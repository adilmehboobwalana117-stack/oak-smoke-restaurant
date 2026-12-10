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
import com.example.data.DutyAttendanceStatus
import com.example.data.StaffDutyLog
import com.example.data.StaffMember
import com.example.data.daysInMonth
import com.example.data.formatMonthTitle
import com.example.data.formatWorkedHoursShort
import java.io.FileOutputStream
import java.util.Locale

/**
 * 100% offline Android PrintManager + PdfDocument generator for the
 * 1-Month Staff Duty & Attendance Register (Landscape A4).
 */
object DutySheetPrintService {

    fun printMonthlyDutyRegister(
        context: Context,
        monthKey: String,
        staffList: List<StaffMember>,
        dutyLogs: List<StaffDutyLog>
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable."))
            val jobName = "OakSmoke_StaffDuty_$monthKey"
            printManager.print(
                jobName,
                MonthlyDutyPrintAdapter(monthKey, staffList, dutyLogs),
                PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4.asLandscape())
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private class MonthlyDutyPrintAdapter(
        private val monthKey: String,
        private val staffList: List<StaffMember>,
        private val dutyLogs: List<StaffDutyLog>
    ) : PrintDocumentAdapter() {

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
            val info = PrintDocumentInfo.Builder("OakSmoke_Duty_$monthKey.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val doc = PdfDocument()
            try {
                // Landscape A4: 842 x 595 pt
                val pageW = 842
                val pageH = 595
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
                val canvas: Canvas = page.canvas

                val headerBg = Paint().apply { color = Color.parseColor("#1C1714") }
                val accentPaint = Paint().apply { color = Color.parseColor("#E69445") }
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F6EFE6")
                    textSize = 16f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E69445")
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#1C1714")
                    textSize = 7.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#2B2420")
                    textSize = 7f
                }
                val gridLine = Paint().apply {
                    color = Color.parseColor("#D9CEC4")
                    strokeWidth = 0.7f
                }

                canvas.drawRect(0f, 0f, pageW.toFloat(), 62f, headerBg)
                canvas.drawRect(0f, 59f, pageW.toFloat(), 62f, accentPaint)
                canvas.drawText("OAK & SMOKE RESTAURANT HASILPUR — 1-MONTH STAFF DUTY SHEET", 24f, 30f, titlePaint)
                canvas.drawText(
                    "MONTH: ${formatMonthTitle(monthKey).uppercase(Locale.US)} ($monthKey)   |   LEGEND: P=Present, L=Late, HD=Half Day, A=Absent, OFF=Day Off",
                    24f,
                    48f,
                    subPaint
                )

                val totalDays = daysInMonth(monthKey)
                val leftColW = 112f
                val summaryColW = 92f
                val dayColW = (pageW - 48f - leftColW - summaryColW) / totalDays.toFloat()
                val startX = 24f
                var y = 84f

                // Header row
                canvas.drawText("STAFF / ID", startX + 2f, y, cellBold)
                for (d in 1..totalDays) {
                    val x = startX + leftColW + (d - 1) * dayColW
                    canvas.drawText("$d", x + 3f, y, cellBold)
                }
                val sumX = startX + leftColW + totalDays * dayColW + 4f
                canvas.drawText("P / A / OFF / HRS", sumX, y, cellBold)
                y += 6f
                canvas.drawLine(startX, y, pageW - 24f, y, gridLine)
                y += 14f

                val logsByStaffAndDate = dutyLogs.associateBy { "${it.staffDocId}|${it.dateKey}" }
                val rows: List<Triple<String, String, String>> = if (staffList.isNotEmpty()) {
                    staffList.map { Triple(it.id, it.staffId, it.fullName) }
                } else {
                    dutyLogs.distinctBy { it.staffDocId }.map { Triple(it.staffDocId, it.staffId, it.staffName) }
                }

                rows.take(26).forEach { (docId, sId, name) ->
                    if (y > pageH - 36f) return@forEach
                    canvas.drawText("${sId.take(7)} ${name.take(14)}", startX + 2f, y, cellText)
                    var presentCount = 0
                    var absentCount = 0
                    var offCount = 0
                    var totalMins = 0L

                    for (d in 1..totalDays) {
                        val dateKey = String.format(Locale.US, "%s-%02d", monthKey, d)
                        val log = logsByStaffAndDate["$docId|$dateKey"]
                        val code = if (log != null) {
                            val st = DutyAttendanceStatus.fromRaw(log.status)
                            when (st) {
                                DutyAttendanceStatus.PRESENT, DutyAttendanceStatus.LATE, DutyAttendanceStatus.HALF_DAY -> presentCount++
                                DutyAttendanceStatus.ABSENT -> absentCount++
                                DutyAttendanceStatus.DAY_OFF -> offCount++
                            }
                            totalMins += log.workedMinutes
                            st.shortCode
                        } else "·"
                        val x = startX + leftColW + (d - 1) * dayColW
                        val p = Paint(cellBold).apply {
                            color = when (code) {
                                "P" -> Color.parseColor("#1E6B3A")
                                "A" -> Color.parseColor("#B3261E")
                                "OFF" -> Color.parseColor("#3F51B5")
                                "L", "HD" -> Color.parseColor("#B26A00")
                                else -> Color.parseColor("#999999")
                            }
                            textSize = if (code.length >= 3) 5.8f else 7f
                        }
                        canvas.drawText(code, x + 2f, y, p)
                    }
                    val hrsText = if (totalMins > 0L) formatWorkedHoursShort(totalMins) else "0h"
                    canvas.drawText("$presentCount / $absentCount / $offCount / $hrsText", sumX, y, cellBold)
                    y += 5f
                    canvas.drawLine(startX, y, pageW - 24f, y, gridLine)
                    y += 13f
                }

                doc.finishPage(page)
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                doc.close()
            }
        }
    }
}
