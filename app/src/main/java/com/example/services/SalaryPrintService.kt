package com.example.services

import android.content.Context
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
import com.example.data.DailyPayrollSummaryRow
import com.example.data.DutyAttendanceStatus
import com.example.data.MonthlyPayrollSummaryRow
import com.example.data.SalaryCycle
import com.example.data.SalaryPaymentMethod
import com.example.data.SalaryPayoutStatus
import com.example.data.StaffSalaryPayout
import com.example.data.formatMonthTitle
import com.example.data.formatPkr
import com.example.data.formatWorkedHoursShort
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% offline Android PrintManager PDF generator for Oak & Smoke Restaurant Hasilpur:
 * 1. Individual Staff Salary Slip (Daily Wage or Monthly Salary)
 * 2. Landscape A4 Monthly Payroll Register (all staff attendance, earned, paid, due)
 * 3. Landscape A4 Daily Wage Sheet (all staff for a selected date)
 */
object SalaryPrintService {

    fun printIndividualPayslipPdf(context: Context, payout: StaffSalaryPayout): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))
            val jobName = "OakSmoke_Payslip_${payout.staffId}_${payout.periodKey}"
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    if (destination == null) {
                        callback?.onWriteFailed("Invalid print destination")
                        return
                    }
                    val pdf = PdfDocument()
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
                        val page = pdf.startPage(pageInfo)
                        drawIndividualPayslip(page.canvas, payout)
                        pdf.finishPage(page)
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            pdf.writeTo(out)
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.message ?: "Failed to write payslip PDF")
                    } finally {
                        pdf.close()
                    }
                }
            }
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attrs)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printMonthlyPayrollSheetPdf(
        context: Context,
        monthKey: String,
        rows: List<MonthlyPayrollSummaryRow>,
        deductAbsences: Boolean
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))
            val jobName = "OakSmoke_Monthly_Payroll_$monthKey"
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    if (destination == null) {
                        callback?.onWriteFailed("Invalid print destination")
                        return
                    }
                    val pdf = PdfDocument()
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(842, 595, 1).create()
                        val page = pdf.startPage(pageInfo)
                        drawMonthlyPayrollSheet(page.canvas, monthKey, rows, deductAbsences)
                        pdf.finishPage(page)
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            pdf.writeTo(out)
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.message ?: "Failed to render monthly payroll PDF")
                    } finally {
                        pdf.close()
                    }
                }
            }
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attrs)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun printDailySalarySheetPdf(
        context: Context,
        dateKey: String,
        rows: List<DailyPayrollSummaryRow>
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))
            val jobName = "OakSmoke_Daily_Wages_$dateKey"
            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback?,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    if (destination == null) {
                        callback?.onWriteFailed("Invalid print destination")
                        return
                    }
                    val pdf = PdfDocument()
                    try {
                        val pageInfo = PdfDocument.PageInfo.Builder(842, 595, 1).create()
                        val page = pdf.startPage(pageInfo)
                        drawDailySalarySheet(page.canvas, dateKey, rows)
                        pdf.finishPage(page)
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            pdf.writeTo(out)
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback?.onWriteFailed(e.message ?: "Failed to render daily salary sheet PDF")
                    } finally {
                        pdf.close()
                    }
                }
            }
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attrs)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun drawIndividualPayslip(canvas: Canvas, payout: StaffSalaryPayout) {
        val margin = 42f
        val rightEdge = 553f
        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, 595f, 842f, bgPaint)

        val headerBg = Paint().apply { color = Color.parseColor("#1D1916") }
        canvas.drawRect(0f, 0f, 595f, 108f, headerBg)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B041")
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#444444")
            textSize = 11f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111111")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightValPaint = Paint(valuePaint).apply { textAlign = Paint.Align.RIGHT }
        val linePaint = Paint().apply {
            color = Color.parseColor("#DDDDDD")
            strokeWidth = 1f
        }

        val cycleLabel = SalaryCycle.fromRaw(payout.payCycle).displayLabel.uppercase(Locale.US)
        val statusLabel = SalaryPayoutStatus.fromRaw(payout.paymentStatus).displayLabel
        val methodLabel = SalaryPaymentMethod.fromRaw(payout.paymentMethod).displayLabel

        canvas.drawText("OAK & SMOKE RESTAURANT HASILPUR", margin, 42f, titlePaint)
        canvas.drawText("OFFICIAL SALARY PAYSLIP · $cycleLabel ($statusLabel)", margin, 64f, subPaint)
        canvas.drawText(
            "Period: ${payout.periodKey}   |   Paid Date: ${payout.dateKey}   |   Slip ID: ${payout.id.take(10)}",
            margin,
            84f,
            subPaint
        )

        var y = 142f
        canvas.drawText("Employee Name:", margin, y, labelPaint)
        canvas.drawText("${payout.staffName} (${payout.staffId})", 180f, y, valuePaint)
        y += 22f
        canvas.drawText("Role / Department:", margin, y, labelPaint)
        canvas.drawText(payout.roleTier, 180f, y, valuePaint)
        y += 22f
        canvas.drawText("Payment Method:", margin, y, labelPaint)
        canvas.drawText(methodLabel, 180f, y, valuePaint)
        y += 22f
        canvas.drawText("Authorized By:", margin, y, labelPaint)
        canvas.drawText(payout.paidByRole, 180f, y, valuePaint)

        y += 26f
        canvas.drawLine(margin, y, rightEdge, y, linePaint)
        y += 24f

        val sectionPaint = Paint(valuePaint).apply { textSize = 12.5f }
        canvas.drawText("ATTENDANCE SUMMARY (FROM DUTY REGISTER)", margin, y, sectionPaint)
        y += 22f
        canvas.drawText(
            "Present: ${payout.presentDays}d    |    Half Days: ${payout.halfDays}d    |    Absent: ${payout.absentDays}d    |    Day Off: ${payout.dayOffDays}d",
            margin,
            y,
            labelPaint
        )

        y += 26f
        canvas.drawLine(margin, y, rightEdge, y, linePaint)
        y += 26f

        canvas.drawText("EARNINGS & DEDUCTIONS BREAKDOWN", margin, y, sectionPaint)
        y += 26f

        fun drawRow(label: String, amt: String, isBold: Boolean = false) {
            canvas.drawText(label, margin, y, if (isBold) valuePaint else labelPaint)
            canvas.drawText(amt, rightEdge, y, rightValPaint)
            y += 22f
        }

        drawRow("Base Salary / Wage", formatPkr(payout.baseAmountPkr))
        if (payout.bonusPkr > 0L) {
            drawRow("Overtime / Performance Bonus (+)", "+ ${formatPkr(payout.bonusPkr)}")
        }
        if (payout.advanceOrDeductionPkr > 0L) {
            drawRow("Advance / Absence Deduction (-)", "- ${formatPkr(payout.advanceOrDeductionPkr)}")
        }
        y += 8f
        canvas.drawLine(margin, y, rightEdge, y, linePaint)
        y += 28f

        val netBg = Paint().apply { color = Color.parseColor("#FFF4E5") }
        canvas.drawRect(margin - 6f, y - 20f, rightEdge + 6f, y + 12f, netBg)
        val totalPaint = Paint(valuePaint).apply { textSize = 15f; color = Color.parseColor("#1D1916") }
        val totalRight = Paint(totalPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("NET AMOUNT PAID", margin, y, totalPaint)
        canvas.drawText(formatPkr(payout.netPaidPkr), rightEdge, y, totalRight)

        y += 42f
        if (payout.notes.isNotBlank()) {
            canvas.drawText("Notes: ${payout.notes}", margin, y, labelPaint)
            y += 28f
        }

        y = 710f
        canvas.drawLine(margin, y, margin + 170f, y, linePaint)
        canvas.drawLine(rightEdge - 170f, y, rightEdge, y, linePaint)
        y += 16f
        canvas.drawText("Manager / Owner Signature", margin, y, labelPaint)
        canvas.drawText("Employee Signature", rightEdge - 170f, y, labelPaint)

        val footerPaint = Paint(labelPaint).apply { textSize = 9.5f; color = Color.GRAY }
        val stamped = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.US).format(Date())
        canvas.drawText("Generated Offline by Oak & Smoke Payroll System · $stamped", margin, 810f, footerPaint)
    }

    private fun drawMonthlyPayrollSheet(
        canvas: Canvas,
        monthKey: String,
        rows: List<MonthlyPayrollSummaryRow>,
        deductAbsences: Boolean
    ) {
        val margin = 28f
        val width = 842f
        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, width, 595f, bgPaint)

        val headerBg = Paint().apply { color = Color.parseColor("#1D1916") }
        canvas.drawRect(0f, 0f, width, 66f, headerBg)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B041")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
        }
        canvas.drawText(
            "OAK & SMOKE HASILPUR · MONTHLY SALARY & PAYROLL SHEET (${formatMonthTitle(monthKey).uppercase(Locale.US)})",
            margin,
            28f,
            titlePaint
        )
        val totalEarned = rows.sumOf { it.earnedPkr }
        val totalPaid = rows.sumOf { it.alreadyPaidPkr }
        val totalDue = rows.sumOf { it.remainingDuePkr }
        val deductTag = if (deductAbsences) "Absence Deduction: ON" else "Absence Deduction: OFF (Fixed Monthly)"
        canvas.drawText(
            "Staff: ${rows.size}  |  Total Earned: ${formatPkr(totalEarned)}  |  Paid/Advances: ${formatPkr(totalPaid)}  |  Balance Due: ${formatPkr(totalDue)}  |  $deductTag",
            margin,
            49f,
            subPaint
        )

        val colsX = floatArrayOf(28f, 165f, 225f, 290f, 365f, 455f, 520f, 610f, 705f, 814f)
        val headers = listOf("Employee", "ID", "Cycle", "Rate", "P/HD/A/OFF", "Hours", "Earned", "Paid/Adv", "Balance Due")
        val headerRowBg = Paint().apply { color = Color.parseColor("#F1EDE6") }
        canvas.drawRect(margin, 78f, width - margin, 98f, headerRowBg)

        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1916")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        headers.forEachIndexed { i, h ->
            canvas.drawText(h, colsX[i] + 3f, 92f, thPaint)
        }

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#222222")
            textSize = 9f
        }
        val boldCell = Paint(cellPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val divider = Paint().apply { color = Color.parseColor("#E0E0E0"); strokeWidth = 0.8f }

        var y = 114f
        rows.take(20).forEach { row ->
            val cycleShort = if (row.staff.effectiveSalaryCycle() == SalaryCycle.DAILY) "Daily" else "Monthly"
            val rateStr = if (row.staff.effectiveSalaryCycle() == SalaryCycle.DAILY) {
                "${row.perDayRatePkr}/d"
            } else {
                "${row.staff.monthlySalaryPkr}/m"
            }
            val att = "${row.presentDays}P/${row.halfDays}H/${row.absentDays}A/${row.dayOffDays}O"

            canvas.drawText(row.staff.fullName.take(22), colsX[0] + 3f, y, boldCell)
            canvas.drawText(row.staff.staffId.take(9), colsX[1] + 3f, y, cellPaint)
            canvas.drawText(cycleShort, colsX[2] + 3f, y, cellPaint)
            canvas.drawText(rateStr, colsX[3] + 3f, y, cellPaint)
            canvas.drawText(att, colsX[4] + 3f, y, cellPaint)
            canvas.drawText(formatWorkedHoursShort(row.workedMinutes), colsX[5] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.earnedPkr), colsX[6] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.alreadyPaidPkr), colsX[7] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.remainingDuePkr), colsX[8] + 3f, y, boldCell)
            canvas.drawLine(margin, y + 6f, width - margin, y + 6f, divider)
            y += 20f
        }

        y += 8f
        canvas.drawRect(margin, y - 13f, width - margin, y + 9f, headerRowBg)
        canvas.drawText("TOTAL PAYROLL", colsX[0] + 3f, y, thPaint)
        canvas.drawText(formatPkr(totalEarned), colsX[6] + 3f, y, thPaint)
        canvas.drawText(formatPkr(totalPaid), colsX[7] + 3f, y, thPaint)
        canvas.drawText(formatPkr(totalDue), colsX[8] + 3f, y, thPaint)

        val footerPaint = Paint(cellPaint).apply { color = Color.GRAY; textSize = 8.5f }
        val stamped = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.US).format(Date())
        canvas.drawText("Oak & Smoke Restaurant Hasilpur · Printed Offline $stamped", margin, 576f, footerPaint)
    }

    private fun drawDailySalarySheet(
        canvas: Canvas,
        dateKey: String,
        rows: List<DailyPayrollSummaryRow>
    ) {
        val margin = 28f
        val width = 842f
        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, width, 595f, bgPaint)

        val headerBg = Paint().apply { color = Color.parseColor("#1D1916") }
        canvas.drawRect(0f, 0f, width, 66f, headerBg)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5B041")
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10f
        }
        val totalSuggested = rows.sumOf { it.suggestedPayPkr }
        val totalPaid = rows.sumOf { it.paidTodayPkr }
        val totalRem = rows.sumOf { it.remainingTodayPkr }

        canvas.drawText("OAK & SMOKE HASILPUR · DAILY SALARY / WAGE SHEET ($dateKey)", margin, 28f, titlePaint)
        canvas.drawText(
            "Staff: ${rows.size}  |  Daily Earned: ${formatPkr(totalSuggested)}  |  Paid Today: ${formatPkr(totalPaid)}  |  Remaining: ${formatPkr(totalRem)}",
            margin,
            49f,
            subPaint
        )

        val colsX = floatArrayOf(28f, 175f, 240f, 320f, 430f, 520f, 615f, 710f)
        val headers = listOf("Employee", "ID", "Pay Type", "Duty Status", "Daily Rate", "Due Today", "Paid Today", "Remaining")
        val headerRowBg = Paint().apply { color = Color.parseColor("#F1EDE6") }
        canvas.drawRect(margin, 78f, width - margin, 98f, headerRowBg)

        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1916")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        headers.forEachIndexed { i, h ->
            canvas.drawText(h, colsX[i] + 3f, 92f, thPaint)
        }

        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#222222"); textSize = 9f }
        val boldCell = Paint(cellPaint).apply { typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val divider = Paint().apply { color = Color.parseColor("#E0E0E0"); strokeWidth = 0.8f }

        var y = 114f
        rows.take(20).forEach { row ->
            val dutyLabel = row.dutyLog?.let { DutyAttendanceStatus.fromRaw(it.status).displayLabel } ?: "Not Marked"
            val payType = if (row.staff.effectiveSalaryCycle() == SalaryCycle.DAILY) "Daily Wage" else "Monthly"
            canvas.drawText(row.staff.fullName.take(22), colsX[0] + 3f, y, boldCell)
            canvas.drawText(row.staff.staffId.take(9), colsX[1] + 3f, y, cellPaint)
            canvas.drawText(payType, colsX[2] + 3f, y, cellPaint)
            canvas.drawText(dutyLabel, colsX[3] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.dailyRatePkr), colsX[4] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.suggestedPayPkr), colsX[5] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.paidTodayPkr), colsX[6] + 3f, y, cellPaint)
            canvas.drawText(formatPkr(row.remainingTodayPkr), colsX[7] + 3f, y, boldCell)
            canvas.drawLine(margin, y + 6f, width - margin, y + 6f, divider)
            y += 20f
        }

        y += 8f
        canvas.drawRect(margin, y - 13f, width - margin, y + 9f, headerRowBg)
        canvas.drawText("DAILY TOTAL", colsX[0] + 3f, y, thPaint)
        canvas.drawText(formatPkr(totalSuggested), colsX[5] + 3f, y, thPaint)
        canvas.drawText(formatPkr(totalPaid), colsX[6] + 3f, y, thPaint)
        canvas.drawText(formatPkr(totalRem), colsX[7] + 3f, y, thPaint)

        val footerPaint = Paint(cellPaint).apply { color = Color.GRAY; textSize = 8.5f }
        val stamped = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.US).format(Date())
        canvas.drawText("Oak & Smoke Restaurant Hasilpur · Printed Offline $stamped", margin, 576f, footerPaint)
    }
}
