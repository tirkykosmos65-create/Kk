package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.launch

private enum class DemoRole(val label: String) {
    OWNER("Owner"),
    ADMIN("Admin"),
    MEMBER("Member")
}

/**
 * Strictly local, in-memory interactive preview of IronPulse across all 3 roles.
 * Performs ZERO Firestore reads/writes so Google Sign-In remains strictly required for real data.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoModeScreen(
    onExitToSignIn: () -> Unit
) {
    val today = remember { DateUtils.todayIso() }
    val initial = remember { DemoDataFactory.create() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var role by remember { mutableStateOf(DemoRole.OWNER) }
    var ownerDest by remember { mutableStateOf(OwnerDestination.DASHBOARD) }

    var gyms by remember { mutableStateOf(initial.gyms) }
    var members by remember { mutableStateOf(initial.members) }
    val plans = initial.plans
    var payments by remember { mutableStateOf(initial.payments) }
    var attendance by remember { mutableStateOf(initial.attendance) }
    val trainers = initial.trainers
    val workouts = initial.workouts
    var reminders by remember { mutableStateOf(initial.reminders) }
    var notifications by remember { mutableStateOf(initial.notifications) }

    val primaryGym = gyms.first()
    val demoBackendStatus = remember { ReminderBackendStatus(gymId = primaryGym.id, backendDeployed = false) }
    val checkedInTodayIds = remember(attendance, today) {
        attendance.filter { it.date == today }.map { it.memberId }.toSet()
    }

    fun toast(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
    }

    BackHandler {
        when {
            role == DemoRole.OWNER && !ownerDest.isPrimaryBottom -> ownerDest = OwnerDestination.MORE
            role == DemoRole.OWNER && ownerDest != OwnerDestination.DASHBOARD -> ownerDest = OwnerDestination.DASHBOARD
            role != DemoRole.OWNER -> role = DemoRole.OWNER
            else -> onExitToSignIn()
        }
    }

    val doCheckIn: (Member) -> Unit = { m ->
        if (m.id !in checkedInTodayIds) {
            attendance = listOf(
                AttendanceRecord(
                    id = "demo_att_${m.id}_$today",
                    gymId = primaryGym.id,
                    ownerUid = primaryGym.ownerUid,
                    memberId = m.id,
                    memberName = m.name,
                    memberAuthUid = m.memberAuthUid,
                    date = today,
                    checkInMethod = "manual",
                    checkedInAt = nowTimestamp(),
                    createdAt = nowTimestamp()
                )
            ) + attendance
            toast("Demo: Checked in ${m.name}.")
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SlateElevated,
                    contentColor = PureWhite,
                    actionColor = PulseOrange
                )
            }
        },
        topBar = {
            Column(modifier = Modifier.background(CarbonSurface)) {
                // Prominent honest DEMO MODE banner + Exit to Sign In
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PulseOrangeMuted)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Visibility, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(16.dp))
                        Text(
                            "INTERACTIVE DEMO • Sample Data (Local)",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseOrangeBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = onExitToSignIn,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp).testTag("exit_demo_button")
                    ) {
                        Text("Sign In", color = PureWhite, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }

                // Role switcher + back navigation for sub-screens
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (role == DemoRole.OWNER && !ownerDest.isPrimaryBottom) {
                            IconButton(onClick = { ownerDest = OwnerDestination.MORE }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = PureWhite)
                            }
                        }
                        Text(
                            text = when (role) {
                                DemoRole.OWNER -> if (ownerDest == OwnerDestination.DASHBOARD) primaryGym.name else ownerDest.label
                                DemoRole.ADMIN -> "Super Admin Demo"
                                DemoRole.MEMBER -> "Member Portal Demo"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DemoRole.entries.forEach { r ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    if (r == DemoRole.OWNER) ownerDest = OwnerDestination.DASHBOARD
                                },
                                label = { Text(r.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("demo_role_${r.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PulseOrange,
                                    selectedLabelColor = ObsidianBlack
                                )
                            )
                        }
                    }
                }
                HorizontalDivider(color = SteelBorderSubtle)
            }
        },
        bottomBar = {
            if (role == DemoRole.OWNER) {
                NavigationBar(
                    containerColor = CarbonSurface,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets.navigationBars
                ) {
                    OwnerDestination.entries.filter { it.isPrimaryBottom }.forEach { dest ->
                        val selected = ownerDest == dest || (dest == OwnerDestination.MORE && !ownerDest.isPrimaryBottom)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { ownerDest = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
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
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                when (role) {
                    DemoRole.ADMIN -> DemoSuperAdminView(
                        gyms = gyms,
                        onUpdateStatus = { target, newStatus ->
                            gyms = gyms.map { if (it.id == target.id) it.copy(status = newStatus.wire) else it }
                            toast("Demo: ${target.name} marked ${newStatus.label}.")
                        }
                    )

                    DemoRole.MEMBER -> DemoMemberPortalView(
                        gym = primaryGym,
                        member = members.first(),
                        payments = payments,
                        workout = workouts.firstOrNull(),
                        notifications = notifications,
                        today = today
                    )

                    DemoRole.OWNER -> when (ownerDest) {
                        OwnerDestination.DASHBOARD -> OwnerDashboardScreen(
                            gym = primaryGym,
                            members = members,
                            payments = payments,
                            attendance = attendance,
                            reminderBackendStatus = demoBackendStatus,
                            onNavigate = { ownerDest = it }
                        )

                        OwnerDestination.MEMBERS -> DemoMembersTab(
                            members = members,
                            today = today,
                            checkedInIds = checkedInTodayIds,
                            onQuickCheckIn = doCheckIn,
                            onQuickRenew = { m ->
                                val base = if (m.expiryDate >= today) m.expiryDate else today
                                val newExp = DateUtils.addDays(base, 30)
                                members = members.map {
                                    if (it.id == m.id) it.copy(expiryDate = newExp, pendingFees = it.pendingFees + 79.0) else it
                                }
                                toast("Demo: Renewed ${m.name} through ${DateUtils.formatDisplayDate(newExp)}.")
                            }
                        )

                        OwnerDestination.PAYMENTS -> DemoPaymentsTab(
                            gym = primaryGym,
                            payments = payments,
                            onConfirmCashOrUpi = { p ->
                                payments = payments.map {
                                    if (it.id == p.id) it.copy(status = "paid", confirmedAt = nowTimestamp()) else it
                                }
                                members = members.map {
                                    if (it.id == p.memberId) it.copy(pendingFees = (it.pendingFees - p.amount).coerceAtLeast(0.0)) else it
                                }
                                toast("Demo: Confirmed ${DateUtils.formatCurrency(p.amount)} from ${p.memberName}!")
                            },
                            onFeedback = { toast(it) }
                        )

                        OwnerDestination.ATTENDANCE -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    KpiMetricCard("Today", "${checkedInTodayIds.size}", "of ${members.size} members", Icons.Rounded.HowToReg, PulseOrange, Modifier.weight(1f))
                                    KpiMetricCard("Total Logs", "${attendance.size}", "QR & manual", Icons.Rounded.QrCodeScanner, StatusCyan, Modifier.weight(1f))
                                }
                            }
                            items(members, key = { it.id }) { m ->
                                val present = m.id in checkedInTodayIds
                                val expired = m.effectiveStatus(today) == MemberStatus.EXPIRED
                                IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = present) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        AvatarBadge(m.name, null, size = 42.dp, accent = if (present) StatusEmerald else if (expired) StatusCrimson else PulseOrange)
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(m.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                                if (expired) StatusPill("Expired", StatusCrimson, StatusCrimsonBg)
                                            }
                                            Text(if (present) "Checked in today" else m.planName, style = MaterialTheme.typography.bodySmall, color = if (present) StatusEmerald else AshText)
                                        }
                                        if (present) {
                                            OutlinedButton(
                                                onClick = {
                                                    attendance = attendance.filterNot { it.memberId == m.id && it.date == today }
                                                    toast("Demo: Removed ${m.name}'s check-in.")
                                                },
                                                border = BorderStroke(1.dp, SteelBorder)
                                            ) { Text("Undo", color = AshText, style = MaterialTheme.typography.labelSmall) }
                                        } else {
                                            Button(onClick = { doCheckIn(m) }) { Text("Check In", style = MaterialTheme.typography.labelSmall) }
                                        }
                                    }
                                }
                            }
                        }

                        OwnerDestination.MORE -> DemoMoreMenu(
                            unreadCount = notifications.count { !it.read },
                            onSelect = { ownerDest = it },
                            onExitToSignIn = onExitToSignIn
                        )

                        OwnerDestination.PLANS -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(plans, key = { it.id }) { p ->
                                IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = true) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(p.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                            Text("${p.durationDays} days • ${p.parsedCycle.label}", style = MaterialTheme.typography.bodySmall, color = AshText)
                                            p.description?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MutedText) }
                                        }
                                        Text(DateUtils.formatCurrency(p.price), style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily), color = PulseOrange)
                                    }
                                }
                            }
                        }

                        OwnerDestination.TRAINERS -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(trainers, key = { it.id }) { t ->
                                IronCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        AvatarBadge(t.name, null, size = 46.dp)
                                        Column(Modifier.weight(1f)) {
                                            Text(t.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                            Text("${t.specialty} • ${t.phone}", style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                                            Text(t.schedule, style = MaterialTheme.typography.labelSmall, color = AshText)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            StatusPill(if (t.active) "Active" else "Off", if (t.active) StatusEmerald else AshText, if (t.active) StatusEmeraldBg else SlateElevated)
                                            Spacer(Modifier.height(4.dp))
                                            Text("${DateUtils.formatCurrency(t.salary)}/mo", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                                        }
                                    }
                                }
                            }
                        }

                        OwnerDestination.WORKOUTS -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(workouts, key = { it.id }) { w ->
                                IronCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(w.title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                            Text("${w.goal} • ${w.weeklySchedule}", style = MaterialTheme.typography.bodySmall, color = AshText)
                                        }
                                        StatusPill(w.level.uppercase(), PulseOrangeBright, PulseOrangeMuted)
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    w.exercises.forEach { ex ->
                                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${ex.day.take(3)}: ${ex.name}", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                            Text("${ex.sets} × ${ex.reps} • ${ex.restSeconds}s", style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text("${w.assignedMemberIds.size} member(s) assigned", style = MaterialTheme.typography.labelSmall, color = StatusCyan)
                                }
                            }
                        }

                        OwnerDestination.REMINDERS -> DemoRemindersTab(
                            gym = primaryGym,
                            members = members,
                            reminders = reminders,
                            today = today,
                            onLogReminder = { m, stage ->
                                val msg = DateUtils.interpolateReminderTemplate(primaryGym.remindersConfig.messageTemplate, m.name, m.pendingFees, m.expiryDate)
                                reminders = listOf(
                                    ReminderLog(
                                        id = "r_demo_${System.currentTimeMillis()}",
                                        gymId = primaryGym.id, ownerUid = primaryGym.ownerUid,
                                        memberId = m.id, memberName = m.name, memberPhone = m.phone,
                                        expiryDate = m.expiryDate, stage = stage, channel = "whatsapp",
                                        amountDue = m.pendingFees, message = msg,
                                        status = "skipped_unconfigured",
                                        errorMessage = "Cloud Functions secrets not deployed.",
                                        dedupeKey = "${m.id}_${m.expiryDate}_$stage",
                                        createdAt = nowTimestamp(), updatedAt = nowTimestamp()
                                    )
                                ) + reminders
                                toast("Logged honestly as skipped_unconfigured (not sent).")
                            }
                        )

                        OwnerDestination.REPORTS -> OwnerReportsScreen(
                            gym = primaryGym,
                            members = members,
                            payments = payments,
                            attendance = attendance,
                            trainers = trainers,
                            onFeedback = { toast(it) }
                        )

                        OwnerDestination.NOTIFICATIONS -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Gym Alerts", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                    TextButton(onClick = {
                                        notifications = notifications.map { it.copy(read = true) }
                                        toast("Demo: All alerts marked read.")
                                    }) { Text("Mark all read", color = PulseOrange) }
                                }
                            }
                            items(notifications, key = { it.id }) { n ->
                                IronCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    accentBorder = !n.read,
                                    onClick = { notifications = notifications.map { if (it.id == n.id) it.copy(read = true) else it } }
                                ) {
                                    Text(n.title, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = AshText)
                                }
                            }
                        }

                        OwnerDestination.PROFILE -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            IronCard(modifier = Modifier.fillMaxWidth()) {
                                Text(primaryGym.name, style = MaterialTheme.typography.titleLarge, color = PureWhite)
                                Text(primaryGym.phone, style = MaterialTheme.typography.bodyMedium, color = PulseOrangeBright)
                                Text(primaryGym.address, style = MaterialTheme.typography.bodySmall, color = AshText)
                                Spacer(Modifier.height(10.dp))
                                Text("Sign in with Google to create and save your real gym in Firebase Firestore.", style = MaterialTheme.typography.bodySmall, color = MutedText)
                            }
                            Button(onClick = onExitToSignIn, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) {
                                Text("Sign In with Google to Go Live", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoMoreMenu(
    unreadCount: Int,
    onSelect: (OwnerDestination) -> Unit,
    onExitToSignIn: () -> Unit
) {
    val modules = listOf(
        OwnerDestination.PLANS to "4 custom plans",
        OwnerDestination.TRAINERS to "3 coaches & payroll",
        OwnerDestination.WORKOUTS to "2 weekly workout plans",
        OwnerDestination.REMINDERS to "Setup required (honest status)",
        OwnerDestination.REPORTS to "Live PDF, Print & Excel export",
        OwnerDestination.NOTIFICATIONS to "$unreadCount unread alert(s)",
        OwnerDestination.PROFILE to "Apex Iron Fitness"
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Explore Demo Modules", style = MaterialTheme.typography.headlineSmall, color = PureWhite) }
        items(modules) { (dest, sub) ->
            IronCard(modifier = Modifier.fillMaxWidth(), onClick = { onSelect(dest) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(PulseOrangeMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(dest.icon, contentDescription = dest.label, tint = PulseOrange)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(dest.label, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = AshText)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AshText)
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Button(onClick = onExitToSignIn, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Exit Demo & Sign In with Google", fontWeight = FontWeight.Bold)
            }
        }
    }
}
