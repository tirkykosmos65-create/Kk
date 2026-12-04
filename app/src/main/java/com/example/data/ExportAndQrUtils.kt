package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

object ExportAndQrUtils {

    /**
     * Generates a scannable ISO QR code Bitmap for a member check-in token.
     */
    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 2,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(sizePx * sizePx)
            val dark = Color.parseColor("#0D0D10")
            val light = Color.WHITE
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix.get(x, y)) dark else light
                }
            }
            bitmap.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Copies a zero-permission Photo Picker image URI into app-local filesDir/media/
     * resized cleanly so it remains displayable across sessions without storage permissions.
     */
    fun copyPickedPhotoLocally(context: Context, sourceUri: Uri, prefix: String = "photo"): String? {
        return try {
            val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
            val outFile = File(mediaDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                val raw = BitmapFactory.decodeStream(input) ?: return null
                val maxDim = 480
                val scale = minOf(maxDim.toFloat() / raw.width, maxDim.toFloat() / raw.height, 1f)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        raw,
                        (raw.width * scale).toInt().coerceAtLeast(1),
                        (raw.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else raw
                FileOutputStream(outFile).use { fos ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
                }
                if (scaled !== raw) scaled.recycle()
                raw.recycle()
            }
            Uri.fromFile(outFile).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun exportDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    /**
     * Builds a styled printable PDF payment receipt.
     */
    fun generateReceiptPdf(context: Context, gym: Gym, payment: Payment): File {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val bgHeader = Paint().apply { color = Color.parseColor("#0D0D10") }
        val accentPaint = Paint().apply { color = Color.parseColor("#FF6A00") }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#D1D1DA")
            textSize = 11f
            isAntiAlias = true
        }
        val labelPaint = Paint().apply {
            color = Color.parseColor("#555562")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val valuePaint = Paint().apply {
            color = Color.parseColor("#111115")
            textSize = 13f
            isAntiAlias = true
        }
        val amountPaint = Paint().apply {
            color = Color.parseColor("#FF6A00")
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E4E4EC")
            strokeWidth = 1.2f
        }

        // Header block
        canvas.drawRect(0f, 0f, 595f, 150f, bgHeader)
        canvas.drawRect(0f, 144f, 595f, 150f, accentPaint)
        canvas.drawText(gym.name.uppercase(), 44f, 62f, titlePaint)
        canvas.drawText(gym.address, 44f, 88f, subtitlePaint)
        canvas.drawText("Phone: ${gym.phone}  |  ${gym.ownerEmail}", 44f, 108f, subtitlePaint)
        canvas.drawText("OFFICIAL PAYMENT RECEIPT", 44f, 132f, subtitlePaint.apply {
            color = Color.parseColor("#FF8533")
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        })

        var y = 200f
        fun drawRow(label: String, value: String) {
            canvas.drawText(label, 44f, y, labelPaint)
            canvas.drawText(value, 240f, y, valuePaint)
            y += 14f
            canvas.drawLine(44f, y, 551f, y, linePaint)
            y += 28f
        }

        drawRow("RECEIPT NUMBER", payment.receiptNo)
        drawRow("PAYMENT DATE", DateUtils.formatDisplayDate(payment.paymentDate))
        drawRow("MEMBER NAME", payment.memberName)
        drawRow("MEMBER PHONE", payment.memberPhone)
        drawRow("PLAN", payment.planName)
        drawRow("PAYMENT METHOD", payment.parsedMethod.label.uppercase())
        drawRow("VERIFICATION STATUS", payment.parsedStatus.label.uppercase())
        if (!payment.referenceNo.isNullOrBlank()) {
            drawRow("REFERENCE / UTR", payment.referenceNo)
        }
        if (!payment.gatewayOrderId.isNullOrBlank()) {
            drawRow("GATEWAY ORDER ID", payment.gatewayOrderId)
        }
        if (payment.confirmedAt != null) {
            drawRow("CONFIRMED AT", DateUtils.formatTimestamp(payment.confirmedAt))
        }

        y += 16f
        val boxPaint = Paint().apply { color = Color.parseColor("#FFF4EC") }
        canvas.drawRect(44f, y, 551f, y + 84f, boxPaint)
        canvas.drawRect(44f, y, 50f, y + 84f, accentPaint)
        canvas.drawText("TOTAL AMOUNT", 68f, y + 32f, labelPaint)
        canvas.drawText(DateUtils.formatCurrency(payment.amount), 68f, y + 66f, amountPaint)

        y += 120f
        if (!payment.notes.isNullOrBlank()) {
            canvas.drawText("NOTES", 44f, y, labelPaint)
            y += 20f
            canvas.drawText(payment.notes, 44f, y, valuePaint)
            y += 30f
        }

        val footerPaint = Paint().apply {
            color = Color.parseColor("#7A7A88")
            textSize = 10f
            isAntiAlias = true
        }
        val verifyNote = when (payment.parsedStatus) {
            PaymentStatus.PAID -> "Payment confirmed and recorded in IronPulse."
            PaymentStatus.UNVERIFIED -> "NOTICE: Unverified online gateway payment awaiting server webhook signature."
            PaymentStatus.PENDING_CONFIRMATION -> "NOTICE: Pending owner confirmation of receipt. Not yet marked paid."
            else -> "Status: ${payment.parsedStatus.label}"
        }
        canvas.drawText(verifyNote, 44f, 780f, footerPaint)
        canvas.drawText("Generated on ${DateUtils.formatDisplayDate(DateUtils.todayIso())} via IronPulse", 44f, 800f, footerPaint)

        doc.finishPage(page)
        val outFile = File(exportDir(context), "receipt_${payment.receiptNo}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun printPdfFile(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    fun shareReceiptPdf(context: Context, gym: Gym, payment: Payment) {
        val file = generateReceiptPdf(context, gym, payment)
        shareFile(context, file, "application/pdf", "Share Payment Receipt")
    }

    /**
     * Builds a comprehensive multi-page-safe Gym Business Report PDF.
     */
    fun buildReportPdf(
        context: Context,
        gym: Gym,
        members: List<Member>,
        payments: List<Payment>,
        attendance: List<AttendanceRecord>,
        trainers: List<Trainer> = emptyList(),
        periodLabel: String,
        periodIncome: Double
    ): File {
        val today = DateUtils.todayIso()
        val monthKey = DateUtils.currentMonthKey()
        val activeCount = members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE }
        val expiredCount = members.count { it.effectiveStatus(today) == MemberStatus.EXPIRED }
        val pendingFeesTotal = members.sumOf { it.pendingFees }
        val paidPayments = payments.filter { it.parsedStatus == PaymentStatus.PAID }
        val cashTotal = paidPayments.filter { it.parsedMethod == PaymentMethod.CASH }.sumOf { it.amount }
        val upiTotal = paidPayments.filter { it.parsedMethod == PaymentMethod.UPI }.sumOf { it.amount }
        val gwTotal = paidPayments.filter { it.parsedMethod == PaymentMethod.GATEWAY }.sumOf { it.amount }
        val monthAttendance = attendance.count { it.date.startsWith(monthKey) }
        val activePayroll = trainers.filter { it.active }.sumOf { it.salary }

        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
        var canvas = page.canvas

        val headerBg = Paint().apply { color = Color.parseColor("#0D0D10") }
        val orange = Paint().apply { color = Color.parseColor("#FF6A00") }
        val h1 = Paint().apply {
            color = Color.WHITE; textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true
        }
        val h2 = Paint().apply {
            color = Color.parseColor("#111115"); textSize = 13.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true
        }
        val sub = Paint().apply { color = Color.parseColor("#C7C7D4"); textSize = 10.5f; isAntiAlias = true }
        val body = Paint().apply { color = Color.parseColor("#22222A"); textSize = 10f; isAntiAlias = true }
        val boldBody = Paint().apply {
            color = Color.parseColor("#111115"); textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); isAntiAlias = true
        }
        val line = Paint().apply { color = Color.parseColor("#DFDFE7"); strokeWidth = 1f }
        val footerPaint = Paint().apply { color = Color.parseColor("#7A7A88"); textSize = 9.5f; isAntiAlias = true }

        fun drawFooter() {
            canvas.drawText(
                "${gym.name} • Generated ${DateUtils.formatDisplayDate(today)} • Page $pageNum",
                40f, 820f, footerPaint
            )
        }

        var y = 148f
        fun ensureSpace(needed: Float) {
            if (y + needed > 792f) {
                drawFooter()
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
                canvas = page.canvas
                canvas.drawRect(0f, 0f, 595f, 44f, headerBg)
                canvas.drawRect(0f, 41f, 595f, 44f, orange)
                canvas.drawText("${gym.name} — Business Report (cont.)", 40f, 27f, sub)
                y = 72f
            }
        }

        canvas.drawRect(0f, 0f, 595f, 118f, headerBg)
        canvas.drawRect(0f, 113f, 595f, 118f, orange)
        canvas.drawText("${gym.name} — Business Report", 40f, 52f, h1)
        canvas.drawText("Period: $periodLabel  |  Generated: ${DateUtils.formatDisplayDate(today)}", 40f, 78f, sub)
        canvas.drawText("${gym.address.take(64)}  |  ${gym.phone}", 40f, 98f, sub)

        canvas.drawText("Executive Summary", 40f, y, h2)
        y += 20f
        val stats = listOf(
            "Confirmed Income ($periodLabel)" to DateUtils.formatCurrency(periodIncome),
            "All-Time Confirmed (Cash / UPI / Gateway)" to "${DateUtils.formatCurrency(cashTotal)} / ${DateUtils.formatCurrency(upiTotal)} / ${DateUtils.formatCurrency(gwTotal)}",
            "Total Pending Dues" to "${DateUtils.formatCurrency(pendingFeesTotal)} (${members.count { it.pendingFees > 0 }} members)",
            "Members (Total / Active / Expired)" to "${members.size} / $activeCount / $expiredCount",
            "Attendance (This Month / All-Time)" to "$monthAttendance / ${attendance.size} check-ins",
            "Active Trainer Payroll" to "${DateUtils.formatCurrency(activePayroll)}/mo (${trainers.count { it.active }} coaches)"
        )
        stats.forEach { (k, v) ->
            canvas.drawText(k, 40f, y, body)
            canvas.drawText(v, 310f, y, boldBody)
            y += 9f
            canvas.drawLine(40f, y, 555f, y, line)
            y += 17f
        }

        y += 12f
        ensureSpace(70f)
        canvas.drawText("Payments Ledger (${payments.size} total, showing up to 40)", 40f, y, h2)
        y += 18f
        canvas.drawText("Date", 40f, y, boldBody)
        canvas.drawText("Member", 112f, y, boldBody)
        canvas.drawText("Method", 275f, y, boldBody)
        canvas.drawText("Status", 345f, y, boldBody)
        canvas.drawText("Amount", 475f, y, boldBody)
        y += 7f
        canvas.drawLine(40f, y, 555f, y, orange)
        y += 15f

        payments.take(40).forEach { p ->
            ensureSpace(20f)
            canvas.drawText(p.paymentDate, 40f, y, body)
            canvas.drawText(p.memberName.take(24), 112f, y, body)
            canvas.drawText(p.parsedMethod.label, 275f, y, body)
            canvas.drawText(p.status.replace("_", " ").take(18), 345f, y, body)
            canvas.drawText(DateUtils.formatCurrency(p.amount), 475f, y, boldBody)
            y += 16f
        }

        val pendingList = members.filter { it.pendingFees > 0.0 }.sortedByDescending { it.pendingFees }
        if (pendingList.isNotEmpty()) {
            y += 16f
            ensureSpace(50f)
            canvas.drawText("Members with Pending Dues (${pendingList.size})", 40f, y, h2)
            y += 18f
            pendingList.take(30).forEach { m ->
                ensureSpace(18f)
                canvas.drawText("${m.name.take(26)} (${m.phone})", 40f, y, body)
                canvas.drawText("Exp: ${m.expiryDate}", 320f, y, body)
                canvas.drawText(DateUtils.formatCurrency(m.pendingFees), 475f, y, boldBody)
                y += 16f
            }
        }

        val renewals = members.filter { DateUtils.daysBetween(today, it.expiryDate) in -14..14 }.sortedBy { it.expiryDate }
        if (renewals.isNotEmpty()) {
            y += 16f
            ensureSpace(50f)
            canvas.drawText("Renewals Window (-14 to +14 days: ${renewals.size})", 40f, y, h2)
            y += 18f
            renewals.take(30).forEach { m ->
                ensureSpace(18f)
                val diff = DateUtils.daysBetween(today, m.expiryDate)
                val tag = if (diff < 0) "${-diff}d overdue" else if (diff == 0) "Today" else "In ${diff}d"
                canvas.drawText("${m.name.take(26)} (${m.planName.take(18)})", 40f, y, body)
                canvas.drawText(m.expiryDate, 360f, y, body)
                canvas.drawText(tag, 475f, y, boldBody)
                y += 16f
            }
        }

        drawFooter()
        doc.finishPage(page)
        val outFile = File(exportDir(context), "ironpulse_report_${today}.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        return outFile
    }

    fun exportReportPdf(
        context: Context,
        gym: Gym,
        members: List<Member>,
        payments: List<Payment>,
        attendance: List<AttendanceRecord>,
        trainers: List<Trainer> = emptyList(),
        periodLabel: String,
        periodIncome: Double
    ): File {
        val outFile = buildReportPdf(context, gym, members, payments, attendance, trainers, periodLabel, periodIncome)
        shareFile(context, outFile, "application/pdf", "Export Report PDF")
        return outFile
    }

    /**
     * Generates and shares a genuine Excel-compatible SpreadsheetML (.xls) workbook with
     * separate sheets for Summary, Members, Payments, Attendance, Renewals, and Trainers.
     */
    fun exportReportExcel(
        context: Context,
        gym: Gym,
        members: List<Member>,
        payments: List<Payment>,
        attendance: List<AttendanceRecord>,
        trainers: List<Trainer> = emptyList()
    ): File {
        fun esc(raw: String): String = raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        fun cell(v: String, isNum: Boolean = false): String =
            if (isNum) "<Cell><Data ss:Type=\"Number\">${esc(v)}</Data></Cell>"
            else "<Cell><Data ss:Type=\"String\">${esc(v)}</Data></Cell>"

        fun row(cells: List<String>): String = "<Row>${cells.joinToString("")}</Row>"

        val today = DateUtils.todayIso()
        val monthKey = DateUtils.currentMonthKey()
        val yearKey = DateUtils.currentYearKey()
        val paid = payments.filter { it.parsedStatus == PaymentStatus.PAID }
        val activeCount = members.count { it.effectiveStatus(today) == MemberStatus.ACTIVE }
        val expiredCount = members.count { it.effectiveStatus(today) == MemberStatus.EXPIRED }
        val renewals = members.filter { DateUtils.daysBetween(today, it.expiryDate) in -14..14 }.sortedBy { it.expiryDate }

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")

        // Sheet 1: Summary
        sb.appendLine("""<Worksheet ss:Name="Summary"><Table>""")
        sb.appendLine(row(listOf(cell("Metric"), cell("Value"))))
        sb.appendLine(row(listOf(cell("Gym Name"), cell(gym.name))))
        sb.appendLine(row(listOf(cell("Generated Date"), cell(today))))
        sb.appendLine(row(listOf(cell("Total Members"), cell(members.size.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Active Members"), cell(activeCount.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Expired Members"), cell(expiredCount.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Daily Confirmed Income ($today)"), cell(paid.filter { it.paymentDate == today }.sumOf { it.amount }.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Monthly Confirmed Income ($monthKey)"), cell(paid.filter { it.paymentDate.startsWith(monthKey) }.sumOf { it.amount }.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Yearly Confirmed Income ($yearKey)"), cell(paid.filter { it.paymentDate.startsWith(yearKey) }.sumOf { it.amount }.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Total Pending Dues"), cell(members.sumOf { it.pendingFees }.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Monthly Attendance Check-Ins"), cell(attendance.count { it.date.startsWith(monthKey) }.toString(), isNum = true))))
        sb.appendLine(row(listOf(cell("Active Trainer Monthly Payroll"), cell(trainers.filter { it.active }.sumOf { it.salary }.toString(), isNum = true))))
        sb.appendLine("""</Table></Worksheet>""")

        // Sheet 2: Members
        sb.appendLine("""<Worksheet ss:Name="Members"><Table>""")
        sb.appendLine(row(listOf("Name", "Phone", "Email", "Address", "Joining Date", "Plan", "Plan Price", "Start Date", "Expiry Date", "Status", "Pending Fees", "Workout").map { cell(it) }))
        members.forEach { m ->
            sb.appendLine(
                row(
                    listOf(
                        cell(m.name), cell(m.phone), cell(m.email.orEmpty()), cell(m.address),
                        cell(m.joiningDate), cell(m.planName), cell(m.planPrice.toString(), isNum = true),
                        cell(m.startDate), cell(m.expiryDate), cell(m.effectiveStatus(today).label),
                        cell(m.pendingFees.toString(), isNum = true), cell(m.assignedWorkoutTitle.orEmpty())
                    )
                )
            )
        }
        sb.appendLine("""</Table></Worksheet>""")

        // Sheet 3: Payments
        sb.appendLine("""<Worksheet ss:Name="Payments"><Table>""")
        sb.appendLine(row(listOf("Receipt No", "Date", "Member", "Phone", "Plan", "Method", "Status", "Amount", "Reference", "Gateway Order").map { cell(it) }))
        payments.forEach { p ->
            sb.appendLine(
                row(
                    listOf(
                        cell(p.receiptNo), cell(p.paymentDate), cell(p.memberName),
                        cell(p.memberPhone), cell(p.planName), cell(p.parsedMethod.label),
                        cell(p.parsedStatus.label), cell(p.amount.toString(), isNum = true),
                        cell(p.referenceNo.orEmpty()), cell(p.gatewayOrderId.orEmpty())
                    )
                )
            )
        }
        sb.appendLine("""</Table></Worksheet>""")

        // Sheet 4: Attendance
        sb.appendLine("""<Worksheet ss:Name="Attendance"><Table>""")
        sb.appendLine(row(listOf("Date", "Member", "Check-In Method").map { cell(it) }))
        attendance.forEach { a ->
            sb.appendLine(row(listOf(cell(a.date), cell(a.memberName), cell(a.checkInMethod.uppercase()))))
        }
        sb.appendLine("""</Table></Worksheet>""")

        // Sheet 5: Renewals
        sb.appendLine("""<Worksheet ss:Name="Renewals"><Table>""")
        sb.appendLine(row(listOf("Member", "Phone", "Plan", "Expiry Date", "Days Remaining", "Pending Fees").map { cell(it) }))
        renewals.forEach { m ->
            val diff = DateUtils.daysBetween(today, m.expiryDate)
            sb.appendLine(
                row(
                    listOf(
                        cell(m.name), cell(m.phone), cell(m.planName), cell(m.expiryDate),
                        cell(diff.toString(), isNum = true), cell(m.pendingFees.toString(), isNum = true)
                    )
                )
            )
        }
        sb.appendLine("""</Table></Worksheet>""")

        // Sheet 6: Trainers
        sb.appendLine("""<Worksheet ss:Name="Trainers"><Table>""")
        sb.appendLine(row(listOf("Name", "Phone", "Email", "Specialty", "Monthly Salary", "Schedule", "Status").map { cell(it) }))
        trainers.forEach { t ->
            sb.appendLine(
                row(
                    listOf(
                        cell(t.name), cell(t.phone), cell(t.email.orEmpty()), cell(t.specialty),
                        cell(t.salary.toString(), isNum = true), cell(t.schedule),
                        cell(if (t.active) "Active" else "Off")
                    )
                )
            )
        }
        sb.appendLine("""</Table></Worksheet>""")
        sb.appendLine("""</Workbook>""")

        val safeGym = gym.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24).ifBlank { "gym" }
        val file = File(exportDir(context), "ironpulse_${safeGym}_${today}.xls")
        file.writeText(sb.toString(), Charsets.UTF_8)
        shareFile(context, file, "application/vnd.ms-excel", "Export Excel Workbook")
        return file
    }
}
