package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class IronPulseViewModel(
    private val gymRepo: GymRepository,
    private val opsRepo: GymOpsRepository,
    val currentUserId: String,
    val userEmail: String,
    val userDisplayName: String,
    val userPhotoUrl: String?
) : ViewModel() {

    private val _bootstrapError = MutableStateFlow<String?>(null)
    val bootstrapError: StateFlow<String?> = _bootstrapError.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    // Allows Super Admin to switch cleanly between Platform Console and an optional owned gym
    private val _adminViewOwnGym = MutableStateFlow(false)
    val adminViewOwnGym: StateFlow<Boolean> = _adminViewOwnGym.asStateFlow()

    // Selected gym's members when Super Admin opens "Link Member Account"
    private val _adminLinkingMembers = MutableStateFlow<List<Member>>(emptyList())
    val adminLinkingMembers: StateFlow<List<Member>> = _adminLinkingMembers.asStateFlow()

    init {
        bootstrapProfile()
    }

    fun bootstrapProfile() {
        viewModelScope.launch {
            _bootstrapError.value = null
            val res = gymRepo.ensureUserProfile(
                uid = currentUserId,
                email = userEmail,
                displayName = userDisplayName,
                photoUrl = userPhotoUrl
            )
            res.onFailure { err ->
                _bootstrapError.value = friendlyFirestoreMessage(err, "Unable to initialize user profile.")
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun setAdminViewOwnGym(viewOwn: Boolean) {
        _adminViewOwnGym.value = viewOwn
    }

    // -------------------------------------------------------------------------
    // Active User Profile
    // -------------------------------------------------------------------------

    val userProfileState: StateFlow<UiState<UserProfile?>> = gymRepo.observeUserProfile(currentUserId)
        .toUiStateFlow(OperationType.GET, "users/$currentUserId", currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val currentProfile: Flow<UserProfile?> = userProfileState
        .map { (it as? UiState.Success)?.data }
        .distinctUntilChanged()

    // -------------------------------------------------------------------------
    // Super Admin Streams (only active when role == super_admin)
    // -------------------------------------------------------------------------

    val allGymsState: StateFlow<UiState<List<Gym>>> = currentProfile
        .flatMapLatest { profile ->
            if (profile?.parsedRole == UserRole.SUPER_ADMIN) {
                gymRepo.observeAllGyms().toUiStateFlow(OperationType.LIST, "gyms", currentUserId)
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allUsersState: StateFlow<UiState<List<UserProfile>>> = currentProfile
        .flatMapLatest { profile ->
            if (profile?.parsedRole == UserRole.SUPER_ADMIN) {
                gymRepo.observeAllUsers().toUiStateFlow(OperationType.LIST, "users", currentUserId)
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    // -------------------------------------------------------------------------
    // Gym Owner Streams (strictly filtered by ownerUid == currentUserId)
    // -------------------------------------------------------------------------

    val ownedGymState: StateFlow<UiState<Gym?>> = currentProfile
        .flatMapLatest { profile ->
            val role = profile?.parsedRole
            if (role == UserRole.OWNER || role == UserRole.SUPER_ADMIN) {
                gymRepo.observeOwnedGyms(currentUserId)
                    .map { it.firstOrNull() }
                    .toUiStateFlow(OperationType.LIST, "gyms", currentUserId)
            } else {
                flowOf(UiState.Success(null))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val activeOwnedGymId: Flow<String?> = ownedGymState
        .map { state ->
            val gym = (state as? UiState.Success)?.data
            if (gym != null && gym.parsedStatus == GymStatus.APPROVED) gym.id else null
        }
        .distinctUntilChanged()

    val ownerMembers: StateFlow<UiState<List<Member>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else gymRepo.observeMembersForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/members", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val ownerPlans: StateFlow<UiState<List<MembershipPlan>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else gymRepo.observePlansForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/plans", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val ownerPayments: StateFlow<UiState<List<Payment>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else gymRepo.observePaymentsForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/payments", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val ownerAttendance: StateFlow<UiState<List<AttendanceRecord>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeAttendanceForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/attendance", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val ownerTrainers: StateFlow<UiState<List<Trainer>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeTrainersForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/trainers", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val ownerWorkouts: StateFlow<UiState<List<WorkoutPlan>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeWorkoutsForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/workouts", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val ownerReminders: StateFlow<UiState<List<ReminderLog>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeRemindersForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/reminders", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val reminderBackendStatus: StateFlow<ReminderBackendStatus> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(ReminderBackendStatus(backendDeployed = false))
            else opsRepo.observeReminderBackendStatus(gymId)
                .catch { emit(ReminderBackendStatus(gymId = gymId, backendDeployed = false)) }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            ReminderBackendStatus(backendDeployed = false)
        )

    val ownerNotifications: StateFlow<UiState<List<GymNotification>>> = activeOwnedGymId
        .flatMapLatest { gymId ->
            if (gymId == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeNotificationsForOwner(gymId, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gymId/notifications", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    // -------------------------------------------------------------------------
    // Member Portal Streams (strictly filtered by memberAuthUid == currentUserId)
    // -------------------------------------------------------------------------

    private val memberGymId: Flow<String?> = currentProfile
        .map { if (it?.parsedRole == UserRole.MEMBER) it.gymId?.takeIf { id -> id.isNotBlank() } else null }
        .distinctUntilChanged()

    val memberGym: StateFlow<UiState<Gym?>> = memberGymId
        .flatMapLatest { gid ->
            if (gid == null) flowOf(UiState.Success(null))
            else gymRepo.observeGym(gid).toUiStateFlow(OperationType.GET, "gyms/$gid", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val memberSelf: StateFlow<UiState<Member?>> = memberGymId
        .flatMapLatest { gid ->
            if (gid == null) flowOf(UiState.Success(null))
            else gymRepo.observeOwnMemberRecord(gid, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gid/members", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val memberPayments: StateFlow<UiState<List<Payment>>> = memberGymId
        .flatMapLatest { gid ->
            if (gid == null) flowOf(UiState.Success(emptyList()))
            else gymRepo.observePaymentsForMember(gid, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gid/payments", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val memberAttendance: StateFlow<UiState<List<AttendanceRecord>>> = memberGymId
        .flatMapLatest { gid ->
            if (gid == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeAttendanceForMember(gid, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gid/attendance", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val memberWorkouts: StateFlow<UiState<List<WorkoutPlan>>> = memberGymId
        .flatMapLatest { gid ->
            if (gid == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeWorkoutsForMember(gid, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gid/workouts", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    val memberNotifications: StateFlow<UiState<List<GymNotification>>> = memberGymId
        .flatMapLatest { gid ->
            if (gid == null) flowOf(UiState.Success(emptyList()))
            else opsRepo.observeNotificationsForMember(gid, currentUserId)
                .toUiStateFlow(OperationType.LIST, "gyms/$gid/notifications", currentUserId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Success(emptyList()))

    // -------------------------------------------------------------------------
    // Actions: Super Admin
    // -------------------------------------------------------------------------

    private fun runAction(onRun: suspend () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                onRun()
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateGymStatus(gym: Gym, status: GymStatus, note: String?) = runAction {
        gymRepo.updateGymStatus(gym.id, status, note)
            .onSuccess {
                opsRepo.createNotification(
                    gymId = gym.id,
                    gymOwnerUid = gym.ownerUid,
                    type = "announcement",
                    title = "Gym Status: ${status.label}",
                    body = note?.takeIf { it.isNotBlank() }
                        ?: "Super Admin updated ${gym.name} status to ${status.label}.",
                    audience = "owner"
                )
                _snackbarMessage.value = "${gym.name} marked ${status.label}."
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun broadcastAnnouncement(gyms: List<Gym>, title: String, body: String) = runAction {
        if (title.isBlank() || body.isBlank()) {
            _snackbarMessage.value = "Title and message are required."
            return@runAction
        }
        var sent = 0
        gyms.forEach { g ->
            opsRepo.createNotification(
                gymId = g.id,
                gymOwnerUid = g.ownerUid,
                type = "announcement",
                title = title,
                body = body,
                audience = "all"
            ).onSuccess { sent++ }
        }
        _snackbarMessage.value = "Announcement sent to $sent gym(s)."
    }

    fun loadMembersForAdminLinking(gymId: String) {
        viewModelScope.launch {
            gymRepo.getGymMembersOnce(gymId)
                .onSuccess { _adminLinkingMembers.value = it }
                .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
        }
    }

    fun linkUserToMember(targetUid: String, gymId: String, memberId: String) = runAction {
        gymRepo.linkUserToMember(targetUid, gymId, memberId)
            .onSuccess { _snackbarMessage.value = "User linked to Member portal (past history synced)." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun unlinkUserFromMember(user: UserProfile) = runAction {
        gymRepo.unlinkUserFromMember(user.id, user.gymId, user.memberId)
            .onSuccess { _snackbarMessage.value = "${user.displayName} unlinked back to owner role." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun recalculateGymCountersAsAdmin(gym: Gym) = runAction {
        gymRepo.recalculateGymCountersAsAdmin(gym.id)
            .onSuccess { (total, active, rev) ->
                _snackbarMessage.value = "Synced ${gym.name}: $total members ($active active), ${DateUtils.formatCurrency(rev)}."
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    // -------------------------------------------------------------------------
    // Actions: Gym Registration & Profile
    // -------------------------------------------------------------------------

    fun createGym(name: String, address: String, phone: String, logoUrl: String?) = runAction {
        val profile = (userProfileState.value as? UiState.Success)?.data
        val isOwner = profile?.parsedRole == UserRole.OWNER
        gymRepo.createGymProfile(
            name = name,
            address = address,
            phone = phone,
            logoUrl = logoUrl,
            ownerName = profile?.displayName ?: userDisplayName,
            ownerEmail = profile?.email ?: userEmail,
            bindToUserDoc = isOwner
        ).onSuccess {
            _snackbarMessage.value = "Gym registered! Status is pending Super Admin approval."
        }.onFailure {
            _snackbarMessage.value = friendlyFirestoreMessage(it)
        }
    }

    fun updateGymProfile(gymId: String, name: String, address: String, phone: String, logoUrl: String?) = runAction {
        gymRepo.updateGymProfile(gymId, name, address, phone, logoUrl)
            .onSuccess { _snackbarMessage.value = "Gym profile saved." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun saveRemindersConfig(gymId: String, config: RemindersConfig) = runAction {
        gymRepo.updateRemindersConfig(gymId, config)
            .onSuccess { _snackbarMessage.value = "Reminder templates & schedule saved." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    private suspend fun refreshGymCounters(gymId: String, deltaTotal: Long = 0L, deltaActive: Long = 0L, deltaRevenue: Double = 0.0) {
        val members = (ownerMembers.value as? UiState.Success)?.data.orEmpty()
        val payments = (ownerPayments.value as? UiState.Success)?.data.orEmpty()
        val today = DateUtils.todayIso()
        val total = (members.size.toLong() + deltaTotal).coerceAtLeast(0L)
        val active = (members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE }.toLong() + deltaActive).coerceAtLeast(0L)
        val rev = (payments.filter { it.parsedStatus == PaymentStatus.PAID }.sumOf { it.amount } + deltaRevenue).coerceAtLeast(0.0)
        gymRepo.syncGymCounters(gymId, total, active, rev)
    }

    // -------------------------------------------------------------------------
    // Actions: Members
    // -------------------------------------------------------------------------

    fun addMember(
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
    ) = runAction {
        gymRepo.addMember(
            gymId, name, phone, email, address, photoUrl,
            joiningDate, planId, planName, planPrice, startDate, expiryDate, pendingFees
        ).onSuccess {
            val isActive = expiryDate >= DateUtils.todayIso()
            refreshGymCounters(gymId, deltaTotal = 1L, deltaActive = if (isActive) 1L else 0L)
            opsRepo.createNotification(
                gymId = gymId,
                gymOwnerUid = currentUserId,
                type = "new_member",
                title = "New Member Registered",
                body = "$name joined on $planName (expires ${DateUtils.formatDisplayDate(expiryDate)})."
            )
            if (pendingFees > 0.0) {
                opsRepo.createNotification(
                    gymId = gymId,
                    gymOwnerUid = currentUserId,
                    type = "fee_due",
                    title = "Fee Due: $name",
                    body = "${DateUtils.formatCurrency(pendingFees)} pending for $planName."
                )
            }
            _snackbarMessage.value = "Member $name added."
        }.onFailure {
            _snackbarMessage.value = friendlyFirestoreMessage(it)
        }
    }

    fun updateMember(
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
    ) = runAction {
        gymRepo.updateMember(
            gymId, memberId, name, phone, email, address, photoUrl,
            joiningDate, planId, planName, planPrice, startDate, expiryDate, pendingFees, status
        ).onSuccess {
            refreshGymCounters(gymId)
            _snackbarMessage.value = "Member updated."
        }.onFailure {
            _snackbarMessage.value = friendlyFirestoreMessage(it)
        }
    }

    fun deleteMember(gymId: String, member: Member) = runAction {
        val wasActive = member.effectiveStatus() == MemberStatus.ACTIVE
        gymRepo.deleteMember(gymId, member.id)
            .onSuccess {
                refreshGymCounters(gymId, deltaTotal = -1L, deltaActive = if (wasActive) -1L else 0L)
                _snackbarMessage.value = "Member ${member.name} deleted."
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun renewMemberPlan(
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
    ) = runAction {
        val wasActive = member.effectiveStatus() == MemberStatus.ACTIVE
        val willBeActive = newExpiryDate >= DateUtils.todayIso()
        val deltaActive = when {
            !wasActive && willBeActive -> 1L
            wasActive && !willBeActive -> -1L
            else -> 0L
        }
        gymRepo.renewMemberPlan(
            gymId = gymId,
            member = member,
            planId = planId,
            planName = planName,
            planPrice = planPrice,
            newStartDate = newStartDate,
            newExpiryDate = newExpiryDate,
            addFeeToPending = addFeeToPending,
            recordPendingMethod = recordPendingMethod,
            referenceNo = referenceNo,
            gatewayOrderId = gatewayOrderId
        ).onSuccess {
            refreshGymCounters(gymId, deltaActive = deltaActive)
            opsRepo.createNotification(
                gymId = gymId,
                gymOwnerUid = currentUserId,
                type = "new_member",
                title = "Membership Renewed: ${member.name}",
                body = "Renewed on $planName through ${DateUtils.formatDisplayDate(newExpiryDate)}.",
                audience = if (member.memberAuthUid.isNullOrBlank()) "owner" else "all",
                memberAuthUid = member.memberAuthUid
            )
            _snackbarMessage.value = when (recordPendingMethod) {
                PaymentMethod.GATEWAY ->
                    "Renewed ${member.name} & logged UNVERIFIED gateway payment (awaiting webhook)."
                PaymentMethod.CASH, PaymentMethod.UPI ->
                    "Renewed ${member.name} & logged pending ${recordPendingMethod.label} payment. Confirm receipt to mark Paid."
                null ->
                    "Renewed ${member.name} through ${DateUtils.formatDisplayDate(newExpiryDate)}."
            }
        }.onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    // -------------------------------------------------------------------------
    // Actions: Plans
    // -------------------------------------------------------------------------

    fun savePlan(
        gymId: String,
        planId: String?,
        name: String,
        cycle: PlanCycle,
        price: Double,
        durationDays: Long,
        description: String?,
        active: Boolean
    ) = runAction {
        gymRepo.savePlan(gymId, planId, name, cycle, price, durationDays, description, active)
            .onSuccess { _snackbarMessage.value = if (planId == null) "Plan created." else "Plan updated." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun deletePlan(gymId: String, planId: String) = runAction {
        gymRepo.deletePlan(gymId, planId)
            .onSuccess { _snackbarMessage.value = "Plan deleted." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    // -------------------------------------------------------------------------
    // Actions: Payments (Verified two-step Cash/UPI + Webhook-only Gateway)
    // -------------------------------------------------------------------------

    fun recordPayment(
        gymId: String,
        member: Member,
        amount: Double,
        method: PaymentMethod,
        referenceNo: String?,
        gatewayOrderId: String?,
        notes: String?,
        paymentDate: String
    ) = runAction {
        gymRepo.recordPayment(gymId, member, amount, method, referenceNo, gatewayOrderId, notes, paymentDate)
            .onSuccess {
                _snackbarMessage.value = when (method) {
                    PaymentMethod.GATEWAY ->
                        "Gateway payment recorded as UNVERIFIED. Will update only after server webhook confirms."
                    else ->
                        "${method.label} payment recorded. Tap 'Confirm Receipt' after verifying funds to mark Paid."
                }
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun confirmPaymentReceipt(
        gymId: String,
        payment: Payment,
        member: Member?,
        referenceNo: String?,
        extendDays: Int?
    ) = runAction {
        gymRepo.confirmCashOrUpiPayment(gymId, payment, member, referenceNo, extendDays)
            .onSuccess {
                refreshGymCounters(gymId, deltaRevenue = payment.amount)
                opsRepo.createNotification(
                    gymId = gymId,
                    gymOwnerUid = currentUserId,
                    type = "payment_confirmed",
                    title = "Payment Confirmed: ${payment.memberName}",
                    body = "${DateUtils.formatCurrency(payment.amount)} via ${payment.parsedMethod.label} confirmed (${payment.receiptNo}).",
                    audience = if (member?.memberAuthUid.isNullOrBlank()) "owner" else "all",
                    memberAuthUid = member?.memberAuthUid
                )
                _snackbarMessage.value = "Receipt confirmed! Payment marked Paid."
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun markPaymentFailed(gymId: String, paymentId: String, reason: String?) = runAction {
        gymRepo.markPaymentFailed(gymId, paymentId, reason)
            .onSuccess { _snackbarMessage.value = "Payment marked as failed." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    // -------------------------------------------------------------------------
    // Actions: Attendance
    // -------------------------------------------------------------------------

    fun checkInMember(gymId: String, member: Member, method: String = "manual") = runAction {
        opsRepo.checkInMember(gymId, member, DateUtils.todayIso(), method)
            .onSuccess { created ->
                _snackbarMessage.value = if (created) {
                    "Checked in ${member.name} (${method.uppercase()})."
                } else {
                    "${member.name} is already checked in today."
                }
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun checkInByQrCode(gymId: String, scannedCode: String) = runAction {
        val trimmed = scannedCode.trim()
        val members = (ownerMembers.value as? UiState.Success)?.data.orEmpty()
        val match = members.firstOrNull {
            it.qrCode.equals(trimmed, ignoreCase = true) ||
                it.id.equals(trimmed, ignoreCase = true) ||
                it.phone.filter(Char::isDigit) == trimmed.filter(Char::isDigit).takeIf { d -> d.length >= 6 }
        }
        if (match == null) {
            _snackbarMessage.value = "No member matches QR code: $trimmed"
            return@runAction
        }
        opsRepo.checkInMember(gymId, match, DateUtils.todayIso(), "qr")
            .onSuccess { created ->
                _snackbarMessage.value = if (created) {
                    "QR Check-In confirmed for ${match.name}."
                } else {
                    "${match.name} already checked in today."
                }
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun removeAttendance(gymId: String, attendanceId: String) = runAction {
        opsRepo.removeAttendance(gymId, attendanceId)
            .onSuccess { _snackbarMessage.value = "Check-in removed." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    // -------------------------------------------------------------------------
    // Actions: Trainers & Workouts
    // -------------------------------------------------------------------------

    fun saveTrainer(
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
    ) = runAction {
        opsRepo.saveTrainer(gymId, trainerId, name, phone, email, specialty, photoUrl, salary, schedule, active)
            .onSuccess { _snackbarMessage.value = if (trainerId == null) "Trainer added." else "Trainer updated." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun deleteTrainer(gymId: String, trainerId: String) = runAction {
        opsRepo.deleteTrainer(gymId, trainerId)
            .onSuccess { _snackbarMessage.value = "Trainer deleted." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun saveWorkoutPlan(
        gymId: String,
        workoutId: String?,
        title: String,
        level: String,
        goal: String,
        weeklySchedule: String,
        exercises: List<WorkoutExercise>,
        assignedMembers: List<Member>,
        previousAssignedMemberIds: List<String> = emptyList()
    ) = runAction {
        opsRepo.saveWorkoutPlan(
            gymId, workoutId, title, level, goal, weeklySchedule,
            exercises, assignedMembers, previousAssignedMemberIds
        ).onSuccess {
            _snackbarMessage.value = if (workoutId == null) "Workout plan created." else "Workout plan updated."
        }.onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun deleteWorkoutPlan(gymId: String, workout: WorkoutPlan) = runAction {
        opsRepo.deleteWorkoutPlan(gymId, workout.id, workout.assignedMemberIds)
            .onSuccess { _snackbarMessage.value = "Workout plan deleted." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    // -------------------------------------------------------------------------
    // Actions: Fee Reminders & Notifications
    // -------------------------------------------------------------------------

    fun sendManualReminder(
        gymId: String,
        member: Member,
        channel: String,
        message: String,
        stage: String = "manual"
    ) = runAction {
        val status = reminderBackendStatus.value
        opsRepo.queueManualReminder(gymId, member, channel, message, status, stage)
            .onSuccess { recordedStatus ->
                _snackbarMessage.value = if (recordedStatus == "queued") {
                    "Reminder queued for Cloud Function dispatch to ${member.name}."
                } else {
                    "Logged as NOT SENT (skipped_unconfigured) — deploy Cloud Functions & WhatsApp/Twilio secrets first."
                }
            }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun markNotificationRead(gymId: String, notificationId: String) = runAction {
        opsRepo.markNotificationRead(gymId, notificationId)
    }

    fun markAllNotificationsRead(gymId: String, notifications: List<GymNotification>) = runAction {
        val unreadIds = notifications.filter { !it.read }.map { it.id }
        if (unreadIds.isEmpty()) {
            _snackbarMessage.value = "All notifications are already read."
            return@runAction
        }
        opsRepo.markAllNotificationsRead(gymId, unreadIds)
            .onSuccess { _snackbarMessage.value = "Marked ${unreadIds.size} notification(s) as read." }
            .onFailure { _snackbarMessage.value = friendlyFirestoreMessage(it) }
    }

    fun deleteNotification(gymId: String, notificationId: String) = runAction {
        opsRepo.deleteNotification(gymId, notificationId)
            .onSuccess { _snackbarMessage.value = "Notification removed." }
    }

    /**
     * Scans live gym members for expiring (<=7d), expired, and unpaid dues and writes
     * deduplicated in-app alerts for today.
     */
    fun scanExpiryAndDueAlerts(
        gymId: String,
        members: List<Member>,
        existingNotifications: List<GymNotification>
    ) = runAction {
        val today = DateUtils.todayIso()
        val existingTitles = existingNotifications.map { it.title }.toSet()
        var created = 0
        members.filter { it.status != "inactive" }.forEach { m ->
            val diff = DateUtils.daysBetween(today, m.expiryDate)
            if (diff in -30..7) {
                val title = if (diff < 0) "Expired ($today): ${m.name}"
                else if (diff == 0) "Expires Today ($today): ${m.name}"
                else "Expiring Soon ($today): ${m.name}"
                if (title !in existingTitles) {
                    val body = if (diff < 0) "${m.name}'s ${m.planName} expired ${-diff}d ago (${DateUtils.formatDisplayDate(m.expiryDate)})."
                    else if (diff == 0) "${m.name}'s ${m.planName} expires today."
                    else "${m.name}'s ${m.planName} expires in ${diff}d (${DateUtils.formatDisplayDate(m.expiryDate)})."
                    opsRepo.createNotification(
                        gymId = gymId,
                        gymOwnerUid = currentUserId,
                        type = "expiry",
                        title = title,
                        body = body,
                        audience = if (m.memberAuthUid.isNullOrBlank()) "owner" else "all",
                        memberAuthUid = m.memberAuthUid
                    ).onSuccess { created++ }
                }
            }
            if (m.pendingFees > 0.0) {
                val dueTitle = "Fee Due ($today): ${m.name}"
                if (dueTitle !in existingTitles) {
                    opsRepo.createNotification(
                        gymId = gymId,
                        gymOwnerUid = currentUserId,
                        type = "fee_due",
                        title = dueTitle,
                        body = "${DateUtils.formatCurrency(m.pendingFees)} pending on ${m.planName} (due ${DateUtils.formatDisplayDate(m.expiryDate)}).",
                        audience = if (m.memberAuthUid.isNullOrBlank()) "owner" else "all",
                        memberAuthUid = m.memberAuthUid
                    ).onSuccess { created++ }
                }
            }
        }
        _snackbarMessage.value = if (created > 0) "Created $created new expiry/due alert(s)."
        else "No new expiry or fee-due alerts for today."
    }

    /**
     * Posts a gym announcement visible to the owner and fanned out to every linked member's portal.
     */
    fun postGymAnnouncement(
        gymId: String,
        title: String,
        body: String,
        members: List<Member>
    ) = runAction {
        if (title.isBlank() || body.isBlank()) {
            _snackbarMessage.value = "Title and message are required."
            return@runAction
        }
        opsRepo.createNotification(
            gymId = gymId,
            gymOwnerUid = currentUserId,
            type = "announcement",
            title = title.trim(),
            body = body.trim(),
            audience = "owner"
        )
        val linkedUids = members.mapNotNull { it.memberAuthUid?.takeIf { u -> u.isNotBlank() } }.distinct()
        linkedUids.take(100).forEach { mUid ->
            opsRepo.createNotification(
                gymId = gymId,
                gymOwnerUid = currentUserId,
                type = "announcement",
                title = title.trim(),
                body = body.trim(),
                audience = "member",
                memberAuthUid = mUid
            )
        }
        _snackbarMessage.value = "Announcement posted (delivered to ${linkedUids.size} linked member portal(s))."
    }
}
