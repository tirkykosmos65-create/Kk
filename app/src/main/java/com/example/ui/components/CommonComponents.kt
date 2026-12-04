package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.theme.*

@Composable
fun IronCard(
    modifier: Modifier = Modifier,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(
        width = 1.dp,
        color = if (accentBorder) PulseOrange.copy(alpha = 0.55f) else SteelBorder
    )
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = GraphiteCard,
            border = border
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            color = GraphiteCard,
            border = border
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color = PulseOrange,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    IronCard(
        modifier = modifier,
        accentBorder = accentColor == PulseOrange,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = AshText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = SpaceGroteskFamily,
                fontWeight = FontWeight.Bold
            ),
            color = PureWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    fgColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.35f))
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun GymStatusPill(status: GymStatus) {
    when (status) {
        GymStatus.APPROVED -> StatusPill("Approved", StatusEmerald, StatusEmeraldBg)
        GymStatus.PENDING -> StatusPill("Pending", StatusAmber, StatusAmberBg)
        GymStatus.REJECTED -> StatusPill("Rejected", StatusCrimson, StatusCrimsonBg)
        GymStatus.SUSPENDED -> StatusPill("Suspended", StatusCrimson, StatusCrimsonBg)
    }
}

@Composable
fun PaymentStatusPill(status: PaymentStatus) {
    when (status) {
        PaymentStatus.PAID -> StatusPill("Paid", StatusEmerald, StatusEmeraldBg)
        PaymentStatus.PENDING_CONFIRMATION -> StatusPill("Confirm Receipt", StatusAmber, StatusAmberBg)
        PaymentStatus.UNVERIFIED -> StatusPill("Unverified", StatusCyan, StatusCyanBg)
        PaymentStatus.FAILED -> StatusPill("Failed", StatusCrimson, StatusCrimsonBg)
        PaymentStatus.REFUNDED -> StatusPill("Refunded", StatusViolet, StatusVioletBg)
    }
}

@Composable
fun ReminderStatusPill(status: String) {
    when (status) {
        "sent" -> StatusPill("Sent", StatusEmerald, StatusEmeraldBg)
        "queued" -> StatusPill("Queued", StatusCyan, StatusCyanBg)
        "failed" -> StatusPill("Failed", StatusCrimson, StatusCrimsonBg)
        else -> StatusPill("Not Sent", StatusAmber, StatusAmberBg)
    }
}

@Composable
fun AvatarBadge(
    name: String,
    photoUrl: String?,
    size: Dp = 44.dp,
    accent: Color = PulseOrange
) {
    val initials = remember(name) {
        name.trim().split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "IP" }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.18f))
            .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "$name photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = PureWhite
        )
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(actionLabel, color = PulseOrange, style = MaterialTheme.typography.labelMedium)
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = PulseOrange,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    testTag: String? = null
) {
    IronCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PulseOrangeMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = PureWhite, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = AshText, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String, onRetry: (() -> Unit)? = null) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = StatusCrimsonBg,
        border = BorderStroke(1.dp, StatusCrimson.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = StatusCrimson)
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text("Retry", color = StatusCrimson)
                }
            }
        }
    }
}

/**
 * Custom animated 6-Month Confirmed Income Bar & Trend Chart using Compose Canvas.
 */
