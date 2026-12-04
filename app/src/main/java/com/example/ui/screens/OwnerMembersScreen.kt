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

@Composable
fun OwnerMembersScreen(
    gym: Gym,
    members: List<Member>,
    plans: List<MembershipPlan>,
    payments: List<Payment>,
    attendance: List<AttendanceRecord>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel,
    onQuickRecordPayment: (Member) -> Unit,
    onQuickSendReminder: (Member) -> Unit
) {
    val today = remember { DateUtils.todayIso() }
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") }
    var showFormFor by remember { mutableStateOf<Member?>(null) }
    var showCreateForm by remember { mutableStateOf(false) }
    var selectedDetail by remember { mutableStateOf<Member?>(null) }
    var renewMember by remember { mutableStateOf<Member?>(null) }
    var qrMember by remember { mutableStateOf<Member?>(null) }
    var deleteCandidate by remember { mutableStateOf<Member?>(null) }

    val expiringCount = remember(members, today) {
        members.count { DateUtils.daysBetween(today, it.expiryDate) in 0..7 && it.status != "inactive" }
    }

    val filtered = remember(members, search, filter, today) {
        val q = search.trim().lowercase()
        members.filter { m ->
            val matchQuery = q.isBlank() ||
                m.name.lowercase().contains(q) ||
                m.phone.lowercase().contains(q) ||
                m.email.orEmpty().lowercase().contains(q)
            val eff = m.effectiveStatus(today)
            val matchFilter = when (filter) {
                "active" -> eff == MemberStatus.ACTIVE
                "expiring" -> DateUtils.daysBetween(today, m.expiryDate) in 0..7 && m.status != "inactive"
                "expired" -> eff == MemberStatus.EXPIRED
                "dues" -> m.pendingFees > 0.0
                else -> true
            }
            matchQuery && matchFilter
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search by member name or phone...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = PulseOrange) },
                    trailingIcon = {
                        if (search.isNotBlank()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = AshText)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("members_search_input")
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "all" to "All (${members.size})",
                        "active" to "Active (${members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE }})",
                        "expiring" to "Expiring 7d ($expiringCount)",
                        "expired" to "Expired (${members.count { it.effectiveStatus(today) == MemberStatus.EXPIRED }})",
                        "dues" to "Dues (${members.count { it.pendingFees > 0 }})"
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

            if (filtered.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Groups,
                        title = if (members.isEmpty()) "No members yet" else "No matching members",
                        subtitle = if (members.isEmpty()) "Add your first gym member with photo, plan, start & expiry dates."
                        else "Try a different name, phone number, or filter chip.",
                        actionLabel = "Add Member",
                        onAction = { showCreateForm = true },
                        testTag = "empty_add_member_button"
                    )
                }
            } else {
                items(filtered, key = { it.id }) { member ->
                    val status = member.effectiveStatus(today)
                    val daysLeft = DateUtils.daysBetween(today, member.expiryDate)
                    IronCard(
                        onClick = { selectedDetail = member },
                        accentBorder = status == MemberStatus.EXPIRED || daysLeft in 0..3,
                        modifier = Modifier.fillMaxWidth().testTag("member_card_${member.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarBadge(member.name, member.photoUrl, size = 48.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                Text(member.phone, style = MaterialTheme.typography.bodySmall, color = PulseOrangeBright)
                                Text(
                                    "${member.planName} • Exp ${DateUtils.formatDisplayDate(member.expiryDate)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AshText
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                StatusPill(
                                    label = status.label,
                                    fgColor = when (status) {
                                        MemberStatus.ACTIVE -> StatusEmerald
                                        MemberStatus.EXPIRED -> StatusCrimson
                                        MemberStatus.INACTIVE -> AshText
                                    },
                                    bgColor = when (status) {
                                        MemberStatus.ACTIVE -> StatusEmeraldBg
                                        MemberStatus.EXPIRED -> StatusCrimsonBg
                                        MemberStatus.INACTIVE -> SlateElevated
                                    }
                                )
                                if (member.pendingFees > 0.0) {
                                    Text(
                                        "Due ${DateUtils.formatCurrency(member.pendingFees)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StatusAmber
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.checkInMember(gym.id, member, "manual") },
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                border = BorderStroke(1.dp, SteelBorder)
                            ) {
                                Icon(Icons.Rounded.HowToReg, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Check-In", color = PureWhite, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { renewMember = member },
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.55f))
                            ) {
                                Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Renew", color = PureWhite, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            IconButton(onClick = { qrMember = member }) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = "QR Pass ${member.name}", tint = PulseOrange)
                            }
                            IconButton(onClick = { showFormFor = member }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit ${member.name}", tint = AshText)
                            }
                            IconButton(onClick = { deleteCandidate = member }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${member.name}", tint = StatusCrimson)
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateForm = true },
            containerColor = PulseOrange,
            contentColor = ObsidianBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_member_fab")
        ) {
            Icon(Icons.Rounded.PersonAdd, contentDescription = "Add member")
        }
    }

    if (showCreateForm || showFormFor != null) {
        MemberFormDialog(
            existing = showFormFor,
            plans = plans,
            isBusy = isBusy,
            onDismiss = { showCreateForm = false; showFormFor = null },
            onSave = { data ->
                val editing = showFormFor
                if (editing == null) {
                    viewModel.addMember(
                        gymId = gym.id,
                        name = data.name,
                        phone = data.phone,
                        email = data.email.ifBlank { null },
                        address = data.address,
                        photoUrl = data.photoUrl.ifBlank { null },
                        joiningDate = data.joiningDate,
                        planId = data.planId,
                        planName = data.planName,
                        planPrice = data.planPrice,
                        startDate = data.startDate,
                        expiryDate = data.expiryDate,
                        pendingFees = data.pendingFees
                    )
                } else {
                    viewModel.updateMember(
                        gymId = gym.id,
                        memberId = editing.id,
                        name = data.name,
                        phone = data.phone,
                        email = data.email.ifBlank { null },
                        address = data.address,
                        photoUrl = data.photoUrl.ifBlank { null },
                        joiningDate = data.joiningDate,
                        planId = data.planId,
                        planName = data.planName,
                        planPrice = data.planPrice,
                        startDate = data.startDate,
                        expiryDate = data.expiryDate,
                        pendingFees = data.pendingFees,
                        status = data.status
                    )
                }
                showCreateForm = false
                showFormFor = null
            }
        )
    }

    selectedDetail?.let { m ->
        val memberPays = remember(payments, m.id) { payments.filter { it.memberId == m.id } }
        val memberPaidTotal = remember(memberPays) { memberPays.filter { it.parsedStatus == PaymentStatus.PAID }.sumOf { it.amount } }
        val memberVisits = remember(attendance, m.id) { attendance.filter { it.memberId == m.id } }
        val lastVisit = memberVisits.maxByOrNull { it.date }?.date

        AlertDialog(
            onDismissRequest = { selectedDetail = null },
            containerColor = GraphiteCard,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AvatarBadge(m.name, m.photoUrl, size = 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(m.name, color = PureWhite, style = MaterialTheme.typography.titleLarge)
                        Text(m.phone, color = PulseOrangeBright, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CarbonSurface, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("TOTAL PAID", style = MaterialTheme.typography.labelSmall, color = MutedText)
                            Text(DateUtils.formatCurrency(memberPaidTotal), style = MaterialTheme.typography.titleSmall, color = StatusEmerald)
                        }
                        Column {
                            Text("PENDING", style = MaterialTheme.typography.labelSmall, color = MutedText)
                            Text(DateUtils.formatCurrency(m.pendingFees), style = MaterialTheme.typography.titleSmall, color = if (m.pendingFees > 0) StatusAmber else StatusEmerald)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("VISITS", style = MaterialTheme.typography.labelSmall, color = MutedText)
                            Text("${memberVisits.size}", style = MaterialTheme.typography.titleSmall, color = StatusCyan)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (!m.email.isNullOrBlank()) DetailPair("Email", m.email)
                    DetailPair("Address", m.address)
                    DetailPair("Joined", DateUtils.formatDisplayDate(m.joiningDate))
                    DetailPair("Plan", "${m.planName} (${DateUtils.formatCurrency(m.planPrice)})")
                    DetailPair("Start Date", DateUtils.formatDisplayDate(m.startDate))
                    DetailPair("Expiry Date", DateUtils.formatDisplayDate(m.expiryDate))
                    DetailPair("Last Check-In", lastVisit?.let { DateUtils.formatDisplayDate(it) } ?: "None yet")
                    DetailPair("Workout", m.assignedWorkoutTitle?.takeIf { it.isNotBlank() } ?: "Not assigned")
                    DetailPair("Portal Account", if (m.memberAuthUid.isNullOrBlank()) "Not linked yet" else "Linked")
                    if (memberPays.isNotEmpty()) {
                        HorizontalDivider(color = SteelBorderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                        Text("Recent Payments (${memberPays.size})", style = MaterialTheme.typography.labelMedium, color = PulseOrangeBright)
                        memberPays.take(3).forEach { p ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${p.paymentDate} • ${p.parsedMethod.label}", style = MaterialTheme.typography.labelSmall, color = AshText)
                                Text(
                                    "${DateUtils.formatCurrency(p.amount)} (${p.parsedStatus.label})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (p.parsedStatus == PaymentStatus.PAID) StatusEmerald else StatusAmber
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { selectedDetail = null; onQuickRecordPayment(m) },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Record Pay", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
                        OutlinedButton(
                            onClick = { selectedDetail = null; renewMember = m },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.6f))
                        ) { Text("Renew", color = PulseOrangeBright, style = MaterialTheme.typography.labelMedium) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { selectedDetail = null; qrMember = m },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SteelBorder)
                        ) { Text("QR Pass", color = PureWhite, style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { selectedDetail = null; onQuickSendReminder(m) },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SteelBorder)
                        ) { Text("Send Reminder", color = PureWhite, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedDetail = null; showFormFor = m }) { Text("Edit", color = PulseOrange) }
            },
            confirmButton = {
                TextButton(onClick = { selectedDetail = null }) { Text("Close", color = AshText) }
            }
        )
    }

    renewMember?.let { m ->
        RenewMemberDialog(
            member = m,
            plans = plans,
            isBusy = isBusy,
            onDismiss = { renewMember = null },
            onConfirm = { planId, planName, price, start, expiry, addPending, payMethod, ref, gwOrder ->
                viewModel.renewMemberPlan(
                    gymId = gym.id,
                    member = m,
                    planId = planId,
                    planName = planName,
                    planPrice = price,
                    newStartDate = start,
                    newExpiryDate = expiry,
                    addFeeToPending = addPending,
                    recordPendingMethod = payMethod,
                    referenceNo = ref,
                    gatewayOrderId = gwOrder
                )
                renewMember = null
            }
        )
    }

    qrMember?.let { m ->
        MemberQrDialog(
            memberName = m.name,
            gymName = gym.name,
            qrToken = m.qrCode,
            expiryDate = m.expiryDate,
            onDismiss = { qrMember = null }
        )
    }

    deleteCandidate?.let { m ->
        ConfirmActionDialog(
            title = "Delete Member?",
            body = "Remove ${m.name} (${m.phone}) permanently from ${gym.name}? Existing payment history remains intact for audit.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteMember(gym.id, m)
                deleteCandidate = null
            },
            onDismiss = { deleteCandidate = null }
        )
    }
}

@Composable
private fun DetailPair(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MutedText)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = PureWhite)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RenewMemberDialog(
    member: Member,
    plans: List<MembershipPlan>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        planId: String?,
        planName: String,
        price: Double,
        newStart: String,
        newExpiry: String,
        addFeeToPending: Boolean,
        recordMethod: PaymentMethod?,
        refNo: String?,
        gatewayOrderId: String?
    ) -> Unit
) {
    val today = remember { DateUtils.todayIso() }
    val matchingPlan = remember(member, plans) {
        plans.firstOrNull { it.id == member.planId || it.name == member.planName } ?: plans.firstOrNull { it.active }
    }
    var selectedPlanId by remember { mutableStateOf(matchingPlan?.id ?: member.planId) }
    var planName by remember { mutableStateOf(matchingPlan?.name ?: member.planName) }
    var price by remember { mutableStateOf((matchingPlan?.price ?: member.planPrice).toString()) }
    var durationDays by remember { mutableIntStateOf((matchingPlan?.durationDays ?: 30L).toInt()) }
    val defaultStart = remember(member, today) { if (member.expiryDate > today) member.expiryDate else today }
    var newStart by remember { mutableStateOf(defaultStart) }
    var newExpiry by remember { mutableStateOf(DateUtils.addDays(defaultStart, durationDays)) }
    var addFeeToPending by remember { mutableStateOf(true) }
    var logPaymentNow by remember { mutableStateOf(false) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var referenceNo by remember { mutableStateOf("") }
    var gatewayOrderId by remember { mutableStateOf("") }
    var planMenu by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = {
            Column {
                Text("Renew Membership", color = PureWhite, style = MaterialTheme.typography.headlineSmall)
                Text("${member.name} • Current exp ${DateUtils.formatDisplayDate(member.expiryDate)}", color = AshText, style = MaterialTheme.typography.bodySmall)
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (plans.any { it.active }) {
                    ExposedDropdownMenuBox(expanded = planMenu, onExpandedChange = { planMenu = it }) {
                        OutlinedTextField(
                            value = planName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Renewal Plan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(planMenu) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = planMenu, onDismissRequest = { planMenu = false }) {
                            plans.filter { it.active }.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} • ${DateUtils.formatCurrency(p.price)} (${p.durationDays}d)") },
                                    onClick = {
                                        selectedPlanId = p.id
                                        planName = p.name
                                        price = p.price.toString()
                                        durationDays = p.durationDays.toInt()
                                        if (DateUtils.isValidIsoDate(newStart)) {
                                            newExpiry = DateUtils.addDays(newStart, durationDays)
                                        }
                                        planMenu = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(planName, { planName = it }, label = { Text("Plan Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it; error = null },
                    label = { Text("Renewal Price *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerField(
                    label = "New Start Date *",
                    value = newStart,
                    onValueChange = { next ->
                        newStart = next
                        if (DateUtils.isValidIsoDate(next)) {
                            newExpiry = DateUtils.addDays(next, durationDays)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerField(
                    label = "New Expiry Date *",
                    value = newExpiry,
                    onValueChange = { newExpiry = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = addFeeToPending, onCheckedChange = { addFeeToPending = it })
                    Text("Add renewal price to pending dues", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = logPaymentNow, onCheckedChange = { logPaymentNow = it })
                    Text("Also log payment (pending confirmation / unverified)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                }
                if (logPaymentNow) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMethod.entries.forEach { pm ->
                            FilterChip(
                                selected = paymentMethod == pm,
                                onClick = { paymentMethod = pm },
                                label = { Text(if (pm == PaymentMethod.GATEWAY) "Gateway" else pm.label) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                            )
                        }
                    }
                    if (paymentMethod == PaymentMethod.GATEWAY) {
                        OutlinedTextField(gatewayOrderId, { gatewayOrderId = it }, label = { Text("Gateway Order ID *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    } else {
                        OutlinedTextField(referenceNo, { referenceNo = it }, label = { Text("Ref / UTR (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        if (paymentMethod == PaymentMethod.GATEWAY) "Gateway payment stays UNVERIFIED until webhook confirms."
                        else "Confirm receipt on Payments tab to mark Paid & deduct from dues.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber
                    )
                }
                if (error != null) ErrorBanner(error!!)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) } },
        confirmButton = {
            Button(
                onClick = {
                    val p = price.toDoubleOrNull()
                    when {
                        planName.isBlank() -> error = "Enter plan name."
                        p == null || p < 0.0 -> error = "Enter valid non-negative price."
                        !DateUtils.isValidIsoDate(newStart) -> error = "Start date must be YYYY-MM-DD."
                        !DateUtils.isValidIsoDate(newExpiry) -> error = "Expiry date must be YYYY-MM-DD."
                        logPaymentNow && paymentMethod == PaymentMethod.GATEWAY && gatewayOrderId.isBlank() ->
                            error = "Enter gateway order ID."
                        else -> onConfirm(
                            selectedPlanId,
                            planName.trim(),
                            p,
                            newStart.trim(),
                            newExpiry.trim(),
                            addFeeToPending,
                            if (logPaymentNow) paymentMethod else null,
                            referenceNo.trim().ifBlank { null },
                            gatewayOrderId.trim().ifBlank { null }
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("confirm_renew_member_button")
            ) {
                Text("Renew Plan")
            }
        }
    )
}

private data class MemberFormData(
    val name: String,
    val phone: String,
    val email: String,
    val address: String,
    val photoUrl: String,
    val joiningDate: String,
    val planId: String?,
    val planName: String,
    val planPrice: Double,
    val startDate: String,
    val expiryDate: String,
    val pendingFees: Double,
    val status: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MemberFormDialog(
    existing: Member?,
    plans: List<MembershipPlan>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (MemberFormData) -> Unit
) {
    val today = remember { DateUtils.todayIso() }
    val initialPlan = remember(existing, plans) {
        plans.firstOrNull { it.id == existing?.planId } ?: plans.firstOrNull { it.active }
    }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var email by remember { mutableStateOf(existing?.email.orEmpty()) }
    var address by remember { mutableStateOf(existing?.address.orEmpty()) }
    var photoUrl by remember { mutableStateOf(existing?.photoUrl.orEmpty()) }
    var joiningDate by remember { mutableStateOf(existing?.joiningDate?.ifBlank { today } ?: today) }
    var selectedPlanId by remember { mutableStateOf(existing?.planId ?: initialPlan?.id) }
    var selectedPlanDays by remember { mutableIntStateOf((initialPlan?.durationDays ?: 30L).toInt()) }
    var planName by remember { mutableStateOf(existing?.planName ?: initialPlan?.name ?: "Monthly Standard") }
    var planPrice by remember { mutableStateOf((existing?.planPrice ?: initialPlan?.price ?: 0.0).toString()) }
    var startDate by remember { mutableStateOf(existing?.startDate?.ifBlank { today } ?: today) }
    var expiryDate by remember {
        mutableStateOf(
            existing?.expiryDate?.ifBlank {
                DateUtils.addDays(today, (initialPlan?.durationDays ?: 30L).toInt())
            } ?: DateUtils.addDays(today, (initialPlan?.durationDays ?: 30L).toInt())
        )
    }
    var pendingFees by remember {
        mutableStateOf((existing?.pendingFees ?: initialPlan?.price ?: 0.0).toString())
    }
    var status by remember { mutableStateOf(existing?.status ?: "active") }
    var planDropdown by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = {
            Text(
                if (existing == null) "Add Member" else "Edit Member",
                style = MaterialTheme.typography.headlineSmall,
                color = PureWhite
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PhotoPickerField("Member Photo", photoUrl, { photoUrl = it }, prefix = "member")
                OutlinedTextField(name, { name = it; error = null }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("member_name_input"))
                OutlinedTextField(phone, { phone = it; error = null }, label = { Text("Mobile Number *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth().testTag("member_phone_input"))
                OutlinedTextField(email, { email = it }, label = { Text("Email (for Member Portal link)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it; error = null }, label = { Text("Address *") }, minLines = 2, modifier = Modifier.fillMaxWidth().testTag("member_address_input"))

                if (plans.any { it.active }) {
                    ExposedDropdownMenuBox(expanded = planDropdown, onExpandedChange = { planDropdown = it }) {
                        OutlinedTextField(
                            value = planName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Select Plan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(planDropdown) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = planDropdown, onDismissRequest = { planDropdown = false }) {
                            plans.filter { it.active }.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} • ${DateUtils.formatCurrency(p.price)} (${p.durationDays}d)") },
                                    onClick = {
                                        selectedPlanId = p.id
                                        selectedPlanDays = p.durationDays.toInt()
                                        planName = p.name
                                        planPrice = p.price.toString()
                                        if (existing == null) pendingFees = p.price.toString()
                                        if (DateUtils.isValidIsoDate(startDate)) {
                                            expiryDate = DateUtils.addDays(startDate, p.durationDays.toInt())
                                        }
                                        planDropdown = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(planName, { planName = it }, label = { Text("Plan Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        planPrice, { planPrice = it },
                        label = { Text("Plan Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        pendingFees, { pendingFees = it },
                        label = { Text("Pending Dues") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }

                IsoDatePickerField(
                    label = "Joining Date *",
                    value = joiningDate,
                    onValueChange = { joiningDate = it },
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerField(
                    label = "Start Date *",
                    value = startDate,
                    onValueChange = { next ->
                        startDate = next
                        if (existing == null && DateUtils.isValidIsoDate(next)) {
                            expiryDate = DateUtils.addDays(next, selectedPlanDays)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                IsoDatePickerField(
                    label = "Expiry Date *",
                    value = expiryDate,
                    onValueChange = { expiryDate = it },
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("active", "expired", "inactive").forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                }

                if (error != null) ErrorBanner(error!!)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val priceNum = planPrice.toDoubleOrNull()
                    val pendingNum = pendingFees.toDoubleOrNull()
                    when {
                        name.trim().isEmpty() -> error = "Enter member name."
                        phone.trim().length < 5 -> error = "Enter a valid mobile number (at least 5 chars)."
                        address.trim().isEmpty() -> error = "Enter address."
                        planName.trim().isEmpty() -> error = "Enter or select a plan."
                        priceNum == null || priceNum < 0 -> error = "Plan price must be a non-negative number."
                        pendingNum == null || pendingNum < 0 -> error = "Pending dues must be a non-negative number."
                        !DateUtils.isValidIsoDate(joiningDate) -> error = "Joining date must be YYYY-MM-DD."
                        !DateUtils.isValidIsoDate(startDate) -> error = "Start date must be YYYY-MM-DD."
                        !DateUtils.isValidIsoDate(expiryDate) -> error = "Expiry date must be YYYY-MM-DD."
                        else -> onSave(
                            MemberFormData(
                                name = name.trim(),
                                phone = phone.trim(),
                                email = email.trim(),
                                address = address.trim(),
                                photoUrl = photoUrl.trim(),
                                joiningDate = joiningDate.trim(),
                                planId = selectedPlanId,
                                planName = planName.trim(),
                                planPrice = priceNum,
                                startDate = startDate.trim(),
                                expiryDate = expiryDate.trim(),
                                pendingFees = pendingNum,
                                status = status
                            )
                        )
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("save_member_button")
            ) {
                Text(if (existing == null) "Add Member" else "Save")
            }
        }
    )
}
