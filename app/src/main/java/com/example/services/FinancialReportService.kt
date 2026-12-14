package com.example.services

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.OfflinePosVault
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.PermanentVendor
import com.example.data.PrinterPaperSize
import com.example.data.StaffMember
import com.example.data.VendorPaymentMethod
import com.example.data.currentMonthKey
import com.example.data.formatPkr
import com.example.data.todayDateKey
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

enum class ReportPeriod(val displayLabel: String) {
    DAILY("Daily Report"),
    MONTHLY("Monthly Report")
}

data class MonthlyTrendPoint(
    val label: String,
    val salesPkr: Long,
    val expensesPkr: Long
) {
    val profitPkr: Long get() = salesPkr - expensesPkr
}

data class VendorExpenseSummary(
    val vendorName: String,
    val vendorPhone: String,
    val entryCount: Int,
    val totalAmountPkr: Long,
    val creditPendingPkr: Long,
    val vendorAddress: String = "",
    val vendorBankDetails: String = "",
    val paymentMethodsSummary: String = ""
)

data class FinancialReportSnapshot(
    val period: ReportPeriod,
    val periodKey: String,
    val grossSalesPkr: Long,
    val totalExpensesPkr: Long,
    val netProfitPkr: Long,
    val deliveredOrderCount: Int,
    val activeOrderCount: Int,
    val averageTicketPkr: Long,
    val expensesByCategory: Map<ExpenseCategory, Long>,
    val vendorSummary: List<VendorExpenseSummary>,
    val totalVendorCreditPendingPkr: Long,
    val filteredOrders: List<OrderRecord>,
    val filteredExpenses: List<ExpenseEntry>,
    val staffList: List<StaffMember>,
    val expensesByPaymentMethod: Map<VendorPaymentMethod, Long> = emptyMap(),
    val permanentVendors: List<PermanentVendor> = emptyList()
)

object FinancialReportService {

    fun buildSnapshot(
        period: ReportPeriod,
        orders: List<OrderRecord>,
        expenses: List<ExpenseEntry>,
        staff: List<StaffMember>,
        permanentVendors: List<PermanentVendor> = emptyList()
    ): FinancialReportSnapshot {
        val key = if (period == ReportPeriod.DAILY) todayDateKey() else currentMonthKey()
        val matchingOrders = orders.filter {
            if (period == ReportPeriod.DAILY) it.dateKey == key else it.monthKey == key
        }
        val delivered = matchingOrders.filter { it.status == OrderStatus.DELIVERED.name }
        val active = matchingOrders.filter {
            it.status != OrderStatus.DELIVERED.name && it.status != OrderStatus.CANCELLED.name
        }
        val matchingExpenses = expenses.filter {
            if (period == ReportPeriod.DAILY) it.dateKey == key else it.monthKey == key
        }
        val grossSales = delivered.sumOf { it.totalPkr }
        val totalExpenses = matchingExpenses.sumOf { it.amountPkr }
        val netProfit = grossSales - totalExpenses
        val avgTicket = if (delivered.isNotEmpty()) grossSales / delivered.size else 0L
        val byCat = ExpenseCategory.entries.associateWith { cat ->
            matchingExpenses.filter { it.category == cat.name }.sumOf { it.amountPkr }
        }
        val byPaymentMethod = VendorPaymentMethod.entries.associateWith { method ->
            matchingExpenses
                .filter { VendorPaymentMethod.fromRaw(it.paymentMethod) == method }
                .sumOf { it.amountPkr }
        }

        val vendorById = permanentVendors.associateBy { it.id }
        val vendorByName = permanentVendors.associateBy { it.vendorName.trim().lowercase() }

        val vendorGroups = matchingExpenses
            .groupBy { it.vendorName.trim().ifBlank { "General / Walk-In Supplier" } }
            .map { (vName, list) ->
                val matchedPermanent = list.firstNotNullOfOrNull { exp ->
                    vendorById[exp.vendorId] ?: vendorByName[vName.trim().lowercase()]
                }
                val phone = list.firstOrNull { it.vendorPhone.isNotBlank() }?.vendorPhone
                    ?: matchedPermanent?.phone.orEmpty()
                val address = list.firstOrNull { it.vendorAddress.isNotBlank() }?.vendorAddress
                    ?: matchedPermanent?.address.orEmpty()
                val bankInfo = list.firstOrNull { it.vendorBankDetails.isNotBlank() }?.vendorBankDetails
                    ?: matchedPermanent?.formattedBankSummary().orEmpty()
                val methodsUsed = list
                    .map { VendorPaymentMethod.fromRaw(it.paymentMethod).displayLabel }
                    .distinct()
                    .joinToString(", ")
                val creditPending = list
                    .filter { it.paymentStatus == "CREDIT" || it.paymentStatus == "PARTIAL" }
                    .sumOf { it.amountPkr }
                VendorExpenseSummary(
                    vendorName = vName,
                    vendorPhone = phone,
                    entryCount = list.size,
                    totalAmountPkr = list.sumOf { it.amountPkr },
                    creditPendingPkr = creditPending,
                    vendorAddress = address,
                    vendorBankDetails = bankInfo,
                    paymentMethodsSummary = methodsUsed
                )
            }
            .sortedByDescending { it.totalAmountPkr }

        val totalCreditPending = vendorGroups.sumOf { it.creditPendingPkr }

        return FinancialReportSnapshot(
            period = period,
            periodKey = key,
            grossSalesPkr = grossSales,
            totalExpensesPkr = totalExpenses,
            netProfitPkr = netProfit,
            deliveredOrderCount = delivered.size,
            activeOrderCount = active.size,
            averageTicketPkr = avgTicket,
            expensesByCategory = byCat,
            vendorSummary = vendorGroups,
            totalVendorCreditPendingPkr = totalCreditPending,
            filteredOrders = matchingOrders,
            filteredExpenses = matchingExpenses,
            staffList = staff,
            expensesByPaymentMethod = byPaymentMethod,
            permanentVendors = permanentVendors
        )
    }

