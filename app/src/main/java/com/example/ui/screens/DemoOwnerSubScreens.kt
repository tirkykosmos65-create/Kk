package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.google.firebase.Timestamp
import java.util.Date

@Composable
internal fun DemoMembersTab(
    members: List<Member>,
    today: String,
    checkedInIds: Set<String>,
    onQuickCheckIn: (Member) -> Unit,
    onQuickRenew: (Member) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var qrMember by remember { mutableStateOf<Member?>(null) }

    val filtered = remember(members, search, filter, today) {
        val q = search.trim().lowercase()
        members.filter { m ->
            val matchQ = q.isBlank() || m.name.lowercase().contains(q) || m.phone.contains(q)
            val diff = DateUtils.daysBetween(today, m.expiryDate)
            val matchF = when (filter) {
                "active" -> m.effectiveStatus(today) == MemberStatus.ACTIVE
                "expiring" -> diff in 0..7
                "expired" -> m.effectiveStatus(today) == MemberStatus.EXPIRED
                else -> true
            }
            matchQ && matchF
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search sample members by name or phone...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "All", "active" to "Active", "expiring" to "Expiring 7d", "expired" to "Expired").forEach { (k, lbl) ->
                    FilterChip(
                        selected = filter == k,
                        onClick = { filter = k },
                        label = { Text(lbl) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                    )
                }
            }
        }
        items(filtered, key = { it.id }) { m ->
            val status = m.effectiveStatus(today)
            val present = m.id in checkedInIds
            IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = status == MemberStatus.EXPIRED) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AvatarBadge(m.name, m.photoUrl, size = 46.dp, accent = if (status == MemberStatus.EXPIRED) StatusCrimson else PulseOrange)
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                        Text("${m.planName} • Exp ${DateUtils.formatDisplayDate(m.expiryDate)}", style = MaterialTheme.typography.bodySmall, color = AshText)
                        Text(
                            if (m.pendingFees > 0.0) "Due: ${DateUtils.formatCurrency(m.pendingFees)}" else "Paid up",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (m.pendingFees > 0.0) StatusAmber else StatusEmerald
                        )
                    }
                    StatusPill(
                        label = status.label,
                        fgColor = if (status == MemberStatus.ACTIVE) StatusEmerald else StatusCrimson,
                        bgColor = if (status == MemberStatus.ACTIVE) StatusEmeraldBg else StatusCrimsonBg
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { qrMember = m }, border = BorderStroke(1.dp, SteelBorder), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("QR", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = { onQuickRenew(m) }, border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.6f)), shape = RoundedCornerShape(10.dp)) {
                        Text("+30d Renew", color = PulseOrangeBright, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { onQuickCheckIn(m) },
                        enabled = !present,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(if (present) "Present" else "Check In", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }

    qrMember?.let { m ->
        val bmp = remember(m.qrCode) { ExportAndQrUtils.generateQrBitmap(m.qrCode, 420) }
        AlertDialog(
            onDismissRequest = { qrMember = null },
            containerColor = GraphiteCard,
            title = { Text("${m.name} • QR Pass", color = PureWhite) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    bmp?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "Member QR code",
                            modifier = Modifier.size(210.dp).clip(RoundedCornerShape(16.dp))
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(m.qrCode, style = MaterialTheme.typography.labelSmall, color = AshText)
                }
            },
            confirmButton = { TextButton(onClick = { qrMember = null }) { Text("Close", color = PulseOrange) } }
        )
    }
}

