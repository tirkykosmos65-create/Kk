package com.example.data

import com.google.firebase.Timestamp
import java.util.Date

data class DemoDataset(
    val gyms: List<Gym>,
    val members: List<Member>,
    val plans: List<MembershipPlan>,
    val payments: List<Payment>,
    val attendance: List<AttendanceRecord>,
    val trainers: List<Trainer>,
    val workouts: List<WorkoutPlan>,
    val reminders: List<ReminderLog>,
    val notifications: List<GymNotification>
)

/**
 * Strictly local, in-memory sample dataset used ONLY when the user explicitly opens
 * the interactive Demo Preview from the sign-in screen. Never written to Firestore.
 */
object DemoDataFactory {

    fun create(): DemoDataset {
        val today = DateUtils.todayIso()
        val months = DateUtils.lastSixMonths() // oldest -> newest (6 pairs of yyyy-MM, MMM)
        val now = Timestamp(Date())
        val twoHoursAgo = Timestamp(Date(System.currentTimeMillis() - 7_200_000L))
        val yesterdayTs = Timestamp(Date(System.currentTimeMillis() - 86_400_000L))

        val gymId = "demo_gym_apex"
        val ownerUid = "demo_owner_uid"

        val gyms = listOf(
            Gym(
                id = gymId,
                name = "Apex Iron Fitness",
                status = "approved",
                ownerUid = ownerUid,
                ownerName = "Marcus Cole",
                ownerEmail = "marcus@apexiron.demo",
                address = "124 Industrial Blvd, Downtown",
                phone = "+1 555 014 8820",
                memberCount = 8,
                activeMemberCount = 6,
                totalConfirmedRevenue = 14820.0,
                createdAt = yesterdayTs,
                updatedAt = now
            ),
            Gym(
                id = "demo_gym_forge",
                name = "Pulse Forge Athletics",
                status = "pending",
                ownerUid = "demo_owner_2",
                ownerName = "Priya Nair",
                ownerEmail = "priya@pulseforge.demo",
                address = "88 Harbor Way, Westside",
                phone = "+1 555 018 3319",
                statusNote = "New franchise application awaiting verification",
                memberCount = 0,
                activeMemberCount = 0,
                totalConfirmedRevenue = 0.0,
                createdAt = now,
                updatedAt = now
            ),
            Gym(
                id = "demo_gym_titan",
                name = "Titan Barbell Club",
                status = "suspended",
                ownerUid = "demo_owner_3",
                ownerName = "Devon Brooks",
                ownerEmail = "devon@titanbarbell.demo",
                address = "410 Oakridge Ave, North",
                phone = "+1 555 019 7741",
                statusNote = "Temporarily paused pending license renewal",
                memberCount = 42,
                activeMemberCount = 29,
                totalConfirmedRevenue = 9450.0,
                createdAt = yesterdayTs,
                updatedAt = yesterdayTs
            )
        )

        val plans = listOf(
            MembershipPlan(
                id = "plan_monthly", gymId = gymId, ownerUid = ownerUid,
                name = "Monthly Pro", cycle = "monthly", price = 79.0, durationDays = 30,
                description = "Full gym floor, cardio zone, and locker access.", active = true
            ),
            MembershipPlan(
                id = "plan_quarterly", gymId = gymId, ownerUid = ownerUid,
                name = "Quarterly Strength", cycle = "quarterly", price = 210.0, durationDays = 90,
                description = "Includes 2 trainer check-ins and custom workout split.", active = true
            ),
            MembershipPlan(
                id = "plan_half", gymId = gymId, ownerUid = ownerUid,
                name = "Half-Yearly Shred", cycle = "half_yearly", price = 390.0, durationDays = 180,
                description = "6-month value pass with QR express entry.", active = true
            ),
            MembershipPlan(
                id = "plan_yearly", gymId = gymId, ownerUid = ownerUid,
                name = "Annual Elite", cycle = "yearly", price = 699.0, durationDays = 365,
                description = "All-access membership + recovery lounge.", active = true
            )
        )

        val members = listOf(
            Member(
                id = "m_1", gymId = gymId, ownerUid = ownerUid,
                name = "Jordan Blake", phone = "+15550101001", email = "jordan@demo.local",
                address = "42 Oak Street", joiningDate = DateUtils.addDays(today, -62),
                planId = "plan_quarterly", planName = "Quarterly Strength", planPrice = 210.0,
                startDate = DateUtils.addDays(today, -62), expiryDate = DateUtils.addDays(today, 28),
                pendingFees = 45.0, status = "active", qrCode = "IRONPULSE:$gymId:m_1",
                assignedWorkoutId = "w_1", assignedWorkoutTitle = "Push / Pull / Legs",
                memberAuthUid = "demo_member_uid"
            ),
            Member(
                id = "m_2", gymId = gymId, ownerUid = ownerUid,
                name = "Aarav Sharma", phone = "+15550101002", email = "aarav@demo.local",
                address = "19 Cedar Lane", joiningDate = DateUtils.addDays(today, -27),
                planId = "plan_monthly", planName = "Monthly Pro", planPrice = 79.0,
                startDate = DateUtils.addDays(today, -27), expiryDate = DateUtils.addDays(today, 3),
                pendingFees = 79.0, status = "active", qrCode = "IRONPULSE:$gymId:m_2",
                assignedWorkoutId = "w_1", assignedWorkoutTitle = "Push / Pull / Legs"
            ),
            Member(
                id = "m_3", gymId = gymId, ownerUid = ownerUid,
                name = "Elena Rostova", phone = "+15550101003", email = "elena@demo.local",
                address = "77 Pine Terrace", joiningDate = DateUtils.addDays(today, -12),
                planId = "plan_yearly", planName = "Annual Elite", planPrice = 699.0,
                startDate = DateUtils.addDays(today, -12), expiryDate = DateUtils.addDays(today, 353),
                pendingFees = 0.0, status = "active", qrCode = "IRONPULSE:$gymId:m_3",
                assignedWorkoutId = "w_2", assignedWorkoutTitle = "Athletic Conditioning"
            ),
            Member(
                id = "m_4", gymId = gymId, ownerUid = ownerUid,
                name = "Maya Lin", phone = "+15550101004", email = "maya@demo.local",
                address = "305 Maple Ave", joiningDate = DateUtils.addDays(today, -23),
                planId = "plan_monthly", planName = "Monthly Pro", planPrice = 79.0,
                startDate = DateUtils.addDays(today, -23), expiryDate = DateUtils.addDays(today, 7),
                pendingFees = 0.0, status = "active", qrCode = "IRONPULSE:$gymId:m_4",
                assignedWorkoutId = "w_2", assignedWorkoutTitle = "Athletic Conditioning"
            ),
            Member(
                id = "m_5", gymId = gymId, ownerUid = ownerUid,
                name = "Carlos Mendez", phone = "+15550101005", email = "carlos@demo.local",
                address = "512 Birch Rd", joiningDate = DateUtils.addDays(today, -36),
                planId = "plan_monthly", planName = "Monthly Pro", planPrice = 79.0,
                startDate = DateUtils.addDays(today, -36), expiryDate = DateUtils.addDays(today, -6),
                pendingFees = 79.0, status = "active", qrCode = "IRONPULSE:$gymId:m_5"
            ),
            Member(
                id = "m_6", gymId = gymId, ownerUid = ownerUid,
                name = "Nadia Okafor", phone = "+15550101006", email = "nadia@demo.local",
                address = "14 Summit Dr", joiningDate = DateUtils.addDays(today, -93),
                planId = "plan_quarterly", planName = "Quarterly Strength", planPrice = 210.0,
                startDate = DateUtils.addDays(today, -93), expiryDate = DateUtils.addDays(today, -3),
                pendingFees = 210.0, status = "active", qrCode = "IRONPULSE:$gymId:m_6"
            ),
            Member(
                id = "m_7", gymId = gymId, ownerUid = ownerUid,
                name = "Liam Carter", phone = "+15550101007", email = "liam@demo.local",
                address = "603 River St", joiningDate = DateUtils.addDays(today, -4),
                planId = "plan_half", planName = "Half-Yearly Shred", planPrice = 390.0,
                startDate = DateUtils.addDays(today, -4), expiryDate = DateUtils.addDays(today, 176),
                pendingFees = 0.0, status = "active", qrCode = "IRONPULSE:$gymId:m_7",
                assignedWorkoutId = "w_1", assignedWorkoutTitle = "Push / Pull / Legs"
            ),
            Member(
                id = "m_8", gymId = gymId, ownerUid = ownerUid,
                name = "Zoe Patel", phone = "+15550101008", email = "zoe@demo.local",
                address = "92 Lakeview Ct", joiningDate = today,
                planId = "plan_monthly", planName = "Monthly Pro", planPrice = 79.0,
                startDate = today, expiryDate = DateUtils.addDays(today, 30),
                pendingFees = 79.0, status = "active", qrCode = "IRONPULSE:$gymId:m_8"
            )
        )

        val monthlyTotals = listOf(1820.0, 2140.0, 1980.0, 2490.0, 2860.0, 1650.0)
        val historicalPaid = months.mapIndexed { idx, (monthKey, _) ->
            val dateIso = if (idx == 5) DateUtils.addDays(today, -1).takeIf { it.startsWith(monthKey) } ?: "$monthKey-01"
            else "$monthKey-14"
            Payment(
                id = "pay_hist_$idx", gymId = gymId, ownerUid = ownerUid,
                memberId = if (idx % 2 == 0) "m_3" else "m_1",
                memberName = if (idx % 2 == 0) "Elena Rostova" else "Jordan Blake",
                memberPhone = if (idx % 2 == 0) "+15550101003" else "+15550101001",
                memberAuthUid = if (idx % 2 == 1) "demo_member_uid" else null,
                planName = if (idx % 2 == 0) "Annual & Renewals" else "Quarterly Strength",
                amount = monthlyTotals[idx],
                method = if (idx % 3 == 0) "cash" else "upi",
                status = "paid",
                referenceNo = "UTR90812$idx",
                receiptNo = "IP-${monthKey.replace("-", "")}-00${idx + 1}",
                paymentDate = dateIso,
                confirmedByUid = ownerUid,
                confirmedAt = yesterdayTs,
                createdAt = yesterdayTs,
                updatedAt = yesterdayTs
            )
        }.reversed()

        val currentPayments = listOf(
            Payment(
                id = "pay_pending_upi", gymId = gymId, ownerUid = ownerUid,
                memberId = "m_2", memberName = "Aarav Sharma", memberPhone = "+15550101002",
                planName = "Monthly Pro", amount = 79.0, method = "upi",
                status = "pending_confirmation", referenceNo = "UTR440192837",
                receiptNo = "IP-DEMO-101", paymentDate = today,
                notes = "Verify UPI credit before tapping Confirm Receipt",
                createdAt = now, updatedAt = now
            ),
            Payment(
                id = "pay_pending_cash", gymId = gymId, ownerUid = ownerUid,
                memberId = "m_8", memberName = "Zoe Patel", memberPhone = "+15550101008",
                planName = "Monthly Pro", amount = 79.0, method = "cash",
                status = "pending_confirmation", receiptNo = "IP-DEMO-102",
                paymentDate = today, notes = "Front desk cash envelope",
                createdAt = twoHoursAgo, updatedAt = twoHoursAgo
            ),
            Payment(
                id = "pay_gw_unverified", gymId = gymId, ownerUid = ownerUid,
                memberId = "m_6", memberName = "Nadia Okafor", memberPhone = "+15550101006",
                planName = "Quarterly Strength", amount = 210.0, method = "gateway",
                status = "unverified", gatewayOrderId = "order_rzp_demo_8821",
                gatewayVerified = false, receiptNo = "IP-DEMO-103",
                paymentDate = today, notes = "Locked until server webhook HMAC verifies",
                createdAt = twoHoursAgo, updatedAt = twoHoursAgo
            ),
            Payment(
                id = "pay_jordan_recent", gymId = gymId, ownerUid = ownerUid,
                memberId = "m_1", memberName = "Jordan Blake", memberPhone = "+15550101001",
                memberAuthUid = "demo_member_uid",
                planName = "Quarterly Strength", amount = 165.0, method = "upi",
                status = "paid", referenceNo = "UTR77281904",
                receiptNo = "IP-DEMO-099", paymentDate = today,
                confirmedByUid = ownerUid, confirmedAt = twoHoursAgo,
                createdAt = twoHoursAgo, updatedAt = twoHoursAgo
            )
        )

        val attendance = listOf(
            AttendanceRecord("a_1", gymId, ownerUid, "m_1", "Jordan Blake", "demo_member_uid", today, "qr", twoHoursAgo, twoHoursAgo),
            AttendanceRecord("a_2", gymId, ownerUid, "m_3", "Elena Rostova", null, today, "qr", now, now),
            AttendanceRecord("a_3", gymId, ownerUid, "m_7", "Liam Carter", null, today, "manual", now, now),
            AttendanceRecord("a_4", gymId, ownerUid, "m_4", "Maya Lin", null, today, "qr", twoHoursAgo, twoHoursAgo),
            AttendanceRecord("a_5", gymId, ownerUid, "m_1", "Jordan Blake", "demo_member_uid", DateUtils.addDays(today, -1), "qr", yesterdayTs, yesterdayTs),
            AttendanceRecord("a_6", gymId, ownerUid, "m_2", "Aarav Sharma", null, DateUtils.addDays(today, -1), "manual", yesterdayTs, yesterdayTs),
            AttendanceRecord("a_7", gymId, ownerUid, "m_3", "Elena Rostova", null, DateUtils.addDays(today, -1), "qr", yesterdayTs, yesterdayTs),
            AttendanceRecord("a_8", gymId, ownerUid, "m_1", "Jordan Blake", "demo_member_uid", DateUtils.addDays(today, -2), "qr", yesterdayTs, yesterdayTs),
            AttendanceRecord("a_9", gymId, ownerUid, "m_5", "Carlos Mendez", null, DateUtils.addDays(today, -3), "manual", yesterdayTs, yesterdayTs)
        )

        val trainers = listOf(
            Trainer("t_1", gymId, ownerUid, "Vikram Rao", "+15550129001", "vikram@apexiron.demo", "Strength & Powerlifting", null, 3200.0, "Mon–Sat, 6:00 AM – 2:00 PM", true),
            Trainer("t_2", gymId, ownerUid, "Sofia Alvarez", "+15550129002", "sofia@apexiron.demo", "HIIT & Mobility", null, 2850.0, "Mon–Fri, 2:00 PM – 9:00 PM", true),
            Trainer("t_3", gymId, ownerUid, "Derek Stone", "+15550129003", "derek@apexiron.demo", "Olympic Lifting", null, 2600.0, "Weekend Sessions (On Leave)", false)
        )

        val workouts = listOf(
            WorkoutPlan(
                id = "w_1", gymId = gymId, ownerUid = ownerUid,
                title = "Push / Pull / Legs", level = "intermediate",
                goal = "Hypertrophy & Strength",
                weeklySchedule = "Mon: Push • Wed: Pull • Fri: Legs",
                exercises = listOf(
                    WorkoutExercise("Monday", "Barbell Bench Press", 4, "8-10", 90),
                    WorkoutExercise("Monday", "Incline Dumbbell Press", 3, "10-12", 75),
                    WorkoutExercise("Monday", "Overhead Cable Triceps", 3, "12-15", 60),
                    WorkoutExercise("Wednesday", "Weighted Pull-Ups", 4, "6-8", 120),
                    WorkoutExercise("Wednesday", "Barbell Bent-Over Row", 4, "8-10", 90),
                    WorkoutExercise("Friday", "Back Squat", 4, "6-8", 150),
                    WorkoutExercise("Friday", "Romanian Deadlift", 3, "8-10", 120)
                ),
                assignedMemberIds = listOf("m_1", "m_2", "m_7"),
                assignedMemberAuthUids = listOf("demo_member_uid")
            ),
            WorkoutPlan(
                id = "w_2", gymId = gymId, ownerUid = ownerUid,
                title = "Athletic Conditioning", level = "beginner",
                goal = "Fat Loss & Stamina",
                weeklySchedule = "Tue: Upper Circuit • Thu: Core & Sled • Sat: Conditioning",
                exercises = listOf(
                    WorkoutExercise("Tuesday", "Kettlebell Swings", 4, "15", 45),
                    WorkoutExercise("Tuesday", "Dumbbell Push Press", 3, "12", 60),
                    WorkoutExercise("Thursday", "Sled Push", 5, "30m", 90),
                    WorkoutExercise("Saturday", "Assault Bike Intervals", 6, "45s on / 45s off", 45)
                ),
                assignedMemberIds = listOf("m_3", "m_4"),
                assignedMemberAuthUids = emptyList()
            )
        )

        val reminders = listOf(
            ReminderLog(
                id = "r_1", gymId = gymId, ownerUid = ownerUid,
                memberId = "m_5", memberName = "Carlos Mendez", memberPhone = "+15550101005",
                expiryDate = DateUtils.addDays(today, -6), stage = "overdue_6d", channel = "whatsapp",
                amountDue = 79.0,
                message = "Hi Carlos Mendez, your gym fee of $79 is due on ${DateUtils.formatDisplayDate(DateUtils.addDays(today, -6))}. Please pay on time to keep your membership active.",
                status = "skipped_unconfigured",
                errorMessage = "WhatsApp/Twilio Cloud Functions secrets are NOT deployed yet.",
                dedupeKey = "m_5_${DateUtils.addDays(today, -6)}_overdue_6d",
                triggeredBy = "manual", createdAt = twoHoursAgo, updatedAt = twoHoursAgo
            )
        )

        val notifications = listOf(
            GymNotification("n_1", gymId, ownerUid, "new_member", "New Member Registered", "Zoe Patel joined on Monthly Pro (expires ${DateUtils.formatDisplayDate(DateUtils.addDays(today, 30))}).", null, "owner", false, now),
            GymNotification("n_2", gymId, ownerUid, "expiry", "Overdue Expiry: Carlos Mendez", "Carlos Mendez's Monthly Pro expired 6 days ago ($79 pending).", null, "owner", false, twoHoursAgo),
            GymNotification("n_3", gymId, ownerUid, "payment_confirmed", "Payment Confirmed: Jordan Blake", "$165 via UPI confirmed (IP-DEMO-099).", "demo_member_uid", "all", false, twoHoursAgo),
            GymNotification("n_4", gymId, ownerUid, "announcement", "Weekend Barbell Clinic", "Free squat & deadlift form workshop this Saturday at 10:00 AM with Coach Vikram.", "demo_member_uid", "member", false, yesterdayTs)
        )

        return DemoDataset(
            gyms = gyms,
            members = members,
            plans = plans,
            payments = currentPayments + historicalPaid,
            attendance = attendance,
            trainers = trainers,
            workouts = workouts,
            reminders = reminders,
            notifications = notifications
        )
    }
}
