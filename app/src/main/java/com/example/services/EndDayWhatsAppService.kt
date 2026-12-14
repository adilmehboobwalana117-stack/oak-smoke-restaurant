package com.example.services

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderType
import com.example.data.VendorPaymentMethod
import com.example.data.formatPkr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Formats and sends the Oak & Smoke End-of-Day Closing Report directly to the Owner's WhatsApp
 * via `https://wa.me/<phone>?text=...` (works with both WhatsApp Messenger & WhatsApp Business,
 * requires zero restricted permissions, and falls back gracefully to Android Share sheet).
 */
object EndDayWhatsAppService {

    /**
     * Normalizes Pakistani (`03xx...`, `3xx...`, `+92...`, `0092...`) and international phone
     * numbers into digits-only E.164 format required by `https://wa.me/<digits>`.
     * Returns empty string if input has fewer than 10 valid digits.
     */
    fun normalizeWhatsAppPhone(rawPhone: String): String {
        val trimmed = rawPhone.trim()
        if (trimmed.isBlank()) return ""
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.length < 10) return ""
        val normalized = when {
            digitsOnly.startsWith("00") && digitsOnly.length >= 12 -> digitsOnly.drop(2)
            digitsOnly.startsWith("0") && digitsOnly.length == 11 -> "92" + digitsOnly.drop(1)
            digitsOnly.startsWith("3") && digitsOnly.length == 10 -> "92$digitsOnly"
            else -> digitsOnly
        }
        return if (normalized.length in 10..15) normalized else ""
    }

    /**
     * Builds a comprehensive, clean WhatsApp-formatted End-of-Day Closing Report containing:
     * - Delivered orders, gross sales, total daily expenses, and net profit (PKR)
     * - Order breakdown by Dine-In, Delivery, Takeaway, and Call/WhatsApp
     * - Daily expenses by category & payment method
     * - Itemized daily expenses with vendor names, payment method, and description
     * - Unpaid vendor credit summary & low-stock alerts
     */
    fun buildEndOfDayWhatsAppReport(
        snapshot: FinancialReportSnapshot,
        todayOrders: List<OrderRecord> = emptyList(),
        closedByLabel: String = "Owner / Manager",
        lowStockCount: Int = 0,
        closingNotes: String = "",
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        val timeText = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(timestampMillis))
        val deliveredOrders = todayOrders.filter { it.status.equals("DELIVERED", ignoreCase = true) }
        val dineInCount = deliveredOrders.count { OrderType.fromRaw(it.orderType) == OrderType.DINE_IN }
        val deliveryCount = deliveredOrders.count { OrderType.fromRaw(it.orderType) == OrderType.COD_DELIVERY }
        val takeawayCount = deliveredOrders.count { OrderType.fromRaw(it.orderType) == OrderType.TAKEAWAY }
        val callWaCount = deliveredOrders.count {
            val ch = OrderChannel.fromRaw(it.orderChannel)
            ch == OrderChannel.CALL || ch == OrderChannel.WHATSAPP
        }

        return buildString {
            appendLine("*OAK & SMOKE RESTAURANT HASILPUR*")
            appendLine("*END OF DAY CLOSING REPORT*")
            appendLine("Date: ${snapshot.periodKey}")
            appendLine("Closed At: $timeText")
            appendLine("Closed By: $closedByLabel")
            appendLine("--------------------------------")
            appendLine("*FINANCIAL SUMMARY*")
            appendLine("Delivered Orders: ${snapshot.deliveredOrderCount}")
            if (snapshot.activeOrderCount > 0) {
                appendLine("Pending / Active Orders: ${snapshot.activeOrderCount}")
            }
            appendLine("Avg Order Value: ${formatPkr(snapshot.averageTicketPkr)}")
            appendLine("Gross Sales: ${formatPkr(snapshot.grossSalesPkr)}")
            appendLine("Total Expenses: ${formatPkr(snapshot.totalExpensesPkr)}")
            appendLine("*NET PROFIT: ${formatPkr(snapshot.netProfitPkr)}*")

            if (deliveredOrders.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("*ORDER CHANNELS*")
                appendLine("Dine-In: $dineInCount | Delivery: $deliveryCount | Takeaway: $takeawayCount")
                if (callWaCount > 0) {
                    appendLine("Call / WhatsApp Orders: $callWaCount")
                }
            }

            val nonZeroCats = snapshot.expensesByCategory.filter { it.value > 0L }
            if (nonZeroCats.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("*EXPENSES BY CATEGORY*")
                nonZeroCats.forEach { (cat, amt) ->
                    appendLine("- ${cat.displayLabel}: ${formatPkr(amt)}")
                }
            }

            val nonZeroMethods = snapshot.expensesByPaymentMethod.filter { it.value > 0L }
            if (nonZeroMethods.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("*VENDOR PAYMENT METHODS*")
                nonZeroMethods.forEach { (method, amt) ->
                    appendLine("- ${method.displayLabel}: ${formatPkr(amt)}")
                }
            }

            if (snapshot.filteredExpenses.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("*DAILY EXPENSES (${snapshot.filteredExpenses.size})*")
                snapshot.filteredExpenses.take(15).forEachIndexed { idx, exp ->
                    val methodLbl = VendorPaymentMethod.fromRaw(exp.paymentMethod).displayLabel
                    val statusTag = if (exp.paymentStatus != "PAID") " [${exp.paymentStatus}]" else ""
                    val vendorPart = if (exp.vendorName.isNotBlank()) " | ${exp.vendorName}" else ""
                    appendLine("${idx + 1}. ${exp.title}: ${formatPkr(exp.amountPkr)}$vendorPart ($methodLbl)$statusTag")
                    val desc = exp.paymentDescription.ifBlank { exp.notes }.trim()
                    if (desc.isNotBlank()) {
                        appendLine("   Note: ${desc.take(65)}")
                    }
                }
                if (snapshot.filteredExpenses.size > 15) {
                    appendLine("... +${snapshot.filteredExpenses.size - 15} more expenses (see full PDF)")
                }
            }

            val unpaidVendors = snapshot.vendorSummary.filter { it.creditPendingPkr > 0L }
            if (unpaidVendors.isNotEmpty()) {
                appendLine("--------------------------------")
                appendLine("*UNPAID VENDOR CREDIT*")
                unpaidVendors.take(6).forEach { v ->
                    appendLine("- ${v.vendorName}: ${formatPkr(v.creditPendingPkr)} pending")
                }
            }

            if (lowStockCount > 0) {
                appendLine("--------------------------------")
                appendLine("*LOW STOCK ALERTS:* $lowStockCount item(s) need restock")
            }

            if (closingNotes.isNotBlank()) {
                appendLine("--------------------------------")
                appendLine("*CLOSING NOTE:* ${closingNotes.trim().take(200)}")
            }

            appendLine("--------------------------------")
            append("Sent from Oak & Smoke POS")
        }.trim()
    }

    /**
     * Builds the direct `https://wa.me/<phone>?text=<encoded>` URL for WhatsApp.
     */
    fun buildWhatsAppUrl(rawPhone: String, message: String): String {
        val normalized = normalizeWhatsAppPhone(rawPhone)
        val encoded = Uri.encode(message)
        return if (normalized.isNotBlank()) {
            "https://wa.me/$normalized?text=$encoded"
        } else {
            "https://wa.me/?text=$encoded"
        }
    }

    /**
     * Opens the Owner's WhatsApp chat pre-filled with the complete End-of-Day Closing Report.
     * Falls back to Android's share sheet if no WhatsApp handler is available.
     */
    fun sendReportToOwnerWhatsApp(
        context: Context,
        ownerWhatsAppPhone: String,
        reportText: String
    ): Result<Unit> {
        val normalized = normalizeWhatsAppPhone(ownerWhatsAppPhone)
        if (normalized.isBlank()) {
            return Result.failure(
                IllegalArgumentException("Enter a valid Owner WhatsApp number (e.g., 03001234567 or +923001234567).")
            )
        }
        val waUrl = buildWhatsAppUrl(normalized, reportText)
        return try {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(waUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            Result.success(Unit)
        } catch (_: Exception) {
            try {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Oak & Smoke End of Day Report")
                    putExtra(Intent.EXTRA_TEXT, reportText)
                }
                val chooser = Intent.createChooser(shareIntent, "Send End of Day Report to Owner").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