@Composable
fun SixMonthIncomeChart(
    points: List<MonthlyIncomePoint>,
    modifier: Modifier = Modifier
) {
    var selectedIdx by remember(points) { mutableIntStateOf(points.lastIndex.coerceAtLeast(0)) }
    val maxVal = remember(points) { (points.maxOfOrNull { it.amount } ?: 0.0).coerceAtLeast(100.0) }
    val animatedFractions = points.mapIndexed { idx, p ->
        animateFloatAsState(
            targetValue = (p.amount / maxVal).toFloat().coerceIn(0f, 1f),
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
            label = "bar_$idx"
        ).value
    }

    val selected = points.getOrNull(selectedIdx)
    IronCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("6-Month Income", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                Text(
                    "Confirmed paid cash, UPI & verified webhook revenue",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText
                )
            }
            if (selected != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PulseOrangeMuted,
                    border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(selected.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                        Text(
                            DateUtils.formatCurrency(selected.amount),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = PureWhite
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(164.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val chartHeight = size.height - 12.dp.toPx()
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.48f).coerceAtMost(38.dp.toPx())

            // Subtle horizontal guide lines
            for (i in 0..3) {
                val y = chartHeight * (i / 3f) + 6.dp.toPx()
                drawLine(
                    color = SteelBorderSubtle,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val linePath = Path()
            points.forEachIndexed { idx, _ ->
                val frac = animatedFractions[idx]
                val barH = (chartHeight * frac).coerceAtLeast(if (points[idx].amount > 0) 8.dp.toPx() else 3.dp.toPx())
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f
                val top = chartHeight - barH + 6.dp.toPx()
                val isSelected = idx == selectedIdx

                val brush = if (isSelected) {
                    Brush.verticalGradient(listOf(PulseOrangeBright, PulseOrange, PulseOrangeDeep))
                } else {
                    Brush.verticalGradient(listOf(PulseOrange.copy(alpha = 0.52f), PulseOrangeDeep.copy(alpha = 0.25f)))
                }
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                )

                val pt = Offset(centerX, top)
                if (idx == 0) linePath.moveTo(pt.x, pt.y) else linePath.lineTo(pt.x, pt.y)
            }

            if (points.size > 1 && points.any { it.amount > 0 }) {
                drawPath(
                    path = linePath,
                    color = PureWhite.copy(alpha = 0.5f),
                    style = Stroke(width = 1.6.dp.toPx())
                )
                points.forEachIndexed { idx, _ ->
                    val frac = animatedFractions[idx]
                    val barH = (chartHeight * frac).coerceAtLeast(if (points[idx].amount > 0) 8.dp.toPx() else 3.dp.toPx())
                    val centerX = slotWidth * idx + slotWidth / 2f
                    val top = chartHeight - barH + 6.dp.toPx()
                    drawCircle(
                        color = if (idx == selectedIdx) PulseOrangeBright else PureWhite,
                        radius = if (idx == selectedIdx) 4.dp.toPx() else 2.5.dp.toPx(),
                        center = Offset(centerX, top)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEachIndexed { idx, p ->
                val isSelected = idx == selectedIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedIdx = idx }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = p.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) PulseOrange else AshText,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/**
 * Zero-permission Android Photo Picker selector (Google Play compliant) with optional HTTPS URL entry.
 */
@Composable
fun PhotoPickerField(
    label: String,
    photoUrl: String,
    onPhotoUrlChange: (String) -> Unit,
    prefix: String = "photo"
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = ExportAndQrUtils.copyPickedPhotoLocally(context, uri, prefix)
            if (saved != null) onPhotoUrlChange(saved)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = AshText)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AvatarBadge(name = label, photoUrl = photoUrl.takeIf { it.isNotBlank() }, size = 56.dp)
            OutlinedButton(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, PulseOrange.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = PulseOrange, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Pick Photo", color = PureWhite)
            }
            if (photoUrl.isNotBlank()) {
                IconButton(onClick = { onPhotoUrlChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear photo", tint = AshText)
                }
            }
        }
        OutlinedTextField(
            value = photoUrl,
            onValueChange = onPhotoUrlChange,
            label = { Text("Or paste Image / Storage URL (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
fun MemberQrDialog(
    memberName: String,
    gymName: String,
    qrToken: String,
    expiryDate: String,
    onDismiss: () -> Unit
) {
    val qrBitmap = remember(qrToken) { ExportAndQrUtils.generateQrBitmap(qrToken, 540) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = {
            Column {
                Text("Member QR Pass", style = MaterialTheme.typography.headlineSmall, color = PureWhite)
                Text("$memberName • $gymName", style = MaterialTheme.typography.bodySmall, color = AshText)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White,
                    modifier = Modifier.size(232.dp)
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR check-in code for $memberName",
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        )
                    }
                }
                Text(
                    text = qrToken,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = PulseOrangeBright,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Valid through ${DateUtils.formatDisplayDate(expiryDate)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AshText
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text("Done")
            }
        }
    )
}

@Composable
fun PaymentReceiptDialog(
    gym: Gym,
    payment: Payment,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Payment Receipt", style = MaterialTheme.typography.headlineSmall, color = PureWhite)
                    Text(payment.receiptNo, style = MaterialTheme.typography.labelSmall, color = PulseOrangeBright)
                }
                PaymentStatusPill(payment.parsedStatus)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, SteelBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(gym.name, style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        Text(gym.address, style = MaterialTheme.typography.bodySmall, color = AshText)
                        HorizontalDivider(color = SteelBorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                        ReceiptLine("Member", payment.memberName)
                        ReceiptLine("Phone", payment.memberPhone)
                        ReceiptLine("Plan", payment.planName)
                        ReceiptLine("Date", DateUtils.formatDisplayDate(payment.paymentDate))
                        ReceiptLine("Method", payment.parsedMethod.label)
                        if (!payment.referenceNo.isNullOrBlank()) {
                            ReceiptLine("Reference / UTR", payment.referenceNo)
                        }
                        if (!payment.gatewayOrderId.isNullOrBlank()) {
                            ReceiptLine("Gateway Order", payment.gatewayOrderId)
                        }
                        if (payment.confirmedAt != null) {
                            ReceiptLine("Confirmed", DateUtils.formatTimestamp(payment.confirmedAt))
                        }
                        HorizontalDivider(color = SteelBorderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("TOTAL", style = MaterialTheme.typography.labelLarge, color = AshText)
                            Text(
                                DateUtils.formatCurrency(payment.amount),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = PulseOrange
                            )
                        }
                    }
                }
                if (payment.parsedStatus == PaymentStatus.UNVERIFIED) {
                    Text(
                        "Gateway payment is UNVERIFIED pending server webhook signature verification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusCyan
                    )
                } else if (payment.parsedStatus == PaymentStatus.PENDING_CONFIRMATION) {
                    Text(
                        "Not yet marked Paid. Owner must explicitly confirm receipt of funds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAmber
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    try {
                        ExportAndQrUtils.shareReceiptPdf(context, gym, payment)
                    } catch (e: Exception) {
                        onFeedback("Share failed: ${e.localizedMessage}")
                    }
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("PDF")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    try {
                        val file = ExportAndQrUtils.generateReceiptPdf(context, gym, payment)
                        ExportAndQrUtils.printPdfFile(context, file, "Receipt_${payment.receiptNo}")
                    } catch (e: Exception) {
                        onFeedback("Print failed: ${e.localizedMessage}")
                    }
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Print")
            }
        }
    )
}

@Composable
private fun ReceiptLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MutedText)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = PureWhite,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    body: String,
    confirmLabel: String,
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GraphiteCard,
        title = { Text(title, color = PureWhite, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(body, color = AshText, style = MaterialTheme.typography.bodyMedium) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = AshText) }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDestructive) StatusCrimson else PulseOrange,
                    contentColor = if (isDestructive) PureWhite else ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(confirmLabel)
            }
        }
    )
}

/**
 * Editable YYYY-MM-DD field paired with a native Material 3 DatePickerDialog button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsoDatePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        trailingIcon = {
            IconButton(onClick = { showPicker = true }) {
                Icon(
                    Icons.Rounded.CalendarToday,
                    contentDescription = "Pick $label",
                    tint = PulseOrange,
                    modifier = Modifier.size(18.dp)
                )
            }
        },
        modifier = modifier.then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    )

    if (showPicker) {
        val initialMillis = remember(value) { DateUtils.utcMillisFromIso(value) }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            colors = DatePickerDefaults.colors(containerColor = GraphiteCard),
            confirmButton = {
                Button(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onValueChange(DateUtils.isoFromUtcMillis(millis))
                        }
                        showPicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text("Cancel", color = AshText)
                }
            }
        ) {
            DatePicker(
                state = pickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = GraphiteCard,
                    selectedDayContainerColor = PulseOrange,
                    selectedDayContentColor = ObsidianBlack,
                    todayDateBorderColor = PulseOrange,
                    todayContentColor = PulseOrangeBright
                )
            )
        }
    }
}
