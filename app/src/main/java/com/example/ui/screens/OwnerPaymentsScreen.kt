package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel

@Composable
fun OwnerPaymentsScreen(
    gym: Gym,
    members: List<Member>,
    plans: List<MembershipPlan>,
    payments: List<Payment>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel,
    initialMemberId: String? = null,
    onInitialMemberConsumed: () -> Unit = {}
) {
    val today = remember { DateUtils.todayIso() }
    val monthKey = remember { DateUtils.currentMonthKey() }
    var sectionTab by remember { mutableIntStateOf(0) } // 0: History, 1: Outstanding, 2: Income
    var filter by remember { mutableStateOf("all") }
    var methodFilter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var showRecordDialog by remember { mutableStateOf(false) }
    var recordPreselectMember by remember { mutableStateOf<Member?>(null) }
    var confirmPayment by remember { mutableStateOf<Payment?>(null) }
    var receiptPayment by remember { mutableStateOf<Payment?>(null) }
    var failPayment by remember { mutableStateOf<Payment?>(null) }

    LaunchedEffect(initialMemberId, members) {
        if (!initialMemberId.isNullOrBlank()) {
            val target = members.firstOrNull { it.id == initialMemberId }
            if (target != null) {
                recordPreselectMember = target
                showRecordDialog = true
            }
            onInitialMemberConsumed()
        }
    }

    val paid = remember(payments) { payments.filter { it.parsedStatus == PaymentStatus.PAID } }
    val todayPaid = remember(paid, today) { paid.filter { it.paymentDate == today } }
    val monthPaid = remember(paid, monthKey) { paid.filter { it.paymentDate.startsWith(monthKey) } }
    val dailyIncome = remember(todayPaid) { todayPaid.sumOf { it.amount } }
    val monthlyIncome = remember(monthPaid) { monthPaid.sumOf { it.amount } }
    val outstandingMembers = remember(members) { members.filter { it.pendingFees > 0.0 }.sortedByDescending { it.pendingFees } }
    val outstandingTotal = remember(outstandingMembers) { outstandingMembers.sumOf { it.pendingFees } }

    val filtered = remember(payments, filter, methodFilter, search) {
        val q = search.trim().lowercase()
        payments.filter { p ->
            val matchStatus = when (filter) {
                "pending_confirmation" -> p.parsedStatus == PaymentStatus.PENDING_CONFIRMATION
                "unverified" -> p.parsedStatus == PaymentStatus.UNVERIFIED
                "paid" -> p.parsedStatus == PaymentStatus.PAID
                "failed" -> p.parsedStatus == PaymentStatus.FAILED
                else -> true
            }
            val matchMethod = methodFilter == "all" || p.method == methodFilter
            val matchQuery = q.isBlank() ||
                p.memberName.lowercase().contains(q) ||
                p.memberPhone.lowercase().contains(q) ||
                p.receiptNo.lowercase().contains(q) ||
                p.referenceNo.orEmpty().lowercase().contains(q) ||
                p.gatewayOrderId.orEmpty().lowercase().contains(q)
            matchStatus && matchMethod && matchQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Today Income",
                        value = DateUtils.formatCurrency(dailyIncome),
                        subtitle = "${todayPaid.size} confirmed today",
                        icon = Icons.Rounded.Today,
                        accentColor = StatusEmerald,
                        modifier = Modifier.weight(1f),
                        onClick = { sectionTab = 2 }
                    )
                    KpiMetricCard(
                        title = "Monthly Income",
                        value = DateUtils.formatCurrency(monthlyIncome),
                        subtitle = "${monthPaid.size} in $monthKey",
                        icon = Icons.Rounded.CalendarMonth,
                        accentColor = PulseOrange,
                        modifier = Modifier.weight(1f),
                        onClick = { sectionTab = 2 }
                    )
                }
                Spacer(Modifier.height(10.dp))
                KpiMetricCard(
                    title = "Total Outstanding Dues",
                    value = DateUtils.formatCurrency(outstandingTotal),
                    subtitle = "${outstandingMembers.size} member(s) have unpaid balances",
                    icon = Icons.Rounded.AccountBalanceWallet,
                    accentColor = if (outstandingTotal > 0) StatusAmber else StatusEmerald,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { sectionTab = 1 }
                )
            }

            item {
                TabRow(
                    selectedTabIndex = sectionTab,
                    containerColor = GraphiteCard,
                    contentColor = PulseOrange,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp))
                ) {
                    listOf(
                        "History (${payments.size})",
                        "Dues (${outstandingMembers.size})",
                        "Income"
                    ).forEachIndexed { idx, label ->
                        Tab(
                            selected = sectionTab == idx,
                            onClick = { sectionTab = idx },
                            text = { Text(label, color = if (sectionTab == idx) PulseOrange else AshText, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }

            when (sectionTab) {
                0 -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = StatusCyanBg,
                            border = BorderStroke(1.dp, StatusCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(18.dp))
                                Text(
                                    stringResource(R.string.gateway_unverified_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite
                                )
                            }
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Search member, receipt #, UTR, order ID...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                            trailingIcon = {
                                if (search.isNotBlank()) {
                                    IconButton(onClick = { search = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = AshText)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("payments_search_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "all" to "All (${payments.size})",
                                "pending_confirmation" to "Confirm (${payments.count { it.parsedStatus == PaymentStatus.PENDING_CONFIRMATION }})",
                                "unverified" to "Unverified (${payments.count { it.parsedStatus == PaymentStatus.UNVERIFIED }})",
                                "paid" to "Paid (${paid.size})",
                                "failed" to "Failed (${payments.count { it.parsedStatus == PaymentStatus.FAILED }})"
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
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("all" to "Any Method", "cash" to "Cash", "upi" to "UPI", "gateway" to "Gateway").forEach { (mKey, mLbl) ->
                                FilterChip(
                                    selected = methodFilter == mKey,
                                    onClick = { methodFilter = mKey },
                                    label = { Text(mLbl, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PulseOrangeMuted,
                                        selectedLabelColor = PulseOrangeBright,
                                        containerColor = CarbonSurface,
                                        labelColor = MutedText
                                    )
                                )
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Payments,
                                title = "No payments found",
                                subtitle = "Record a Cash, UPI, or Online Gateway payment. Cash & UPI require explicit receipt confirmation.",
                                actionLabel = "Record Payment",
                                onAction = {
                                    if (members.isEmpty()) viewModel.showMessage("Add a member first before recording a payment.")
                                    else { recordPreselectMember = null; showRecordDialog = true }
                                },
                                testTag = "empty_record_payment_button"
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { p ->
                            IronCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentBorder = p.parsedStatus == PaymentStatus.PENDING_CONFIRMATION
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.memberName, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                        Text(
                                            "${p.parsedMethod.label} • ${DateUtils.formatDisplayDate(p.paymentDate)} • ${p.receiptNo}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AshText
                                        )
                                        if (!p.referenceNo.isNullOrBlank()) {
                                            Text("Ref: ${p.referenceNo}", style = MaterialTheme.typography.bodySmall, color = MutedText)
                                        }
                                        if (!p.gatewayOrderId.isNullOrBlank()) {
                                            Text("Order: ${p.gatewayOrderId}", style = MaterialTheme.typography.bodySmall, color = StatusCyan)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            DateUtils.formatCurrency(p.amount),
                                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                                            color = if (p.parsedStatus == PaymentStatus.PAID) StatusEmerald else PureWhite
                                        )
                                        PaymentStatusPill(p.parsedStatus)
                                    }
                                }

                                if (p.parsedStatus == PaymentStatus.UNVERIFIED) {
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "Locked: Awaiting server webhook (paymentGatewayWebhook) HMAC verification.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusCyan
                                    )
                                }

                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (p.parsedStatus == PaymentStatus.PENDING_CONFIRMATION && p.parsedMethod != PaymentMethod.GATEWAY) {
                                        Button(
                                            onClick = { confirmPayment = p },
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f).height(44.dp).testTag("confirm_payment_${p.id}"),
                                            colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald, contentColor = ObsidianBlack),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Confirm Receipt", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    if (p.parsedStatus == PaymentStatus.PENDING_CONFIRMATION || p.parsedStatus == PaymentStatus.UNVERIFIED) {
                                        OutlinedButton(
                                            onClick = { failPayment = p },
                                            enabled = !isBusy,
                                            modifier = Modifier.height(44.dp),
                                            border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Mark Failed", color = StatusCrimson, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { receiptPayment = p },
                                        modifier = Modifier.height(44.dp),
                                        border = BorderStroke(1.dp, SteelBorder),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Rounded.Print, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Receipt", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (outstandingMembers.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Verified,
                                title = "Zero pending balances",
                                subtitle = "All registered members are currently paid up."
                            )
                        }
                    } else {
                        items(outstandingMembers, key = { "due_${it.id}" }) { m ->
                            IronCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AvatarBadge(m.name, m.photoUrl, size = 44.dp, accent = StatusAmber)
                                    Column(Modifier.weight(1f)) {
                                        Text(m.name, color = PureWhite, style = MaterialTheme.typography.titleSmall)
                                        Text("${m.phone} • ${m.planName}", color = AshText, style = MaterialTheme.typography.bodySmall)
                                        Text("Exp: ${DateUtils.formatDisplayDate(m.expiryDate)}", color = MutedText, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            DateUtils.formatCurrency(m.pendingFees),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                            color = StatusAmber
                                        )
                                        Button(
                                            onClick = {
                                                recordPreselectMember = m
                                                showRecordDialog = true
                                            },
                                            modifier = Modifier.height(36.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Collect", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item {
                        IncomeBreakdownCard(
                            title = "Daily Income ($today)",
                            records = todayPaid
                        )
                    }
                    item {
                        IncomeBreakdownCard(
                            title = "Monthly Income (${DateUtils.formatMonthLabel(monthKey)})",
                            records = monthPaid
                        )
                    }
                    val dailyGroups = paid
                        .filter { it.paymentDate.startsWith(monthKey) }
                        .groupBy { it.paymentDate }
                        .entries
                        .sortedByDescending { it.key }
                    if (dailyGroups.isNotEmpty()) {
                        item { SectionHeader("Day-by-Day Confirmed ($monthKey)") }
                        items(dailyGroups, key = { it.key }) { (date, list) ->
                            IronCard(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(DateUtils.formatDisplayDate(date), color = PureWhite, style = MaterialTheme.typography.titleSmall)
                                        Text("${list.size} confirmed receipt(s)", color = AshText, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(
                                        DateUtils.formatCurrency(list.sumOf { it.amount }),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                        color = StatusEmerald
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                if (members.isEmpty()) viewModel.showMessage("Add a member first before recording a payment.")
                else {
                    recordPreselectMember = null
                    showRecordDialog = true
                }
            },
            containerColor = PulseOrange,
            contentColor = ObsidianBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("record_payment_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Record payment")
        }
    }

    if (showRecordDialog) {
        RecordPaymentDialog(
            members = members,
            initialMember = recordPreselectMember,
            isBusy = isBusy,
            onDismiss = { showRecordDialog = false; recordPreselectMember = null },
            onSave = { member, amount, method, ref, orderId, notes, date ->
                viewModel.recordPayment(gym.id, member, amount, method, ref, orderId, notes, date)
                showRecordDialog = false
                recordPreselectMember = null
            }
        )
    }

    confirmPayment?.let { payment ->
        val member = members.firstOrNull { it.id == payment.memberId }
        val matchingPlan = plans.firstOrNull { it.id == payment.planId || it.name == payment.planName }
        var refNo by remember(payment.id) { mutableStateOf(payment.referenceNo.orEmpty()) }
        var renewMembership by remember(payment.id) { mutableStateOf(false) }
        var extendDays by remember(payment.id) { mutableStateOf((matchingPlan?.durationDays ?: 30L).toString()) }

        AlertDialog(
            onDismissRequest = { confirmPayment = null },
            containerColor = GraphiteCard,
            title = { Text("Confirm Payment Receipt", color = PureWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Confirm that you actually received ${DateUtils.formatCurrency(payment.amount)} via ${payment.parsedMethod.label} from ${payment.memberName}. Once marked Paid, amount & status are locked by Firestore security rules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AshText
                    )
                    OutlinedTextField(
                        value = refNo,
                        onValueChange = { refNo = it },
                        label = { Text(if (payment.parsedMethod == PaymentMethod.UPI) "UPI UTR / Transaction ID" else "Cash Receipt Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (member != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(checked = renewMembership, onCheckedChange = { renewMembership = it })
                            Text("Also extend expiry date (renewal)", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                        }
                        if (renewMembership) {
                            OutlinedTextField(
                                value = extendDays,
                                onValueChange = { extendDays = it },
                                label = { Text("Extend by days") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPayment = null }) { Text("Cancel", color = AshText) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.confirmPaymentReceipt(
                            gymId = gym.id,
                            payment = payment,
                            member = member,
                            referenceNo = refNo.trim().ifBlank { null },
                            extendDays = if (renewMembership) extendDays.toIntOrNull() else null
                        )
                        confirmPayment = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusEmerald, contentColor = ObsidianBlack),
                    modifier = Modifier.testTag("confirm_receipt_submit_button")
                ) {
                    Text("Mark Paid", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    failPayment?.let { payment ->
        ConfirmActionDialog(
            title = "Mark Payment Failed?",
            body = "Mark ${payment.receiptNo} (${DateUtils.formatCurrency(payment.amount)}) as Failed?",
            confirmLabel = "Mark Failed",
            isDestructive = true,
            onConfirm = {
                viewModel.markPaymentFailed(gym.id, payment.id, "Marked failed by gym owner")
                failPayment = null
            },
            onDismiss = { failPayment = null }
        )
    }

    receiptPayment?.let { payment ->
        PaymentReceiptDialog(
            gym = gym,
            payment = payment,
            onDismiss = { receiptPayment = null },
            onFeedback = { viewModel.showMessage(it) }
        )
    }
}

@Composable
private fun IncomeBreakdownCard(title: String, records: List<Payment>) {
    val cash = records.filter { it.parsedMethod == PaymentMethod.CASH }.sumOf { it.amount }
    val upi = records.filter { it.parsedMethod == PaymentMethod.UPI }.sumOf { it.amount }
    val gw = records.filter { it.parsedMethod == PaymentMethod.GATEWAY }.sumOf { it.amount }
    val total = cash + upi + gw
    IronCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = PureWhite)
            Text(
                DateUtils.formatCurrency(total),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily),
                color = StatusEmerald
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("CASH", style = MaterialTheme.typography.labelSmall, color = MutedText)
                Text(DateUtils.formatCurrency(cash), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = StatusEmerald)
            }
            Column {
                Text("UPI", style = MaterialTheme.typography.labelSmall, color = MutedText)
                Text(DateUtils.formatCurrency(upi), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = PulseOrange)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("GATEWAY (VERIFIED)", style = MaterialTheme.typography.labelSmall, color = MutedText)
                Text(DateUtils.formatCurrency(gw), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily), color = StatusCyan)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordPaymentDialog(
    members: List<Member>,
    initialMember: Member?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        member: Member,
        amount: Double,
        method: PaymentMethod,
        ref: String?,
        orderId: String?,
        notes: String?,
        date: String
    ) -> Unit
) {
    val startMember = initialMember ?: members.firstOrNull { it.pendingFees > 0 } ?: members.firstOrNull()
    var selectedMember by remember(initialMember) { mutableStateOf(startMember) }
    var memberMenu by remember { mutableStateOf(false) }
    var amount by remember(initialMember) {
        mutableStateOf(
            (startMember?.let { if (it.pendingFees > 0) it.pendingFees else it.planPrice } ?: 0.0)
                .takeIf { it > 0 }?.toString().orEmpty()
        )
    }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var referenceNo by remember { mutableStateOf("") }
    var gatewayOrderId by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var paymentDate by remember { mutableStateOf(DateUtils.todayIso()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = { Text("Record Payment", color = PureWhite, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(expanded = memberMenu, onExpandedChange = { memberMenu = it }) {
                    OutlinedTextField(
                        value = selectedMember?.let { "${it.name} (Due ${DateUtils.formatCurrency(it.pendingFees)})" } ?: "Select member",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Member *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(memberMenu) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = memberMenu, onDismissRequest = { memberMenu = false }) {
                        members.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("${m.name} • ${m.phone} (Due ${DateUtils.formatCurrency(m.pendingFees)})") },
                                onClick = {
                                    selectedMember = m
                                    val suggested = if (m.pendingFees > 0) m.pendingFees else m.planPrice
                                    if (suggested > 0) amount = suggested.toString()
                                    memberMenu = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it; error = null },
                    label = { Text("Amount *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_amount_input")
                )

                Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = AshText)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = method == pm,
                            onClick = { method = pm },
                            label = { Text(if (pm == PaymentMethod.GATEWAY) "Gateway" else pm.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PulseOrange,
                                selectedLabelColor = ObsidianBlack
                            )
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (method == PaymentMethod.GATEWAY) StatusCyanBg else StatusAmberBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (method == PaymentMethod.GATEWAY) {
                            "Will be saved as UNVERIFIED until your payment gateway webhook verifies the HMAC signature server-side."
                        } else {
                            "Will be saved as AWAITING CONFIRMATION. Mark it Paid only after you verify receipt of ${method.label} funds."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (method == PaymentMethod.GATEWAY) {
                    OutlinedTextField(
                        value = gatewayOrderId,
                        onValueChange = { gatewayOrderId = it },
                        label = { Text("Gateway Order ID *") },
                        placeholder = { Text("order_RazorpayOrStripeId") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = referenceNo,
                        onValueChange = { referenceNo = it },
                        label = { Text(if (method == PaymentMethod.UPI) "UPI UTR / Reference (optional)" else "Receipt Ref (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                IsoDatePickerField(
                    label = "Payment Date *",
                    value = paymentDate,
                    onValueChange = { paymentDate = it },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) ErrorBanner(error!!)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = selectedMember
                    val amt = amount.toDoubleOrNull()
                    when {
                        m == null -> error = "Select a member."
                        amt == null || amt <= 0.0 -> error = "Enter an amount greater than 0."
                        !DateUtils.isValidIsoDate(paymentDate) -> error = "Date must be YYYY-MM-DD."
                        method == PaymentMethod.GATEWAY && gatewayOrderId.isBlank() -> error = "Enter gateway order ID."
                        else -> onSave(
                            m, amt, method,
                            referenceNo.trim().ifBlank { null },
                            gatewayOrderId.trim().ifBlank { null },
                            notes.trim().ifBlank { null },
                            paymentDate.trim()
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("submit_record_payment_button")
            ) {
                Text(if (method == PaymentMethod.GATEWAY) "Log Unverified" else "Record Pending")
            }
        }
    )
}
