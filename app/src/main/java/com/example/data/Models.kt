package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val SUPER_ADMIN_EMAIL = "tirkykosmos65@gmail.com"

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val wire: String, val label: String) {
    SUPER_ADMIN("super_admin", "Super Admin"),
    OWNER("owner", "Gym Owner"),
    MEMBER("member", "Member");

    companion object {
        fun fromWire(raw: String?): UserRole =
            entries.firstOrNull { it.wire == raw } ?: OWNER
    }
}

enum class GymStatus(val wire: String, val label: String) {
    PENDING("pending", "Pending Approval"),
    APPROVED("approved", "Approved"),
    REJECTED("rejected", "Rejected"),
    SUSPENDED("suspended", "Suspended");

    companion object {
        fun fromWire(raw: String?): GymStatus =
            entries.firstOrNull { it.wire == raw } ?: PENDING
    }
}

enum class PlanCycle(val wire: String, val label: String, val defaultDays: Int) {
    MONTHLY("monthly", "Monthly", 30),
    QUARTERLY("quarterly", "Quarterly", 90),
    HALF_YEARLY("half_yearly", "Half-Yearly", 180),
    YEARLY("yearly", "Yearly", 365),
    CUSTOM("custom", "Custom", 45);

    companion object {
        fun fromWire(raw: String?): PlanCycle =
            entries.firstOrNull { it.wire == raw } ?: MONTHLY
    }
}

enum class PaymentMethod(val wire: String, val label: String) {
    CASH("cash", "Cash"),
    UPI("upi", "UPI"),
    GATEWAY("gateway", "Online Gateway");

    companion object {
        fun fromWire(raw: String?): PaymentMethod =
            entries.firstOrNull { it.wire == raw } ?: CASH
    }
}

enum class PaymentStatus(val wire: String, val label: String) {
    PENDING_CONFIRMATION("pending_confirmation", "Awaiting Confirmation"),
    UNVERIFIED("unverified", "Unverified (Webhook Pending)"),
    PAID("paid", "Paid"),
    FAILED("failed", "Failed"),
    REFUNDED("refunded", "Refunded");

    companion object {
        fun fromWire(raw: String?): PaymentStatus =
            entries.firstOrNull { it.wire == raw } ?: PENDING_CONFIRMATION
    }
}

enum class MemberStatus(val wire: String, val label: String) {
    ACTIVE("active", "Active"),
    EXPIRED("expired", "Expired"),
    INACTIVE("inactive", "Inactive");

    companion object {
        fun fromWire(raw: String?): MemberStatus =
            entries.firstOrNull { it.wire == raw } ?: ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val role: String = "owner",
    val displayName: String = "",
    val email: String = "",
    val phone: String? = null,
    val photoUrl: String? = null,
    val gymId: String? = null,
    val memberId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromWire(role)
}

@Keep
@IgnoreExtraProperties
data class RemindersConfig(
    val enabled: Boolean = false,
    val whatsappEnabled: Boolean = true,
    val smsEnabled: Boolean = true,
    val messageTemplate: String = "Hi [Member Name], your gym fee of [Amount] is due on [Due Date]. Please pay on time to keep your membership active.",
    val expiryTemplate: String = "Hi [Member Name], your gym membership expires on [Due Date]. Renew now to avoid interruption. Due amount: [Amount].",
    val daysBeforeFirst: Long = 7L,
    val daysBeforeSecond: Long = 3L,
    val overdueIntervalDays: Long = 3L,
    val sendTimeUtc: String = "09:00"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "enabled" to enabled,
        "whatsappEnabled" to whatsappEnabled,
        "smsEnabled" to smsEnabled,
        "messageTemplate" to messageTemplate.trim().take(600),
        "expiryTemplate" to expiryTemplate.trim().take(600),
        "daysBeforeFirst" to daysBeforeFirst.coerceIn(1L, 30L),
        "daysBeforeSecond" to daysBeforeSecond.coerceIn(1L, 14L),
        "overdueIntervalDays" to overdueIntervalDays.coerceIn(1L, 30L),
        "sendTimeUtc" to sendTimeUtc.trim().ifBlank { "09:00" }.take(10)
    )
}

