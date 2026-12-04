package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import java.util.Locale

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun openSmsDraft(context: Context, phone: String, body: String): Boolean {
    return try {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${Uri.encode(phone.trim())}")
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

// =============================================================================
// 1. FEE & EXPIRY REMINDERS (HONEST BACKEND STATUS + DUE QUEUE + TEMPLATES)
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerRemindersScreen(
    gym: Gym,
    members: List<Member>,
    reminders: List<ReminderLog>,
    backendStatus: ReminderBackendStatus,
    isBusy: Boolean,
    viewModel: IronPulseViewModel,
    initialMemberId: String? = null,
    onInitialMemberConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val today = remember { DateUtils.todayIso() }
    val cfg = gym.remindersConfig

    var enabled by remember(cfg) { mutableStateOf(cfg.enabled) }
    var whatsappEnabled by remember(cfg) { mutableStateOf(cfg.whatsappEnabled) }
    var smsEnabled by remember(cfg) { mutableStateOf(cfg.smsEnabled) }
    var feeTemplate by remember(cfg) { mutableStateOf(cfg.messageTemplate) }
    var expiryTemplate by remember(cfg) { mutableStateOf(cfg.expiryTemplate) }
    var beforeFirst by remember(cfg) { mutableStateOf(cfg.daysBeforeFirst.toString()) }
    var beforeSecond by remember(cfg) { mutableStateOf(cfg.daysBeforeSecond.toString()) }
    var overdueEvery by remember(cfg) { mutableStateOf(cfg.overdueIntervalDays.toString()) }
    var sendTimeUtc by remember(cfg) { mutableStateOf(cfg.sendTimeUtc) }

    var showManualSendDialog by remember { mutableStateOf(false) }
    var manualPreselectedMember by remember { mutableStateOf<Member?>(null) }
    var manualStage by remember { mutableStateOf("manual") }
    var manualUseExpiryTemplate by remember { mutableStateOf(false) }

    var activeTab by remember { mutableIntStateOf(0) } // 0: Due Queue, 1: Templates & Rules, 2: History
    var historyStatusFilter by remember { mutableStateOf("all") } // all | sent | queued | failed | skipped_unconfigured

    val isBackendActive = backendStatus.backendDeployed && (backendStatus.whatsappReady || backendStatus.twilioReady)
    val previewMember = members.firstOrNull { it.pendingFees > 0.0 } ?: members.firstOrNull()

    val feePreviewText = remember(feeTemplate, previewMember, today) {
        DateUtils.interpolateReminderTemplate(
            template = feeTemplate,
            memberName = previewMember?.name ?: "Alex Rivera",
            amountDue = previewMember?.pendingFees?.takeIf { it > 0.0 } ?: 79.0,
            dueDate = previewMember?.expiryDate?.ifBlank { today } ?: DateUtils.addDays(today, 3)
        )
    }
    val expiryPreviewText = remember(expiryTemplate, previewMember, today) {
        DateUtils.interpolateReminderTemplate(
            template = expiryTemplate,
            memberName = previewMember?.name ?: "Alex Rivera",
            amountDue = previewMember?.pendingFees?.takeIf { it > 0.0 } ?: 79.0,
            dueDate = previewMember?.expiryDate?.ifBlank { today } ?: DateUtils.addDays(today, 3)
        )
    }

    val dueQueue = remember(members, cfg, today) {
        members.mapNotNull { m ->
            val evaluated = DateUtils.evaluateDueReminderStage(m, cfg, today) ?: return@mapNotNull null
            Triple(m, evaluated.first, evaluated.second)
        }.sortedBy { it.first.expiryDate }
    }

    val sentKeys = remember(reminders) {
        reminders
            .filter { it.status == "sent" || it.status == "queued" }
            .map { "${it.memberId}_${it.expiryDate}_${it.stage}" }
            .toSet()
    }
    val filteredReminders = remember(reminders, historyStatusFilter) {
        if (historyStatusFilter == "all") reminders
        else reminders.filter { it.status == historyStatusFilter }
    }

    // Consume deep-link from Member Detail -> Send Reminder
    LaunchedEffect(initialMemberId, members) {
        if (!initialMemberId.isNullOrBlank()) {
            val target = members.firstOrNull { it.id == initialMemberId }
            if (target != null) {
                val stageInfo = DateUtils.evaluateDueReminderStage(target, cfg, today)
                manualPreselectedMember = target
                manualStage = stageInfo?.first ?: "manual"
                manualUseExpiryTemplate = stageInfo?.first == "expiry"
                showManualSendDialog = true
            }
            onInitialMemberConsumed()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Explicit honest backend credential status card (NEVER pretends reminders work without backend!)
        item {
            if (!isBackendActive) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = StatusCrimsonBg,
                    border = BorderStroke(1.5.dp, StatusCrimson.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().testTag("reminders_not_active_card")
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusCrimson, modifier = Modifier.size(28.dp))
                            Column {
                                StatusPill("NOT ACTIVE", StatusCrimson, ObsidianBlack)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.reminders_not_active_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureWhite
                                )
                            }
                        }
                        Text(
                            stringResource(R.string.reminders_not_active_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = AshText
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ObsidianBlack.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("REQUIRED SERVER-SIDE SECRETS (functions/src/index.ts)", style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                            SecretChecklistRow("WHATSAPP_ACCESS_TOKEN & PHONE_NUMBER_ID", backendStatus.whatsappReady)
                            SecretChecklistRow("TWILIO_ACCOUNT_SID, AUTH_TOKEN & FROM_NUMBER", backendStatus.twilioReady)
                            SecretChecklistRow("Cloud Function: dailyFeeAndExpiryReminders", backendStatus.backendDeployed)
                            SecretChecklistRow("PAYMENT_WEBHOOK_SECRET (Gateway HMAC)", backendStatus.webhookReady)
                        }
                        Text(
                            "Run: firebase functions:secrets:set <KEY> && firebase deploy --only functions (see README.md). All API keys live strictly in Cloud Functions Secret Manager — never in frontend APK code.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AshText
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = StatusEmeraldBg,
                    border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = StatusEmerald)
                            Text("Cloud Functions Reminder Backend ACTIVE", style = MaterialTheme.typography.titleSmall, color = PureWhite)
                        }
                        Text(
                            "WhatsApp: ${if (backendStatus.whatsappReady) "Ready" else "Not set"} • Twilio SMS: ${if (backendStatus.twilioReady) "Ready" else "Not set"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AshText
                        )
                        backendStatus.lastScheduledRunAt?.let {
                            Text("Last daily run: ${DateUtils.formatTimestamp(it)}", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                        }
                    }
                }
            }
        }

        // Manual Send Now CTA
        item {
            Button(
                onClick = {
                    if (members.isEmpty()) {
                        viewModel.showMessage("Add a member first to send a reminder.")
                    } else {
                        val defaultMember = dueQueue.firstOrNull()?.first
                            ?: members.firstOrNull { it.pendingFees > 0.0 }
                            ?: members.firstOrNull()
                        val stageInfo = defaultMember?.let { DateUtils.evaluateDueReminderStage(it, cfg, today) }
                        manualPreselectedMember = defaultMember
                        manualStage = stageInfo?.first ?: "manual"
                        manualUseExpiryTemplate = stageInfo?.first == "expiry"
                        showManualSendDialog = true
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("send_reminder_now_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isBackendActive) "Manual Send Now" else "Log / Test Manual Reminder (Send Now)",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item {
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = GraphiteCard,
                contentColor = PulseOrange,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Due (${dueQueue.size})", color = if (activeTab == 0) PulseOrange else AshText, maxLines = 1) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Templates", color = if (activeTab == 1) PulseOrange else AshText, maxLines = 1) }
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("History (${reminders.size})", color = if (activeTab == 2) PulseOrange else AshText, maxLines = 1) }
                )
            }
        }

        when (activeTab) {
            0 -> {
                if (dueQueue.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Verified,
                            title = "No reminders due today",
                            subtitle = "Members approaching ${cfg.daysBeforeFirst}d/${cfg.daysBeforeSecond}d before expiry, on due date, overdue every ${cfg.overdueIntervalDays}d, or carrying pending fees appear here."
                        )
                    }
                } else {
                    items(dueQueue, key = { "q_${it.first.id}" }) { (member, stageCode, stageLabel) ->
                        val isOverdueOrExpired = stageCode.startsWith("overdue") || stageCode == "expiry"
                        val alreadySent = "${member.id}_${member.expiryDate}_$stageCode" in sentKeys
                        IronCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentBorder = isOverdueOrExpired && !alreadySent
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(member.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                    Text(
                                        "${member.phone} • ${member.planName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AshText
                                    )
                                    Text(
                                        "Expiry: ${DateUtils.formatDisplayDate(member.expiryDate)}" +
                                            if (member.pendingFees > 0.0) " • Due ${DateUtils.formatCurrency(member.pendingFees)}" else " • Paid up",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (member.pendingFees > 0.0) StatusAmber else AshText
                                    )
                                }
                                StatusPill(
                                    label = stageLabel,
                                    fgColor = if (isOverdueOrExpired) StatusCrimson else StatusAmber,
                                    bgColor = if (isOverdueOrExpired) StatusCrimsonBg else StatusAmberBg
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (alreadySent) "Stage already queued/sent (deduplicated)"
                                    else "Stage: ${stageCode.replace("_", " ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (alreadySent) StatusEmerald else MutedText
                                )
                                Button(
                                    onClick = {
                                        manualPreselectedMember = member
                                        manualStage = stageCode
                                        manualUseExpiryTemplate = stageCode == "expiry"
                                        showManualSendDialog = true
                                    },
                                    enabled = !isBusy,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 42.dp).testTag("queue_send_${member.id}")
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Send Now", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    IronCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Daily Schedule & Channels", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(
                            "Deduplicated per member + expiry date + stage. Stops automatically once renewed or pending fees reach $0.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AshText
                        )
                        Spacer(Modifier.height(10.dp))
                        ToggleLine("Enable Daily Cloud Schedule", enabled) { enabled = it }
                        ToggleLine("WhatsApp Business Cloud API", whatsappEnabled) { whatsappEnabled = it }
                        ToggleLine("SMS via Twilio", smsEnabled) { smsEnabled = it }

                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                beforeFirst, { beforeFirst = it },
                                label = { Text("1st (days before)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                beforeSecond, { beforeSecond = it },
                                label = { Text("2nd (days before)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                overdueEvery, { overdueEvery = it },
                                label = { Text("Overdue every (d)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                sendTimeUtc, { sendTimeUtc = it },
                                label = { Text("Run Time (UTC)") },
                                singleLine = true, modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item {
                    IronCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Fee Due Message Template", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text("Tap a placeholder to insert:", style = MaterialTheme.typography.bodySmall, color = AshText)
                        Spacer(Modifier.height(6.dp))
                        PlaceholderChipRow { token ->
                            feeTemplate = "$feeTemplate $token".trim()
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = feeTemplate,
                            onValueChange = { feeTemplate = it },
                            label = { Text("Fee Due Template") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("fee_template_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        TemplatePreviewBox("FEE DUE LIVE PREVIEW", feePreviewText)

                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = SteelBorderSubtle)
                        Spacer(Modifier.height(14.dp))

                        Text("Membership Expiry Template", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text("Tap a placeholder to insert:", style = MaterialTheme.typography.bodySmall, color = AshText)
                        Spacer(Modifier.height(6.dp))
                        PlaceholderChipRow { token ->
                            expiryTemplate = "$expiryTemplate $token".trim()
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = expiryTemplate,
                            onValueChange = { expiryTemplate = it },
                            label = { Text("Membership Expiry Template") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("expiry_template_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        TemplatePreviewBox("EXPIRY LIVE PREVIEW", expiryPreviewText)

                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                viewModel.saveRemindersConfig(
                                    gym.id,
                                    RemindersConfig(
                                        enabled = enabled,
                                        whatsappEnabled = whatsappEnabled,
                                        smsEnabled = smsEnabled,
                                        messageTemplate = feeTemplate.trim(),
                                        expiryTemplate = expiryTemplate.trim(),
                                        daysBeforeFirst = beforeFirst.toLongOrNull()?.coerceIn(1L, 30L) ?: 7L,
                                        daysBeforeSecond = beforeSecond.toLongOrNull()?.coerceIn(1L, 14L) ?: 3L,
                                        overdueIntervalDays = overdueEvery.toLongOrNull()?.coerceIn(1L, 30L) ?: 3L,
                                        sendTimeUtc = sendTimeUtc.trim().ifBlank { "09:00" }
                                    )
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_reminder_config_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Save Reminder Configuration")
                        }
                    }
                }
            }

            else -> {
                item {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "all" to "All (${reminders.size})",
                            "sent" to "Sent (${reminders.count { it.status == "sent" }})",
                            "queued" to "Queued (${reminders.count { it.status == "queued" }})",
                            "failed" to "Failed (${reminders.count { it.status == "failed" }})",
                            "skipped_unconfigured" to "Not Sent (${reminders.count { it.status == "skipped_unconfigured" }})"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = historyStatusFilter == key,
                                onClick = { historyStatusFilter = key },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PulseOrange,
                                    selectedLabelColor = ObsidianBlack
                                )
                            )
                        }
                    }
                }

                if (filteredReminders.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.MarkChatRead,
                            title = if (reminders.isEmpty()) "No reminders logged yet" else "No matching reminder logs",
                            subtitle = if (reminders.isEmpty()) {
                                "Scheduled daily reminders (7d, 3d, due day, every 3d overdue) and manual Send Now attempts appear here with exact status."
                            } else {
                                "Switch the status filter chip to view other reminder logs."
                            }
                        )
                    }
                } else {
                    items(filteredReminders, key = { it.id }) { rem ->
                        IronCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rem.memberName, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                    Text(
                                        "${rem.memberPhone} • ${rem.channel.uppercase()} • ${rem.stage.replace("_", " ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AshText
                                    )
                                }
                                ReminderStatusPill(rem.status)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(rem.message, style = MaterialTheme.typography.bodySmall, color = PureWhite)
                            if (!rem.errorMessage.isNullOrBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(rem.errorMessage, style = MaterialTheme.typography.bodySmall, color = StatusAmber)
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Key: ${rem.dedupeKey.take(28)} • ${DateUtils.formatTimestamp(rem.createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MutedText,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        copyToClipboard(context, "Reminder message", rem.message)
                                        viewModel.showMessage("Reminder text copied.")
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy reminder message", tint = AshText, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showManualSendDialog) {
        var selectedMember by remember(manualPreselectedMember) {
            mutableStateOf(
                manualPreselectedMember
                    ?: members.firstOrNull { it.pendingFees > 0.0 }
                    ?: members.firstOrNull()
            )
        }
        var memberMenu by remember { mutableStateOf(false) }
        var channel by remember { mutableStateOf("whatsapp") }
        var useExpiry by remember(manualUseExpiryTemplate) { mutableStateOf(manualUseExpiryTemplate) }
        var activeStage by remember(manualStage) { mutableStateOf(manualStage) }
        var customMessage by remember(selectedMember, useExpiry) {
            mutableStateOf(
                selectedMember?.let {
                    val tpl = if (useExpiry) expiryTemplate else feeTemplate
                    DateUtils.interpolateReminderTemplate(tpl, it.name, it.pendingFees, it.expiryDate)
                }.orEmpty()
            )
        }

        AlertDialog(
            onDismissRequest = { showManualSendDialog = false },
            containerColor = GraphiteCard,
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Send Manual Reminder", color = PureWhite)
                    StatusPill(
                        label = activeStage.replace("_", " "),
                        fgColor = PulseOrangeBright,
                        bgColor = PulseOrangeMuted
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isBackendActive) {
                        Surface(color = StatusAmberBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Notice: Backend secrets are NOT active. Logging this attempt records status honestly as skipped_unconfigured (NOT sent).",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    ExposedDropdownMenuBox(expanded = memberMenu, onExpandedChange = { memberMenu = it }) {
                        OutlinedTextField(
                            value = selectedMember?.let { "${it.name} (${DateUtils.formatCurrency(it.pendingFees)})" } ?: "Select member",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Member") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(memberMenu) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = memberMenu, onDismissRequest = { memberMenu = false }) {
                            members.forEach { m ->
                                DropdownMenuItem(
                                    text = { Text("${m.name} • ${m.phone} • Due ${DateUtils.formatCurrency(m.pendingFees)}") },
                                    onClick = {
                                        selectedMember = m
                                        val evaluated = DateUtils.evaluateDueReminderStage(m, cfg, today)
                                        activeStage = evaluated?.first ?: "manual"
                                        val tpl = if (useExpiry) expiryTemplate else feeTemplate
                                        customMessage = DateUtils.interpolateReminderTemplate(tpl, m.name, m.pendingFees, m.expiryDate)
                                        memberMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("whatsapp" to "WhatsApp", "sms" to "SMS", "both" to "Both").forEach { (k, lbl) ->
                            FilterChip(
                                selected = channel == k,
                                onClick = { channel = k },
                                label = { Text(lbl) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PulseOrange, selectedLabelColor = ObsidianBlack)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !useExpiry,
                            onClick = { useExpiry = false },
                            label = { Text("Fee Due Template") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = StatusCyan, selectedLabelColor = ObsidianBlack)
                        )
                        FilterChip(
                            selected = useExpiry,
                            onClick = { useExpiry = true },
                            label = { Text("Expiry Template") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = StatusCyan, selectedLabelColor = ObsidianBlack)
                        )
                    }
                    OutlinedTextField(
                        value = customMessage,
                        onValueChange = { customMessage = it },
                        label = { Text("Message") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, "Reminder message", customMessage)
                                viewModel.showMessage("Message copied to clipboard.")
                            },
                            enabled = customMessage.isNotBlank(),
                            border = BorderStroke(1.dp, SteelBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = AshText, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Text", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                val phone = selectedMember?.phone.orEmpty()
                                if (phone.isNotBlank()) {
                                    val launched = openSmsDraft(context, phone, customMessage)
                                    if (!launched) viewModel.showMessage("No SMS app available on this device.")
                                }
                            },
                            enabled = selectedMember != null && customMessage.isNotBlank(),
                            border = BorderStroke(1.dp, SteelBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Sms, contentDescription = null, tint = StatusCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("SMS Draft", color = PureWhite, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showManualSendDialog = false }) { Text("Cancel", color = AshText) } },
            confirmButton = {
                Button(
                    onClick = {
                        selectedMember?.let {
                            viewModel.sendManualReminder(gym.id, it, channel, customMessage, stage = activeStage)
                            showManualSendDialog = false
                            activeTab = 2
                        }
                    },
                    enabled = selectedMember != null && customMessage.isNotBlank() && !isBusy,
                    modifier = Modifier.testTag("confirm_send_manual_reminder_button")
                ) {
                    Text(if (isBackendActive) "Queue & Send" else "Log Attempt")
                }
            }
        )
    }
}

@Composable
private fun PlaceholderChipRow(onInsert: (String) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("[Member Name]", "[Amount]", "[Due Date]").forEach { token ->
            AssistChip(
                onClick = { onInsert(token) },
                label = { Text(token, style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright) },
                border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.5f))
            )
        }
    }
}

@Composable
private fun TemplatePreviewBox(title: String, preview: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, SteelBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
            Spacer(Modifier.height(4.dp))
            Text(preview, style = MaterialTheme.typography.bodySmall, color = PureWhite)
        }
    }
}

@Composable
private fun SecretChecklistRow(label: String, ready: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (ready) StatusEmerald else StatusCrimson,
            modifier = Modifier.size(16.dp)
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = if (ready) PureWhite else AshText)
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = PureWhite)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// =============================================================================
// 2. REPORTS & NATIVE PDF / PRINT / EXCEL EXPORT
// =============================================================================

@Composable
fun OwnerReportsScreen(
    gym: Gym,
    members: List<Member>,
    payments: List<Payment>,
    attendance: List<AttendanceRecord>,
    trainers: List<Trainer>,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val today = remember { DateUtils.todayIso() }
    val monthKey = remember { DateUtils.currentMonthKey() }
    val yearKey = remember { DateUtils.currentYearKey() }

    var periodTab by remember { mutableIntStateOf(1) } // 0: Daily, 1: Monthly, 2: Yearly

    val paid = remember(payments) { payments.filter { it.parsedStatus == PaymentStatus.PAID } }
    val dailyIncome = remember(paid, today) { paid.filter { it.paymentDate == today }.sumOf { it.amount } }
    val monthlyIncome = remember(paid, monthKey) { paid.filter { it.paymentDate.startsWith(monthKey) }.sumOf { it.amount } }
    val yearlyIncome = remember(paid, yearKey) { paid.filter { it.paymentDate.startsWith(yearKey) }.sumOf { it.amount } }

    val (periodLabel, periodIncome, periodPayments) = when (periodTab) {
        0 -> Triple("Today ($today)", dailyIncome, paid.filter { it.paymentDate == today })
        1 -> Triple("Month ($monthKey)", monthlyIncome, paid.filter { it.paymentDate.startsWith(monthKey) })
        else -> Triple("Year ($yearKey)", yearlyIncome, paid.filter { it.paymentDate.startsWith(yearKey) })
    }

    val activeCount = remember(members, today) { members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE } }
    val expiredCount = remember(members, today) { members.count { it.effectiveStatus(today) == MemberStatus.EXPIRED } }
    val activeRatio = if (members.isEmpty()) 0f else activeCount.toFloat() / members.size.toFloat()
    val pendingMembers = remember(members) { members.filter { it.pendingFees > 0.0 }.sortedByDescending { it.pendingFees } }
    val renewalsSoon = remember(members, today) {
        members.filter { DateUtils.daysBetween(today, it.expiryDate) in -7..14 }.sortedBy { it.expiryDate }
    }
    val sixMonthPoints = remember(paid) {
        DateUtils.lastSixMonths().map { (k, lbl) ->
            MonthlyIncomePoint(k, lbl, paid.filter { it.paymentDate.startsWith(k) }.sumOf { it.amount })
        }
    }

    // Monthly attendance analytics
    val monthAttendance = remember(attendance, monthKey) { attendance.filter { it.date.startsWith(monthKey) } }
    val activeDaysMap = remember(monthAttendance) { monthAttendance.groupBy { it.date }.mapValues { it.value.size } }
    val activeDaysCount = activeDaysMap.size
    val avgDailyVisits = if (activeDaysCount == 0) 0.0 else monthAttendance.size.toDouble() / activeDaysCount.toDouble()
    val peakDay = activeDaysMap.maxByOrNull { it.value }
    val qrVisits = remember(monthAttendance) { monthAttendance.count { it.checkInMethod == "qr" } }
    val manualVisits = monthAttendance.size - qrVisits
    val topRegulars = remember(monthAttendance) {
        monthAttendance
            .groupBy { it.memberName }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
            .take(3)
    }

    // Trainer payroll summary
    val activeTrainers = remember(trainers) { trainers.filter { it.active }.sortedByDescending { it.salary } }
    val activePayroll = remember(activeTrainers) { activeTrainers.sumOf { it.salary } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Export PDF, Print PDF & Excel Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        try {
                            ExportAndQrUtils.exportReportPdf(
                                context = context,
                                gym = gym,
                                members = members,
                                payments = payments,
                                attendance = attendance,
                                trainers = trainers,
                                periodLabel = periodLabel,
                                periodIncome = periodIncome
                            )
                        } catch (e: Exception) {
                            onFeedback("PDF export failed: ${e.localizedMessage}")
                        }
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("export_pdf_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        try {
                            val file = ExportAndQrUtils.buildReportPdf(
                                context = context,
                                gym = gym,
                                members = members,
                                payments = payments,
                                attendance = attendance,
                                trainers = trainers,
                                periodLabel = periodLabel,
                                periodIncome = periodIncome
                            )
                            ExportAndQrUtils.printPdfFile(context, file, "${gym.name} Report ($periodLabel)")
                        } catch (e: Exception) {
                            onFeedback("Print failed: ${e.localizedMessage}")
                        }
                    },
                    modifier = Modifier.height(50.dp).testTag("print_pdf_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.7f)),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = "Print report PDF", tint = PulseOrange, modifier = Modifier.size(20.dp))
                }
                OutlinedButton(
                    onClick = {
                        try {
                            ExportAndQrUtils.exportReportExcel(
                                context = context,
                                gym = gym,
                                members = members,
                                payments = payments,
                                attendance = attendance,
                                trainers = trainers
                            )
                        } catch (e: Exception) {
                            onFeedback("Excel export failed: ${e.localizedMessage}")
                        }
                    },
                    modifier = Modifier.weight(1f).height(50.dp).testTag("export_excel_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, StatusEmerald.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.TableChart, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Excel", color = PureWhite, fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            TabRow(
                selectedTabIndex = periodTab,
                containerColor = GraphiteCard,
                contentColor = PulseOrange,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                listOf("Daily", "Monthly", "Yearly").forEachIndexed { idx, lbl ->
                    Tab(selected = periodTab == idx, onClick = { periodTab = idx }, text = { Text(lbl, color = if (periodTab == idx) PulseOrange else AshText) })
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricCard(
                    title = "Confirmed Income",
                    value = DateUtils.formatCurrency(periodIncome),
                    subtitle = "${periodPayments.size} paid in $periodLabel",
                    icon = Icons.Rounded.TrendingUp,
                    accentColor = StatusEmerald,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Pending Fees",
                    value = DateUtils.formatCurrency(pendingMembers.sumOf { it.pendingFees }),
                    subtitle = "${pendingMembers.size} member(s)",
                    icon = Icons.Rounded.WarningAmber,
                    accentColor = StatusAmber,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            val cashSum = periodPayments.filter { it.parsedMethod == PaymentMethod.CASH }.sumOf { it.amount }
            val upiSum = periodPayments.filter { it.parsedMethod == PaymentMethod.UPI }.sumOf { it.amount }
            val gwSum = periodPayments.filter { it.parsedMethod == PaymentMethod.GATEWAY }.sumOf { it.amount }
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Text("Payment Method Split ($periodLabel)", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MethodCol("Cash", cashSum, StatusEmerald)
                    MethodCol("UPI", upiSum, PulseOrange)
                    MethodCol("Gateway (Verified)", gwSum, StatusCyan)
                }
            }
        }

        item { SixMonthIncomeChart(sixMonthPoints) }

        // Active vs Expired visual bar
        item {
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Text("Active vs Expired Members", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Active: $activeCount (${(activeRatio * 100).toInt()}%)", color = StatusEmerald, style = MaterialTheme.typography.labelMedium)
                    Text("Expired: $expiredCount", color = StatusCrimson, style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { activeRatio },
                    color = StatusEmerald,
                    trackColor = if (expiredCount > 0) StatusCrimson.copy(alpha = 0.55f) else SlateElevated,
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(999.dp))
                )
            }
        }

        // Attendance Analytics card
        item {
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Attendance Analytics ($monthKey)", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill("QR $qrVisits", StatusCyan, StatusCyanBg)
                        StatusPill("Manual $manualVisits", PulseOrangeBright, PulseOrangeMuted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ReportStatCol("Visits", "${monthAttendance.size}", PulseOrange)
                    ReportStatCol("Active Days", "$activeDaysCount", StatusCyan)
                    ReportStatCol("Daily Avg", String.format(Locale.US, "%.1f", avgDailyVisits), StatusEmerald)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = peakDay?.let {
                        "Peak day: ${DateUtils.formatDisplayDate(it.key)} (${it.value} check-ins)"
                    } ?: "Peak day: No check-ins recorded this month yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AshText
                )
                if (topRegulars.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CarbonSurface, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("TOP REGULAR MEMBERS", style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                        topRegulars.forEachIndexed { idx, entry ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${idx + 1}. ${entry.key}", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                Text("${entry.value} visits", style = MaterialTheme.typography.labelSmall, color = StatusEmerald)
                            }
                        }
                    }
                }
            }
        }

        // Trainer Payroll Summary card
        item {
            IronCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Trainer Payroll Summary", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(
                            "${activeTrainers.size} active • ${trainers.size - activeTrainers.size} off",
                            style = MaterialTheme.typography.bodySmall,
                            color = AshText
                        )
                    }
                    Text(
                        "${DateUtils.formatCurrency(activePayroll)}/mo",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = PulseOrange
                    )
                }
                if (activeTrainers.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        activeTrainers.take(5).forEach { t ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${t.name} (${t.specialty})", style = MaterialTheme.typography.bodySmall, color = PureWhite)
                                Text(
                                    DateUtils.formatCurrency(t.salary),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = StatusEmerald
                                )
                            }
                        }
                        if (activeTrainers.size > 5) {
                            Text("+${activeTrainers.size - 5} more in Excel Trainers sheet", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        }
                    }
                }
            }
        }

        item { SectionHeader("Pending Fees Ledger (${pendingMembers.size})") }
        if (pendingMembers.isEmpty()) {
            item {
                IronCard(Modifier.fillMaxWidth()) {
                    Text("No pending fees! Every member is paid up.", color = StatusEmerald, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(pendingMembers.take(15), key = { "due_${it.id}" }) { m ->
                IronCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(m.name, color = PureWhite, style = MaterialTheme.typography.titleSmall)
                            Text("${m.phone} • Exp ${DateUtils.formatDisplayDate(m.expiryDate)}", color = AshText, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            DateUtils.formatCurrency(m.pendingFees),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = StatusAmber
                        )
                    }
                }
            }
        }

        item { SectionHeader("Upcoming & Recent Renewals (${renewalsSoon.size})") }
        if (renewalsSoon.isEmpty()) {
            item {
                IronCard(Modifier.fillMaxWidth()) {
                    Text("No renewals due within the -7 to +14 day window.", color = AshText, style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(renewalsSoon.take(15), key = { "ren_${it.id}" }) { m ->
                val diff = DateUtils.daysBetween(today, m.expiryDate)
                IronCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(m.name, color = PureWhite, style = MaterialTheme.typography.titleSmall)
                            Text("${m.planName} • ${DateUtils.formatDisplayDate(m.expiryDate)}", color = AshText, style = MaterialTheme.typography.bodySmall)
                        }
                        StatusPill(
                            label = if (diff < 0) "${-diff}d overdue" else if (diff == 0) "Today" else "In ${diff}d",
                            fgColor = if (diff < 0) StatusCrimson else StatusAmber,
                            bgColor = if (diff < 0) StatusCrimsonBg else StatusAmberBg
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun MethodCol(label: String, amount: Double, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedText)
        Text(
            DateUtils.formatCurrency(amount),
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = color
        )
    }
}

@Composable
private fun ReportStatCol(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedText)
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
            color = color
        )
    }
}
