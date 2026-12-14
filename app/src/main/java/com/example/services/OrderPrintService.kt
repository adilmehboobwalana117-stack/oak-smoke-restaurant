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
import com.example.data.OfflinePosVault
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.PrinterPaperSize
import com.example.data.formatPkr
import com.example.data.formatTimestampShort
import com.example.data.parsedLineItems
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object OrderPrintService {

    /**
     * Converts the user's selected [PrinterPaperSize] (58mm, 76mm, 80mm, A5, A4) into an
     * Android [PrintAttributes.MediaSize] so Android PrintManager matches thermal rolls and sheets.
     */
    fun resolvePrintMediaSize(paperSize: PrinterPaperSize): PrintAttributes.MediaSize = when (paperSize) {
        PrinterPaperSize.THERMAL_58MM -> PrintAttributes.MediaSize(
            "OAK_SMOKE_58MM",
            "58mm Thermal Roll",
            2283,
            11693
        )
        PrinterPaperSize.THERMAL_76MM -> PrintAttributes.MediaSize(
            "OAK_SMOKE_76MM",
            "76mm Thermal Roll",
            2992,
            11693
        )
        PrinterPaperSize.THERMAL_80MM -> PrintAttributes.MediaSize(
            "OAK_SMOKE_80MM",
            "80mm Thermal Roll",
            3150,
            11693
        )
        PrinterPaperSize.ISO_A5 -> PrintAttributes.MediaSize.ISO_A5
        PrinterPaperSize.ISO_A4 -> PrintAttributes.MediaSize.ISO_A4
    }

    /**
     * Prints a Kitchen Order Ticket (KOT) containing STRICTLY preparation/order details ONLY.
     * Deliberately excludes all prices, subtotals, discounts, totals, and customer billing info.
     * Uses the saved [PrinterPaperSize] (58mm, 76mm, 80mm, A5, or A4).
     */
    fun printKitchenTicket(
        context: Context,
        order: OrderRecord,
        paperSizeOverride: PrinterPaperSize? = null
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))
            val paperSize = paperSizeOverride ?: OfflinePosVault.loadPrinterPaperSize(context)
            val jobName = "OakSmoke_KOT_${order.orderNumber}_${paperSize.shortLabel}"
            printManager.print(
                jobName,
                KitchenTicketPrintAdapter(order, paperSize),
                PrintAttributes.Builder()
                    .setMediaSize(resolvePrintMediaSize(paperSize))
                    .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                    .build()
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Prints a complete Customer Bill / Invoice containing ALL order, customer, staff,
     * itemized pricing, loyalty discount, payment method, and grand total details.
     * Uses the saved [PrinterPaperSize] (58mm, 76mm, 80mm, A5, or A4).
     */
    fun printCustomerBill(
        context: Context,
        order: OrderRecord,
        paperSizeOverride: PrinterPaperSize? = null
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))
            val paperSize = paperSizeOverride ?: OfflinePosVault.loadPrinterPaperSize(context)
            val jobName = "OakSmoke_Bill_${order.orderNumber}_${paperSize.shortLabel}"
            printManager.print(
                jobName,
                CustomerBillPrintAdapter(order, paperSize),
                PrintAttributes.Builder()
                    .setMediaSize(resolvePrintMediaSize(paperSize))
                    .setColorMode(
                        if (paperSize.isThermalRoll) PrintAttributes.COLOR_MODE_MONOCHROME
                        else PrintAttributes.COLOR_MODE_COLOR
                    )
                    .build()
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private class KitchenTicketPrintAdapter(
        private val order: OrderRecord,
        private val paperSize: PrinterPaperSize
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
            val info = PrintDocumentInfo.Builder("KOT_${order.orderNumber}_${paperSize.shortLabel}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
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
                if (paperSize.isThermalRoll) {
                    writeThermalKot(doc)
                } else {
                    writeSheetKot(doc)
                }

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

        private fun writeThermalKot(doc: PdfDocument) {
            val pageWidth = paperSize.pdfWidthPt
            val pageHeight = paperSize.pdfHeightPt
            val margin = if (paperSize == PrinterPaperSize.THERMAL_58MM) 7f else 10f
            val maxTextWidth = pageWidth - (margin * 2)
            val isCompact = paperSize == PrinterPaperSize.THERMAL_58MM

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 12f else 14f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val subCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 8f else 9f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 8.5f else 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 9.5f else 11f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 7.5f else 8.5f
                typeface = Typeface.MONOSPACE
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                strokeWidth = 0.9f
            }

            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas
            var y = 18f

            fun ensureSpace(needed: Float) {
                if (y + needed > pageHeight - 18f) {
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas
                    y = 18f
                    canvas.drawText("KOT ${order.orderNumber} (P$pageNumber)", margin, y, sectionPaint)
                    y += 12f
                }
            }

            val cx = pageWidth / 2f
            canvas.drawText("KITCHEN KOT", cx, y, titlePaint)
            y += 12f
            canvas.drawText("OAK & SMOKE (${paperSize.shortLabel})", cx, y, subCenterPaint)
            y += 8f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 13f

            val orderType = OrderType.fromRaw(order.orderType)
            val tbl = if (order.tableLabel.isNotBlank()) " | ${order.tableLabel}" else ""
            canvas.drawText("ORD: ${order.orderNumber}", margin, y, sectionPaint)
            y += 12f
            wrapText("${orderType.displayLabel.uppercase(Locale.US)}$tbl", sectionPaint, maxTextWidth).forEach {
                canvas.drawText(it, margin, y, sectionPaint)
                y += 11f
            }
            canvas.drawText("Time: ${formatTimestampShort(order.createdAt)}", margin, y, bodyPaint)
            y += 10f
            if (order.handledByStaffId.isNotBlank()) {
                canvas.drawText("Staff: ${order.handledByStaffId}", margin, y, bodyPaint)
                y += 10f
            }
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 13f

            order.parsedLineItems().forEach { item ->
                val lines = wrapText("${item.qty}x ${item.name}", itemPaint, maxTextWidth)
                ensureSpace(lines.size * 13f + 6f)
                lines.forEach { ln ->
                    canvas.drawText(ln, margin, y, itemPaint)
                    y += 12.5f
                }
                y += 3f
            }

            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 12f
            if (order.notes.isNotBlank()) {
                ensureSpace(32f)
                canvas.drawText("NOTES:", margin, y, sectionPaint)
                y += 11f
                wrapText(order.notes, bodyPaint, maxTextWidth).forEach { ln ->
                    ensureSpace(12f)
                    canvas.drawText(ln, margin, y, bodyPaint)
                    y += 10f
                }
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 11f
            }
            ensureSpace(18f)
            canvas.drawText("KITCHEN COPY - NO PRICES", cx, y, subCenterPaint)
            doc.finishPage(page)
        }

        private fun writeSheetKot(doc: PdfDocument) {
            val isA4 = paperSize == PrinterPaperSize.ISO_A4
            val pageWidth = if (isA4) 595 else 420
            val pageHeight = if (isA4) 842 else 595
            val scale = if (isA4) 595f / 420f else 1f
            val virtualWidth = 420
            val virtualHeight = 595
            val margin = 28f
            val maxTextWidth = virtualWidth - (margin * 2)

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val orderNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 22f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = 11f
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                strokeWidth = 1.4f
            }
            val thinLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                strokeWidth = 0.8f
            }

            var pageNumber = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            var canvas: Canvas = page.canvas.apply { if (scale != 1f) scale(scale, scale) }
            var y = 38f

            fun ensureSpace(needed: Float) {
                if (y + needed > virtualHeight - 40f) {
                    doc.finishPage(page)
                    pageNumber++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                    canvas = page.canvas.apply { if (scale != 1f) scale(scale, scale) }
                    y = 38f
                    canvas.drawText("KOT ${order.orderNumber} (Continued - Page $pageNumber)", margin, y, sectionPaint)
                    y += 16f
                    canvas.drawLine(margin, y, virtualWidth - margin, y, thinLinePaint)
                    y += 16f
                }
            }

            canvas.drawText("KITCHEN ORDER TICKET (KOT)", margin, y, headerPaint)
            y += 16f
            canvas.drawText("Oak & Smoke Restaurant Hasilpur — Kitchen Copy (${paperSize.shortLabel})", margin, y, bodyPaint)
            y += 12f
            canvas.drawLine(margin, y, virtualWidth - margin, y, linePaint)
            y += 24f

            val orderType = OrderType.fromRaw(order.orderType)
            val tableInfo = if (order.tableLabel.isNotBlank()) "  |  ${order.tableLabel}" else ""
            canvas.drawText(order.orderNumber, margin, y, orderNumPaint)
            y += 18f
            canvas.drawText("TYPE: ${orderType.displayLabel.uppercase(Locale.US)}$tableInfo", margin, y, sectionPaint)
            y += 15f
            val timeStr = formatTimestampShort(order.createdAt)
            val staffInfo = if (order.handledByStaffId.isNotBlank()) "  |  Staff: ${order.handledByStaffId}" else ""
            canvas.drawText("Time: $timeStr$staffInfo  |  Total Items: ${order.itemCount}", margin, y, bodyPaint)
            y += 12f
            canvas.drawLine(margin, y, virtualWidth - margin, y, linePaint)
            y += 20f

            canvas.drawText("QTY", margin, y, sectionPaint)
            canvas.drawText("DISH / PREPARATION ITEM", margin + 52f, y, sectionPaint)
            y += 8f
            canvas.drawLine(margin, y, virtualWidth - margin, y, thinLinePaint)
            y += 18f

            order.parsedLineItems().forEach { item ->
                val nameLines = wrapText(item.name, itemPaint, maxTextWidth - 56f)
                ensureSpace(nameLines.size * 18f + 12f)
                canvas.drawText("${item.qty}x", margin, y, itemPaint)
                nameLines.forEachIndexed { idx, line ->
                    canvas.drawText(line, margin + 52f, y + (idx * 17f), itemPaint)
                }
                y += (nameLines.size * 17f) + 8f
                canvas.drawLine(margin, y - 4f, virtualWidth - margin, y - 4f, thinLinePaint)
                y += 8f
            }

            ensureSpace(70f)
            y += 6f
            canvas.drawText("KITCHEN NOTES / SPECIAL INSTRUCTIONS:", margin, y, sectionPaint)
            y += 16f
            val noteText = order.notes.ifBlank { "Standard spice & preparation." }
            wrapText(noteText, bodyPaint, maxTextWidth).forEach { line ->
                ensureSpace(16f)
                canvas.drawText(line, margin, y, bodyPaint)
                y += 14f
            }

            y += 14f
            canvas.drawLine(margin, y, virtualWidth - margin, y, linePaint)
            y += 16f
            canvas.drawText("FOR KITCHEN PREPARATION ONLY — NO BILLING OR PRICE DETAILS", margin, y, bodyPaint)

            doc.finishPage(page)
        }
    }

    private class CustomerBillPrintAdapter(
        private val order: OrderRecord,
        private val paperSize: PrinterPaperSize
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
            val info = PrintDocumentInfo.Builder("Bill_${order.orderNumber}_${paperSize.shortLabel}.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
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
                if (paperSize.isThermalRoll) {
                    writeThermalBill(doc)
                } else {
                    writeSheetBill(doc)
                }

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

        private fun writeThermalBill(doc: PdfDocument) {
            val pageWidth = paperSize.pdfWidthPt
            val pageHeight = paperSize.pdfHeightPt
            val isCompact = paperSize == PrinterPaperSize.THERMAL_58MM
            val margin = if (isCompact) 7f else 10f
            val rightX = pageWidth - margin
            val contentWidth = pageWidth - (margin * 2)

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 11.5f else 13.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val subCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 7.2f else 8.2f
                typeface = Typeface.MONOSPACE
                textAlign = Paint.Align.CENTER
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 8f else 9f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val boldRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 8f else 9f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val totalLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 9.5f else 11f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val totalRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 9.5f else 11f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 7.4f else 8.4f
                typeface = Typeface.MONOSPACE
            }
            val bodyRightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = if (isCompact) 7.4f else 8.4f
                typeface = Typeface.MONOSPACE
                textAlign = Paint.Align.RIGHT
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                strokeWidth = 0.85f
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
                    canvas.drawText("Bill ${order.orderNumber} (P$pageNum)", margin, y, boldPaint)
                    y += 12f
                }
            }

            fun drawRow(left: String, right: String, useBold: Boolean = false) {
                ensureSpace(12f)
                canvas.drawText(left, margin, y, if (useBold) boldPaint else bodyPaint)
                canvas.drawText(right, rightX, y, if (useBold) boldRightPaint else bodyRightPaint)
                y += if (isCompact) 10.5f else 11.5f
            }

            val cx = pageWidth / 2f
            canvas.drawText("OAK & SMOKE", cx, y, brandPaint)
            y += 11f
            canvas.drawText("RESTAURANT HASILPUR", cx, y, subCenterPaint)
            y += 9.5f
            canvas.drawText("Karahi · Smoked BBQ · Platters", cx, y, subCenterPaint)
            y += 7f
            canvas.drawLine(margin, y, rightX, y, linePaint)
            y += 11f

            val orderType = OrderType.fromRaw(order.orderType)
            drawRow("Bill: ${order.orderNumber}", orderType.displayLabel, useBold = true)
            if (order.tableLabel.isNotBlank()) {
                canvas.drawText("Table: ${order.tableLabel}", margin, y, bodyPaint)
                y += 10f
            }
            canvas.drawText("Date: ${formatTimestampShort(order.createdAt)}", margin, y, bodyPaint)
            y += 10f
            if (order.customerName.isNotBlank()) {
                wrapText("Guest: ${order.customerName}", bodyPaint, contentWidth).forEach {
                    canvas.drawText(it, margin, y, bodyPaint)
                    y += 9.5f
                }
            }
            if (order.customerPhone.isNotBlank()) {
                canvas.drawText("Phone: ${order.customerPhone}", margin, y, bodyPaint)
                y += 10f
            }
            if (order.deliveryAddress.isNotBlank() && order.orderType == OrderType.COD_DELIVERY.name) {
                wrapText("Addr: ${order.deliveryAddress}", bodyPaint, contentWidth).forEach {
                    ensureSpace(11f)
                    canvas.drawText(it, margin, y, bodyPaint)
                    y += 9.5f
                }
            }
            canvas.drawLine(margin, y, rightX, y, linePaint)
            y += 11f

            drawRow("ITEM", "PKR", useBold = true)
            canvas.drawLine(margin, y - 4f, rightX, y - 4f, linePaint)
            y += 5f

            order.parsedLineItems().forEach { item ->
                val priceStr = if (item.lineTotalPkr > 0L) formatPkr(item.lineTotalPkr) else ""
                val priceWidth = bodyRightPaint.measureText(priceStr) + 6f
                val nameMaxW = (contentWidth - priceWidth).coerceAtLeast(60f)
                val nameLines = wrapText("${item.qty}x ${item.name}", bodyPaint, nameMaxW)
                ensureSpace(nameLines.size * 10.5f + 4f)
                nameLines.forEachIndexed { idx, lineText ->
                    canvas.drawText(lineText, margin, y, bodyPaint)
                    if (idx == 0 && priceStr.isNotBlank()) {
                        canvas.drawText(priceStr, rightX, y, bodyRightPaint)
                    }
                    y += 10f
                }
                y += 2f
            }

            canvas.drawLine(margin, y, rightX, y, linePaint)
            y += 11f
            drawRow("Subtotal:", formatPkr(order.subtotalPkr))
            if (order.discountPkr > 0L) {
                val discLbl = order.discountLabel.ifBlank { "Discount" }.take(16)
                drawRow("$discLbl:", "-${formatPkr(order.discountPkr)}")
            }
            if (order.taxPkr > 0L) {
                val taxName = order.taxLabel.ifBlank { "Tax" }.take(10)
                val pctSuffix = if (order.taxPercent > 0L) " ${order.taxPercent}%" else ""
                drawRow("$taxName$pctSuffix:", "+${formatPkr(order.taxPkr)}")
            }
            if (order.serviceChargePkr > 0L) {
                val svcSuffix = if (order.serviceChargePercent > 0L) " ${order.serviceChargePercent}%" else ""
                drawRow("Service$svcSuffix:", "+${formatPkr(order.serviceChargePkr)}")
            }
            if (order.deliveryFeePkr > 0L) {
                drawRow("Delivery:", "+${formatPkr(order.deliveryFeePkr)}")
            }
            canvas.drawLine(margin, y - 2f, rightX, y - 2f, linePaint)
            y += 11f

            ensureSpace(26f)
            canvas.drawText("TOTAL:", margin, y, totalLeftPaint)
            canvas.drawText(formatPkr(order.totalPkr), rightX, y, totalRightPaint)
            y += 12f
            val payMode = if (order.paymentMethod == "CASH_COUNTER") "Cash Counter" else "COD"
            drawRow("Payment:", payMode)
            canvas.drawLine(margin, y - 2f, rightX, y - 2f, linePaint)
            y += 10f
            ensureSpace(22f)
            canvas.drawText("Thank you for dining with us!", cx, y, subCenterPaint)
            y += 10f
            canvas.drawText("Oak & Smoke Hasilpur (${paperSize.shortLabel})", cx, y, subCenterPaint)

            doc.finishPage(page)
        }

        private fun writeSheetBill(doc: PdfDocument) {
            val isA5 = paperSize == PrinterPaperSize.ISO_A5
            val pageWidth = if (isA5) 420 else 595
            val pageHeight = if (isA5) 595 else 842
            val scale = if (isA5) 420f / 595f else 1f
            val virtualWidth = 595
            val virtualHeight = 842
            val margin = 42f
            val contentWidth = virtualWidth - (margin * 2)

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 22, 16)
                textSize = 22f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(184, 114, 18)
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 22, 16)
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(45, 45, 45)
                textSize = 11f
            }
            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(25, 25, 25)
                textSize = 11f
                typeface = Typeface.MONOSPACE
            }
            val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 20, 20)
                textSize = 16f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                textSize = 9.5f
            }
            val boxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(248, 244, 238)
                style = Paint.Style.FILL
            }
            val totalFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(252, 240, 215)
                style = Paint.Style.FILL
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(210, 198, 182)
                strokeWidth = 1f
            }
            val boldDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(184, 114, 18)
                strokeWidth = 2f
            }

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas: Canvas = page.canvas.apply { if (scale != 1f) scale(scale, scale) }
            var y = 50f

            fun ensureSpace(needed: Float) {
                if (y + needed > virtualHeight - 54f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas.apply { if (scale != 1f) scale(scale, scale) }
                    y = 50f
                    canvas.drawText("Oak & Smoke Restaurant Hasilpur — Bill ${order.orderNumber} (Page $pageNum)", margin, y, sectionPaint)
                    y += 14f
                    canvas.drawLine(margin, y, virtualWidth - margin, y, dividerPaint)
                    y += 18f
                }
            }

            canvas.drawText("OAK & SMOKE RESTAURANT", margin, y, brandPaint)
            y += 17f
            canvas.drawText("HASILPUR  ·  AUTHENTIC PAKISTANI KARAHI, SMOKED BBQ & PLATTERS", margin, y, accentPaint)
            y += 15f
            val printedAt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
            canvas.drawText("OFFICIAL CUSTOMER BILL / RECEIPT (${paperSize.shortLabel})   |   Printed: $printedAt", margin, y, mutedPaint)
            y += 12f
            canvas.drawLine(margin, y, virtualWidth - margin, y, boldDividerPaint)
            y += 18f

            val orderType = OrderType.fromRaw(order.orderType)
            val orderStatus = OrderStatus.fromRaw(order.status)
            val paymentLabel = if (order.paymentMethod.equals("CASH_COUNTER", ignoreCase = true)) {
                "Cash at Counter"
            } else {
                "Cash on Delivery (COD)"
            }
            val locationLine = when {
                order.deliveryAddress.isNotBlank() -> order.deliveryAddress
                order.tableLabel.isNotBlank() -> "Dine-In (${order.tableLabel}), Oak & Smoke Hasilpur"
                else -> "Oak & Smoke Restaurant Counter, Hasilpur"
            }
            val locationWrapped = wrapText(locationLine, bodyPaint, contentWidth - 20f)
            val infoBoxHeight = 112f + (locationWrapped.size * 14f)

            canvas.drawRoundRect(margin, y, virtualWidth - margin, y + infoBoxHeight, 8f, 8f, boxFillPaint)
            var iy = y + 20f
            val col2X = margin + 270f

            canvas.drawText("Bill / Order #:", margin + 12f, iy, sectionPaint)
            canvas.drawText(order.orderNumber, margin + 102f, iy, monoPaint)
            canvas.drawText("Order Date:", col2X, iy, sectionPaint)
            canvas.drawText(formatTimestampShort(order.createdAt), col2X + 78f, iy, bodyPaint)
            iy += 18f

            canvas.drawText("Service Type:", margin + 12f, iy, sectionPaint)
            val channelObj = OrderChannel.fromRaw(order.orderChannel)
            val channelSuffix = if (channelObj == OrderChannel.CALL || channelObj == OrderChannel.WHATSAPP) " · ${channelObj.displayLabel}" else ""
            val serviceValue = if (order.tableLabel.isNotBlank()) "${orderType.displayLabel} (${order.tableLabel})$channelSuffix" else "${orderType.displayLabel}$channelSuffix"
            canvas.drawText(serviceValue, margin + 102f, iy, bodyPaint)
            canvas.drawText("Order Status:", col2X, iy, sectionPaint)
            canvas.drawText(orderStatus.displayLabel, col2X + 78f, iy, bodyPaint)
            iy += 18f

            canvas.drawText("Payment:", margin + 12f, iy, sectionPaint)
            canvas.drawText(paymentLabel, margin + 102f, iy, bodyPaint)
            canvas.drawText("Served By:", col2X, iy, sectionPaint)
            canvas.drawText(order.handledByStaffId.ifBlank { "Oak & Smoke Desk" }, col2X + 78f, iy, bodyPaint)
            iy += 20f

            canvas.drawLine(margin + 12f, iy - 6f, virtualWidth - margin - 12f, iy - 6f, dividerPaint)
            iy += 10f

            canvas.drawText("Customer:", margin + 12f, iy, sectionPaint)
            canvas.drawText(order.customerName.ifBlank { "Walk-In Guest" }, margin + 102f, iy, bodyPaint)
            canvas.drawText("Phone:", col2X, iy, sectionPaint)
            canvas.drawText(order.customerPhone.ifBlank { "N/A" }, col2X + 78f, iy, bodyPaint)
            iy += 18f

            canvas.drawText("Address / Table:", margin + 12f, iy, sectionPaint)
            iy += 15f
            locationWrapped.forEach { line ->
                canvas.drawText(line, margin + 12f, iy, bodyPaint)
                iy += 14f
            }

            y += infoBoxHeight + 22f

            val colNoX = margin
            val colItemX = margin + 26f
            val colQtyX = margin + 300f
            val colRateX = margin + 350f
            val colAmtX = margin + 432f

            canvas.drawText("#", colNoX, y, sectionPaint)
            canvas.drawText("ITEM DESCRIPTION", colItemX, y, sectionPaint)
            canvas.drawText("QTY", colQtyX, y, sectionPaint)
            canvas.drawText("RATE", colRateX, y, sectionPaint)
            canvas.drawText("AMOUNT", colAmtX, y, sectionPaint)
            y += 8f
            canvas.drawLine(margin, y, virtualWidth - margin, y, boldDividerPaint)
            y += 18f

            order.parsedLineItems().forEachIndexed { idx, lineItem ->
                val nameLines = wrapText(lineItem.name, bodyPaint, 264f)
                ensureSpace(nameLines.size * 15f + 14f)
                canvas.drawText("${idx + 1}", colNoX, y, monoPaint)
                nameLines.forEachIndexed { lIdx, textLine ->
                    canvas.drawText(textLine, colItemX, y + (lIdx * 14f), bodyPaint)
                }
                canvas.drawText("${lineItem.qty}", colQtyX, y, monoPaint)
                val rateStr = if (lineItem.unitPricePkr > 0L) formatPkr(lineItem.unitPricePkr) else "—"
                val amtStr = if (lineItem.lineTotalPkr > 0L) formatPkr(lineItem.lineTotalPkr) else "—"
                canvas.drawText(rateStr, colRateX, y, monoPaint)
                canvas.drawText(amtStr, colAmtX, y, monoPaint)
                y += (nameLines.size * 14f) + 8f
                canvas.drawLine(margin, y - 4f, virtualWidth - margin, y - 4f, dividerPaint)
                y += 8f
            }

            ensureSpace(210f)
            y += 8f
            val labelX = margin + 210f
            val valX = margin + 410f

            canvas.drawText("Total Items:", labelX, y, bodyPaint)
            canvas.drawText("${order.itemCount}", valX, y, monoPaint)
            y += 17f

            canvas.drawText("Subtotal (PKR):", labelX, y, bodyPaint)
            canvas.drawText(formatPkr(order.subtotalPkr), valX, y, monoPaint)
            y += 17f

            if (order.discountPkr > 0L || order.loyaltyPointsRedeemed > 0L) {
                val discTitle = when {
                    order.discountLabel.isNotBlank() -> order.discountLabel.take(28)
                    order.loyaltyPointsRedeemed > 0L -> "Loyalty (${order.loyaltyPointsRedeemed} pts)"
                    else -> "Discount"
                }
                canvas.drawText("$discTitle:", labelX, y, bodyPaint)
                canvas.drawText("-${formatPkr(order.discountPkr)}", valX, y, monoPaint)
                y += 17f
            }

            if (order.taxPkr > 0L) {
                val taxName = order.taxLabel.ifBlank { "Tax" }.take(20)
                val pctSuffix = if (order.taxPercent > 0L) " (${order.taxPercent}%)" else ""
                canvas.drawText("$taxName$pctSuffix:", labelX, y, bodyPaint)
                canvas.drawText("+${formatPkr(order.taxPkr)}", valX, y, monoPaint)
                y += 17f
            }

            if (order.serviceChargePkr > 0L) {
                val svcSuffix = if (order.serviceChargePercent > 0L) " (${order.serviceChargePercent}%)" else ""
                canvas.drawText("Service Charges$svcSuffix:", labelX, y, bodyPaint)
                canvas.drawText("+${formatPkr(order.serviceChargePkr)}", valX, y, monoPaint)
                y += 17f
            }

            if (order.deliveryFeePkr > 0L) {
                canvas.drawText("Delivery Charges:", labelX, y, bodyPaint)
                canvas.drawText("+${formatPkr(order.deliveryFeePkr)}", valX, y, monoPaint)
                y += 17f
            }

            y += 4f
            canvas.drawRoundRect(labelX - 10f, y, virtualWidth - margin, y + 34f, 6f, 6f, totalFillPaint)
            canvas.drawText("GRAND TOTAL:", labelX, y + 22f, sectionPaint)
            canvas.drawText(formatPkr(order.totalPkr), valX - 10f, y + 22f, totalPaint)
            y += 48f

            if (order.notes.isNotBlank()) {
                ensureSpace(46f)
                canvas.drawText("Order Notes:", margin, y, sectionPaint)
                y += 14f
                wrapText(order.notes, bodyPaint, contentWidth).forEach { noteLine ->
                    ensureSpace(15f)
                    canvas.drawText(noteLine, margin, y, bodyPaint)
                    y += 14f
                }
                y += 10f
            }

            ensureSpace(48f)
            canvas.drawLine(margin, y, virtualWidth - margin, y, dividerPaint)
            y += 18f
            canvas.drawText("Thank you for dining with Oak & Smoke Restaurant Hasilpur!", margin, y, sectionPaint)
            y += 14f
            canvas.drawText("All amounts are in Pakistani Rupees (PKR). Please keep this bill for your records.", margin, y, mutedPaint)

            doc.finishPage(page)
        }
    }
}