    fun buildMonthlyTrends(orders: List<OrderRecord>, expenses: List<ExpenseEntry>): List<MonthlyTrendPoint> {
        val keys = (orders.map { it.monthKey } + expenses.map { it.monthKey } + currentMonthKey())
            .filter { it.length == 7 }
            .distinct()
            .sorted()
            .takeLast(6)

        return keys.map { month ->
            val sales = orders
                .filter { it.monthKey == month && it.status == OrderStatus.DELIVERED.name }
                .sumOf { it.totalPkr }
            val exp = expenses
                .filter { it.monthKey == month }
                .sumOf { it.amountPkr }
            MonthlyTrendPoint(label = month.takeLast(2) + "/" + month.substring(2, 4), salesPkr = sales, expensesPkr = exp)
        }
    }

    fun writePdfReport(snapshot: FinancialReportSnapshot, outputStream: OutputStream) {
        val doc = createPdfDocument(snapshot)
        try {
            doc.writeTo(outputStream)
        } finally {
            doc.close()
        }
    }

    fun writeExcelWorkbook(snapshot: FinancialReportSnapshot, outputStream: OutputStream) {
        val xml = buildExcelSpreadsheetXml(snapshot)
        outputStream.write(xml.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun shareReportFile(context: Context, snapshot: FinancialReportSnapshot, isPdf: Boolean) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val ext = if (isPdf) "pdf" else "xls"
        val mime = if (isPdf) "application/pdf" else "application/vnd.ms-excel"
        val fileName = "OakAndSmoke_${snapshot.period.name.lowercase()}_${snapshot.periodKey}.$ext"
        val outFile = File(reportsDir, fileName)
        FileOutputStream(outFile).use { fos ->
            if (isPdf) writePdfReport(snapshot, fos) else writeExcelWorkbook(snapshot, fos)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Oak & Smoke Restaurant Hasilpur - ${snapshot.period.displayLabel} (${snapshot.periodKey})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share ${if (isPdf) "PDF" else "Excel"} Report"))
    }

    fun printFinancialReport(
        context: Context,
        snapshot: FinancialReportSnapshot,
        paperSizeOverride: PrinterPaperSize? = null
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val paperSize = paperSizeOverride ?: OfflinePosVault.loadPrinterPaperSize(context)
        val jobName = "Oak & Smoke ${snapshot.period.displayLabel} (${snapshot.periodKey}) [${paperSize.shortLabel}]"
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
                val info = PrintDocumentInfo.Builder("oak_smoke_${snapshot.periodKey}_${paperSize.shortLabel}.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val doc = if (paperSize.isThermalRoll) {
                    createThermalPdfDocument(snapshot, paperSize)
                } else {
                    createPdfDocument(snapshot, paperSize)
                }
                try {
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        doc.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage ?: "Print failed")
                } finally {
                    doc.close()
                }
            }
        }
        printManager.print(
            jobName,
            adapter,
            PrintAttributes.Builder()
                .setMediaSize(OrderPrintService.resolvePrintMediaSize(paperSize))
                .setColorMode(
                    if (paperSize.isThermalRoll) PrintAttributes.COLOR_MODE_MONOCHROME
                    else PrintAttributes.COLOR_MODE_COLOR
                )
                .build()
        )
    }

    private fun createThermalPdfDocument(
        snapshot: FinancialReportSnapshot,
        paperSize: PrinterPaperSize
    ): PdfDocument {
        val doc = PdfDocument()
        val pageWidth = paperSize.pdfWidthPt
        val pageHeight = paperSize.pdfHeightPt
        val isCompact = paperSize == PrinterPaperSize.THERMAL_58MM
        val margin = if (isCompact) 7f else 10f
        val rightX = pageWidth - margin

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isCompact) 10.5f else 12f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isCompact) 7.8f else 8.8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val boldRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isCompact) 7.8f else 8.8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isCompact) 7.2f else 8.2f
            typeface = Typeface.MONOSPACE
        }
        val bodyRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (isCompact) 7.2f else 8.2f
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.RIGHT
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 0.8f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas
        var y = 18f

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 16f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 18f
            }
        }

        fun drawRow(left: String, right: String, bold: Boolean = false) {
            ensureSpace(12f)
            canvas.drawText(left, margin, y, if (bold) boldPaint else bodyPaint)
            canvas.drawText(right, rightX, y, if (bold) boldRight else bodyRight)
            y += if (isCompact) 10.5f else 11.5f
        }

        val cx = pageWidth / 2f
        canvas.drawText("OAK & SMOKE HASILPUR", cx, y, titlePaint)
        y += 11f
        canvas.drawText("${snapshot.period.displayLabel} (${paperSize.shortLabel})", cx, y, bodyPaint.apply { textAlign = Paint.Align.CENTER })
        bodyPaint.textAlign = Paint.Align.LEFT
        y += 10f
        canvas.drawText("Period: ${snapshot.periodKey}", margin, y, bodyPaint)
        y += 7f
        canvas.drawLine(margin, y, rightX, y, linePaint)
        y += 11f

        drawRow("Delivered Orders:", "${snapshot.deliveredOrderCount}")
        drawRow("Gross Sales:", formatPkr(snapshot.grossSalesPkr))
        drawRow("Total Expenses:", formatPkr(snapshot.totalExpensesPkr))
        canvas.drawLine(margin, y - 3f, rightX, y - 3f, linePaint)
        y += 6f
        drawRow("NET PROFIT:", formatPkr(snapshot.netProfitPkr), bold = true)
        canvas.drawLine(margin, y - 3f, rightX, y - 3f, linePaint)
        y += 8f

        val nonZeroCats = snapshot.expensesByCategory.filter { it.value > 0L }
        if (nonZeroCats.isNotEmpty()) {
            ensureSpace(16f)
            canvas.drawText("EXPENSES BY CATEGORY", margin, y, boldPaint)
            y += 11f
            nonZeroCats.forEach { (cat, amt) ->
                drawRow(cat.displayLabel.take(if (isCompact) 16 else 22), formatPkr(amt))
            }
            canvas.drawLine(margin, y - 3f, rightX, y - 3f, linePaint)
            y += 8f
        }

        if (snapshot.filteredExpenses.isNotEmpty()) {
            ensureSpace(16f)
            canvas.drawText("DAILY EXPENSES (${snapshot.filteredExpenses.size})", margin, y, boldPaint)
            y += 11f
            snapshot.filteredExpenses.take(30).forEach { exp ->
                val maxTitle = if (isCompact) 16 else 22
                drawRow(exp.title.take(maxTitle), formatPkr(exp.amountPkr), bold = true)
                val vMeta = buildList {
                    if (exp.vendorName.isNotBlank()) add(exp.vendorName.take(16))
                    add(VendorPaymentMethod.fromRaw(exp.paymentMethod).displayLabel)
                }.joinToString(" | ")
                if (vMeta.isNotBlank()) {
                    ensureSpace(10f)
                    canvas.drawText("  $vMeta", margin, y, bodyPaint)
                    y += 9.5f
                }
            }
        }
        doc.finishPage(page)
        return doc
    }

    private fun createPdfDocument(
        snapshot: FinancialReportSnapshot,
        paperSize: PrinterPaperSize = PrinterPaperSize.ISO_A4
    ): PdfDocument {
        val doc = PdfDocument()
        val isA5 = paperSize == PrinterPaperSize.ISO_A5
        val pageW = if (isA5) 420 else 595
        val pageH = if (isA5) 595 else 842
        val scale = if (isA5) 420f / 595f else 1f

        val headerBg = Paint().apply { color = Color.parseColor("#1C1714") }
        val accentPaint = Paint().apply { color = Color.parseColor("#E69445") }
        val titlePaint = Paint().apply {
            color = Color.parseColor("#F6EFE6")
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#E69445")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#1C1714")
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#2B2420")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#5C4F46")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
        val monoPaint = Paint().apply {
            color = Color.parseColor("#1C1714")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D9CEC4")
            strokeWidth = 1f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas: Canvas = page.canvas.apply { if (scale != 1f) scale(scale, scale) }

        fun drawBrandedHeader(c: Canvas, subLabel: String) {
            c.drawRect(0f, 0f, 595f, 82f, headerBg)
            c.drawRect(0f, 78f, 595f, 82f, accentPaint)
            c.drawText("OAK & SMOKE RESTAURANT HASILPUR", 36f, 38f, titlePaint)
            c.drawText(subLabel, 36f, 60f, subtitlePaint)
        }

        var y = 108f
        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > 805f) {
                doc.finishPage(page)
                pageNum += 1
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas.apply { if (scale != 1f) scale(scale, scale) }
                drawBrandedHeader(
                    canvas,
                    "${snapshot.period.displayLabel.uppercase()} · ${snapshot.periodKey} · PAGE $pageNum"
                )
                y = 108f
            }
        }

        drawBrandedHeader(
            canvas,
            "${snapshot.period.displayLabel.uppercase()}  |  PERIOD: ${snapshot.periodKey}  |  CURRENCY: PKR"
        )

        canvas.drawText("FINANCIAL SUMMARY", 36f, y, sectionPaint)
        y += 18f
        canvas.drawText("Gross COD Sales (Delivered):", 36f, y, bodyPaint)
        canvas.drawText(formatPkr(snapshot.grossSalesPkr), 330f, y, monoPaint)
        y += 15f
        canvas.drawText("Total Operating Expenses:", 36f, y, bodyPaint)
        canvas.drawText(formatPkr(snapshot.totalExpensesPkr), 330f, y, monoPaint)
        y += 15f
        if (snapshot.totalVendorCreditPendingPkr > 0L) {
            canvas.drawText("Vendor Credit Pending:", 36f, y, bodyPaint)
            canvas.drawText(formatPkr(snapshot.totalVendorCreditPendingPkr), 330f, y, monoPaint)
            y += 15f
        }
        canvas.drawText("Net Profit / (Loss):", 36f, y, sectionPaint)
        canvas.drawText(formatPkr(snapshot.netProfitPkr), 330f, y, monoPaint)
        y += 15f
        canvas.drawText("Delivered Orders / Avg Ticket:", 36f, y, bodyPaint)
        canvas.drawText("${snapshot.deliveredOrderCount} orders (${formatPkr(snapshot.averageTicketPkr)} avg)", 330f, y, monoPaint)

        y += 14f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 20f

        // Two-column compact summary: Category (left) + Payment Methods to Vendor (right)
        canvas.drawText("EXPENSES BY CATEGORY", 36f, y, sectionPaint)
        canvas.drawText("EXPENSES BY PAYMENT METHOD", 310f, y, sectionPaint)
        y += 16f
        val catRows = snapshot.expensesByCategory.entries.toList()
        val payRows = snapshot.expensesByPaymentMethod.entries.filter { it.value > 0L }.ifEmpty {
            snapshot.expensesByPaymentMethod.entries.take(4)
        }
        val maxSideRows = maxOf(catRows.size, payRows.size)
        for (idx in 0 until maxSideRows) {
            if (idx < catRows.size) {
                val (cat, total) = catRows[idx]
                canvas.drawText(cat.displayLabel.take(22), 36f, y, bodyPaint)
                canvas.drawText(formatPkr(total), 205f, y, monoPaint)
            }
            if (idx < payRows.size) {
                val (method, total) = payRows[idx]
                canvas.drawText(method.displayLabel.take(22), 310f, y, bodyPaint)
                canvas.drawText(formatPkr(total), 475f, y, monoPaint)
            }
            y += 14f
        }

        y += 10f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 20f

        // Daily / Period Expenses with Vendor Details, Payment Method, Description of Payment & Bank Info
        canvas.drawText("DAILY EXPENSES & VENDOR PAYMENT DETAILS (${snapshot.filteredExpenses.size})", 36f, y, sectionPaint)
        y += 16f
        if (snapshot.filteredExpenses.isEmpty()) {
            canvas.drawText("No expenses recorded in this period.", 36f, y, bodyPaint)
            y += 15f
        } else {
            snapshot.filteredExpenses.forEach { exp ->
                val methodLbl = VendorPaymentMethod.fromRaw(exp.paymentMethod).displayLabel
                val payDesc = exp.paymentDescription.ifBlank { exp.notes }
                val hasSubLine = payDesc.isNotBlank() || exp.vendorBankDetails.isNotBlank() || exp.paymentReference.isNotBlank() || exp.vendorAddress.isNotBlank()
                ensureSpace(if (hasSubLine) 34f else 18f)

                val vendorTag = if (exp.vendorName.isNotBlank()) " · ${exp.vendorName.take(22)}" else ""
                val phoneTag = if (exp.vendorPhone.isNotBlank()) " (${exp.vendorPhone.take(14)})" else ""
                val stTag = if (exp.paymentStatus != "PAID") " [${exp.paymentStatus}]" else ""
                canvas.drawText(
                    "${exp.dateKey} ${exp.title.take(24)}$vendorTag$phoneTag$stTag",
                    36f,
                    y,
                    bodyPaint
                )
                canvas.drawText(formatPkr(exp.amountPkr), 465f, y, monoPaint)
                y += 12f

                val detailParts = buildList {
                    add("Method: $methodLbl")
                    if (exp.invoiceNumber.isNotBlank()) add("Inv #${exp.invoiceNumber.take(14)}")
                    if (exp.paymentReference.isNotBlank()) add("Ref: ${exp.paymentReference.take(20)}")
                    if (payDesc.isNotBlank()) add("Desc: ${payDesc.take(48)}")
                }.joinToString(" | ")
                canvas.drawText("  $detailParts".take(98), 36f, y, mutedPaint)
                y += 11f
                if (exp.vendorBankDetails.isNotBlank() || exp.vendorAddress.isNotBlank()) {
                    val bankAddr = buildList {
                        if (exp.vendorBankDetails.isNotBlank()) add("Bank: ${exp.vendorBankDetails.take(55)}")
                        if (exp.vendorAddress.isNotBlank()) add("Addr: ${exp.vendorAddress.take(35)}")
                    }.joinToString(" | ")
                    canvas.drawText("  $bankAddr".take(98), 36f, y, mutedPaint)
                    y += 11f
                }
                y += 3f
            }
        }

        if (snapshot.vendorSummary.isNotEmpty()) {
            ensureSpace(50f)
            y += 6f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 18f
            val pendingSuffix = if (snapshot.totalVendorCreditPendingPkr > 0L) {
                "  |  CREDIT PENDING: ${formatPkr(snapshot.totalVendorCreditPendingPkr)}"
            } else ""
            canvas.drawText("VENDOR SUMMARY (${snapshot.vendorSummary.size})$pendingSuffix", 36f, y, sectionPaint)
            y += 15f
            snapshot.vendorSummary.forEach { v ->
                ensureSpace(28f)
                val phonePart = if (v.vendorPhone.isNotBlank()) " (${v.vendorPhone.take(14)})" else ""
                val crPart = if (v.creditPendingPkr > 0L) " | Cr:${formatPkr(v.creditPendingPkr)}" else ""
                canvas.drawText("${v.vendorName.take(26)}$phonePart · ${v.entryCount}x", 36f, y, bodyPaint)
                canvas.drawText("${formatPkr(v.totalAmountPkr)}$crPart", 370f, y, monoPaint)
                y += 12f
                val meta = buildList {
                    if (v.paymentMethodsSummary.isNotBlank()) add("Via: ${v.paymentMethodsSummary.take(30)}")
                    if (v.vendorBankDetails.isNotBlank()) add("Bank: ${v.vendorBankDetails.take(50)}")
                }.joinToString(" | ")
                if (meta.isNotBlank()) {
                    canvas.drawText("  $meta".take(98), 36f, y, mutedPaint)
                    y += 12f
                }
            }
        }

        if (snapshot.permanentVendors.isNotEmpty()) {
            ensureSpace(60f)
            y += 8f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 18f
            canvas.drawText("PERMANENT VENDORS & BANK DETAILS (${snapshot.permanentVendors.size})", 36f, y, sectionPaint)
            y += 16f
            snapshot.permanentVendors.forEach { pv ->
                ensureSpace(34f)
                val catLbl = ExpenseCategory.fromRaw(pv.businessCategory).displayLabel
                val defMethod = VendorPaymentMethod.fromRaw(pv.defaultPaymentMethod).displayLabel
                val headLine = buildList {
                    add(pv.vendorName.take(28))
                    add("[$catLbl]")
                    if (pv.phone.isNotBlank()) add(pv.phone.take(16))
                    add("Default: $defMethod")
                }.joinToString(" · ")
                canvas.drawText(headLine.take(96), 36f, y, bodyPaint)
                y += 12f
                val bankLine = pv.formattedBankSummary().ifBlank { "No bank account saved" }
                val addrPart = if (pv.address.isNotBlank()) " | Addr: ${pv.address.take(36)}" else ""
                canvas.drawText("  Bank: $bankLine$addrPart".take(98), 36f, y, mutedPaint)
                y += 14f
            }
        }

        if (snapshot.staffList.isNotEmpty()) {
            ensureSpace(46f)
            y += 8f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 18f
            canvas.drawText("STAFF PAYROLL & PERFORMANCE (${snapshot.staffList.size})", 36f, y, sectionPaint)
            y += 15f
            snapshot.staffList.forEach { member ->
                ensureSpace(16f)
                canvas.drawText("${member.staffId} - ${member.fullName.take(22)} (${member.roleTier})", 36f, y, bodyPaint)
                canvas.drawText("${formatPkr(member.monthlySalaryPkr)} [${member.salaryStatus}] | ${member.ordersHandledCount} ord", 300f, y, monoPaint)
                y += 14f
            }
        }

        doc.finishPage(page)
        return doc
    }

    private fun escapeXml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun buildExcelSpreadsheetXml(snapshot: FinancialReportSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")

        // Sheet 1: Profit, KPI & Payment Method Summary
        sb.appendLine("""  <Worksheet ss:Name="Summary">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine(rowXml("Oak & Smoke Restaurant Hasilpur", "${snapshot.period.displayLabel} (${snapshot.periodKey})"))
        sb.appendLine(rowXml("Metric", "Amount (PKR)"))
        sb.appendLine(rowNumXml("Gross Sales (Delivered)", snapshot.grossSalesPkr))
        sb.appendLine(rowNumXml("Total Operating Expenses", snapshot.totalExpensesPkr))
        sb.appendLine(rowNumXml("Vendor Credit Pending", snapshot.totalVendorCreditPendingPkr))
        sb.appendLine(rowNumXml("Net Profit", snapshot.netProfitPkr))
        sb.appendLine(rowNumXml("Delivered Orders", snapshot.deliveredOrderCount.toLong()))
        sb.appendLine(rowNumXml("Average Order Value", snapshot.averageTicketPkr))
        sb.appendLine(rowXml("Expenses By Payment Method", "Amount (PKR)"))
        snapshot.expensesByPaymentMethod.forEach { (method, amt) ->
            sb.appendLine(rowNumXml(method.displayLabel, amt))
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 2: Daily Expenses with Full Vendor Details, Payment Method, Description & Bank Details
        sb.appendLine("""  <Worksheet ss:Name="Expenses">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine(
            rowXml(
                "Date", "Title", "Category", "Vendor Name", "Vendor Phone", "Vendor Address",
                "Vendor Bank Details", "Payment Method", "Payment Description", "Payment Ref #",
                "Invoice #", "Payment Status", "Amount (PKR)", "Notes"
            )
        )
        snapshot.filteredExpenses.forEach { exp ->
            sb.appendLine(
                """      <Row>""" +
                    cellStr(exp.dateKey) + cellStr(exp.title) + cellStr(exp.category) +
                    cellStr(exp.vendorName) + cellStr(exp.vendorPhone) + cellStr(exp.vendorAddress) +
                    cellStr(exp.vendorBankDetails) + cellStr(VendorPaymentMethod.fromRaw(exp.paymentMethod).displayLabel) +
                    cellStr(exp.paymentDescription) + cellStr(exp.paymentReference) +
                    cellStr(exp.invoiceNumber) + cellStr(exp.paymentStatus) + cellNum(exp.amountPkr) + cellStr(exp.notes) +
                    """</Row>"""
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 3: Vendor Summary & Payables
        sb.appendLine("""  <Worksheet ss:Name="Vendors">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine(rowXml("Vendor Name", "Phone", "Address", "Payment Methods Used", "Bank Details", "Entries", "Total Spend (PKR)", "Credit Pending (PKR)"))
        snapshot.vendorSummary.forEach { v ->
            sb.appendLine(
                """      <Row>""" +
                    cellStr(v.vendorName) + cellStr(v.vendorPhone) + cellStr(v.vendorAddress) +
                    cellStr(v.paymentMethodsSummary) + cellStr(v.vendorBankDetails) +
                    cellNum(v.entryCount.toLong()) + cellNum(v.totalAmountPkr) + cellNum(v.creditPendingPkr) +
                    """</Row>"""
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 4: Permanent Vendors Directory & Bank Accounts
        sb.appendLine("""  <Worksheet ss:Name="Permanent_Vendors">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine(
            rowXml(
                "Vendor Name", "Category", "Contact Person", "Phone", "Address",
                "Bank Name", "Account Title", "Account Number", "IBAN", "Mobile Wallet #",
                "Default Payment Method", "Active", "Notes"
            )
        )
        snapshot.permanentVendors.forEach { pv ->
            sb.appendLine(
                """      <Row>""" +
                    cellStr(pv.vendorName) + cellStr(ExpenseCategory.fromRaw(pv.businessCategory).displayLabel) +
                    cellStr(pv.contactPerson) + cellStr(pv.phone) + cellStr(pv.address) +
                    cellStr(pv.bankName) + cellStr(pv.accountTitle) + cellStr(pv.accountNumber) +
                    cellStr(pv.iban) + cellStr(pv.mobileWalletNumber) +
                    cellStr(VendorPaymentMethod.fromRaw(pv.defaultPaymentMethod).displayLabel) +
                    cellStr(if (pv.active) "Active" else "Inactive") + cellStr(pv.notes) +
                    """</Row>"""
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 5: Orders
        sb.appendLine("""  <Worksheet ss:Name="Orders">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine(rowXml("Date", "Order #", "Type", "Table", "Customer", "Status", "Subtotal", "Discount", "Total (PKR)", "Staff ID"))
        snapshot.filteredOrders.forEach { ord ->
            sb.appendLine(
                """      <Row>""" +
                    cellStr(ord.dateKey) + cellStr(ord.orderNumber) + cellStr(ord.orderType) + cellStr(ord.tableLabel) +
                    cellStr(ord.customerName) + cellStr(ord.status) + cellNum(ord.subtotalPkr) + cellNum(ord.discountPkr) +
                    cellNum(ord.totalPkr) + cellStr(ord.handledByStaffId) +
                    """</Row>"""
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")

        // Sheet 6: Staff Payroll
        sb.appendLine("""  <Worksheet ss:Name="Staff_Payroll">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine(rowXml("Staff ID", "Name", "Role Tier", "Monthly Salary (PKR)", "Salary Status", "Loyalty Pts", "Orders Handled"))
        snapshot.staffList.forEach { s ->
            sb.appendLine(
                """      <Row>""" +
                    cellStr(s.staffId) + cellStr(s.fullName) + cellStr(s.roleTier) +
                    cellNum(s.monthlySalaryPkr) + cellStr(s.salaryStatus) +
                    cellNum(s.loyaltyPoints) + cellNum(s.ordersHandledCount) +
                    """</Row>"""
            )
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")
        sb.appendLine("""</Workbook>""")
        return sb.toString()
    }

    private fun cellStr(v: String) = """<Cell><Data ss:Type="String">${escapeXml(v)}</Data></Cell>"""
    private fun cellNum(v: Long) = """<Cell><Data ss:Type="Number">$v</Data></Cell>"""
    private fun rowXml(vararg cols: String) = "      <Row>${cols.joinToString("") { cellStr(it) }}</Row>"
    private fun rowNumXml(label: String, value: Long) = "      <Row>${cellStr(label)}${cellNum(value)}</Row>"
}
