package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.IronPulseViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerAttendanceScreen(
    gym: Gym,
    members: List<Member>,
    attendance: List<AttendanceRecord>,
    isBusy: Boolean,
    viewModel: IronPulseViewModel
) {
    val today = remember { DateUtils.todayIso() }
    val currentMonthKey = remember { DateUtils.currentMonthKey() }
    val monthOptions = remember { DateUtils.lastMonths(12) }

    var tab by remember { mutableIntStateOf(0) } // 0: Today, 1: History, 2: Monthly Report
    var search by remember { mutableStateOf("") }
    var todayFilter by remember { mutableStateOf("all") } // all | present | absent
    var historySearch by remember { mutableStateOf("") }
    var historyRange by remember { mutableStateOf("all") } // all | today | 7d | month
    var selectedMonth by remember { mutableStateOf(currentMonthKey) }
    var monthMenuExpanded by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }

    val todayRecords = remember(attendance, today) { attendance.filter { it.date == today } }
    val checkedInTodayIds = remember(todayRecords) { todayRecords.map { it.memberId }.toSet() }
    val currentMonthRecords = remember(attendance, currentMonthKey) {
        attendance.filter { it.date.startsWith(currentMonthKey) }
    }
    val selectedMonthRecords = remember(attendance, selectedMonth) {
        attendance.filter { it.date.startsWith(selectedMonth) }
    }
    val sevenDaysAgo = remember(today) { DateUtils.addDays(today, -6) }
    val filteredHistory = remember(attendance, historySearch, historyRange, today, sevenDaysAgo, currentMonthKey) {
        val q = historySearch.trim().lowercase()
        attendance.filter { rec ->
            val matchesName = q.isBlank() || rec.memberName.lowercase().contains(q)
            val matchesDate = when (historyRange) {
                "today" -> rec.date == today
                "7d" -> rec.date >= sevenDaysAgo && rec.date <= today
                "month" -> rec.date.startsWith(currentMonthKey)
                else -> true
            }
            matchesName && matchesDate
        }
    }
    val groupedHistory = remember(filteredHistory) {
        filteredHistory
            .groupBy { it.date }
            .entries
            .sortedByDescending { it.key }
    }
    val activeDayMap = remember(selectedMonthRecords) {
        selectedMonthRecords.groupBy { it.date }.mapValues { it.value.size }
    }
    val countsByMember = remember(members, selectedMonthRecords) {
        members.map { m ->
            m to selectedMonthRecords.count { it.memberId == m.id }
        }.sortedByDescending { it.second }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiMetricCard(
                    title = "Today Check-Ins",
                    value = "${todayRecords.size}",
                    subtitle = "${members.size} total members",
                    icon = Icons.Rounded.HowToReg,
                    accentColor = PulseOrange,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "This Month",
                    value = "${currentMonthRecords.size}",
                    subtitle = "${currentMonthRecords.map { it.date }.distinct().size} active days",
                    icon = Icons.Rounded.CalendarMonth,
                    accentColor = StatusCyan,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Prominent QR Check-In CTA button
        item {
            Button(
                onClick = { showQrScanner = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("open_qr_scanner_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PulseOrange, contentColor = ObsidianBlack)
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text("Scan Member QR Check-In", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }

        item {
            TabRow(
                selectedTabIndex = tab,
                containerColor = GraphiteCard,
                contentColor = PulseOrange,
                modifier = Modifier.clip(RoundedCornerShape(14.dp))
            ) {
                listOf("Today", "History", "Monthly").forEachIndexed { idx, label ->
                    Tab(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        modifier = Modifier.testTag("attendance_tab_$idx"),
                        text = { Text(label, color = if (tab == idx) PulseOrange else AshText) }
                    )
                }
            }
        }

        when (tab) {
            0 -> {
                val presentCount = members.count { it.id in checkedInTodayIds }
                val absentCount = (members.size - presentCount).coerceAtLeast(0)

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Quick search member by name or phone...") },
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
                            modifier = Modifier.fillMaxWidth().testTag("attendance_today_search")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple("all", "All", members.size),
                                Triple("present", "Present", presentCount),
                                Triple("absent", "Absent", absentCount)
                            ).forEach { (key, label, count) ->
                                FilterChip(
                                    selected = todayFilter == key,
                                    onClick = { todayFilter = key },
                                    modifier = Modifier.testTag("attendance_filter_$key"),
                                    label = { Text("$label ($count)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PulseOrange,
                                        selectedLabelColor = ObsidianBlack
                                    )
                                )
                            }
                        }
                    }
                }

                val filteredMembers = members.filter { m ->
                    val q = search.trim().lowercase()
                    val matchesSearch = q.isBlank() || m.name.lowercase().contains(q) || m.phone.contains(q)
                    val isPresent = m.id in checkedInTodayIds
                    val matchesFilter = when (todayFilter) {
                        "present" -> isPresent
                        "absent" -> !isPresent
                        else -> true
                    }
                    matchesSearch && matchesFilter
                }

                if (filteredMembers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.HowToReg,
                            title = if (members.isEmpty()) "No members available" else "No matching members",
                            subtitle = if (members.isEmpty()) {
                                "Add members first to mark daily or QR attendance."
                            } else {
                                "Try clearing the search query or switching the Present/Absent filter."
                            }
                        )
                    }
                } else {
                    items(filteredMembers, key = { it.id }) { m ->
                        val isPresent = m.id in checkedInTodayIds
                        val record = todayRecords.firstOrNull { it.memberId == m.id }
                        val effective = m.effectiveStatus(today)
                        val isExpired = effective == MemberStatus.EXPIRED

                        IronCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentBorder = isPresent
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AvatarBadge(
                                    name = m.name,
                                    photoUrl = m.photoUrl,
                                    size = 44.dp,
                                    accent = when {
                                        isPresent -> StatusEmerald
                                        isExpired -> StatusCrimson
                                        else -> PulseOrange
                                    }
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = m.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = PureWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isExpired) {
                                            StatusPill(
                                                label = "Expired",
                                                fgColor = StatusCrimson,
                                                bgColor = StatusCrimsonBg
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (isPresent) {
                                            "Checked in at ${DateUtils.formatTime(record?.checkedInAt)} (${record?.checkInMethod?.uppercase()})"
                                        } else {
                                            val dueSuffix = if (m.pendingFees > 0.0) " • Due ${DateUtils.formatCurrency(m.pendingFees)}" else ""
                                            "${m.planName} • Exp ${DateUtils.formatDisplayDate(m.expiryDate)}$dueSuffix"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            isPresent -> StatusEmerald
                                            isExpired -> StatusAmber
                                            else -> AshText
                                        }
                                    )
                                }
                                if (isPresent) {
                                    OutlinedButton(
                                        onClick = { record?.let { viewModel.removeAttendance(gym.id, it.id) } },
                                        enabled = !isBusy,
                                        border = BorderStroke(1.dp, SteelBorder),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Undo", color = AshText, style = MaterialTheme.typography.labelSmall)
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.checkInMember(gym.id, m, "manual") },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isExpired) StatusAmber else PulseOrange,
                                            contentColor = ObsidianBlack
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("checkin_btn_${m.id}")
                                    ) {
                                        Text(if (isExpired) "Check In!" else "Check In", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = historySearch,
                            onValueChange = { historySearch = it },
                            placeholder = { Text("Search attendance history by member...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AshText) },
                            trailingIcon = {
                                if (historySearch.isNotEmpty()) {
                                    IconButton(onClick = { historySearch = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = AshText)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("attendance_history_search")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "all" to "All",
                                "today" to "Today",
                                "7d" to "7 Days",
                                "month" to "This Month"
                            ).forEach { (key, lbl) ->
                                FilterChip(
                                    selected = historyRange == key,
                                    onClick = { historyRange = key },
                                    label = { Text(lbl) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PulseOrange,
                                        selectedLabelColor = ObsidianBlack
                                    )
                                )
                            }
                        }
                    }
                }

                val grouped = groupedHistory

                if (grouped.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = if (attendance.isEmpty()) "No attendance history yet" else "No matching check-ins",
                            subtitle = if (attendance.isEmpty()) {
                                "Daily manual and QR check-ins will appear grouped by date."
                            } else {
                                "Adjust your date range filter or search text."
                            }
                        )
                    }
                } else {
                    grouped.forEach { (dateIso, dayRecords) ->
                        item(key = "hdr_$dateIso") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (dateIso == today) "Today • ${DateUtils.formatDisplayDate(dateIso)}"
                                    else DateUtils.formatDisplayDate(dateIso),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PulseOrangeBright,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StatusPill(
                                    label = "${dayRecords.size} check-in${if (dayRecords.size == 1) "" else "s"}",
                                    fgColor = PureWhite,
                                    bgColor = SlateElevated
                                )
                            }
                        }
                        items(dayRecords, key = { it.id }) { rec ->
                            IronCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.memberName, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                        Text(
                                            DateUtils.formatTime(rec.checkedInAt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AshText
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        StatusPill(
                                            label = rec.checkInMethod.uppercase(),
                                            fgColor = if (rec.checkInMethod == "qr") StatusCyan else PulseOrangeBright,
                                            bgColor = if (rec.checkInMethod == "qr") StatusCyanBg else PulseOrangeMuted
                                        )
                                        IconButton(
                                            onClick = { viewModel.removeAttendance(gym.id, rec.id) },
                                            enabled = !isBusy
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Undo check-in",
                                                tint = MutedText,
                                                modifier = Modifier.size(20.dp)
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
                val activeDaysCount = activeDayMap.size
                val denominatorDays = activeDaysCount.coerceAtLeast(1)
                val avgPerDay = if (activeDaysCount == 0) 0.0 else selectedMonthRecords.size.toDouble() / activeDaysCount.toDouble()
                val peakDayEntry = activeDayMap.maxByOrNull { it.value }
                val qrCount = selectedMonthRecords.count { it.checkInMethod == "qr" }
                val manualCount = selectedMonthRecords.size - qrCount

                item {
                    ExposedDropdownMenuBox(
                        expanded = monthMenuExpanded,
                        onExpandedChange = { monthMenuExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = DateUtils.formatMonthLabel(selectedMonth),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Report Month") },
                            leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = PulseOrange) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(monthMenuExpanded) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("attendance_month_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = monthMenuExpanded,
                            onDismissRequest = { monthMenuExpanded = false }
                        ) {
                            monthOptions.forEach { (key, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        selectedMonth = key
                                        monthMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    IronCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Summary • ${DateUtils.formatMonthLabel(selectedMonth)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AttendanceStatCol("Check-Ins", "${selectedMonthRecords.size}", PulseOrange)
                            AttendanceStatCol("Active Days", "$activeDaysCount", StatusCyan)
                            AttendanceStatCol("Avg / Day", String.format(Locale.US, "%.1f", avgPerDay), StatusEmerald)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CarbonSurface, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("PEAK DAY", style = MaterialTheme.typography.labelSmall, color = MutedText)
                                Text(
                                    text = peakDayEntry?.let {
                                        "${DateUtils.formatDisplayDate(it.key)} (${it.value})"
                                    } ?: "No visits yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill("QR $qrCount", StatusCyan, StatusCyanBg)
                                StatusPill("Manual $manualCount", PulseOrangeBright, PulseOrangeMuted)
                            }
                        }
                    }
                }

                if (countsByMember.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.BarChart,
                            title = "No members to rank",
                            subtitle = "Add members and log check-ins during ${DateUtils.formatMonthLabel(selectedMonth)}."
                        )
                    }
                } else {
                    item {
                        Text(
                            "Member Attendance Frequency",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                    }
                    items(countsByMember, key = { it.first.id }) { (m, count) ->
                        val ratio = if (activeDaysCount == 0) 0f else (count.toFloat() / denominatorDays.toFloat()).coerceIn(0f, 1f)
                        IronCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(m.name, style = MaterialTheme.typography.titleSmall, color = PureWhite)
                                Text(
                                    "$count visit${if (count == 1) "" else "s"} • ${(ratio * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (count > 0) PulseOrangeBright else MutedText
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (count > 0) PulseOrange else SlateElevated,
                                trackColor = SlateElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showQrScanner) {
        QrCheckInDialog(
            onCodeDetected = { token ->
                showQrScanner = false
                viewModel.checkInByQrCode(gym.id, token)
            },
            onDismiss = { showQrScanner = false }
        )
    }
}

@Composable
private fun AttendanceStatCol(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MutedText)
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
            color = color
        )
    }
}
