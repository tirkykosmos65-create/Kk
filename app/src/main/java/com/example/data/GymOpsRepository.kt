package com.example.data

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

class GymOpsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun compactMap(raw: Map<String, Any?>): Map<String, Any> =
        raw.filterValues { it != null }.mapValues { it.value!! }

    // -------------------------------------------------------------------------
    // Attendance (Daily & QR Check-in, deduplicated per date_memberId)
    // -------------------------------------------------------------------------

    fun observeAttendanceForOwner(gymId: String, ownerUid: String): Flow<List<AttendanceRecord>> =
        db.collection("gyms").document(gymId).collection("attendance")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AttendanceRecord::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.checkedInAt?.seconds ?: 0L }
            }

    fun observeAttendanceForMember(gymId: String, memberAuthUid: String): Flow<List<AttendanceRecord>> =
        db.collection("gyms").document(gymId).collection("attendance")
            .whereEqualTo("memberAuthUid", memberAuthUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AttendanceRecord::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.date }
            }

    suspend fun checkInMember(
        gymId: String,
        member: Member,
        date: String,
        method: String // "manual" | "qr"
    ): Result<Boolean> {
        val docId = "${date}_${member.id}"
        val path = "gyms/$gymId/attendance/$docId"
        return try {
            val uid = requireUserId()
            require(DateUtils.isValidIsoDate(date)) { "Date must be YYYY-MM-DD." }
            val safeMethod = if (method == "qr") "qr" else "manual"
            val ref = db.collection("gyms").document(gymId).collection("attendance").document(docId)
            val existing = ref.get().await()
            if (existing.exists()) {
                return Result.success(false) // Already checked in today
            }
            val payload = compactMap(
                mapOf(
                    "gymId" to gymId,
                    "ownerUid" to uid,
                    "memberId" to member.id,
                    "memberName" to member.name.take(100),
                    "memberAuthUid" to member.memberAuthUid?.takeIf { it.isNotBlank() },
                    "date" to date,
                    "checkInMethod" to safeMethod,
                    "checkedInAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            ref.set(payload).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeAttendance(gymId: String, attendanceId: String): Result<Unit> {
        val path = "gyms/$gymId/attendance/$attendanceId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId).collection("attendance").document(attendanceId)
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

    // -------------------------------------------------------------------------
    // Trainers
    // -------------------------------------------------------------------------

    fun observeTrainersForOwner(gymId: String, ownerUid: String): Flow<List<Trainer>> =
        db.collection("gyms").document(gymId).collection("trainers")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Trainer::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }

    suspend fun saveTrainer(
        gymId: String,
        trainerId: String?,
        name: String,
        phone: String,
        email: String?,
        specialty: String,
        photoUrl: String?,
        salary: Double,
        schedule: String,
        active: Boolean
    ): Result<String> {
        val isCreate = trainerId.isNullOrBlank()
        val id = if (isCreate) "trn_${UUID.randomUUID().toString().replace("-", "").take(12)}" else trainerId!!
        val path = "gyms/$gymId/trainers/$id"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 1..100) { "Trainer name is required." }
            require(phone.trim().length in 5..30) { "Valid contact number is required." }
            require(specialty.trim().length in 1..100) { "Specialty is required." }
            require(salary in 0.0..10_000_000.0) { "Salary must be non-negative." }
            require(schedule.trim().length in 1..200) { "Schedule is required." }

            val ref = db.collection("gyms").document(gymId).collection("trainers").document(id)
            if (isCreate) {
                ref.set(
                    compactMap(
                        mapOf(
                            "gymId" to gymId,
                            "ownerUid" to uid,
                            "name" to name.trim(),
                            "phone" to phone.trim(),
                            "email" to email?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                            "specialty" to specialty.trim(),
                            "photoUrl" to photoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                            "salary" to salary,
                            "schedule" to schedule.trim(),
                            "active" to active,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                ).await()
            } else {
                ref.update(
                    compactMap(
                        mapOf(
                            "name" to name.trim(),
                            "phone" to phone.trim(),
                            "email" to (email?.trim()?.take(200) ?: ""),
                            "specialty" to specialty.trim(),
                            "photoUrl" to (photoUrl?.trim()?.take(500) ?: ""),
                            "salary" to salary,
                            "schedule" to schedule.trim(),
                            "active" to active,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                ).await()
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTrainer(gymId: String, trainerId: String): Result<Unit> {
        val path = "gyms/$gymId/trainers/$trainerId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId).collection("trainers").document(trainerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Workouts & Member Assignment
    // -------------------------------------------------------------------------

    fun observeWorkoutsForOwner(gymId: String, ownerUid: String): Flow<List<WorkoutPlan>> =
        db.collection("gyms").document(gymId).collection("workouts")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WorkoutPlan::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeWorkoutsForMember(gymId: String, memberAuthUid: String): Flow<List<WorkoutPlan>> =
        db.collection("gyms").document(gymId).collection("workouts")
            .whereArrayContains("assignedMemberAuthUids", memberAuthUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(WorkoutPlan::class.java, ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun saveWorkoutPlan(
        gymId: String,
        workoutId: String?,
        title: String,
        level: String,
        goal: String,
        weeklySchedule: String,
        exercises: List<WorkoutExercise>,
        assignedMembers: List<Member>,
        previousAssignedMemberIds: List<String> = emptyList()
    ): Result<String> {
        val isCreate = workoutId.isNullOrBlank()
        val id = if (isCreate) "wrk_${UUID.randomUUID().toString().replace("-", "").take(12)}" else workoutId!!
        val path = "gyms/$gymId/workouts/$id"
        return try {
            val uid = requireUserId()
            require(title.trim().length in 1..120) { "Workout title is required." }
            require(goal.trim().length in 1..120) { "Goal is required." }
            require(weeklySchedule.trim().length in 1..300) { "Weekly schedule is required." }
            val safeLevel = if (level in listOf("beginner", "intermediate", "advanced")) level else "intermediate"
            val boundedExercises = exercises.filter { it.name.isNotBlank() }.take(40).map { it.toMap() }
            val memberIds = assignedMembers.map { it.id }.distinct().take(100)
            val memberIdSet = memberIds.toSet()
            val memberAuthUids = assignedMembers.mapNotNull { it.memberAuthUid?.takeIf { s -> s.isNotBlank() } }
                .distinct().take(100)

            val ref = db.collection("gyms").document(gymId).collection("workouts").document(id)
            if (isCreate) {
                ref.set(
                    mapOf(
                        "gymId" to gymId,
                        "ownerUid" to uid,
                        "title" to title.trim(),
                        "level" to safeLevel,
                        "goal" to goal.trim(),
                        "weeklySchedule" to weeklySchedule.trim(),
                        "exercises" to boundedExercises,
                        "assignedMemberIds" to memberIds,
                        "assignedMemberAuthUids" to memberAuthUids,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "title" to title.trim(),
                        "level" to safeLevel,
                        "goal" to goal.trim(),
                        "weeklySchedule" to weeklySchedule.trim(),
                        "exercises" to boundedExercises,
                        "assignedMemberIds" to memberIds,
                        "assignedMemberAuthUids" to memberAuthUids,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Sync member summary fields for both newly assigned and unassigned members
            val removedIds = previousAssignedMemberIds.filter { it.isNotBlank() && it !in memberIdSet }
            val updates = mutableListOf<Pair<String, Map<String, Any>>>()
            assignedMembers.take(100).forEach { m ->
                updates.add(
                    m.id to mapOf(
                        "assignedWorkoutId" to id,
                        "assignedWorkoutTitle" to title.trim().take(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            removedIds.take(100).forEach { remId ->
                updates.add(
                    remId to mapOf(
                        "assignedWorkoutId" to "",
                        "assignedWorkoutTitle" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            updates.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (mId, data) ->
                    val mRef = db.collection("gyms").document(gymId).collection("members").document(mId)
                    batch.update(mRef, data)
                }
                batch.commit().await()
            }
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkoutPlan(
        gymId: String,
        workoutId: String,
        assignedMemberIds: List<String> = emptyList()
    ): Result<Unit> {
        val path = "gyms/$gymId/workouts/$workoutId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("gyms").document(gymId).collection("workouts").document(workoutId))
            assignedMemberIds.filter { it.isNotBlank() }.take(100).forEach { mId ->
                val mRef = db.collection("gyms").document(gymId).collection("members").document(mId)
                batch.update(
                    mRef,
                    mapOf(
                        "assignedWorkoutId" to "",
                        "assignedWorkoutTitle" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Fee Reminders & Server-Managed Backend Readiness Status
    // -------------------------------------------------------------------------

    fun observeRemindersForOwner(gymId: String, ownerUid: String): Flow<List<ReminderLog>> =
        db.collection("gyms").document(gymId).collection("reminders")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ReminderLog::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    /**
     * Reads gyms/{gymId}/system/reminderStatus — written ONLY by deployed Cloud Functions (Admin SDK).
     * If missing, returns ReminderBackendStatus(backendDeployed = false) so the UI honestly reports
     * that scheduled WhatsApp/SMS reminders are NOT active.
     */
    fun observeReminderBackendStatus(gymId: String): Flow<ReminderBackendStatus> =
        db.collection("gyms").document(gymId).collection("system").document("reminderStatus")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(ReminderBackendStatus::class.java, ServerTimestampBehavior.ESTIMATE)
                        ?: ReminderBackendStatus(gymId = gymId, backendDeployed = false)
                } else {
                    ReminderBackendStatus(gymId = gymId, backendDeployed = false)
                }
            }

    /**
     * Queues a manual reminder request.
     * NEVER fakes 'sent' status! If the Cloud Functions backend is not configured/deployed,
     * status is recorded honestly as 'skipped_unconfigured' with an explanation; otherwise 'queued'
     * for the onDocumentCreated Cloud Function trigger to dispatch via WhatsApp/Twilio.
     */
    suspend fun queueManualReminder(
        gymId: String,
        member: Member,
        channel: String, // "whatsapp" | "sms" | "both"
        message: String,
        backendStatus: ReminderBackendStatus,
        stage: String = "manual"
    ): Result<String> {
        val validStages = setOf(
            "before_7d", "before_3d", "due_day", "overdue_3d",
            "overdue_6d", "overdue_9d", "overdue_recurring", "expiry", "manual"
        )
        val safeStage = if (stage in validStages) stage else "manual"
        val expirySafe = member.expiryDate.ifBlank { DateUtils.todayIso() }
        val reminderId = "rem_man_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "gyms/$gymId/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            require(message.trim().length in 1..1000) { "Reminder message cannot be empty." }
            val safeChannel = if (channel in listOf("whatsapp", "sms", "both")) channel else "whatsapp"

            val channelReady = when (safeChannel) {
                "whatsapp" -> backendStatus.backendDeployed && backendStatus.whatsappReady
                "sms" -> backendStatus.backendDeployed && backendStatus.twilioReady
                else -> backendStatus.backendDeployed && (backendStatus.whatsappReady || backendStatus.twilioReady)
            }
            val status = if (channelReady) "queued" else "skipped_unconfigured"
            val errorNote = if (channelReady) null else
                "Cloud Functions reminder backend or WhatsApp/Twilio secrets are not deployed yet. See README to activate."
            val dedupeKey = "${member.id}_${expirySafe}_${safeStage}_${DateUtils.todayIso()}_${reminderId.takeLast(4)}"

            val payload = compactMap(
                mapOf(
                    "gymId" to gymId,
                    "ownerUid" to uid,
                    "memberId" to member.id,
                    "memberName" to member.name.take(100),
                    "memberPhone" to member.phone.take(30),
                    "expiryDate" to expirySafe,
                    "stage" to safeStage,
                    "channel" to safeChannel,
                    "amountDue" to member.pendingFees.coerceAtLeast(0.0),
                    "message" to message.trim().take(1000),
                    "status" to status,
                    "errorMessage" to errorNote,
                    "dedupeKey" to dedupeKey,
                    "triggeredBy" to "manual",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("gyms").document(gymId).collection("reminders").document(reminderId)
                .set(payload)
                .await()
            Result.success(status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // Notifications & Super Admin Announcements
    // -------------------------------------------------------------------------

    fun observeNotificationsForOwner(gymId: String, ownerUid: String): Flow<List<GymNotification>> =
        db.collection("gyms").document(gymId).collection("notifications")
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GymNotification::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeNotificationsForMember(gymId: String, memberAuthUid: String): Flow<List<GymNotification>> =
        db.collection("gyms").document(gymId).collection("notifications")
            .whereEqualTo("memberAuthUid", memberAuthUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(GymNotification::class.java, ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun createNotification(
        gymId: String,
        gymOwnerUid: String,
        type: String,
        title: String,
        body: String,
        audience: String = "owner",
        memberAuthUid: String? = null
    ): Result<Unit> {
        val id = "ntf_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "gyms/$gymId/notifications/$id"
        return try {
            requireUserId()
            val safeType = if (type in listOf("new_member", "expiry", "fee_due", "payment_confirmed", "announcement"))
                type else "announcement"
            val safeAudience = if (audience in listOf("owner", "member", "all")) audience else "owner"
            val payload = compactMap(
                mapOf(
                    "gymId" to gymId,
                    "ownerUid" to gymOwnerUid,
                    "type" to safeType,
                    "title" to title.trim().take(140),
                    "body" to body.trim().take(600),
                    "memberAuthUid" to memberAuthUid?.takeIf { it.isNotBlank() },
                    "audience" to safeAudience,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            db.collection("gyms").document(gymId).collection("notifications").document(id)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(gymId: String, notificationId: String): Result<Unit> {
        val path = "gyms/$gymId/notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId).collection("notifications").document(notificationId)
                .update(mapOf("read" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(gymId: String, unreadIds: List<String>): Result<Unit> {
        val path = "gyms/$gymId/notifications"
        if (unreadIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId()
            unreadIds.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    val ref = db.collection("gyms").document(gymId).collection("notifications").document(id)
                    batch.update(ref, mapOf("read" to true))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNotification(gymId: String, notificationId: String): Result<Unit> {
        val path = "gyms/$gymId/notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("gyms").document(gymId).collection("notifications").document(notificationId)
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
}
