package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel

// =============================================================================
// 1. MEMBERSHIP PLANS
// =============================================================================

@Composable
fun OwnerPlansScreen(
    gym: Gym,
    plans: List<MembershipPlan>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel
) {
    var editingPlan by remember { mutableStateOf<MembershipPlan?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<MembershipPlan?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Membership Plans", style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                Text(
                    "Monthly, quarterly, half-yearly, yearly, or custom duration plans.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AshText
                )
            }
            if (plans.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.CardMembership,
                        title = "No plans created yet",
                        subtitle = "Create custom plans with price and duration in days for fast member signup.",
                        actionLabel = "Create Plan",
                        onAction = { showCreate = true },
                        testTag = "empty_add_plan_button"
                    )
                }
            } else {
                items(plans, key = { it.id }) { plan ->
                    IronCard(modifier = Modifier.fillMaxWidth(), accentBorder = plan.active) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(plan.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                    StatusPill(
                                        label = plan.parsedCycle.label,
                                        fgColor = PulseOrangeBright,
                                        bgColor = PulseOrangeMuted
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("${plan.durationDays} days duration", style = MaterialTheme.typography.bodySmall, color = AshText)
                                if (!plan.description.isNullOrBlank()) {
                                    Text(plan.description, style = MaterialTheme.typography.bodySmall, color = MutedText)
                                }
                            }
                            Text(
                                DateUtils.formatCurrency(plan.price),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = PulseOrange
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                label = if (plan.active) "Active" else "Paused",
                                fgColor = if (plan.active) StatusEmerald else AshText,
                                bgColor = if (plan.active) StatusEmeraldBg else SlateElevated
                            )
                            Row {
                                IconButton(onClick = { editingPlan = plan }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit plan", tint = AshText)
                                }
                                IconButton(onClick = { deleteCandidate = plan }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete plan", tint = StatusCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            containerColor = PulseOrange,
            contentColor = ObsidianBlack,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("add_plan_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add plan")
        }
    }

    if (showCreate || editingPlan != null) {
        PlanFormDialog(
            existing = editingPlan,
            isBusy = isBusy,
            onDismiss = { showCreate = false; editingPlan = null },
            onSave = { name, cycle, price, days, desc, active ->
                viewModel.savePlan(gym.id, editingPlan?.id, name, cycle, price, days, desc, active)
                showCreate = false; editingPlan = null
            }
        )
    }

    deleteCandidate?.let { p ->
        ConfirmActionDialog(
            title = "Delete Plan?",
            body = "Delete '${p.name}'? Existing members keep their recorded plan name and dates.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { viewModel.deletePlan(gym.id, p.id); deleteCandidate = null },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun PlanFormDialog(
    existing: MembershipPlan?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, PlanCycle, Double, Long, String?, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var cycle by remember { mutableStateOf(existing?.parsedCycle ?: PlanCycle.MONTHLY) }
    var price by remember { mutableStateOf(existing?.price?.toString().orEmpty()) }
    var days by remember { mutableStateOf((existing?.durationDays ?: 30L).toString()) }
    var desc by remember { mutableStateOf(existing?.description.orEmpty()) }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = { Text(if (existing == null) "Create Plan" else "Edit Plan", color = PureWhite) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Plan Name *") }, placeholder = { Text("e.g. Pro Quarterly") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("plan_name_input"))
                Text("Billing Cycle", style = MaterialTheme.typography.labelMedium, color = AshText)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlanCycle.entries.forEach { c ->
                        FilterChip(
                            selected = cycle == c,
                            onClick = {
                                cycle = c
                                if (c != PlanCycle.CUSTOM) days = c.defaultDays.toString()
                            },
                            label = { Text(c.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PulseOrange,
                                selectedLabelColor = ObsidianBlack
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        price, { price = it; error = null },
                        label = { Text("Price *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f).testTag("plan_price_input")
                    )
                    OutlinedTextField(
                        days, { days = it; error = null },
                        label = { Text("Days *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.weight(1f).testTag("plan_days_input")
                    )
                }
                OutlinedTextField(desc, { desc = it }, label = { Text("Description (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Plan Active", color = PureWhite, style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                if (error != null) ErrorBanner(error!!)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) } },
        confirmButton = {
            Button(
                onClick = {
                    val p = price.toDoubleOrNull()
                    val d = days.toLongOrNull()
                    when {
                        name.isBlank() -> error = "Enter plan name."
                        p == null || p < 0.0 -> error = "Enter a valid non-negative price."
                        d == null || d !in 1L..3650L -> error = "Duration must be 1 to 3650 days."
                        else -> onSave(name.trim(), cycle, p, d, desc.trim().ifBlank { null }, active)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("save_plan_button")
            ) { Text("Save Plan") }
        }
    )
}

// =============================================================================
// 2. TRAINERS
// =============================================================================

@Composable
fun OwnerTrainersScreen(
    gym: Gym,
    trainers: List<Trainer>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel
) {
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Trainer?>(null) }
    var deleteCandidate by remember { mutableStateOf<Trainer?>(null) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") } // all | active | off

    val activeCount = remember(trainers) { trainers.count { it.active } }
    val offCount = remember(trainers) { trainers.size - activeCount }
    val totalPayroll = remember(trainers) { trainers.filter { it.active }.sumOf { it.salary } }
    val filteredTrainers = remember(trainers, search, statusFilter) {
        val q = search.trim().lowercase()
        trainers.filter { t ->
            val matchesQuery = q.isBlank() ||
                t.name.lowercase().contains(q) ||
                t.phone.contains(q) ||
                t.specialty.lowercase().contains(q)
            val matchesStatus = when (statusFilter) {
                "active" -> t.active
                "off" -> !t.active
                else -> true
            }
            matchesQuery && matchesStatus
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                KpiMetricCard(
                    title = "Active Trainer Payroll",
                    value = DateUtils.formatCurrency(totalPayroll),
                    subtitle = "$activeCount active of ${trainers.size} trainer(s)",
                    icon = Icons.Rounded.SportsGymnastics,
                    accentColor = PulseOrange,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trainers.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search trainers by name, phone, specialty...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                            trailingIcon = {
                                if (search.isNotEmpty()) {
                                    IconButton(onClick = { search = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = AshText)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("trainer_search_input")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple("all", "All", trainers.size),
                                Triple("active", "Active", activeCount),
                                Triple("off", "Off", offCount)
                            ).forEach { (k, lbl, cnt) ->
                                FilterChip(
                                    selected = statusFilter == k,
                                    onClick = { statusFilter = k },
                                    label = { Text("$lbl ($cnt)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PulseOrange,
                                        selectedLabelColor = ObsidianBlack
                                    )
                                )
                            }
                        }
                    }
                }
            }
            if (filteredTrainers.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.SportsGymnastics,
                        title = if (trainers.isEmpty()) "No trainers yet" else "No matching trainers",
                        subtitle = if (trainers.isEmpty()) {
                            "Add coaches with profile photo, contact, monthly salary, and shift schedule."
                        } else {
                            "Try clearing the search query or switching the status filter."
                        },
                        actionLabel = if (trainers.isEmpty()) "Add Trainer" else null,
                        onAction = if (trainers.isEmpty()) { { showCreate = true } } else null,
                        testTag = "empty_add_trainer_button"
                    )
                }
            } else {
                items(filteredTrainers, key = { it.id }) { t ->
                    IronCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarBadge(t.name, t.photoUrl, size = 50.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Text("${t.specialty} • ${t.phone}", style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                                if (!t.email.isNullOrBlank()) {
                                    Text(t.email, style = MaterialTheme.typography.labelSmall, color = MutedText)
                                }
                                Text("Schedule: ${t.schedule}", style = MaterialTheme.typography.bodySmall, color = AshText)
                                Text(
                                    "Salary: ${DateUtils.formatCurrency(t.salary)}/mo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusEmerald
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusPill(
                                    label = if (t.active) "Active" else "Off",
                                    fgColor = if (t.active) StatusEmerald else AshText,
                                    bgColor = if (t.active) StatusEmeraldBg else SlateElevated
                                )
                                Row {
                                    IconButton(onClick = { editing = t }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit trainer", tint = AshText)
                                    }
                                    IconButton(onClick = { deleteCandidate = t }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete trainer", tint = StatusCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            containerColor = PulseOrange,
            contentColor = ObsidianBlack,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("add_trainer_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add trainer")
        }
    }

    if (showCreate || editing != null) {
        var name by remember(editing) { mutableStateOf(editing?.name.orEmpty()) }
        var phone by remember(editing) { mutableStateOf(editing?.phone.orEmpty()) }
        var email by remember(editing) { mutableStateOf(editing?.email.orEmpty()) }
        var specialty by remember(editing) { mutableStateOf(editing?.specialty ?: "Strength & Conditioning") }
        var photoUrl by remember(editing) { mutableStateOf(editing?.photoUrl.orEmpty()) }
        var salary by remember(editing) { mutableStateOf(editing?.salary?.toString().orEmpty()) }
        var schedule by remember(editing) { mutableStateOf(editing?.schedule ?: "Mon–Sat, 6:00 AM – 2:00 PM") }
        var active by remember(editing) { mutableStateOf(editing?.active ?: true) }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreate = false; editing = null },
            containerColor = GraphiteCard,
            title = { Text(if (editing == null) "Add Trainer" else "Edit Trainer", color = PureWhite) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PhotoPickerField("Trainer Photo", photoUrl, { photoUrl = it }, prefix = "trainer")
                    OutlinedTextField(name, { name = it; error = null }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(phone, { phone = it; error = null }, label = { Text("Phone *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(specialty, { specialty = it }, label = { Text("Specialty *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(salary, { salary = it; error = null }, label = { Text("Monthly Salary *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(schedule, { schedule = it }, label = { Text("Shift Schedule *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Active Coach", color = PureWhite)
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                    if (error != null) ErrorBanner(error!!)
                }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editing = null }) { Text("Cancel", color = AshText) } },
            confirmButton = {
                Button(
                    onClick = {
                        val sal = salary.toDoubleOrNull()
                        when {
                            name.isBlank() -> error = "Enter trainer name."
                            phone.trim().length < 5 -> error = "Enter valid phone number."
                            specialty.isBlank() -> error = "Enter specialty."
                            sal == null || sal < 0 -> error = "Enter valid non-negative salary."
                            schedule.isBlank() -> error = "Enter schedule."
                            else -> {
                                viewModel.saveTrainer(
                                    gym.id, editing?.id, name, phone,
                                    email.ifBlank { null }, specialty,
                                    photoUrl.ifBlank { null }, sal, schedule, active
                                )
                                showCreate = false; editing = null
                            }
                        }
                    },
                    enabled = !isBusy
                ) { Text("Save") }
            }
        )
    }

    deleteCandidate?.let { t ->
        ConfirmActionDialog(
            title = "Delete Trainer?",
            body = "Remove trainer ${t.name} from ${gym.name}?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { viewModel.deleteTrainer(gym.id, t.id); deleteCandidate = null },
            onDismiss = { deleteCandidate = null }
        )
    }
}

// =============================================================================
// 3. WORKOUTS & ASSIGNMENT
// =============================================================================

private val WEEK_DAYS = listOf(
    "Monday" to "Mon",
    "Tuesday" to "Tue",
    "Wednesday" to "Wed",
    "Thursday" to "Thu",
    "Friday" to "Fri",
    "Saturday" to "Sat",
    "Sunday" to "Sun"
)

@Composable
fun OwnerWorkoutsScreen(
    gym: Gym,
    workouts: List<WorkoutPlan>,
    members: List<Member>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel
) {
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WorkoutPlan?>(null) }
    var assignTarget by remember { mutableStateOf<WorkoutPlan?>(null) }
    var deleteCandidate by remember { mutableStateOf<WorkoutPlan?>(null) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Workout Plans", style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                Text(
                    "Build structured exercises, sets, reps, rest intervals, and weekly schedules, then assign to members.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AshText
                )
            }
            if (workouts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.FitnessCenter,
                        title = "No workout plans yet",
                        subtitle = "Create your first strength, hypertrophy, or fat-loss program and assign it to members.",
                        actionLabel = "Create Workout Plan",
                        onAction = { showCreate = true },
                        testTag = "empty_add_workout_button"
                    )
                }
            } else {
                items(workouts, key = { it.id }) { w ->
                    IronCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(w.title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Text("${w.goal} • ${w.weeklySchedule}", style = MaterialTheme.typography.bodySmall, color = AshText)
                            }
                            StatusPill(w.level.uppercase(), PulseOrangeBright, PulseOrangeMuted)
                        }
                        if (w.exercises.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(CarbonSurface, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                w.exercises.take(5).forEach { ex ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${ex.day.take(3)}: ${ex.name}", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                        Text(
                                            if (ex.restSeconds > 0L) "${ex.sets} × ${ex.reps} • ${ex.restSeconds}s"
                                            else "${ex.sets} × ${ex.reps}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PulseOrangeBright
                                        )
                                    }
                                }
                                if (w.exercises.size > 5) {
                                    Text("+${w.exercises.size - 5} more exercises", style = MaterialTheme.typography.labelSmall, color = MutedText)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${w.assignedMemberIds.size} member(s) assigned",
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusCyan
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { assignTarget = w },
                                    enabled = !isBusy,
                                    border = BorderStroke(1.dp, StatusCyan.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 40.dp).testTag("assign_workout_${w.id}")
                                ) {
                                    Icon(Icons.Rounded.PersonAddAlt1, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Assign", color = StatusCyan, style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { editing = w }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit workout", tint = PulseOrange)
                                }
                                IconButton(onClick = { deleteCandidate = w }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete workout", tint = StatusCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            containerColor = PulseOrange,
            contentColor = ObsidianBlack,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("add_workout_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add workout plan")
        }
    }

    if (showCreate || editing != null) {
        WorkoutFormDialog(
            existing = editing,
            members = members,
            isBusy = isBusy,
            onDismiss = { showCreate = false; editing = null },
            onSave = { title, level, goal, schedule, exercises, assigned ->
                viewModel.saveWorkoutPlan(
                    gymId = gym.id,
                    workoutId = editing?.id,
                    title = title,
                    level = level,
                    goal = goal,
                    weeklySchedule = schedule,
                    exercises = exercises,
                    assignedMembers = assigned,
                    previousAssignedMemberIds = editing?.assignedMemberIds.orEmpty()
                )
                showCreate = false; editing = null
            }
        )
    }

    assignTarget?.let { w ->
        QuickAssignWorkoutDialog(
            workout = w,
            members = members,
            isBusy = isBusy,
            onDismiss = { assignTarget = null },
            onSave = { assigned ->
                viewModel.saveWorkoutPlan(
                    gymId = gym.id,
                    workoutId = w.id,
                    title = w.title,
                    level = w.level,
                    goal = w.goal,
                    weeklySchedule = w.weeklySchedule,
                    exercises = w.exercises,
                    assignedMembers = assigned,
                    previousAssignedMemberIds = w.assignedMemberIds
                )
                assignTarget = null
            }
        )
    }

    deleteCandidate?.let { w ->
        ConfirmActionDialog(
            title = "Delete Workout Plan?",
            body = "Delete '${w.title}'? This also clears the assignment from ${w.assignedMemberIds.size} member(s).",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { viewModel.deleteWorkoutPlan(gym.id, w); deleteCandidate = null },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun QuickAssignWorkoutDialog(
    workout: WorkoutPlan,
    members: List<Member>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<Member>) -> Unit
) {
    var assignedIds by remember(workout) { mutableStateOf(workout.assignedMemberIds.toSet()) }
    var search by remember { mutableStateOf("") }
    val filtered = remember(members, search) {
        val q = search.trim().lowercase()
        members.filter { m ->
            q.isBlank() || m.name.lowercase().contains(q) || m.phone.contains(q)
        }.take(100)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = {
            Column {
                Text("Assign Members", color = PureWhite)
                Text(workout.title, style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search member name or phone...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "${assignedIds.size} selected (max 100)",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusCyan
                )
                if (members.isEmpty()) {
                    Text("No members registered yet.", color = AshText, style = MaterialTheme.typography.bodySmall)
                } else {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        filtered.forEach { m ->
                            val checked = m.id in assignedIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        assignedIds = when {
                                            isChecked && assignedIds.size < 100 -> assignedIds + m.id
                                            !isChecked -> assignedIds - m.id
                                            else -> assignedIds
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.name, color = PureWhite, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${m.phone} • ${m.planName}",
                                        color = AshText,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) } },
        confirmButton = {
            Button(
                onClick = { onSave(members.filter { it.id in assignedIds }) },
                enabled = !isBusy
            ) { Text("Save (${assignedIds.size})") }
        }
    )
}

@Composable
private fun WorkoutFormDialog(
    existing: WorkoutPlan?,
    members: List<Member>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, List<WorkoutExercise>, List<Member>) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var level by remember { mutableStateOf(existing?.level ?: "intermediate") }
    var goal by remember { mutableStateOf(existing?.goal ?: "Hypertrophy & Strength") }
    var weeklySchedule by remember { mutableStateOf(existing?.weeklySchedule ?: "Mon: Push • Wed: Pull • Fri: Legs") }
    var exercises by remember {
        mutableStateOf(
            existing?.exercises?.ifEmpty {
                listOf(WorkoutExercise("Monday", "Barbell Bench Press", 4, "8-10", 90))
            } ?: listOf(WorkoutExercise("Monday", "Barbell Bench Press", 4, "8-10", 90))
        )
    }
    var exDay by remember { mutableStateOf("Monday") }
    var exName by remember { mutableStateOf("") }
    var exSets by remember { mutableStateOf("3") }
    var exReps by remember { mutableStateOf("10-12") }
    var exRest by remember { mutableStateOf("60") }
    var assignedIds by remember { mutableStateOf(existing?.assignedMemberIds?.toSet() ?: emptySet()) }
    var memberSearch by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val matchingMembers = remember(members, memberSearch) {
        val q = memberSearch.trim().lowercase()
        members.filter { m ->
            q.isBlank() || m.name.lowercase().contains(q) || m.phone.contains(q)
        }.take(100)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = { Text(if (existing == null) "Create Workout Plan" else "Edit Workout Plan", color = PureWhite) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(title, { title = it; error = null }, label = { Text("Plan Title *") }, placeholder = { Text("e.g. Push / Pull / Legs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("beginner", "intermediate", "advanced").forEach { lv ->
                        FilterChip(
                            selected = level == lv,
                            onClick = { level = lv },
                            label = { Text(lv.replaceFirstChar { it.uppercase() }) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                        )
                    }
                }
                OutlinedTextField(goal, { goal = it }, label = { Text("Goal *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(weeklySchedule, { weeklySchedule = it }, label = { Text("Weekly Schedule *") }, minLines = 2, modifier = Modifier.fillMaxWidth())

                HorizontalDivider(color = SteelBorderSubtle)
                Text("Exercises (${exercises.size}/40)", style = MaterialTheme.typography.titleSmall, color = PulseOrangeBright)
                exercises.forEachIndexed { idx, ex ->
                    Row(
                        modifier = Modifier.fillMaxWidth().background(CarbonSurface, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(ex.name, color = PureWhite, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${ex.day} • ${ex.sets} sets × ${ex.reps} reps • Rest ${ex.restSeconds}s",
                                color = AshText,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        IconButton(onClick = { exercises = exercises.filterIndexed { i, _ -> i != idx } }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove exercise", tint = StatusCrimson, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Text("Day of Week", style = MaterialTheme.typography.labelSmall, color = AshText)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WEEK_DAYS.forEach { (full, short) ->
                        FilterChip(
                            selected = exDay.equals(full, ignoreCase = true),
                            onClick = { exDay = full },
                            label = { Text(short) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                        )
                    }
                }
                OutlinedTextField(exName, { exName = it }, label = { Text("Exercise Name") }, placeholder = { Text("e.g. Incline Dumbbell Press") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(exSets, { exSets = it }, label = { Text("Sets") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(exReps, { exReps = it }, label = { Text("Reps") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(exRest, { exRest = it }, label = { Text("Rest (s)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1.1f))
                }
                OutlinedButton(
                    onClick = {
                        if (exName.isNotBlank() && exercises.size < 40) {
                            exercises = exercises + WorkoutExercise(
                                day = exDay.ifBlank { "Monday" },
                                name = exName.trim(),
                                sets = exSets.toLongOrNull()?.coerceIn(1L, 30L) ?: 3L,
                                reps = exReps.ifBlank { "10" },
                                restSeconds = exRest.toLongOrNull()?.coerceIn(0L, 600L) ?: 60L
                            )
                            exName = ""
                        }
                    },
                    enabled = exName.isNotBlank() && exercises.size < 40,
                    border = BorderStroke(1.dp, PulseOrange),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("+ Add Exercise to ${exDay.take(3)}", color = PulseOrange) }

                if (members.isNotEmpty()) {
                    HorizontalDivider(color = SteelBorderSubtle)
                    Text("Assign to Members (${assignedIds.size}/100)", style = MaterialTheme.typography.titleSmall, color = StatusCyan)
                    OutlinedTextField(
                        value = memberSearch,
                        onValueChange = { memberSearch = it },
                        placeholder = { Text("Search members to assign...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    matchingMembers.forEach { m ->
                        val checked = m.id in assignedIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    assignedIds = when {
                                        isChecked && assignedIds.size < 100 -> assignedIds + m.id
                                        !isChecked -> assignedIds - m.id
                                        else -> assignedIds
                                    }
                                }
                            )
                            Text("${m.name} (${m.phone})", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (error != null) ErrorBanner(error!!)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) } },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        title.isBlank() -> error = "Enter workout plan title."
                        goal.isBlank() -> error = "Enter fitness goal."
                        weeklySchedule.isBlank() -> error = "Enter weekly schedule."
                        else -> {
                            val assigned = members.filter { it.id in assignedIds }
                            onSave(title.trim(), level, goal.trim(), weeklySchedule.trim(), exercises, assigned)
                        }
                    }
                },
                enabled = !isBusy
            ) { Text("Save Plan") }
        }
    )
}

// =============================================================================
// 4. NOTIFICATIONS
// =============================================================================

@Composable
fun OwnerNotificationsScreen(
    gym: Gym,
    notifications: List<GymNotification>,
    members: List<Member>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel
) {
    var filter by remember { mutableStateOf("all") }
    var showAnnouncementDialog by remember { mutableStateOf(false) }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val linkedMemberCount = remember(members) {
        members.mapNotNull { it.memberAuthUid?.takeIf { u -> u.isNotBlank() } }.distinct().size
    }
    val filtered = remember(notifications, filter) {
        if (filter == "all") notifications else notifications.filter { it.type == filter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Quick Action Bar: Scan Dues & Expiry, Post Announcement, Mark All Read
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.scanExpiryAndDueAlerts(gym.id, members, notifications) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("scan_expiry_alerts_button")
                ) {
                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Dues & Expiry", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { showAnnouncementDialog = true },
                    enabled = !isBusy,
                    border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("post_gym_announcement_button")
                ) {
                    Icon(Icons.Rounded.Campaign, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Post Announcement", color = PureWhite, style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = { viewModel.markAllNotificationsRead(gym.id, notifications) },
                    enabled = !isBusy && unreadCount > 0,
                    border = BorderStroke(1.dp, SteelBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("mark_all_notifications_read_button")
                ) {
                    Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = if (unreadCount > 0) StatusEmerald else MutedText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (unreadCount > 0) "Mark All Read ($unreadCount)" else "All Read",
                        color = if (unreadCount > 0) PureWhite else MutedText,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "all" to "All",
                    "new_member" to "New Member",
                    "payment_confirmed" to "Paid",
                    "fee_due" to "Fee Due",
                    "expiry" to "Expiry",
                    "announcement" to "Announcements"
                ).forEach { (k, lbl) ->
                    FilterChip(
                        selected = filter == k,
                        onClick = { filter = k },
                        label = { Text(lbl) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                    )
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.NotificationsNone,
                    title = "All caught up",
                    subtitle = "Tap 'Scan Dues & Expiry' to generate today's alerts, or 'Post Announcement' to notify linked members."
                )
            }
        } else {
            items(filtered, key = { it.id }) { n ->
                val (icon, color) = when (n.type) {
                    "new_member" -> Icons.Rounded.PersonAdd to StatusCyan
                    "payment_confirmed" -> Icons.Rounded.CheckCircle to StatusEmerald
                    "fee_due" -> Icons.Rounded.WarningAmber to StatusAmber
                    "expiry" -> Icons.Rounded.EventBusy to StatusCrimson
                    else -> Icons.Rounded.Campaign to PulseOrange
                }
                IronCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentBorder = !n.read,
                    onClick = { if (!n.read) viewModel.markNotificationRead(gym.id, n.id) }
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall, color = PureWhite, modifier = Modifier.weight(1f, fill = false))
                                if (!n.read) {
                                    StatusPill("NEW", PulseOrangeBright, PulseOrangeMuted)
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(n.body, style = MaterialTheme.typography.bodySmall, color = AshText)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${DateUtils.formatTimestamp(n.createdAt)} • ${n.audience.replaceFirstChar { it.uppercase() }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedText
                            )
                        }
                        IconButton(onClick = { viewModel.deleteNotification(gym.id, n.id) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification", tint = MutedText, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAnnouncementDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var error by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            containerColor = GraphiteCard,
            title = { Text("Post Gym Announcement", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Posts to your gym feed and fans out privately to $linkedMemberCount linked member portal(s).",
                        style = MaterialTheme.typography.bodySmall,
                        color = AshText
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; error = null },
                        label = { Text("Title *") },
                        placeholder = { Text("e.g. Holiday Hours Update") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("announcement_title_input")
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it; error = null },
                        label = { Text("Message *") },
                        placeholder = { Text("Share schedule updates, closures, or events...") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("announcement_body_input")
                    )
                    if (error != null) ErrorBanner(error!!)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel", color = AshText) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            title.isBlank() -> error = "Enter a title."
                            body.isBlank() -> error = "Enter a message."
                            else -> {
                                viewModel.postGymAnnouncement(gym.id, title, body, members)
                                showAnnouncementDialog = false
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("confirm_post_announcement_button")
                ) { Text("Post") }
            }
        )
    }
}

// =============================================================================
// 5. GYM PROFILE SETTINGS
// =============================================================================

@Composable
fun OwnerGymProfileScreen(
    gym: Gym,
    isBusy: Boolean,
    viewModel: IronPulseViewModel,
    onSignOut: () -> Unit
) {
    var name by remember(gym) { mutableStateOf(gym.name) }
    var phone by remember(gym) { mutableStateOf(gym.phone) }
    var address by remember(gym) { mutableStateOf(gym.address) }
    var logoUrl by remember(gym) { mutableStateOf(gym.logoUrl.orEmpty()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        IronCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Gym Profile", style = MaterialTheme.typography.titleLarge, color = PureWhite)
                    Text("ID: ${gym.id}", style = MaterialTheme.typography.labelSmall, color = MutedText)
                }
                GymStatusPill(gym.parsedStatus)
            }
            Spacer(Modifier.height(14.dp))
            PhotoPickerField("Gym Logo", logoUrl, { logoUrl = it }, prefix = "gym_logo")
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(name, { name = it }, label = { Text("Gym Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(phone, { phone = it }, label = { Text("Phone *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(address, { address = it }, label = { Text("Address *") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { viewModel.updateGymProfile(gym.id, name, address, phone, logoUrl.ifBlank { null }) },
                enabled = !isBusy && name.trim().length >= 2 && phone.trim().length >= 5 && address.trim().length >= 2,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save Gym Profile")
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.5f))
        ) {
            Text("Sign Out", color = StatusCrimson)
        }
    }
}