@Keep
@IgnoreExtraProperties
data class Gym(
    @DocumentId val id: String = "",
    val name: String = "",
    val status: String = "pending",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val address: String = "",
    val phone: String = "",
    val logoUrl: String? = null,
    val statusNote: String? = null,
    val remindersConfig: RemindersConfig = RemindersConfig(),
    val memberCount: Long = 0L,
    val activeMemberCount: Long = 0L,
    val totalConfirmedRevenue: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: GymStatus get() = GymStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class Member(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String? = null,
    val address: String = "",
    val photoUrl: String? = null,
    val joiningDate: String = "",
    val planId: String? = null,
    val planName: String = "",
    val planPrice: Double = 0.0,
    val startDate: String = "",
    val expiryDate: String = "",
    val pendingFees: Double = 0.0,
    val status: String = "active",
    val qrCode: String = "",
    val assignedWorkoutId: String? = null,
    val assignedWorkoutTitle: String? = null,
    val memberAuthUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveStatus(today: String = DateUtils.todayIso()): MemberStatus {
        if (status == "inactive") return MemberStatus.INACTIVE
        return if (expiryDate.isNotBlank() && expiryDate < today) MemberStatus.EXPIRED else MemberStatus.ACTIVE
    }
}

@Keep
@IgnoreExtraProperties
data class MembershipPlan(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val cycle: String = "monthly",
    val price: Double = 0.0,
    val durationDays: Long = 30L,
    val description: String? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCycle: PlanCycle get() = PlanCycle.fromWire(cycle)
}

@Keep
@IgnoreExtraProperties
data class Payment(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val memberPhone: String = "",
    val memberAuthUid: String? = null,
    val planId: String? = null,
    val planName: String = "",
    val amount: Double = 0.0,
    val method: String = "cash",
    val status: String = "pending_confirmation",
    val referenceNo: String? = null,
    val receiptNo: String = "",
    val notes: String? = null,
    val paymentDate: String = "",
    val confirmedByUid: String? = null,
    val confirmedAt: Timestamp? = null,
    val gatewayOrderId: String? = null,
    val gatewayVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMethod: PaymentMethod get() = PaymentMethod.fromWire(method)
    val parsedStatus: PaymentStatus get() = PaymentStatus.fromWire(status)
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val memberAuthUid: String? = null,
    val date: String = "",
    val checkInMethod: String = "manual",
    @ServerTimestamp val checkedInAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReminderLog(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val memberId: String = "",
    val memberName: String = "",
    val memberPhone: String = "",
    val expiryDate: String = "",
    val stage: String = "manual",
    val channel: String = "whatsapp",
    val amountDue: Double = 0.0,
    val message: String = "",
    val status: String = "skipped_unconfigured",
    val errorMessage: String? = null,
    val dedupeKey: String = "",
    val triggeredBy: String = "manual",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReminderBackendStatus(
    @DocumentId val id: String = "reminderStatus",
    val gymId: String = "",
    val ownerUid: String = "",
    val backendDeployed: Boolean = false,
    val whatsappReady: Boolean = false,
    val twilioReady: Boolean = false,
    val webhookReady: Boolean = false,
    val lastScheduledRunAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Trainer(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String? = null,
    val specialty: String = "",
    val photoUrl: String? = null,
    val salary: Double = 0.0,
    val schedule: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkoutExercise(
    val day: String = "Monday",
    val name: String = "",
    val sets: Long = 3L,
    val reps: String = "10-12",
    val restSeconds: Long = 60L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "day" to day.trim().ifBlank { "Day 1" }.take(30),
        "name" to name.trim().take(80),
        "sets" to sets.coerceIn(1L, 30L),
        "reps" to reps.trim().ifBlank { "10" }.take(30),
        "restSeconds" to restSeconds.coerceIn(0L, 600L)
    )
}

@Keep
@IgnoreExtraProperties
data class WorkoutPlan(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val title: String = "",
    val level: String = "intermediate",
    val goal: String = "",
    val weeklySchedule: String = "",
    val exercises: List<WorkoutExercise> = emptyList(),
    val assignedMemberIds: List<String> = emptyList(),
    val assignedMemberAuthUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GymNotification(
    @DocumentId val id: String = "",
    val gymId: String = "",
    val ownerUid: String = "",
    val type: String = "announcement",
    val title: String = "",
    val body: String = "",
    val memberAuthUid: String? = null,
    val audience: String = "owner",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class MonthlyIncomePoint(
    val monthKey: String, // YYYY-MM
    val label: String,    // e.g. Jul
    val amount: Double
)
