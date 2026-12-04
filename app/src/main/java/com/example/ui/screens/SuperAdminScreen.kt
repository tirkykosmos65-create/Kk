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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperAdminScreen(
    viewModel: IronPulseViewModel,
    gymsState: UiState<List<Gym>>,
    usersState: UiState<List<UserProfile>>,
    ownedGym: Gym?,
    isBusy: Boolean,
    onOpenOwnGym: () -> Unit,
    onSignOut: () -> Unit
) {
    val gyms = (gymsState as? UiState.Success)?.data.orEmpty()
    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val linkingMembers by viewModel.adminLinkingMembers.collectAsStateWithLifecycle()

    var activeSection by remember { mutableIntStateOf(0) } // 0: Gyms, 1: Users & Roles
    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var userRoleFilter by remember { mutableStateOf("all") }
    var userSearch by remember { mutableStateOf("") }

    var inspectGym by remember { mutableStateOf<Gym?>(null) }
    var statusDialogGym by remember { mutableStateOf<Pair<Gym, GymStatus>?>(null) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showLinkMemberDialog by remember { mutableStateOf(false) }
    var preselectedLinkUser by remember { mutableStateOf<UserProfile?>(null) }
    var unlinkCandidate by remember { mutableStateOf<UserProfile?>(null) }

    BackHandler(enabled = activeSection != 0) {
        activeSection = 0
    }

    val filteredGyms = remember(gyms, filter, search) {
        gyms.filter { g ->
            val matchStatus = filter == "all" || g.status == filter
            val q = search.trim().lowercase()
            val matchQuery = q.isBlank() || g.name.lowercase().contains(q) ||
                g.ownerName.lowercase().contains(q) || g.phone.contains(q) || g.ownerEmail.lowercase().contains(q)
            matchStatus && matchQuery
        }
    }

    val filteredUsers = remember(users, userRoleFilter, userSearch) {
        val q = userSearch.trim().lowercase()
        users.filter { u ->
            val matchRole = userRoleFilter == "all" || u.role == userRoleFilter
            val matchQuery = q.isBlank() || u.displayName.lowercase().contains(q) ||
                u.email.lowercase().contains(q) || u.id.lowercase().contains(q)
            matchRole && matchQuery
        }
    }

    val gymNameById = remember(gyms) { gyms.associate { it.id to it.name } }
    val totalMembers = remember(gyms) { gyms.sumOf { it.memberCount } }
    val totalActiveMembers = remember(gyms) { gyms.sumOf { it.activeMemberCount } }
    val totalRevenue = remember(gyms) { gyms.sumOf { it.totalConfirmedRevenue } }
    val pendingCount = remember(gyms) { gyms.count { it.parsedStatus == GymStatus.PENDING } }
    val approvedCount = remember(gyms) { gyms.count { it.parsedStatus == GymStatus.APPROVED } }

    val navItems = listOf(
        Triple(0, "Gyms", Icons.Rounded.Storefront),
        Triple(1, "Users", Icons.Rounded.ManageAccounts)
    )

    val topBar: @Composable () -> Unit = {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = CarbonSurface),
            title = {
                Column {
                    Text(
                        if (activeSection == 0) "Super Admin" else "Users & Roles",
                        style = MaterialTheme.typography.titleLarge,
                        color = PureWhite
                    )
                    Text(
                        "IronPulse Platform Governance",
                        style = MaterialTheme.typography.labelSmall,
                        color = PulseOrangeBright
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { showAnnouncementDialog = true },
                    modifier = Modifier.testTag("admin_announce_button")
                ) {
                    Icon(Icons.Rounded.Campaign, contentDescription = "Broadcast announcement", tint = PulseOrange)
                }
                IconButton(
                    onClick = {
                        preselectedLinkUser = null
                        showLinkMemberDialog = true
                    },
                    modifier = Modifier.testTag("admin_link_member_button")
                ) {
                    Icon(Icons.Rounded.PersonAddAlt1, contentDescription = "Link member account", tint = PureWhite)
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("admin_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out", tint = AshText)
                }
            }
        )
    }

    val bodyContent: @Composable (Modifier) -> Unit = { contentMod ->
        Box(
            modifier = contentMod
                .fillMaxSize()
                .background(ObsidianBlack),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 960.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (activeSection == 0) {
                    item {
                        IronCard(
                            accentBorder = true,
                            onClick = onOpenOwnGym,
                            modifier = Modifier.fillMaxWidth().testTag("admin_switch_owner_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = PulseOrange)
                                    Column {
                                        Text(
                                            text = if (ownedGym != null) "Open Owner Portal: ${ownedGym.name}" else "Create & Operate Your Own Gym",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PureWhite
                                        )
                                        Text(
                                            text = if (ownedGym != null) "Status: ${ownedGym.parsedStatus.label}" else "Register a gym profile as owner (keeps Super Admin role)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AshText
                                        )
                                    }
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = PulseOrange)
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiMetricCard(
                                title = "Total Gyms",
                                value = "${gyms.size}",
                                subtitle = "$approvedCount live • $pendingCount pending",
                                icon = Icons.Rounded.Storefront,
                                accentColor = PulseOrange,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                title = "Members",
                                value = "$totalMembers",
                                subtitle = "$totalActiveMembers active • ${users.size} accounts",
                                icon = Icons.Rounded.Groups,
                                accentColor = StatusCyan,
                                modifier = Modifier.weight(1f),
                                onClick = { activeSection = 1 }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        KpiMetricCard(
                            title = "Total Confirmed Platform Revenue",
                            value = DateUtils.formatCurrency(totalRevenue),
                            subtitle = "Verified Cash, UPI & webhook payments across all gyms",
                            icon = Icons.Rounded.AccountBalanceWallet,
                            accentColor = StatusEmerald,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showAnnouncementDialog = true },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.5f))
                            ) {
                                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Announce", color = PureWhite)
                            }
                            OutlinedButton(
                                onClick = {
                                    preselectedLinkUser = null
                                    showLinkMemberDialog = true
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SteelBorder)
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Link Member", color = PureWhite)
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search gyms by name, owner, phone...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                            trailingIcon = {
                                if (search.isNotBlank()) {
                                    IconButton(onClick = { search = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = AshText)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("admin_search_gyms_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "all" to "All (${gyms.size})",
                                "pending" to "Pending ($pendingCount)",
                                "approved" to "Approved ($approvedCount)",
                                "suspended" to "Suspended (${gyms.count { it.parsedStatus == GymStatus.SUSPENDED }})",
                                "rejected" to "Rejected (${gyms.count { it.parsedStatus == GymStatus.REJECTED }})"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = filter == key,
                                    onClick = { filter = key },
                                    label = { Text(label) },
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

                    if (gymsState is UiState.Error) {
                        item { ErrorBanner(gymsState.message) }
                    } else if (gymsState is UiState.Loading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = PulseOrange)
                            }
                        }
                    } else if (filteredGyms.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Storefront,
                                title = "No gyms in this view",
                                subtitle = "Gym registrations submitted by owners appear here live from Firestore."
                            )
                        }
                    } else {
                        items(filteredGyms, key = { it.id }) { gym ->
                            AdminGymCard(
                                gym = gym,
                                isBusy = isBusy,
                                onInspect = { inspectGym = gym },
                                onAction = { newStatus -> statusDialogGym = gym to newStatus }
                            )
                        }
                    }
                } else {
                    // Users & Role Governance Directory
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiMetricCard(
                                title = "Owners",
                                value = "${users.count { it.parsedRole == UserRole.OWNER }}",
                                subtitle = "Gym operator accounts",
                                icon = Icons.Rounded.Storefront,
                                accentColor = PulseOrange,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                title = "Linked Members",
                                value = "${users.count { it.parsedRole == UserRole.MEMBER }}",
                                subtitle = "${users.count { it.parsedRole == UserRole.SUPER_ADMIN }} admin(s)",
                                icon = Icons.Rounded.Badge,
                                accentColor = StatusCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = userSearch,
                            onValueChange = { userSearch = it },
                            placeholder = { Text("Search users by name, email, or UID...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("admin_search_users_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "all" to "All (${users.size})",
                                "super_admin" to "Admin",
                                "owner" to "Owners",
                                "member" to "Members"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = userRoleFilter == key,
                                    onClick = { userRoleFilter = key },
                                    label = { Text(label) },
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

                    if (usersState is UiState.Error) {
                        item { ErrorBanner(usersState.message) }
                    } else if (filteredUsers.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.ManageAccounts,
                                title = "No matching accounts",
                                subtitle = "Signed-in Google accounts appear here automatically."
                            )
                        }
                    } else {
                        items(filteredUsers, key = { it.id }) { u ->
                            val (fg, bg) = when (u.parsedRole) {
                                UserRole.SUPER_ADMIN -> PulseOrangeBright to PulseOrangeMuted
                                UserRole.MEMBER -> StatusCyan to StatusCyanBg
                                UserRole.OWNER -> StatusEmerald to StatusEmeraldBg
                            }
                            IronCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarBadge(u.displayName.ifBlank { u.email }, u.photoUrl, size = 44.dp, accent = fg)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            u.displayName.ifBlank { "Unnamed User" },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PureWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(u.email, style = MaterialTheme.typography.bodySmall, color = AshText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val linkedGym = u.gymId?.takeIf { it.isNotBlank() }?.let { gymNameById[it] ?: it }
                                        if (linkedGym != null) {
                                            Text(
                                                "Gym: $linkedGym" + (u.memberId?.takeIf { it.isNotBlank() }?.let { " • Member #$it" } ?: ""),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MutedText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    StatusPill(u.role.replace("_", " "), fg, bg)
                                }
                                if (u.parsedRole != UserRole.SUPER_ADMIN && u.id != viewModel.currentUserId) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                preselectedLinkUser = u
                                                showLinkMemberDialog = true
                                            },
                                            enabled = !isBusy && gyms.any { it.parsedStatus == GymStatus.APPROVED },
                                            modifier = Modifier.weight(1f).height(42.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, StatusCyan.copy(alpha = 0.55f))
                                        ) {
                                            Icon(Icons.Rounded.Link, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                if (u.parsedRole == UserRole.MEMBER) "Relink" else "Link to Member",
                                                color = PureWhite,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (u.parsedRole == UserRole.MEMBER) {
                                            OutlinedButton(
                                                onClick = { unlinkCandidate = u },
                                                enabled = !isBusy,
                                                modifier = Modifier.height(42.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.55f))
                                            ) {
                                                Text("Unlink", color = StatusCrimson, style = MaterialTheme.typography.labelSmall)
                                            }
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {
        val useRail = maxWidth >= 680.dp
        if (useRail) {
            Row(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                NavigationRail(containerColor = CarbonSurface) {
                    Spacer(Modifier.height(12.dp))
                    navItems.forEach { (idx, label, icon) ->
                        NavigationRailItem(
                            selected = activeSection == idx,
                            onClick = { activeSection = idx },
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
                ) { padding -> bodyContent(Modifier.padding(padding)) }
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
                                selected = activeSection == idx,
                                onClick = { activeSection = idx },
                                modifier = Modifier.testTag("admin_nav_$idx"),
                                icon = { Icon(icon, contentDescription = label) },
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
            ) { padding -> bodyContent(Modifier.padding(padding)) }
        }
    }

    // Gym detail inspector dialog with live counter sync
    inspectGym?.let { g ->
        AlertDialog(
            onDismissRequest = { inspectGym = null },
            containerColor = GraphiteCard,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvatarBadge(g.name, g.logoUrl, size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(g.name, color = PureWhite, style = MaterialTheme.typography.titleLarge)
                        GymStatusPill(g.parsedStatus)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminDetailRow("Gym ID", g.id)
                    AdminDetailRow("Owner", g.ownerName)
                    AdminDetailRow("Email", g.ownerEmail)
                    AdminDetailRow("Phone", g.phone)
                    AdminDetailRow("Address", g.address)
                    AdminDetailRow("Members", "${g.memberCount} total (${g.activeMemberCount} active)")
                    AdminDetailRow("Confirmed Revenue", DateUtils.formatCurrency(g.totalConfirmedRevenue))
                    AdminDetailRow(
                        "Reminders Config",
                        if (g.remindersConfig.enabled) "Enabled (${g.remindersConfig.daysBeforeFirst}d/${g.remindersConfig.daysBeforeSecond}d/every ${g.remindersConfig.overdueIntervalDays}d)"
                        else "Disabled"
                    )
                    if (!g.statusNote.isNullOrBlank()) {
                        AdminDetailRow("Status Note", g.statusNote)
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.recalculateGymCountersAsAdmin(g)
                            inspectGym = null
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Recalculate Live Counters", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val next = if (g.parsedStatus == GymStatus.APPROVED) GymStatus.SUSPENDED else GymStatus.APPROVED
                        inspectGym = null
                        statusDialogGym = g to next
                    }
                ) {
                    Text(
                        if (g.parsedStatus == GymStatus.APPROVED) "Suspend" else "Approve",
                        color = if (g.parsedStatus == GymStatus.APPROVED) StatusCrimson else StatusEmerald
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectGym = null }) { Text("Close", color = AshText) }
            }
        )
    }

    // Approve / Reject / Suspend / Reactivate confirmation dialog with optional note
    statusDialogGym?.let { (gym, targetStatus) ->
        var note by remember(gym.id, targetStatus) { mutableStateOf(gym.statusNote.orEmpty()) }
        AlertDialog(
            onDismissRequest = { statusDialogGym = null },
            containerColor = GraphiteCard,
            title = {
                Text(
                    "${targetStatus.label}: ${gym.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Owner: ${gym.ownerName} (${gym.ownerEmail})",
                        style = MaterialTheme.typography.bodySmall,
                        color = AshText
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Status Note (optional)") },
                        placeholder = { Text("Visible to the gym owner...") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { statusDialogGym = null }) { Text("Cancel", color = AshText) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateGymStatus(gym, targetStatus, note.trim().ifBlank { null })
                        statusDialogGym = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (targetStatus == GymStatus.APPROVED) StatusEmerald else StatusCrimson,
                        contentColor = if (targetStatus == GymStatus.APPROVED) ObsidianBlack else PureWhite
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Confirm")
                }
            }
        )
    }

    if (showAnnouncementDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var onlyApproved by remember { mutableStateOf(true) }
        val targetGyms = if (onlyApproved) gyms.filter { it.parsedStatus == GymStatus.APPROVED } else gyms
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            containerColor = GraphiteCard,
            title = { Text("Broadcast Announcement", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Sends an in-app notification to ${targetGyms.size} gym(s).",
                        style = MaterialTheme.typography.bodySmall,
                        color = AshText
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = onlyApproved, onCheckedChange = { onlyApproved = it })
                        Text("Approved gyms only", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                    }
                    OutlinedTextField(title, { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("Message *") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            dismissButton = {
                TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel", color = AshText) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.broadcastAnnouncement(targetGyms, title.trim(), body.trim())
                        showAnnouncementDialog = false
                    },
                    enabled = title.isNotBlank() && body.isNotBlank() && targetGyms.isNotEmpty()
                ) {
                    Text("Send Broadcast")
                }
            }
        )
    }

    if (showLinkMemberDialog) {
        AdminLinkMemberDialog(
            gyms = gyms.filter { it.parsedStatus == GymStatus.APPROVED },
            users = users.filter { it.parsedRole != UserRole.SUPER_ADMIN },
            initialUser = preselectedLinkUser,
            members = linkingMembers,
            onSelectGym = { viewModel.loadMembersForAdminLinking(it.id) },
            onLink = { uid, gymId, memberId ->
                viewModel.linkUserToMember(uid, gymId, memberId)
                showLinkMemberDialog = false
                preselectedLinkUser = null
            },
            onDismiss = {
                showLinkMemberDialog = false
                preselectedLinkUser = null
            }
        )
    }

    unlinkCandidate?.let { u ->
        ConfirmActionDialog(
            title = "Unlink Member Account?",
            body = "Revert ${u.displayName} (${u.email}) from Member back to Owner role? Their member record stays intact in the gym.",
            confirmLabel = "Unlink",
            isDestructive = true,
            onConfirm = {
                viewModel.unlinkUserFromMember(u)
                unlinkCandidate = null
            },
            onDismiss = { unlinkCandidate = null }
        )
    }
}

@Composable
private fun AdminDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MutedText)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = PureWhite,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AdminGymCard(
    gym: Gym,
    isBusy: Boolean,
    onInspect: () -> Unit,
    onAction: (GymStatus) -> Unit
) {
    IronCard(
        modifier = Modifier.fillMaxWidth(),
        accentBorder = gym.parsedStatus == GymStatus.PENDING,
        onClick = onInspect
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AvatarBadge(gym.name, gym.logoUrl, size = 48.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(gym.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Text("${gym.ownerName} • ${gym.phone}", style = MaterialTheme.typography.bodySmall, color = AshText)
                Text(gym.address, style = MaterialTheme.typography.bodySmall, color = MutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GymStatusPill(gym.parsedStatus)
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CarbonSurface, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MiniStat("Members", "${gym.memberCount}")
            MiniStat("Active", "${gym.activeMemberCount}")
            MiniStat("Revenue", DateUtils.formatCurrency(gym.totalConfirmedRevenue))
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (gym.parsedStatus) {
                GymStatus.PENDING -> {
                    Button(
                        onClick = { onAction(GymStatus.APPROVED) },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_gym_${gym.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Approve", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onAction(GymStatus.REJECTED) },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Reject", color = StatusCrimson)
                    }
                }
                GymStatus.APPROVED -> {
                    OutlinedButton(
                        onClick = { onAction(GymStatus.SUSPENDED) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.PauseCircle, contentDescription = null, tint = StatusCrimson, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Suspend Gym", color = StatusCrimson)
                    }
                }
                GymStatus.SUSPENDED, GymStatus.REJECTED -> {
                    Button(
                        onClick = { onAction(GymStatus.APPROVED) },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reactivate / Approve")
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedText)
        Text(value, style = MaterialTheme.typography.titleSmall, color = PureWhite)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminLinkMemberDialog(
    gyms: List<Gym>,
    users: List<UserProfile>,
    initialUser: UserProfile?,
    members: List<Member>,
    onSelectGym: (Gym) -> Unit,
    onLink: (targetUid: String, gymId: String, memberId: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGym by remember { mutableStateOf<Gym?>(null) }
    var selectedMember by remember { mutableStateOf<Member?>(null) }
    var selectedUser by remember(initialUser) { mutableStateOf<UserProfile?>(initialUser) }
    var gymMenu by remember { mutableStateOf(false) }
    var memberMenu by remember { mutableStateOf(false) }
    var userMenu by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = { Text("Link Member Portal Account", color = PureWhite) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Self-signup cannot assign the 'member' role. Linking here securely assigns the role and backfills past payments, attendance, and assigned workouts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AshText
                )

                ExposedDropdownMenuBox(expanded = gymMenu, onExpandedChange = { gymMenu = it }) {
                    OutlinedTextField(
                        value = selectedGym?.name ?: "Select approved gym",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Gym") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(gymMenu) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = gymMenu, onDismissRequest = { gymMenu = false }) {
                        gyms.forEach { g ->
                            DropdownMenuItem(
                                text = { Text(g.name) },
                                onClick = {
                                    selectedGym = g
                                    selectedMember = null
                                    gymMenu = false
                                    onSelectGym(g)
                                }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = memberMenu, onExpandedChange = { memberMenu = it }) {
                    OutlinedTextField(
                        value = selectedMember?.let { "${it.name} (${it.phone})" } ?: "Select member record",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Member Record") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(memberMenu) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = memberMenu, onDismissRequest = { memberMenu = false }) {
                        members.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("${m.name} • ${m.phone}" + if (!m.memberAuthUid.isNullOrBlank()) " [linked]" else "") },
                                onClick = { selectedMember = m; memberMenu = false }
                            )
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = userMenu, onExpandedChange = { userMenu = it }) {
                    OutlinedTextField(
                        value = selectedUser?.let { "${it.displayName} (${it.email})" } ?: "Select Google user",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Signed-In User") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(userMenu) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = userMenu, onDismissRequest = { userMenu = false }) {
                        users.forEach { u ->
                            DropdownMenuItem(
                                text = { Text("${u.displayName} (${u.email}) [${u.role}]") },
                                onClick = { selectedUser = u; userMenu = false }
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val g = selectedGym; val m = selectedMember; val u = selectedUser
                    if (g != null && m != null && u != null) onLink(u.id, g.id, m.id)
                },
                enabled = selectedGym != null && selectedMember != null && selectedUser != null
            ) {
                Text("Assign & Sync")
            }
        }
    )
}
