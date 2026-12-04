package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.rounded.Logout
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberPortalScreen(
    viewModel: IronPulseViewModel,
    onSignOut: () -> Unit
) {
    val gymState by viewModel.memberGym.collectAsStateWithLifecycle()
    val memberState by viewModel.memberSelf.collectAsStateWithLifecycle()
    val paymentsState by viewModel.memberPayments.collectAsStateWithLifecycle()
    val workoutsState by viewModel.memberWorkouts.collectAsStateWithLifecycle()
    val attendanceState by viewModel.memberAttendance.collectAsStateWithLifecycle()
    val notificationsState by viewModel.memberNotifications.collectAsStateWithLifecycle()

    val gym = (gymState as? UiState.Success)?.data
    val member = (memberState as? UiState.Success)?.data
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()
    val workouts = (workoutsState as? UiState.Success)?.data.orEmpty()
    val attendance = (attendanceState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = remember(notifications) { notifications.count { !it.read } }

    var tab by remember { mutableIntStateOf(0) } // 0: Overview, 1: Payments, 2: Workout, 3: Alerts
    var selectedWorkoutDay by remember { mutableStateOf("All") }
    var showQr by remember { mutableStateOf(false) }
    var receiptPayment by remember { mutableStateOf<Payment?>(null) }

    val today = remember { DateUtils.todayIso() }
    val monthKey = remember { DateUtils.currentMonthKey() }
    val monthVisits = remember(attendance, monthKey) { attendance.count { it.date.startsWith(monthKey) } }
    val totalPaid = remember(payments) { payments.filter { it.parsedStatus == PaymentStatus.PAID }.sumOf { it.amount } }

    BackHandler(enabled = tab != 0) { tab = 0 }

    val navItems = listOf(
        Triple(0, "Overview", Icons.Rounded.Person),
        Triple(1, "Payments", Icons.Rounded.ReceiptLong),
        Triple(2, "Workout", Icons.Rounded.FitnessCenter),
        Triple(3, "Alerts", Icons.Rounded.Notifications)
    )

    val topBar: @Composable () -> Unit = {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = CarbonSurface),
            title = {
                Column {
                    Text(gym?.name ?: "Member Portal", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Text("Your Private Fitness Account", style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                }
            },
            actions = {
                if (member != null) {
                    IconButton(onClick = { showQr = true }, modifier = Modifier.testTag("member_qr_button")) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = "Show QR Pass", tint = PulseOrange)
                    }
                    IconButton(onClick = { tab = 3 }, modifier = Modifier.testTag("member_alerts_button")) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(containerColor = PulseOrange, contentColor = ObsidianBlack) {
                                        Text(unreadCount.coerceAtMost(99).toString())
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Alerts", tint = PureWhite)
                        }
                    }
                }
                IconButton(onClick = onSignOut, modifier = Modifier.testTag("member_sign_out_button")) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out", tint = AshText)
                }
            }
        )
    }

    val portalBody: @Composable (Modifier) -> Unit = { contentMod ->
        Box(
            modifier = contentMod
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.TopCenter
        ) {
            if (memberState is UiState.Loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PulseOrange)
                }
            } else if (member == null) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Badge,
                        title = "Member record not linked",
                        subtitle = "Ask your gym owner or Super Admin to link your Google account to your gym membership record."
                    )
                }
            } else {
                val daysLeft = DateUtils.daysBetween(today, member.expiryDate)
                val status = member.effectiveStatus(today)

                LazyColumn(
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (tab) {
                        0 -> {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(178.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.img_workout_banner_1796376039931),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        Modifier.fillMaxSize().background(
                                            Brush.verticalGradient(
                                                listOf(ObsidianBlack.copy(alpha = 0.55f), ObsidianBlack.copy(alpha = 0.94f))
                                            )
                                        )
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(18.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                AvatarBadge(member.name, member.photoUrl, size = 44.dp)
                                                Column {
                                                    Text(member.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                                    Text(member.planName, style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                                                }
                                            }
                                            StatusPill(
                                                label = status.label,
                                                fgColor = if (status == MemberStatus.ACTIVE) StatusEmerald else StatusCrimson,
                                                bgColor = if (status == MemberStatus.ACTIVE) StatusEmeraldBg else StatusCrimsonBg
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Bottom
                                        ) {
                                            Column {
                                                Text("EXPIRY DATE", style = MaterialTheme.typography.labelSmall, color = AshText)
                                                Text(
                                                    DateUtils.formatDisplayDate(member.expiryDate),
                                                    style = MaterialTheme.typography.headlineMedium,
                                                    color = PureWhite
                                                )
                                            }
                                            Text(
                                                text = if (daysLeft < 0) "${-daysLeft}d overdue" else if (daysLeft == 0) "Expires today" else "$daysLeft days left",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (daysLeft <= 3) StatusCrimson else StatusEmerald
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    KpiMetricCard(
                                        title = "Pending Fees",
                                        value = DateUtils.formatCurrency(member.pendingFees),
                                        subtitle = if (member.pendingFees > 0) "Pay at gym desk" else "All dues settled",
                                        icon = Icons.Rounded.AccountBalanceWallet,
                                        accentColor = if (member.pendingFees > 0) StatusAmber else StatusEmerald,
                                        modifier = Modifier.weight(1f),
                                        onClick = { tab = 1 }
                                    )
                                    KpiMetricCard(
                                        title = "Check-Ins",
                                        value = "$monthVisits",
                                        subtitle = "${attendance.size} total visits",
                                        icon = Icons.Rounded.HowToReg,
                                        accentColor = StatusCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            item {
                                Button(
                                    onClick = { showQr = true },
                                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("member_open_qr_cta"),
                                    shape = RoundedCornerShape(16.dp)
                                ) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Open My QR Check-In Pass", fontWeight = FontWeight.Bold)
                                }
                            }

                            item {
                                IronCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Membership Details", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                    Spacer(Modifier.height(8.dp))
                                    MemberInfoLine("Plan", "${member.planName} (${DateUtils.formatCurrency(member.planPrice)})")
                                    MemberInfoLine("Joined", DateUtils.formatDisplayDate(member.joiningDate))
                                    MemberInfoLine("Current Cycle", "${DateUtils.formatDisplayDate(member.startDate)} → ${DateUtils.formatDisplayDate(member.expiryDate)}")
                                    MemberInfoLine("Workout Plan", member.assignedWorkoutTitle?.takeIf { it.isNotBlank() } ?: "Not assigned")
                                    if (gym != null) {
                                        MemberInfoLine("Gym Contact", gym.phone)
                                    }
                                }
                            }

                            if (attendance.isNotEmpty()) {
                                item { SectionHeader("Recent Check-Ins (${attendance.size})") }
                                items(attendance.take(15), key = { it.id }) { a ->
                                    IronCard(Modifier.fillMaxWidth()) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(DateUtils.formatDisplayDate(a.date), color = PureWhite, style = MaterialTheme.typography.titleSmall)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(DateUtils.formatTime(a.checkedInAt), color = AshText, style = MaterialTheme.typography.labelSmall)
                                                StatusPill(
                                                    label = a.checkInMethod.uppercase(),
                                                    fgColor = if (a.checkInMethod == "qr") StatusCyan else PulseOrangeBright,
                                                    bgColor = if (a.checkInMethod == "qr") StatusCyanBg else PulseOrangeMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        1 -> {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    KpiMetricCard(
                                        title = "Total Paid",
                                        value = DateUtils.formatCurrency(totalPaid),
                                        subtitle = "${payments.count { it.parsedStatus == PaymentStatus.PAID }} confirmed",
                                        icon = Icons.Rounded.Verified,
                                        accentColor = StatusEmerald,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiMetricCard(
                                        title = "Pending Dues",
                                        value = DateUtils.formatCurrency(member.pendingFees),
                                        subtitle = "Current balance",
                                        icon = Icons.Rounded.AccountBalanceWallet,
                                        accentColor = if (member.pendingFees > 0) StatusAmber else StatusEmerald,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            item { SectionHeader("Your Payment History (${payments.size})") }
                            if (payments.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.ReceiptLong,
                                        title = "No payment history yet",
                                        subtitle = "Payments recorded for your account appear here with printable PDF receipts."
                                    )
                                }
                            } else {
                                items(payments, key = { it.id }) { p ->
                                    IronCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { if (gym != null) receiptPayment = p }
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                            Column(Modifier.weight(1f)) {
                                                Text(p.planName, color = PureWhite, style = MaterialTheme.typography.titleSmall)
                                                Text("${DateUtils.formatDisplayDate(p.paymentDate)} • ${p.parsedMethod.label}", color = AshText, style = MaterialTheme.typography.bodySmall)
                                                Text("${p.receiptNo} • Tap for PDF receipt", color = MutedText, style = MaterialTheme.typography.labelSmall)
                                            }
                                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    DateUtils.formatCurrency(p.amount),
                                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                                    color = if (p.parsedStatus == PaymentStatus.PAID) StatusEmerald else PureWhite
                                                )
                                                PaymentStatusPill(p.parsedStatus)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            item { SectionHeader("Your Assigned Workout Plan") }
                            if (workouts.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.FitnessCenter,
                                        title = "No workout assigned yet",
                                        subtitle = "Ask your trainer or gym owner to assign a weekly workout plan to your profile."
                                    )
                                }
                            } else {
                                val allDays = listOf("All") + workouts.flatMap { it.exercises.map { ex -> ex.day } }.distinct()
                                if (allDays.size > 2) {
                                    item {
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            allDays.forEach { d ->
                                                FilterChip(
                                                    selected = selectedWorkoutDay == d,
                                                    onClick = { selectedWorkoutDay = d },
                                                    label = { Text(d) },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = PulseOrange,
                                                        selectedLabelColor = ObsidianBlack,
                                                        containerColor = GraphiteCard,
                                                        labelColor = AshText
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                                items(workouts, key = { it.id }) { w ->
                                    val visibleExercises = if (selectedWorkoutDay == "All") w.exercises
                                    else w.exercises.filter { it.day.equals(selectedWorkoutDay, ignoreCase = true) }
                                    IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(Modifier.weight(1f)) {
                                                Text(w.title, style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                                Text(w.goal, style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                                            }
                                            StatusPill(w.level.uppercase(), PulseOrangeBright, PulseOrangeMuted)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(w.weeklySchedule, style = MaterialTheme.typography.bodySmall, color = AshText)
                                        Spacer(Modifier.height(12.dp))
                                        if (visibleExercises.isEmpty()) {
                                            Text("Rest day / no exercises for $selectedWorkoutDay.", style = MaterialTheme.typography.bodySmall, color = MutedText)
                                        } else {
                                            visibleExercises.forEach { ex ->
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = CarbonSurface,
                                                    border = BorderStroke(1.dp, SteelBorderSubtle),
                                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(Modifier.weight(1f)) {
                                                            Text(ex.day.uppercase(), style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                                                            Text(ex.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                                            if (ex.restSeconds > 0L) {
                                                                Text("Rest: ${ex.restSeconds}s", style = MaterialTheme.typography.labelSmall, color = MutedText)
                                                            }
                                                        }
                                                        Text(
                                                            "${ex.sets} × ${ex.reps}",
                                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                            color = StatusEmerald
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            item {
                                SectionHeader(
                                    title = "Your Alerts (${notifications.size})",
                                    actionLabel = if (unreadCount > 0 && gym != null) "Mark all read" else null,
                                    onAction = if (unreadCount > 0 && gym != null) {
                                        { viewModel.markAllNotificationsRead(gym.id, notifications) }
                                    } else null
                                )
                            }
                            if (notifications.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.NotificationsNone,
                                        title = "No alerts yet",
                                        subtitle = "Payment confirmations, renewal notices, fee due reminders, and gym announcements appear here."
                                    )
                                }
                            } else {
                                items(notifications, key = { it.id }) { n ->
                                    val (icon, color) = when (n.type) {
                                        "payment_confirmed" -> Icons.Rounded.CheckCircle to StatusEmerald
                                        "fee_due" -> Icons.Rounded.WarningAmber to StatusAmber
                                        "expiry" -> Icons.Rounded.EventBusy to StatusCrimson
                                        else -> Icons.Rounded.Campaign to PulseOrange
                                    }
                                    IronCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        accentBorder = !n.read,
                                        onClick = { if (!n.read && gym != null) viewModel.markNotificationRead(gym.id, n.id) }
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                                            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(n.title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                                Spacer(Modifier.height(2.dp))
                                                Text(n.body, style = MaterialTheme.typography.bodySmall, color = AshText)
                                                Spacer(Modifier.height(4.dp))
                                                Text(DateUtils.formatTimestamp(n.createdAt), style = MaterialTheme.typography.labelSmall, color = MutedText)
                                            }
                                            if (!n.read) {
                                                StatusPill("New", PulseOrangeBright, PulseOrangeMuted)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        val useRail = maxWidth >= 680.dp
        if (useRail) {
            Row(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                NavigationRail(containerColor = CarbonSurface) {
                    Spacer(Modifier.height(12.dp))
                    navItems.forEach { (idx, label, icon) ->
                        NavigationRailItem(
                            selected = tab == idx,
                            onClick = { tab = idx },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ObsidianBlack,
                                selectedTextColor = PulseOrange,
                                indicatorColor = PulseOrange,
                                unselectedIconColor = AshText,
                                unselectedTextColor = AshText
                            )
                        )
                    }
                }
                VerticalDivider(color = SteelBorderSubtle)
                Scaffold(
                    containerColor = ObsidianBlack,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = topBar
                ) { padding -> portalBody(Modifier.padding(padding)) }
            }
        } else {
            Scaffold(
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = topBar,
                bottomBar = {
                    NavigationBar(containerColor = CarbonSurface, windowInsets = WindowInsets.navigationBars) {
                        navItems.forEach { (idx, label, icon) ->
                            NavigationBarItem(
                                selected = tab == idx,
                                onClick = { tab = idx },
                                icon = {
                                    if (idx == 3 && unreadCount > 0) {
                                        BadgedBox(badge = { Badge(containerColor = PulseOrange, contentColor = ObsidianBlack) { Text(unreadCount.coerceAtMost(99).toString()) } }) {
                                            Icon(icon, contentDescription = label)
                                        }
                                    } else {
                                        Icon(icon, contentDescription = label)
                                    }
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = PulseOrange,
                                    indicatorColor = PulseOrange,
                                    unselectedIconColor = AshText,
                                    unselectedTextColor = AshText
                                )
                            )
                        }
                    }
                }
            ) { padding -> portalBody(Modifier.padding(padding)) }
        }
    }

    if (showQr && member != null) {
        MemberQrDialog(
            memberName = member.name,
            gymName = gym?.name ?: "IronPulse Gym",
            qrToken = member.qrCode,
            expiryDate = member.expiryDate,
            onDismiss = { showQr = false }
        )
    }

    if (receiptPayment != null && gym != null) {
        PaymentReceiptDialog(
            gym = gym,
            payment = receiptPayment!!,
            onDismiss = { receiptPayment = null },
            onFeedback = { viewModel.showMessage(it) }
        )
    }
}

@Composable
private fun MemberInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MutedText)
        Text(value, style = MaterialTheme.typography.bodySmall, color = PureWhite, fontWeight = FontWeight.Medium)
    }
}
