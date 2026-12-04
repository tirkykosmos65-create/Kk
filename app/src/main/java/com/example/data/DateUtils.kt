package com.example.data

import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object DateUtils {
    private val isoFormat get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    private val displayDateFormat get() = SimpleDateFormat("dd MMM yyyy", Locale.US)
    private val displayTimeFormat get() = SimpleDateFormat("hh:mm a", Locale.US)
    private val displayDateTimeFormat get() = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
    private val shortMonthFormat get() = SimpleDateFormat("MMM", Locale.US)
    private val monthKeyFormat get() = SimpleDateFormat("yyyy-MM", Locale.US)

    fun todayIso(): String = isoFormat.format(Date())

    fun currentMonthKey(): String = monthKeyFormat.format(Date())

    fun currentYearKey(): String = todayIso().take(4)

    fun isValidIsoDate(value: String): Boolean {
        if (!Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(value)) return false
        return try {
            isoFormat.parse(value) != null
        } catch (_: Exception) {
            false
        }
    }

    fun addDays(startIso: String, days: Int): String {
        val base = parseIsoOrToday(startIso)
        val cal = Calendar.getInstance().apply {
            time = base
            add(Calendar.DAY_OF_YEAR, days)
        }
        return isoFormat.format(cal.time)
    }

    fun daysBetween(fromIso: String, toIso: String): Int {
        val from = parseIsoOrToday(fromIso)
        val to = parseIsoOrToday(toIso)
        val diffMs = to.time - from.time
        return (diffMs / (1000.0 * 60.0 * 60.0 * 24.0)).roundToInt()
    }

    fun parseIsoOrToday(iso: String): Date {
        return try {
            isoFormat.parse(iso) ?: Date()
        } catch (_: Exception) {
            Date()
        }
    }

    fun formatDisplayDate(iso: String): String {
        if (iso.isBlank()) return "—"
        return try {
            val d = isoFormat.parse(iso) ?: return iso
            displayDateFormat.format(d)
        } catch (_: Exception) {
            iso
        }
    }

    fun formatTimestamp(ts: Timestamp?): String {
        if (ts == null) return "Just now"
        return displayDateTimeFormat.format(ts.toDate())
    }

    fun formatTime(ts: Timestamp?): String {
        if (ts == null) return "Now"
        return displayTimeFormat.format(ts.toDate())
    }

    fun lastSixMonths(): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, -5)
        repeat(6) {
            result.add(monthKeyFormat.format(cal.time) to shortMonthFormat.format(cal.time))
            cal.add(Calendar.MONTH, 1)
        }
        return result
    }

    fun lastMonths(count: Int = 12): List<Pair<String, String>> {
        val labelFmt = SimpleDateFormat("MMM yyyy", Locale.US)
        val result = mutableListOf<Pair<String, String>>()
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        repeat(count) {
            result.add(monthKeyFormat.format(cal.time) to labelFmt.format(cal.time))
            cal.add(Calendar.MONTH, -1)
        }
        return result
    }

    fun formatMonthLabel(monthKey: String): String {
        return try {
            val d = monthKeyFormat.parse(monthKey) ?: return monthKey
            SimpleDateFormat("MMMM yyyy", Locale.US).format(d)
        } catch (_: Exception) {
            monthKey
        }
    }

    fun isoFromUtcMillis(utcMillis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(utcMillis))
    }

    fun utcMillisFromIso(iso: String): Long? {
        if (!isValidIsoDate(iso)) return null
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            fmt.parse(iso)?.time
        } catch (_: Exception) {
            null
        }
    }

    fun formatCurrency(amount: Double): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale.US)
        formatter.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        return formatter.format(amount)
    }

    fun interpolateReminderTemplate(
        template: String,
        memberName: String,
        amountDue: Double,
        dueDate: String
    ): String = template
        .replace("[Member Name]", memberName)
        .replace("[Amount]", formatCurrency(amountDue))
        .replace("[Due Date]", formatDisplayDate(dueDate))

    /**
     * Evaluates the automated reminder stage for a member based on gym RemindersConfig,
     * mirroring functions/src/index.ts daily schedule (7d before, 3d before, due day, every 3d after).
     * Returns pair of (stageCode, humanLabel) or null if member is paid up and not near expiry.
     */
    fun evaluateDueReminderStage(
        member: Member,
        config: RemindersConfig,
        today: String = todayIso()
    ): Pair<String, String>? {
        if (member.status == "inactive" || !isValidIsoDate(member.expiryDate)) return null
        val diff = daysBetween(today, member.expiryDate) // positive = days left, negative = overdue
        val hasDues = member.pendingFees > 0.0
        val first = config.daysBeforeFirst.toInt().coerceAtLeast(1)
        val second = config.daysBeforeSecond.toInt().coerceAtLeast(1)
        val overdueStep = config.overdueIntervalDays.toInt().coerceAtLeast(1)

        return when {
            diff == first -> "before_7d" to "${first}d before"
            diff == second -> "before_3d" to "${second}d before"
            diff == 0 -> "due_day" to "Due today"
            diff < 0 -> {
                val overdueDays = -diff
                when {
                    hasDues && overdueDays == overdueStep -> "overdue_3d" to "Overdue ${overdueDays}d"
                    hasDues && overdueDays == overdueStep * 2 -> "overdue_6d" to "Overdue ${overdueDays}d"
                    hasDues && overdueDays == overdueStep * 3 -> "overdue_9d" to "Overdue ${overdueDays}d"
                    hasDues && overdueDays % overdueStep == 0 -> "overdue_recurring" to "Overdue ${overdueDays}d"
                    hasDues -> "overdue_recurring" to "Overdue ${overdueDays}d (dues)"
                    else -> "expiry" to "Expired ${overdueDays}d ago"
                }
            }
            diff in 1..first -> "before_7d" to "Expires in ${diff}d"
            hasDues -> "manual" to "Fee due (${formatCurrency(member.pendingFees)})"
            else -> null
        }
    }
}
