package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun OwnerDashboardScreen(
    gym: Gym,
    members: List<Member>,
    payments: List<Payment>,
    attendance: List<AttendanceRecord>,
    reminderBackendStatus: ReminderBackendStatus,
    onNavigate: (OwnerDestination) -> Unit
) {
    val today = remember { DateUtils.todayIso() }
    val monthKey = remember { DateUtils.currentMonthKey() }

    val activeMembers = remember(members, today) { members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE } }
    val expiredMembers = remember(members, today) { members.count { it.effectiveStatus(today) == MemberStatus.EXPIRED } }
    val newRegsMonth = remember(members, monthKey) { members.count { it.joiningDate.startsWith(monthKey) } }
    val pendingDues = remember(members) { members.sumOf { it.pendingFees } }
    val todayAttendance = remember(attendance, today) { attendance.count { it.date == today } }

    val paidPayments = remember(payments) { payments.filter { it.parsedStatus == PaymentStatus.PAID } }
    val monthlyIncome = remember(paidPayments, monthKey) {
        paidPayments.filter { it.paymentDate.startsWith(monthKey) }.sumOf { it.amount }
    }
    val awaitingConfirmationCount = remember(payments) {
        payments.count { it.parsedStatus == PaymentStatus.PENDING_CONFIRMATION }
    }
    val unverifiedGatewayCount = remember(payments) {
        payments.count { it.parsedStatus == PaymentStatus.UNVERIFIED }
    }

    val sixMonthPoints = remember(paidPayments) {
        DateUtils.lastSixMonths().map { (key, label) ->
            MonthlyIncomePoint(
                monthKey = key,
                label = label,
                amount = paidPayments.filter { it.paymentDate.startsWith(key) }.sumOf { it.amount }
            )
        }
    }

    val expiringSoon = remember(members, today) {
        members.filter { m ->
            val diff = DateUtils.daysBetween(today, m.expiryDate)
            diff in 0..7
        }.sortedBy { it.expiryDate }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Hero Summary Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(R.drawable.img_workout_banner_1796376039931),
                    contentDescription = stringResource(R.string.cd_workout_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to ObsidianBlack.copy(alpha = 0.94f),
                                0.65f to ObsidianBlack.copy(alpha = 0.72f),
                                1.0f to ObsidianBlack.copy(alpha = 0.35f)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill("Live Gym", StatusEmerald, StatusEmeraldBg)
                        Text(
                            DateUtils.formatDisplayDate(today),
                            style = MaterialTheme.typography.labelSmall,
                            color = AshText
                        )
                    }
                    Column {
                        Text(
                            text = DateUtils.formatCurrency(monthlyIncome),
                            style = MaterialTheme.typography.displayMedium,
                            color = PureWhite
                        )
                        Text(
                            text = "Confirmed monthly income • ${gym.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PulseOrangeBright
                        )
                    }
                }
            }
        }

        // Honest Reminder Backend Setup Banner if unconfigured
        if (!reminderBackendStatus.backendDeployed ||
            (!reminderBackendStatus.whatsappReady && !reminderBackendStatus.twilioReady)
        ) {
            item {
                Surface(
                    onClick = { onNavigate(OwnerDestination.REMINDERS) },
                    shape = RoundedCornerShape(16.dp),
                    color = StatusAmberBg,
                    border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_reminder_setup_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = StatusAmber)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Scheduled Fee Reminders NOT Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite
                            )
                            Text(
                                "Deploy Cloud Functions with WhatsApp/Twilio secrets to enable daily automation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AshText
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = StatusAmber)
                    }
                }
            }
        }

        // Pending Payment Confirmation Alert
        if (awaitingConfirmationCount > 0 || unverifiedGatewayCount > 0) {
            item {
                IronCard(
                    accentBorder = true,
                    onClick = { onNavigate(OwnerDestination.PAYMENTS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = PulseOrange)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                buildString {
                                    if (awaitingConfirmationCount > 0) append("$awaitingConfirmationCount Cash/UPI to confirm")
                                    if (awaitingConfirmationCount > 0 && unverifiedGatewayCount > 0) append(" • ")
                                    if (unverifiedGatewayCount > 0) append("$unverifiedGatewayCount gateway unverified")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = PureWhite
                            )
                            Text(
                                "Tap to review receipts & confirm verified funds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AshText
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = PulseOrange)
                    }
                }
            }
        }

        // 2x3 KPI Cards Grid (All 7 required metrics)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Total Members",
                        value = "${members.size}",
                        subtitle = "+$newRegsMonth this month",
                        icon = Icons.Rounded.Groups,
                        accentColor = PulseOrange,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(OwnerDestination.MEMBERS) }
                    )
                    KpiMetricCard(
                        title = "Active / Expired",
                        value = "$activeMembers / $expiredMembers",
                        subtitle = "Active vs lapsed",
                        icon = Icons.Rounded.Verified,
                        accentColor = if (expiredMembers > 0) StatusAmber else StatusEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(OwnerDestination.MEMBERS) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Today Check-Ins",
                        value = "$todayAttendance",
                        subtitle = if (activeMembers > 0) "${(todayAttendance * 100 / activeMembers)}% of active" else "Daily attendance",
                        icon = Icons.Rounded.QrCodeScanner,
                        accentColor = StatusCyan,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(OwnerDestination.ATTENDANCE) }
                    )
                    KpiMetricCard(
                        title = "Pending Dues",
                        value = DateUtils.formatCurrency(pendingDues),
                        subtitle = "${members.count { it.pendingFees > 0 }} members owe",
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = if (pendingDues > 0) StatusCrimson else StatusEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(OwnerDestination.PAYMENTS) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Monthly Income",
                        value = DateUtils.formatCurrency(monthlyIncome),
                        subtitle = "Confirmed this month",
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = StatusEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(OwnerDestination.REPORTS) }
                    )
                    KpiMetricCard(
                        title = "New Signups",
                        value = "$newRegsMonth",
                        subtitle = "Joined this month",
                        icon = Icons.Rounded.PersonAdd,
                        accentColor = StatusViolet,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(OwnerDestination.MEMBERS) }
                    )
                }
            }
        }

        // Animated 6-Month Income Chart
        item {
            SixMonthIncomeChart(points = sixMonthPoints)
        }

        // Quick Actions Bar
        item {
            SectionHeader("Quick Actions")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionButton(
                    label = "Plans",
                    icon = Icons.Rounded.CardMembership,
                    onClick = { onNavigate(OwnerDestination.PLANS) },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    label = "Workouts",
                    icon = Icons.Rounded.FitnessCenter,
                    onClick = { onNavigate(OwnerDestination.WORKOUTS) },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    label = "Reminders",
                    icon = Icons.Rounded.MarkChatUnread,
                    onClick = { onNavigate(OwnerDestination.REMINDERS) },
                    modifier = Modifier.weight(1f)
                )
                QuickActionButton(
                    label = "Reports",
                    icon = Icons.Rounded.Assessment,
                    onClick = { onNavigate(OwnerDestination.REPORTS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Expiring Soon Section
        item {
            SectionHeader(
                title = "Expiring Within 7 Days",
                actionLabel = "All Members",
                onAction = { onNavigate(OwnerDestination.MEMBERS) }
            )
        }

        if (expiringSoon.isEmpty()) {
            item {
                IronCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No memberships expiring in the next 7 days.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AshText
                    )
                }
            }
        } else {
            items(expiringSoon.take(5), key = { it.id }) { m ->
                val daysLeft = DateUtils.daysBetween(today, m.expiryDate)
                IronCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onNavigate(OwnerDestination.REMINDERS) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AvatarBadge(m.name, m.photoUrl, size = 40.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text("${m.planName} • ${m.phone}", style = MaterialTheme.typography.bodySmall, color = AshText)
                        }
                        StatusPill(
                            label = if (daysLeft == 0) "Due Today" else "${daysLeft}d left",
                            fgColor = if (daysLeft <= 3) StatusCrimson else StatusAmber,
                            bgColor = if (daysLeft <= 3) StatusCrimsonBg else StatusAmberBg
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 68.dp),
        shape = RoundedCornerShape(14.dp),
        color = GraphiteCard,
        border = BorderStroke(1.dp, SteelBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = PulseOrange, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = PureWhite, maxLines = 1)
        }
    }
}