@Composable
internal fun DemoPaymentsTab(
    gym: Gym,
    payments: List<Payment>,
    onConfirmCashOrUpi: (Payment) -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Text("Payment Verification Rules", style = MaterialTheme.typography.titleSmall, color = PulseOrangeBright)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Try tapping 'Confirm Receipt' on a pending Cash/UPI entry below. Online Gateway stays strictly unverified until a server webhook confirms.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AshText
                )
            }
        }
        items(payments, key = { it.id }) { p ->
            val st = p.parsedStatus
            IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = st == PaymentStatus.PENDING_CONFIRMATION) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(p.memberName, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                        Text("${p.planName} • ${p.parsedMethod.label} • ${DateUtils.formatDisplayDate(p.paymentDate)}", style = MaterialTheme.typography.bodySmall, color = AshText)
                        if (!p.referenceNo.isNullOrBlank()) {
                            Text("Ref: ${p.referenceNo}", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        }
                        if (!p.gatewayOrderId.isNullOrBlank()) {
                            Text("Order: ${p.gatewayOrderId}", style = MaterialTheme.typography.labelSmall, color = StatusAmber)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            DateUtils.formatCurrency(p.amount),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (st == PaymentStatus.PAID) StatusEmerald else PureWhite
                        )
                        PaymentStatusPill(st)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st == PaymentStatus.PENDING_CONFIRMATION) {
                        Button(
                            onClick = { onConfirmCashOrUpi(p) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald, contentColor = ObsidianBlack)
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Confirm Receipt", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                        }
                    } else if (st == PaymentStatus.UNVERIFIED) {
                        Text("Locked • Webhook only", style = MaterialTheme.typography.labelSmall, color = StatusAmber, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            try {
                                val pdf = ExportAndQrUtils.generateReceiptPdf(context, gym, p)
                                ExportAndQrUtils.printPdfFile(context, pdf, "Receipt ${p.receiptNo}")
                            } catch (e: Exception) {
                                onFeedback("Receipt preview failed: ${e.localizedMessage}")
                            }
                        },
                        border = BorderStroke(1.dp, SteelBorder),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, tint = AshText, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Receipt PDF", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
internal fun DemoRemindersTab(
    gym: Gym,
    members: List<Member>,
    reminders: List<ReminderLog>,
    today: String,
    onLogReminder: (Member, String) -> Unit
) {
    val dueQueue = remember(members, gym.remindersConfig, today) {
        members.mapNotNull { m ->
            val st = DateUtils.evaluateDueReminderStage(m, gym.remindersConfig, today) ?: return@mapNotNull null
            Triple(m, st.first, st.second)
        }.sortedBy { it.first.expiryDate }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = StatusCrimsonBg,
                border = BorderStroke(1.5.dp, StatusCrimson.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill("NOT ACTIVE", StatusCrimson, ObsidianBlack)
                    Text("Automated Fee Reminders Setup Required", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                    Text(
                        "Even in demo mode, IronPulse stays honest: WhatsApp Cloud API & Twilio secrets are server-side only and not active until Cloud Functions are deployed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AshText
                    )
                }
            }
        }
        item { SectionHeader("Due Queue Today (${dueQueue.size})") }
        items(dueQueue, key = { it.first.id }) { (m, stageCode, stageLabel) ->
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                        Text("${m.phone} • Due ${DateUtils.formatCurrency(m.pendingFees)}", style = MaterialTheme.typography.bodySmall, color = AshText)
                    }
                    StatusPill(stageLabel, StatusAmber, StatusAmberBg)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onLogReminder(m, stageCode) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log Honest Attempt (skipped_unconfigured)")
                }
            }
        }
        item { SectionHeader("Reminder History (${reminders.size})") }
        items(reminders, key = { it.id }) { rem ->
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${rem.memberName} • ${rem.stage.replace("_", " ")}", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                    ReminderStatusPill(rem.status)
                }
                Spacer(Modifier.height(4.dp))
                Text(rem.message, style = MaterialTheme.typography.bodySmall, color = AshText)
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

@Composable
internal fun DemoSuperAdminView(
    gyms: List<Gym>,
    onUpdateStatus: (Gym, GymStatus) -> Unit
) {
    val totalMembers = gyms.sumOf { it.memberCount }
    val totalRev = gyms.sumOf { it.totalConfirmedRevenue }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricCard("Total Gyms", "${gyms.size}", "${gyms.count { it.parsedStatus == GymStatus.PENDING }} pending", Icons.Rounded.Storefront, PulseOrange, Modifier.weight(1f))
                KpiMetricCard("Platform Rev", DateUtils.formatCurrency(totalRev), "$totalMembers members", Icons.Rounded.TrendingUp, StatusEmerald, Modifier.weight(1f))
            }
        }
        items(gyms, key = { it.id }) { g ->
            val st = g.parsedStatus
            IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = st == GymStatus.PENDING) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text("${g.ownerName} • ${g.phone}", style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                        Text(g.address, style = MaterialTheme.typography.bodySmall, color = AshText)
                    }
                    GymStatusPill(st)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st != GymStatus.APPROVED) {
                        Button(
                            onClick = { onUpdateStatus(g, GymStatus.APPROVED) },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald, contentColor = ObsidianBlack),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text(if (st == GymStatus.SUSPENDED) "Reactivate" else "Approve", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                    }
                    if (st == GymStatus.PENDING) {
                        OutlinedButton(onClick = { onUpdateStatus(g, GymStatus.REJECTED) }, border = BorderStroke(1.dp, StatusCrimson), shape = RoundedCornerShape(10.dp)) {
                            Text("Reject", color = StatusCrimson, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (st == GymStatus.APPROVED) {
                        OutlinedButton(onClick = { onUpdateStatus(g, GymStatus.SUSPENDED) }, border = BorderStroke(1.dp, StatusAmber), shape = RoundedCornerShape(10.dp)) {
                            Text("Suspend", color = StatusAmber, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DemoMemberPortalView(
    gym: Gym,
    member: Member,
    payments: List<Payment>,
    workout: WorkoutPlan?,
    notifications: List<GymNotification>,
    today: String
) {
    var selectedDay by remember { mutableStateOf("All") }
    val daysLeft = DateUtils.daysBetween(today, member.expiryDate)
    val qrBitmap = remember(member.qrCode) { ExportAndQrUtils.generateQrBitmap(member.qrCode, 380) }
    val ownPayments = remember(payments, member.id) { payments.filter { it.memberId == member.id } }
    val ownAlerts = remember(notifications) { notifications.filter { it.memberAuthUid == "demo_member_uid" } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(member.name, style = MaterialTheme.typography.titleLarge, color = PureWhite)
                        Text("${gym.name} • ${member.planName}", style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                    }
                    StatusPill("${daysLeft}d left", StatusEmerald, StatusEmeraldBg)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("EXPIRY DATE", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        Text(DateUtils.formatDisplayDate(member.expiryDate), style = MaterialTheme.typography.titleSmall, color = PureWhite)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("PENDING FEES", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        Text(DateUtils.formatCurrency(member.pendingFees), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = if (member.pendingFees > 0) StatusAmber else StatusEmerald)
                    }
                }
            }
        }
        item {
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    qrBitmap?.let {
                        Image(bitmap = it.asImageBitmap(), contentDescription = "Member QR Pass", modifier = Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)))
                    }
                    Column {
                        Text("Your QR Check-In Pass", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text("Show this pass at the front desk scanner for instant daily attendance.", style = MaterialTheme.typography.bodySmall, color = AshText)
                    }
                }
            }
        }
        if (workout != null) {
            item { SectionHeader("Assigned Workout: ${workout.title}") }
            val allDays = listOf("All") + workout.exercises.map { it.day }.distinct()
            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    allDays.forEach { d ->
                        FilterChip(
                            selected = selectedDay == d,
                            onClick = { selectedDay = d },
                            label = { Text(d) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                        )
                    }
                }
            }
            val visible = if (selectedDay == "All") workout.exercises else workout.exercises.filter { it.day == selectedDay }
            items(visible) { ex ->
                IronCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(ex.day.uppercase(), style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                            Text(ex.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                            Text("Rest: ${ex.restSeconds}s", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        }
                        Text("${ex.sets} × ${ex.reps}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = StatusEmerald)
                    }
                }
            }
        }
        item { SectionHeader("Payment History (${ownPayments.size})") }
        items(ownPayments, key = { it.id }) { p ->
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(p.receiptNo, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                        Text("${DateUtils.formatDisplayDate(p.paymentDate)} • ${p.parsedMethod.label}", style = MaterialTheme.typography.bodySmall, color = AshText)
                    }
                    Text(DateUtils.formatCurrency(p.amount), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = StatusEmerald)
                }
            }
        }
        if (ownAlerts.isNotEmpty()) {
            item { SectionHeader("Your Alerts (${ownAlerts.size})") }
            items(ownAlerts, key = { it.id }) { a ->
                IronCard(modifier = Modifier.fillMaxWidth()) {
                    Text(a.title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                    Text(a.body, style = MaterialTheme.typography.bodySmall, color = AshText)
                }
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }
}

internal fun nowTimestamp(): Timestamp = Timestamp(Date())
