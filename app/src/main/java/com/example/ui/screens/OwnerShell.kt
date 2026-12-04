package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel

enum class OwnerDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val isPrimaryBottom: Boolean = false
) {
    DASHBOARD("owner_dashboard", "Home", Icons.Rounded.Dashboard, true),
    MEMBERS("owner_members", "Members", Icons.Rounded.Groups, true),
    PAYMENTS("owner_payments", "Payments", Icons.Rounded.Payments, true),
    ATTENDANCE("owner_attendance", "Attend", Icons.Rounded.QrCodeScanner, true),
    MORE("owner_more", "More", Icons.Rounded.GridView, true),
    PLANS("owner_plans", "Plans", Icons.Rounded.CardMembership),
    TRAINERS("owner_trainers", "Trainers", Icons.Rounded.SportsGymnastics),
    WORKOUTS("owner_workouts", "Workouts", Icons.Rounded.FitnessCenter),
    REMINDERS("owner_reminders", "Reminders", Icons.Rounded.MarkChatUnread),
    REPORTS("owner_reports", "Reports", Icons.Rounded.Assessment),
    NOTIFICATIONS("owner_notifications", "Notifications", Icons.Rounded.Notifications),
    PROFILE("owner_profile", "Gym Profile", Icons.Rounded.Storefront)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerShell(
    gym: Gym,
    viewModel: IronPulseViewModel,
    isSuperAdminAlso: Boolean,
    onSwitchToAdmin: () -> Unit,
    onSignOut: () -> Unit
) {
    var currentDest by remember { mutableStateOf(OwnerDestination.DASHBOARD) }
    var pendingPaymentMemberId by remember { mutableStateOf<String?>(null) }
    var pendingReminderMemberId by remember { mutableStateOf<String?>(null) }

    val membersState by viewModel.ownerMembers.collectAsStateWithLifecycle()
    val plansState by viewModel.ownerPlans.collectAsStateWithLifecycle()
    val paymentsState by viewModel.ownerPayments.collectAsStateWithLifecycle()
    val attendanceState by viewModel.ownerAttendance.collectAsStateWithLifecycle()
    val trainersState by viewModel.ownerTrainers.collectAsStateWithLifecycle()
    val workoutsState by viewModel.ownerWorkouts.collectAsStateWithLifecycle()
    val remindersState by viewModel.ownerReminders.collectAsStateWithLifecycle()
    val backendStatus by viewModel.reminderBackendStatus.collectAsStateWithLifecycle()
    val notificationsState by viewModel.ownerNotifications.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val members = (membersState as? UiState.Success)?.data.orEmpty()
    val plans = (plansState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()
    val attendance = (attendanceState as? UiState.Success)?.data.orEmpty()
    val trainers = (trainersState as? UiState.Success)?.data.orEmpty()
    val workouts = (workoutsState as? UiState.Success)?.data.orEmpty()
    val reminders = (remindersState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val unreadCount = remember(notifications) { notifications.count { !it.read } }

    // Mandatory BackHandler for custom secondary screens so hardware back returns smoothly
    BackHandler(enabled = currentDest != OwnerDestination.DASHBOARD) {
        currentDest = if (!currentDest.isPrimaryBottom) OwnerDestination.MORE else OwnerDestination.DASHBOARD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        val useSidebarRail = maxWidth >= 680.dp

        val topBar: @Composable () -> Unit = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CarbonSurface),
                navigationIcon = {
                    if (!currentDest.isPrimaryBottom && !useSidebarRail) {
                        IconButton(onClick = { currentDest = OwnerDestination.MORE }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = PureWhite)
                        }
                    } else {
                        Box(Modifier.padding(start = 12.dp)) {
                            AvatarBadge(gym.name, gym.logoUrl, size = 34.dp)
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (currentDest == OwnerDestination.DASHBOARD) gym.name else currentDest.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (currentDest == OwnerDestination.DASHBOARD) "Owner Dashboard" else gym.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = PulseOrangeBright,
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    if (isSuperAdminAlso) {
                        TextButton(onClick = onSwitchToAdmin) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Admin console", tint = PulseOrange, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Admin", color = PulseOrange, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(
                        onClick = { currentDest = OwnerDestination.NOTIFICATIONS },
                        modifier = Modifier.testTag("top_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(containerColor = PulseOrange, contentColor = ObsidianBlack) {
                                        Text(unreadCount.coerceAtMost(99).toString())
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", tint = PureWhite)
                        }
                    }
                }
            )
        }

        val activeContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(
                modifier = contentModifier
                    .fillMaxSize()
                    .background(ObsidianBlack),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(modifier = Modifier.widthIn(max = 960.dp).fillMaxSize()) {
                    when (currentDest) {
                        OwnerDestination.DASHBOARD -> OwnerDashboardScreen(
                            gym = gym,
                            members = members,
                            payments = payments,
                            attendance = attendance,
                            reminderBackendStatus = backendStatus,
                            onNavigate = { currentDest = it }
                        )
                        OwnerDestination.MEMBERS -> OwnerMembersScreen(
                            gym = gym,
                            members = members,
                            plans = plans,
                            payments = payments,
                            attendance = attendance,
                            isBusy = isBusy,
                            viewModel = viewModel,
                            onQuickRecordPayment = { member ->
                                pendingPaymentMemberId = member.id
                                currentDest = OwnerDestination.PAYMENTS
                            },
                            onQuickSendReminder = { member ->
                                pendingReminderMemberId = member.id
                                currentDest = OwnerDestination.REMINDERS
                            }
                        )
                        OwnerDestination.PAYMENTS -> OwnerPaymentsScreen(
                            gym = gym,
                            members = members,
                            plans = plans,
                            payments = payments,
                            isBusy = isBusy,
                            viewModel = viewModel,
                            initialMemberId = pendingPaymentMemberId,
                            onInitialMemberConsumed = { pendingPaymentMemberId = null }
                        )
                        OwnerDestination.ATTENDANCE -> OwnerAttendanceScreen(
                            gym = gym,
                            members = members,
                            attendance = attendance,
                            isBusy = isBusy,
                            viewModel = viewModel
                        )
                        OwnerDestination.MORE -> OwnerMoreHubScreen(
                            gym = gym,
                            plansCount = plans.size,
                            trainersCount = trainers.size,
                            workoutsCount = workouts.size,
                            unreadNotifications = unreadCount,
                            remindersActive = backendStatus.backendDeployed && (backendStatus.whatsappReady || backendStatus.twilioReady),
                            onSelect = { currentDest = it },
                            onSignOut = onSignOut
                        )
                        OwnerDestination.PLANS -> OwnerPlansScreen(gym, plans, isBusy, viewModel)
                        OwnerDestination.TRAINERS -> OwnerTrainersScreen(gym, trainers, isBusy, viewModel)
                        OwnerDestination.WORKOUTS -> OwnerWorkoutsScreen(gym, workouts, members, isBusy, viewModel)
                        OwnerDestination.REMINDERS -> OwnerRemindersScreen(
                            gym = gym,
                            members = members,
                            reminders = reminders,
                            backendStatus = backendStatus,
                            isBusy = isBusy,
                            viewModel = viewModel,
                            initialMemberId = pendingReminderMemberId,
                            onInitialMemberConsumed = { pendingReminderMemberId = null }
                        )
                        OwnerDestination.REPORTS -> OwnerReportsScreen(
                            gym = gym,
                            members = members,
                            payments = payments,
                            attendance = attendance,
                            trainers = trainers,
                            onFeedback = { viewModel.showMessage(it) }
                        )
                        OwnerDestination.NOTIFICATIONS -> OwnerNotificationsScreen(gym, notifications, members, isBusy, viewModel)
                        OwnerDestination.PROFILE -> OwnerGymProfileScreen(gym, isBusy, viewModel, onSignOut)
                    }
                }
            }
        }

        if (useSidebarRail) {
            // Wide / tablet / desktop-style sidebar NavigationRail
            Row(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                NavigationRail(
                    containerColor = CarbonSurface,
                    modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            AvatarBadge(gym.name, gym.logoUrl, size = 40.dp)
                        }
                    }
                ) {
                    OwnerDestination.entries.filter { it != OwnerDestination.MORE }.forEach { dest ->
                        val selected = currentDest == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentDest = dest },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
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
                ) { padding ->
                    activeContent(Modifier.padding(padding))
                }
            }
        } else {
            // Mobile bottom NavigationBar with explicit navigationBars safe insets
            Scaffold(
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = topBar,
                bottomBar = {
                    NavigationBar(
                        containerColor = CarbonSurface,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        OwnerDestination.entries.filter { it.isPrimaryBottom }.forEach { dest ->
                            val selected = currentDest == dest ||
                                (dest == OwnerDestination.MORE && !currentDest.isPrimaryBottom)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDest = dest },
                                modifier = Modifier.testTag("nav_${dest.route}"),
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
            ) { padding ->
                activeContent(Modifier.padding(padding))
            }
        }
    }
}

private data class MoreTile(
    val dest: OwnerDestination,
    val subtitle: String,
    val badge: String? = null
)

@Composable
private fun OwnerMoreHubScreen(
    gym: Gym,
    plansCount: Int,
    trainersCount: Int,
    workoutsCount: Int,
    unreadNotifications: Int,
    remindersActive: Boolean,
    onSelect: (OwnerDestination) -> Unit,
    onSignOut: () -> Unit
) {
    val tiles = remember(plansCount, trainersCount, workoutsCount, unreadNotifications, remindersActive) {
        listOf(
            MoreTile(OwnerDestination.PLANS, "$plansCount custom plans"),
            MoreTile(OwnerDestination.TRAINERS, "$trainersCount coaches & salaries"),
            MoreTile(OwnerDestination.WORKOUTS, "$workoutsCount weekly plans"),
            MoreTile(
                OwnerDestination.REMINDERS,
                if (remindersActive) "WhatsApp & SMS active" else "Setup required",
                badge = if (remindersActive) "LIVE" else "OFF"
            ),
            MoreTile(OwnerDestination.REPORTS, "PDF & Excel exports"),
            MoreTile(
                OwnerDestination.NOTIFICATIONS,
                "$unreadNotifications unread alert(s)",
                badge = unreadNotifications.takeIf { it > 0 }?.toString()
            ),
            MoreTile(OwnerDestination.PROFILE, gym.phone)
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Gym Modules", style = MaterialTheme.typography.headlineMedium, color = PureWhite)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(tiles, key = { it.dest.route }) { tile ->
                Surface(
                    onClick = { onSelect(tile.dest) },
                    shape = RoundedCornerShape(18.dp),
                    color = GraphiteCard,
                    border = BorderStroke(1.dp, SteelBorder),
                    modifier = Modifier.fillMaxWidth().height(124.dp).testTag("more_tile_${tile.dest.route}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PulseOrangeMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(tile.dest.icon, contentDescription = tile.dest.label, tint = PulseOrange, modifier = Modifier.size(20.dp))
                            }
                            if (tile.badge != null) {
                                StatusPill(
                                    label = tile.badge,
                                    fgColor = if (tile.badge == "OFF") StatusCrimson else if (tile.badge == "LIVE") StatusEmerald else PulseOrangeBright,
                                    bgColor = if (tile.badge == "OFF") StatusCrimsonBg else if (tile.badge == "LIVE") StatusEmeraldBg else PulseOrangeMuted
                                )
                            }
                        }
                        Column {
                            Text(tile.dest.label, style = MaterialTheme.typography.titleMedium, color = PureWhite, fontWeight = FontWeight.SemiBold)
                            Text(tile.subtitle, style = MaterialTheme.typography.bodySmall, color = AshText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("more_sign_out_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SteelBorder)
        ) {
            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = AshText)
            Spacer(Modifier.width(8.dp))
            Text("Sign Out", color = PureWhite)
        }
    }
}
