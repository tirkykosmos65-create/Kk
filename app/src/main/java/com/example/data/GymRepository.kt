package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class GymRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    internal fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun compactMap(raw: Map<String, Any?>): Map<String, Any> =
        raw.filterValues { it != null }.mapValues { it.value!! }

    // -------------------------------------------------------------------------
    // User Profile & Role Bootstrap
    // -------------------------------------------------------------------------

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                else null
            }

    /**
     * Ensures users/{uid} exists. Self-signup is strictly limited to role = "owner".
     * Bootstrapped Super Admin matches verified email or /admins/{uid} doc.
     */
    suspend fun ensureUserProfile(
        uid: String,
        email: String,
        displayName: String,
        photoUrl: String?
    ): Result<UserProfile> {
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Authenticated user mismatch." }
            val ref = db.collection("users").document(uid)
            val existing = ref.get().await()
            if (existing.exists()) {
                val profile = existing.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(id = uid, role = "owner", displayName = displayName, email = email)
                return Result.success(profile)
            }

            val isAdminDoc = try {
                db.collection("admins").document(uid).get().await().exists()
            } catch (_: Exception) {
                false
            }
            val user = auth.currentUser
            val isVerifiedBootstrapAdmin =
                user?.isEmailVerified == true && user.email.equals(SUPER_ADMIN_EMAIL, ignoreCase = true)

            val assignedRole = if (isAdminDoc || isVerifiedBootstrapAdmin) "super_admin" else "owner"
            val safeName = displayName.trim().ifBlank { email.substringBefore("@").ifBlank { "Gym User" } }.take(100)
            val safeEmail = email.trim().ifBlank { "user@ironpulse.app" }.take(200)

            val payload = compactMap(
                mapOf(
                    "role" to assignedRole,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            ref.set(payload).await()
            Result.success(
                UserProfile(
                    id = uid,
                    role = assignedRole,
                    displayName = safeName,
                    email = safeEmail,
                    photoUrl = photoUrl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Super Admin Queries & Actions
    // -------------------------------------------------------------------------

    fun observeAllGyms(): Flow<List<Gym>> =
        db.collection("gyms")
            .snapshots()
            .map { snap ->
                snap.toObjects(Gym::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun updateGymStatus(gymId: String, newStatus: GymStatus, note: String?): Result<Unit> {
        val path = "gyms/$gymId"
        return try {
            requireUserId()
            require(gymId.isNotBlank()) { "Gym ID is required." }
            val cleanNote = note?.trim()?.take(300) ?: ""
            db.collection("gyms").document(gymId)
                .update(
                    mapOf(
                        "status" to newStatus.wire,
                        "statusNote" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Super Admin links an existing signed-in user to a specific gym member record (role = 'member'),
     * and backfills memberAuthUid across historical payments, attendance, and assigned workouts.
     * Self-signup can NEVER call this due to firestore.rules.
     */
    suspend fun linkUserToMember(
        targetUid: String,
        gymId: String,
        memberId: String
    ): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            require(targetUid.isNotBlank() && gymId.isNotBlank() && memberId.isNotBlank()) {
                "User UID, Gym ID, and Member ID are required."
            }
            val gymRef = db.collection("gyms").document(gymId)
            val memberRef = gymRef.collection("members").document(memberId)
            val memberSnap = memberRef.get().await()
            require(memberSnap.exists()) { "Member document not found in selected gym." }

            val batch = db.batch()
            batch.update(
                db.collection("users").document(targetUid),
                mapOf(
                    "role" to "member",
                    "gymId" to gymId,
                    "memberId" to memberId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                memberRef,
                mapOf(
                    "memberAuthUid" to targetUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            // Backfill historical payments, attendance, and assigned workouts so the member portal is complete immediately.
            val backfillOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()
            val paySnap = gymRef.collection("payments").whereEqualTo("memberId", memberId).get().await()
            paySnap.documents.forEach { doc ->
                backfillOps.add(
                    doc.reference to mapOf(
                        "memberAuthUid" to targetUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val attSnap = gymRef.collection("attendance").whereEqualTo("memberId", memberId).get().await()
            attSnap.documents.forEach { doc ->
                backfillOps.add(doc.reference to mapOf("memberAuthUid" to targetUid))
            }
            val wrkSnap = gymRef.collection("workouts").whereArrayContains("assignedMemberIds", memberId).get().await()
            wrkSnap.documents.forEach { doc ->
                val existingUids = (doc.get("assignedMemberAuthUids") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toMutableSet() ?: mutableSetOf()
                existingUids.add(targetUid)
                backfillOps.add(
                    doc.reference to mapOf(
                        "assignedMemberAuthUids" to existingUids.take(100),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            backfillOps.chunked(400).forEach { chunk ->
                val b = db.batch()
                chunk.forEach { (ref, updates) -> b.update(ref, updates) }
                b.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Super Admin unlinks a member portal account back to 'owner' role and clears memberAuthUid on the member record.
     */
    suspend fun unlinkUserFromMember(
        targetUid: String,
        gymId: String?,
        memberId: String?
    ): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            val activeUid = requireUserId()
            require(targetUid != activeUid) { "You cannot modify your own Super Admin account here." }
            val batch = db.batch()
            batch.update(
                db.collection("users").document(targetUid),
                mapOf(
                    "role" to "owner",
                    "gymId" to "",
                    "memberId" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!gymId.isNullOrBlank() && !memberId.isNullOrBlank()) {
                val gymRef = db.collection("gyms").document(gymId)
                val memRef = gymRef.collection("members").document(memberId)
                if (memRef.get().await().exists()) {
                    batch.update(
                        memRef,
                        mapOf(
                            "memberAuthUid" to "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val wrkSnap = gymRef.collection("workouts")
                    .whereArrayContains("assignedMemberAuthUids", targetUid)
                    .get().await()
                wrkSnap.documents.forEach { doc ->
                    val remaining = (doc.get("assignedMemberAuthUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it != targetUid }
                        .orEmpty()
                    batch.update(
                        doc.reference,
                        mapOf(
                            "assignedMemberAuthUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun getGymMembersOnce(gymId: String): Result<List<Member>> {
        val path = "gyms/$gymId/members"
        return try {
            requireUserId()
            val snap = db.collection("gyms").document(gymId).collection("members").get().await()
            Result.success(snap.toObjects(Member::class.java, ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun recalculateGymCountersAsAdmin(gymId: String): Result<Triple<Long, Long, Double>> {
        val path = "gyms/$gymId"
        return try {
            requireUserId()
            val today = DateUtils.todayIso()
            val gymRef = db.collection("gyms").document(gymId)
            val members = gymRef.collection("members").get().await()
                .toObjects(Member::class.java, ServerTimestampBehavior.ESTIMATE)
            val payments = gymRef.collection("payments").get().await()
                .toObjects(Payment::class.java, ServerTimestampBehavior.ESTIMATE)
            val total = members.size.toLong()
            val active = members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE }.toLong()
            val revenue = payments.filter { it.parsedStatus == PaymentStatus.PAID }.sumOf { it.amount }
            gymRef.update(
                mapOf(
                    "memberCount" to total,
                    "activeMemberCount" to active,
                    "totalConfirmedRevenue" to revenue,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Triple(total, active, revenue))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Gym Owner Profile & Creation
    // -------------------------------------------------------------------------

    fun observeOwnedGyms(ownerUid: String): Flow<List<Gym>> =
        db.collection("gyms")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap -> snap.toObjects(Gym::class.java, ServerTimestampBehavior.ESTIMATE) }

    fun observeGym(gymId: String): Flow<Gym?> =
        db.collection("gyms").document(gymId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) snap.toObject(Gym::class.java, ServerTimestampBehavior.ESTIMATE)
                else null
            }

    suspend fun createGymProfile(
        name: String,
        address: String,
        phone: String,
        logoUrl: String?,
        ownerName: String,
        ownerEmail: String,
        bindToUserDoc: Boolean
    ): Result<String> {
        val gymId = "gym_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "gyms/$gymId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanAddress = address.trim()
            val cleanPhone = phone.trim()
            require(cleanName.length in 2..100) { "Gym name must be 2 to 100 characters." }
            require(cleanAddress.length in 2..300) { "Address must be 2 to 300 characters." }
            require(cleanPhone.length in 5..30) { "Phone must be 5 to 30 characters." }

            val payload = compactMap(
                mapOf(
                    "name" to cleanName,
                    "status" to "pending", // Enforced by firestore.rules; cannot self-approve
                    "ownerUid" to uid,
                    "ownerName" to ownerName.trim().ifBlank { "Owner" }.take(100),
                    "ownerEmail" to ownerEmail.trim().ifBlank { "owner@ironpulse.app" }.take(200),
                    "address" to cleanAddress,
                    "phone" to cleanPhone,
                    "logoUrl" to logoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                    "remindersConfig" to RemindersConfig().toMap(),
                    "memberCount" to 0L,
                    "activeMemberCount" to 0L,
                    "totalConfirmedRevenue" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("gyms").document(gymId).set(payload).await()
            if (bindToUserDoc) {
                db.collection("users").document(uid)
                    .update(
                        mapOf(
                            "gymId" to gymId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
            }
            Result.success(gymId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGymProfile(
        gymId: String,
        name: String,
        address: String,
        phone: String,
        logoUrl: String?
    ): Result<Unit> {
        val path = "gyms/$gymId"
        return try {
            requireUserId()
            require(name.trim().length in 2..100) { "Gym name must be 2 to 100 characters." }
            require(address.trim().length in 2..300) { "Address must be 2 to 300 characters." }
            require(phone.trim().length in 5..30) { "Phone must be 5 to 30 characters." }
            val updates = mutableMapOf<String, Any?>(
                "name" to name.trim(),
                "address" to address.trim(),
                "phone" to phone.trim(),
                "logoUrl" to (logoUrl?.trim()?.take(500) ?: ""),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("gyms").document(gymId).update(compactMap(updates)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRemindersConfig(gymId: String, config: RemindersConfig): Result<Unit> {
        val path = "gyms/$gymId"
        return try {
            requireUserId()
            require(config.messageTemplate.trim().length in 5..600) {
                "Fee reminder message must be 5 to 600 characters."
            }
            require(config.expiryTemplate.trim().length in 5..600) {
                "Expiry reminder message must be 5 to 600 characters."
            }
            db.collection("gyms").document(gymId)
                .update(
                    mapOf(
                        "remindersConfig" to config.toMap(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncGymCounters(
        gymId: String,
        memberCount: Long,
        activeMemberCount: Long,
        totalConfirmedRevenue: Double
    ): Result<Unit> {
        val path = "gyms/$gymId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId)
                .update(
                    mapOf(
                        "memberCount" to memberCount.coerceAtLeast(0L),
                        "activeMemberCount" to activeMemberCount.coerceAtLeast(0L),
                        "totalConfirmedRevenue" to totalConfirmedRevenue.coerceAtLeast(0.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Members
    // -------------------------------------------------------------------------

    fun observeMembersForOwner(gymId: String, ownerUid: String): Flow<List<Member>> =
        db.collection("gyms").document(gymId).collection("members")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Member::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeOwnMemberRecord(gymId: String, memberAuthUid: String): Flow<Member?> =
        db.collection("gyms").document(gymId).collection("members")
            .whereEqualTo("memberAuthUid", memberAuthUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Member::class.java, ServerTimestampBehavior.ESTIMATE).firstOrNull()
            }

    suspend fun addMember(
        gymId: String,
        name: String,
        phone: String,
        email: String?,
        address: String,
        photoUrl: String?,
        joiningDate: String,
        planId: String?,
        planName: String,
        planPrice: Double,
        startDate: String,
        expiryDate: String,
        pendingFees: Double
    ): Result<String> {
        val memberId = "mem_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "gyms/$gymId/members/$memberId"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 1..100) { "Member name is required (max 100 chars)." }
            require(phone.trim().length in 5..30) { "Valid phone number is required." }
            require(address.trim().length in 1..300) { "Address is required." }
            require(DateUtils.isValidIsoDate(joiningDate)) { "Joining date must be YYYY-MM-DD." }
            require(DateUtils.isValidIsoDate(startDate)) { "Start date must be YYYY-MM-DD." }
            require(DateUtils.isValidIsoDate(expiryDate)) { "Expiry date must be YYYY-MM-DD." }
            require(planName.trim().length in 1..100) { "Plan name is required." }
            require(planPrice >= 0.0) { "Plan price must be 0 or greater." }
            require(pendingFees >= 0.0) { "Pending fees must be 0 or greater." }

            val qrCode = "IRONPULSE:$gymId:$memberId"
            val computedStatus = if (expiryDate < DateUtils.todayIso()) "expired" else "active"

            val payload = compactMap(
                mapOf(
                    "gymId" to gymId,
                    "ownerUid" to uid,
                    "name" to name.trim(),
                    "phone" to phone.trim(),
                    "email" to email?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                    "address" to address.trim(),
                    "photoUrl" to photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                    "joiningDate" to joiningDate,
                    "planId" to planId?.takeIf { it.isNotBlank() }?.take(128),
                    "planName" to planName.trim(),
                    "planPrice" to planPrice,
                    "startDate" to startDate,
                    "expiryDate" to expiryDate,
                    "pendingFees" to pendingFees,
                    "status" to computedStatus,
                    "qrCode" to qrCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("gyms").document(gymId).collection("members").document(memberId)
                .set(payload)
                .await()
            Result.success(memberId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMember(
        gymId: String,
        memberId: String,
        name: String,
        phone: String,
        email: String?,
        address: String,
        photoUrl: String?,
        joiningDate: String,
        planId: String?,
        planName: String,
        planPrice: Double,
        startDate: String,
        expiryDate: String,
        pendingFees: Double,
        status: String
    ): Result<Unit> {
        val path = "gyms/$gymId/members/$memberId"
        return try {
            requireUserId()
            require(memberId.isNotBlank()) { "Member ID is required." }
            require(name.trim().length in 1..100) { "Member name is required." }
            require(phone.trim().length in 5..30) { "Valid phone number is required." }
            require(address.trim().length in 1..300) { "Address is required." }
            require(DateUtils.isValidIsoDate(joiningDate) && DateUtils.isValidIsoDate(startDate) && DateUtils.isValidIsoDate(expiryDate)) {
                "Dates must follow YYYY-MM-DD format."
            }
            val cleanStatus = if (status in listOf("active", "expired", "inactive")) status else "active"
            val updates = compactMap(
                mapOf(
                    "name" to name.trim(),
                    "phone" to phone.trim(),
                    "email" to (email?.trim()?.take(200) ?: ""),
                    "address" to address.trim(),
                    "photoUrl" to (photoUrl?.trim()?.take(500) ?: ""),
                    "joiningDate" to joiningDate,
                    "planId" to (planId?.take(128) ?: ""),
                    "planName" to planName.trim().take(100),
                    "planPrice" to planPrice.coerceAtLeast(0.0),
                    "startDate" to startDate,
                    "expiryDate" to expiryDate,
                    "pendingFees" to pendingFees.coerceAtLeast(0.0),
                    "status" to cleanStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("gyms").document(gymId).collection("members").document(memberId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMember(gymId: String, memberId: String): Result<Unit> {
        val path = "gyms/$gymId/members/$memberId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId).collection("members").document(memberId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Renews a member's plan dates and adds the renewal fee to pendingFees.
     * If recordPendingMethod is provided, also logs a pending_confirmation (Cash/UPI)
     * or unverified (Gateway) payment record — NEVER fakes 'paid' status.
     */
    suspend fun renewMemberPlan(
        gymId: String,
        member: Member,
        planId: String?,
        planName: String,
        planPrice: Double,
        newStartDate: String,
        newExpiryDate: String,
        addFeeToPending: Boolean,
        recordPendingMethod: PaymentMethod? = null,
        referenceNo: String? = null,
        gatewayOrderId: String? = null
    ): Result<Unit> {
        val path = "gyms/$gymId/members/${member.id}"
        return try {
            val uid = requireUserId()
            require(planName.trim().length in 1..100) { "Plan name is required." }
            require(planPrice >= 0.0) { "Plan price must be 0 or greater." }
            require(DateUtils.isValidIsoDate(newStartDate) && DateUtils.isValidIsoDate(newExpiryDate)) {
                "Dates must follow YYYY-MM-DD format."
            }
            val updatedPending = if (addFeeToPending) (member.pendingFees + planPrice).coerceAtLeast(0.0) else member.pendingFees
            val batch = db.batch()
            val memRef = db.collection("gyms").document(gymId).collection("members").document(member.id)
            batch.update(
                memRef,
                mapOf(
                    "planId" to (planId?.take(128) ?: ""),
                    "planName" to planName.trim().take(100),
                    "planPrice" to planPrice,
                    "startDate" to newStartDate,
                    "expiryDate" to newExpiryDate,
                    "pendingFees" to updatedPending,
                    "status" to if (newExpiryDate >= DateUtils.todayIso()) "active" else "expired",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (recordPendingMethod != null && planPrice > 0.0) {
                val paymentId = "pay_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val today = DateUtils.todayIso()
                val receiptNo = "IP-${today.replace("-", "")}-${paymentId.takeLast(5).uppercase()}"
                val initialStatus = if (recordPendingMethod == PaymentMethod.GATEWAY) {
                    PaymentStatus.UNVERIFIED.wire
                } else {
                    PaymentStatus.PENDING_CONFIRMATION.wire
                }
                val payPayload = compactMap(
                    mapOf(
                        "gymId" to gymId,
                        "ownerUid" to uid,
                        "memberId" to member.id,
                        "memberName" to member.name.take(100),
                        "memberPhone" to member.phone.take(30),
                        "memberAuthUid" to member.memberAuthUid?.takeIf { it.isNotBlank() },
                        "planId" to planId?.takeIf { it.isNotBlank() },
                        "planName" to planName.trim().take(100),
                        "amount" to planPrice,
                        "method" to recordPendingMethod.wire,
                        "status" to initialStatus,
                        "referenceNo" to referenceNo?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                        "receiptNo" to receiptNo,
                        "notes" to "Plan renewal ($newStartDate to $newExpiryDate)",
                        "paymentDate" to today,
                        "gatewayOrderId" to gatewayOrderId?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                        "gatewayVerified" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("gyms").document(gymId).collection("payments").document(paymentId),
                    payPayload
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Membership Plans
    // -------------------------------------------------------------------------

    fun observePlansForOwner(gymId: String, ownerUid: String): Flow<List<MembershipPlan>> =
        db.collection("gyms").document(gymId).collection("plans")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MembershipPlan::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.price }
            }

    suspend fun savePlan(
        gymId: String,
        planId: String?,
        name: String,
        cycle: PlanCycle,
        price: Double,
        durationDays: Long,
        description: String?,
        active: Boolean
    ): Result<String> {
        val isCreate = planId.isNullOrBlank()
        val id = if (isCreate) "plan_${UUID.randomUUID().toString().replace("-", "").take(12)}" else planId!!
        val path = "gyms/$gymId/plans/$id"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 1..80) { "Plan name must be 1 to 80 characters." }
            require(price in 0.0..10_000_000.0) { "Price must be non-negative." }
            require(durationDays in 1L..3650L) { "Duration must be between 1 and 3650 days." }

            val ref = db.collection("gyms").document(gymId).collection("plans").document(id)
            if (isCreate) {
                val payload = compactMap(
                    mapOf(
                        "gymId" to gymId,
                        "ownerUid" to uid,
                        "name" to name.trim(),
                        "cycle" to cycle.wire,
                        "price" to price,
                        "durationDays" to durationDays,
                        "description" to description?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                ref.set(payload).await()
            } else {
                val updates = compactMap(
                    mapOf(
                        "name" to name.trim(),
                        "cycle" to cycle.wire,
                        "price" to price,
                        "durationDays" to durationDays,
                        "description" to (description?.trim()?.take(300) ?: ""),
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                ref.update(updates).await()
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePlan(gymId: String, planId: String): Result<Unit> {
        val path = "gyms/$gymId/plans/$planId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId).collection("plans").document(planId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Payments (Strict verification rules: NO fake payment success!)
    // -------------------------------------------------------------------------

    fun observePaymentsForOwner(gymId: String, ownerUid: String): Flow<List<Payment>> =
        db.collection("gyms").document(gymId).collection("payments")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Payment::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observePaymentsForMember(gymId: String, memberAuthUid: String): Flow<List<Payment>> =
        db.collection("gyms").document(gymId).collection("payments")
            .whereEqualTo("memberAuthUid", memberAuthUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Payment::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    /**
     * Records a new payment.
     * - Cash / UPI MUST start as 'pending_confirmation' until the owner confirms receipt.
     * - Online Gateway MUST start as 'unverified' with gatewayVerified = false (only webhook can mark paid).
     */
    suspend fun recordPayment(
        gymId: String,
        member: Member,
        amount: Double,
        method: PaymentMethod,
        referenceNo: String?,
        gatewayOrderId: String?,
        notes: String?,
        paymentDate: String
    ): Result<String> {
        val paymentId = "pay_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val receiptNo = "IP-${paymentDate.replace("-", "")}-${paymentId.takeLast(5).uppercase()}"
        val path = "gyms/$gymId/payments/$paymentId"
        return try {
            val uid = requireUserId()
            require(amount > 0.0 && amount <= 10_000_000.0) { "Amount must be greater than zero." }
            require(DateUtils.isValidIsoDate(paymentDate)) { "Payment date must be YYYY-MM-DD." }

            val initialStatus = when (method) {
                PaymentMethod.CASH, PaymentMethod.UPI -> PaymentStatus.PENDING_CONFIRMATION.wire
                PaymentMethod.GATEWAY -> PaymentStatus.UNVERIFIED.wire
            }

            val payload = compactMap(
                mapOf(
                    "gymId" to gymId,
                    "ownerUid" to uid,
                    "memberId" to member.id,
                    "memberName" to member.name.take(100),
                    "memberPhone" to member.phone.take(30),
                    "memberAuthUid" to member.memberAuthUid?.takeIf { it.isNotBlank() },
                    "planId" to member.planId?.takeIf { it.isNotBlank() },
                    "planName" to member.planName.ifBlank { "Custom" }.take(100),
                    "amount" to amount,
                    "method" to method.wire,
                    "status" to initialStatus,
                    "referenceNo" to referenceNo?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                    "receiptNo" to receiptNo,
                    "notes" to notes?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    "paymentDate" to paymentDate,
                    "gatewayOrderId" to gatewayOrderId?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                    "gatewayVerified" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("gyms").document(gymId).collection("payments").document(paymentId)
                .set(payload)
                .await()
            Result.success(paymentId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Explicit owner confirmation of a Cash or UPI payment receipt.
     * Refuses online gateway payments (enforced both here and in firestore.rules).
     */
    suspend fun confirmCashOrUpiPayment(
        gymId: String,
        payment: Payment,
        member: Member?,
        referenceNo: String?,
        extendExpiryByDays: Int? = null
    ): Result<Unit> {
        val path = "gyms/$gymId/payments/${payment.id}"
        return try {
            val uid = requireUserId()
            require(payment.parsedMethod != PaymentMethod.GATEWAY) {
                "Online gateway payments cannot be manually confirmed. Awaiting verified server webhook."
            }
            require(payment.parsedStatus == PaymentStatus.PENDING_CONFIRMATION) {
                "Only payments awaiting confirmation can be confirmed."
            }

            val batch = db.batch()
            val payRef = db.collection("gyms").document(gymId).collection("payments").document(payment.id)
            val payUpdates = mutableMapOf<String, Any>(
                "status" to PaymentStatus.PAID.wire,
                "confirmedByUid" to uid,
                "confirmedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!referenceNo.isNullOrBlank()) {
                payUpdates["referenceNo"] = referenceNo.trim().take(120)
            }
            batch.update(payRef, payUpdates)

            if (member != null && member.id.isNotBlank()) {
                val newPending = (member.pendingFees - payment.amount).coerceAtLeast(0.0)
                val memUpdates = mutableMapOf<String, Any>(
                    "pendingFees" to newPending,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (extendExpiryByDays != null && extendExpiryByDays > 0) {
                    val today = DateUtils.todayIso()
                    val baseDate = if (member.expiryDate > today) member.expiryDate else today
                    val newExpiry = DateUtils.addDays(baseDate, extendExpiryByDays)
                    memUpdates["expiryDate"] = newExpiry
                    memUpdates["status"] = "active"
                }
                val memRef = db.collection("gyms").document(gymId).collection("members").document(member.id)
                batch.update(memRef, memUpdates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markPaymentFailed(gymId: String, paymentId: String, reason: String?): Result<Unit> {
        val path = "gyms/$gymId/payments/$paymentId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "status" to PaymentStatus.FAILED.wire,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!reason.isNullOrBlank()) {
                updates["notes"] = reason.trim().take(300)
            }
            db.collection("gyms").document(gymId).collection("payments").document(paymentId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
