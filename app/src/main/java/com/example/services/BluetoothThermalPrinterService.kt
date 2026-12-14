package com.example.services

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.OfflinePosVault
import com.example.data.OrderRecord
import com.example.data.OrderType
import com.example.data.SalaryCycle
import com.example.data.SalaryPaymentMethod
import com.example.data.SalaryPayoutStatus
import com.example.data.SavedThermalPrinter
import com.example.data.StaffSalaryPayout
import com.example.data.formatPkr
import com.example.data.formatTimestampShort
import com.example.data.parsedLineItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PairedBluetoothPrinter(
    val name: String,
    val address: String
)

/**
 * 100% Offline Bluetooth Classic SPP (ESC/POS) Thermal Printer Service.
 * Supports 58mm (32-col), 76mm (42-col), and 80mm (48-col) thermal receipt printers with zero internet required.
 */
object BluetoothThermalPrinterService {
    fun columnsForWidthMm(paperWidthMm: Int): Int = when {
        paperWidthMm <= 58 -> 32
        paperWidthMm in 59..77 -> 42
        else -> 48
    }
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    // ESC/POS byte commands
    private val CMD_INIT = byteArrayOf(0x1B, 0x40)
    private val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val CMD_DOUBLE_SIZE = byteArrayOf(0x1D, 0x21, 0x11)
    private val CMD_NORMAL_SIZE = byteArrayOf(0x1D, 0x21, 0x00)
    private val CMD_FEED_AND_CUT = byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00)

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun getBluetoothAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(context: Context): Result<List<PairedBluetoothPrinter>> {
        if (!hasBluetoothConnectPermission(context)) {
            return Result.failure(SecurityException("Bluetooth permission is required to view paired printers."))
        }
        val adapter = getBluetoothAdapter(context)
            ?: return Result.failure(IllegalStateException("Bluetooth hardware is not available on this device."))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Turn on Bluetooth in Android Settings to connect your thermal printer."))
        }
        val devices = adapter.bondedDevices.orEmpty()
            .map { dev: BluetoothDevice ->
                PairedBluetoothPrinter(
                    name = dev.name?.ifBlank { dev.address } ?: dev.address,
                    address = dev.address
                )
            }
            .sortedBy { it.name }
        return Result.success(devices)
    }

    suspend fun printTestSlip(context: Context, printer: SavedThermalPrinter): Result<Unit> {
        val cols = columnsForWidthMm(printer.paperWidthMm)
        val bytes = buildEscPosPayload {
            write(CMD_ALIGN_CENTER)
            write(CMD_BOLD_ON)
            write(CMD_DOUBLE_SIZE)
            line("OAK & SMOKE")
            write(CMD_NORMAL_SIZE)
            line("Hasilpur · Offline Thermal POS")
            write(CMD_BOLD_OFF)
            divider(cols)
            write(CMD_ALIGN_LEFT)
            line("Printer: ${printer.name}")
            line("Width: ${printer.paperWidthMm}mm ($cols chars)")
            line("Time: ${SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.US).format(Date())}")
            line("Mode: 100% Offline Ready")
            divider(cols)
            write(CMD_ALIGN_CENTER)
            line("TEST PRINT SUCCESSFUL!")
        }
        return sendRawBytes(context, printer.address, bytes)
    }

    suspend fun printKitchenTicket(
        context: Context,
        order: OrderRecord,
        printerOverride: SavedThermalPrinter? = null
    ): Result<Unit> {
        val printer = printerOverride ?: OfflinePosVault.loadPrinterPreference(context)
            ?: return Result.failure(IllegalStateException("No Bluetooth thermal printer selected. Tap Printer Setup first."))
        val cols = columnsForWidthMm(printer.paperWidthMm)
        val orderType = OrderType.fromRaw(order.orderType)
        val bytes = buildEscPosPayload {
            write(CMD_ALIGN_CENTER)
            write(CMD_BOLD_ON)
            write(CMD_DOUBLE_SIZE)
            line("KITCHEN KOT")
            write(CMD_NORMAL_SIZE)
            line("OAK & SMOKE HASILPUR")
            write(CMD_BOLD_OFF)
            divider(cols)
            write(CMD_ALIGN_LEFT)
            write(CMD_BOLD_ON)
            line("ORDER: ${order.orderNumber}")
            val tbl = if (order.tableLabel.isNotBlank()) " | ${order.tableLabel}" else ""
            line("TYPE:  ${orderType.displayLabel.uppercase(Locale.US)}$tbl")
            write(CMD_BOLD_OFF)
            line("Time:  ${formatTimestampShort(order.createdAt)}")
            if (order.handledByStaffId.isNotBlank()) {
                line("Staff: ${order.handledByStaffId}")
            }
            divider(cols)
            write(CMD_BOLD_ON)
            line(twoCol("QTY  DISH", "PREP", cols))
            write(CMD_BOLD_OFF)
            order.parsedLineItems().forEach { item ->
                write(CMD_BOLD_ON)
                wrapLines("${item.qty}x ${item.name}", cols).forEach { line(it) }
                write(CMD_BOLD_OFF)
            }
            divider(cols)
            if (order.notes.isNotBlank()) {
                write(CMD_BOLD_ON)
                line("NOTES:")
                write(CMD_BOLD_OFF)
                wrapLines(order.notes, cols).forEach { line(it) }
                divider(cols)
            }
            write(CMD_ALIGN_CENTER)
            line("KITCHEN COPY - NO PRICES")
        }
        return sendRawBytes(context, printer.address, bytes)
    }

    suspend fun printCustomerBill(
        context: Context,
        order: OrderRecord,
        printerOverride: SavedThermalPrinter? = null
    ): Result<Unit> {
        val printer = printerOverride ?: OfflinePosVault.loadPrinterPreference(context)
            ?: return Result.failure(IllegalStateException("No Bluetooth thermal printer selected. Tap Printer Setup first."))
        val cols = columnsForWidthMm(printer.paperWidthMm)
        val orderType = OrderType.fromRaw(order.orderType)
        val bytes = buildEscPosPayload {
            write(CMD_ALIGN_CENTER)
            write(CMD_BOLD_ON)
            write(CMD_DOUBLE_SIZE)
            line("OAK & SMOKE")
            write(CMD_NORMAL_SIZE)
            line("RESTAURANT HASILPUR")
            write(CMD_BOLD_OFF)
            line("Karahi · Smoked BBQ · Platters")
            divider(cols)
            write(CMD_ALIGN_LEFT)
            line(twoCol("Bill: ${order.orderNumber}", orderType.displayLabel, cols))
            if (order.tableLabel.isNotBlank()) {
                line("Table: ${order.tableLabel}")
            }
            line("Date:  ${formatTimestampShort(order.createdAt)}")
            if (order.customerName.isNotBlank()) {
                line("Guest: ${order.customerName.take(cols - 7)}")
            }
            if (order.customerPhone.isNotBlank()) {
                line("Phone: ${order.customerPhone}")
            }
            if (order.deliveryAddress.isNotBlank() && order.orderType == OrderType.COD_DELIVERY.name) {
                wrapLines("Addr: ${order.deliveryAddress}", cols).forEach { line(it) }
            }
            divider(cols)
            write(CMD_BOLD_ON)
            line(twoCol("ITEM", "PKR", cols))
            write(CMD_BOLD_OFF)
            order.parsedLineItems().forEach { item ->
                val priceStr = if (item.lineTotalPkr > 0L) formatPkr(item.lineTotalPkr) else ""
                val title = "${item.qty}x ${item.name}"
                if (title.length + priceStr.length + 1 <= cols) {
                    line(twoCol(title, priceStr, cols))
                } else {
                    wrapLines(title, cols).forEach { line(it) }
                    line(twoCol("  @${formatPkr(item.unitPricePkr)}", priceStr, cols))
                }
            }
            divider(cols)
            line(twoCol("Subtotal:", formatPkr(order.subtotalPkr), cols))
            if (order.discountPkr > 0L) {
                val discLbl = order.discountLabel.ifBlank { "Discount" }.take(18)
                line(twoCol("$discLbl:", "-${formatPkr(order.discountPkr)}", cols))
            }
            if (order.taxPkr > 0L) {
                val taxName = order.taxLabel.ifBlank { "Tax" }.take(12)
                val pctSuffix = if (order.taxPercent > 0L) " ${order.taxPercent}%" else ""
                line(twoCol("$taxName$pctSuffix:", "+${formatPkr(order.taxPkr)}", cols))
            }
            if (order.serviceChargePkr > 0L) {
                val svcSuffix = if (order.serviceChargePercent > 0L) " ${order.serviceChargePercent}%" else ""
                line(twoCol("Service$svcSuffix:", "+${formatPkr(order.serviceChargePkr)}", cols))
            }
            if (order.deliveryFeePkr > 0L) {
                line(twoCol("Delivery Chg:", "+${formatPkr(order.deliveryFeePkr)}", cols))
            }
            divider(cols)
            write(CMD_BOLD_ON)
            line(twoCol("GRAND TOTAL:", formatPkr(order.totalPkr), cols))
            write(CMD_BOLD_OFF)
            val payMode = if (order.paymentMethod == "CASH_COUNTER") "Cash at Counter" else "Cash on Delivery"
            line(twoCol("Payment:", payMode, cols))
            divider(cols)
            write(CMD_ALIGN_CENTER)
            line("Thank you for dining with us!")
            line("Oak & Smoke Hasilpur")
        }
        return sendRawBytes(context, printer.address, bytes)
    }

    suspend fun printFinancialSummary(
        context: Context,
        snapshot: FinancialReportSnapshot,
        printerOverride: SavedThermalPrinter? = null
    ): Result<Unit> {
        val printer = printerOverride ?: OfflinePosVault.loadPrinterPreference(context)
            ?: return Result.failure(IllegalStateException("No Bluetooth thermal printer selected. Tap Printer Setup first."))
        val cols = columnsForWidthMm(printer.paperWidthMm)
        val bytes = buildEscPosPayload {
            write(CMD_ALIGN_CENTER)
            write(CMD_BOLD_ON)
            line("OAK & SMOKE HASILPUR")
            line(snapshot.period.displayLabel.uppercase(Locale.US))
            write(CMD_BOLD_OFF)
            line("Period: ${snapshot.periodKey}")
            divider(cols)
            write(CMD_ALIGN_LEFT)
            line(twoCol("Delivered Orders:", "${snapshot.deliveredOrderCount}", cols))
            line(twoCol("Gross Sales:", formatPkr(snapshot.grossSalesPkr), cols))
            line(twoCol("Total Expenses:", formatPkr(snapshot.totalExpensesPkr), cols))
            divider(cols)
            write(CMD_BOLD_ON)
            line(twoCol("NET PROFIT:", formatPkr(snapshot.netProfitPkr), cols))
            write(CMD_BOLD_OFF)
            divider(cols)
            write(CMD_BOLD_ON)
            line("EXPENSES BY CATEGORY")
            write(CMD_BOLD_OFF)
            snapshot.expensesByCategory.filter { it.value > 0L }.forEach { (cat, amt) ->
                line(twoCol(cat.displayLabel.take(cols - 12), formatPkr(amt), cols))
            }
            val nonZeroPayMethods = snapshot.expensesByPaymentMethod.filter { it.value > 0L }
            if (nonZeroPayMethods.isNotEmpty()) {
                divider(cols)
                write(CMD_BOLD_ON)
                line("PAYMENT METHODS (VENDORS)")
                write(CMD_BOLD_OFF)
                nonZeroPayMethods.forEach { (method, amt) ->
                    line(twoCol(method.displayLabel.take(cols - 12), formatPkr(amt), cols))
                }
            }
            if (snapshot.filteredExpenses.isNotEmpty()) {
                divider(cols)
                write(CMD_BOLD_ON)
                line("DAILY EXPENSES (${snapshot.filteredExpenses.size})")
                write(CMD_BOLD_OFF)
                snapshot.filteredExpenses.take(12).forEach { exp ->
                    val methodLbl = com.example.data.VendorPaymentMethod.fromRaw(exp.paymentMethod).displayLabel
                    line(twoCol(exp.title.take(cols - 12), formatPkr(exp.amountPkr), cols))
                    val vLine = buildList {
                        if (exp.vendorName.isNotBlank()) add(exp.vendorName.take(18))
                        add(methodLbl)
                        if (exp.paymentStatus != "PAID") add(exp.paymentStatus)
                    }.joinToString(" | ")
                    wrapLines("  $vLine", cols).forEach { line(it) }
                    val desc = exp.paymentDescription.ifBlank { exp.notes }
                    if (desc.isNotBlank()) {
                        wrapLines("  ${desc.take(64)}", cols).forEach { line(it) }
                    }
                }
            }
            if (snapshot.vendorSummary.isNotEmpty()) {
                divider(cols)
                write(CMD_BOLD_ON)
                line("TOP VENDORS")
                write(CMD_BOLD_OFF)
                snapshot.vendorSummary.take(6).forEach { v ->
                    line(twoCol(v.vendorName.take(cols - 12), formatPkr(v.totalAmountPkr), cols))
                    if (v.creditPendingPkr > 0L) {
                        line(twoCol("  Unpaid Credit:", formatPkr(v.creditPendingPkr), cols))
                    }
                }
            }
            divider(cols)
            write(CMD_ALIGN_CENTER)
            line("Printed Offline · ${SimpleDateFormat("dd MMM hh:mm a", Locale.US).format(Date())}")
        }
        return sendRawBytes(context, printer.address, bytes)
    }

    suspend fun printSalarySlip(
        context: Context,
        payout: StaffSalaryPayout,
        printerOverride: SavedThermalPrinter? = null
    ): Result<Unit> {
        val printer = printerOverride ?: OfflinePosVault.loadPrinterPreference(context)
            ?: return Result.failure(IllegalStateException("No Bluetooth thermal printer selected. Tap Printer Setup first."))
        val cols = columnsForWidthMm(printer.paperWidthMm)
        val cycleLabel = SalaryCycle.fromRaw(payout.payCycle).displayLabel.uppercase(Locale.US)
        val statusLabel = SalaryPayoutStatus.fromRaw(payout.paymentStatus).displayLabel
        val methodLabel = SalaryPaymentMethod.fromRaw(payout.paymentMethod).displayLabel
        val bytes = buildEscPosPayload {
            write(CMD_ALIGN_CENTER)
            write(CMD_BOLD_ON)
            write(CMD_DOUBLE_SIZE)
            line("SALARY SLIP")
            write(CMD_NORMAL_SIZE)
            line("OAK & SMOKE HASILPUR")
            line("$cycleLabel ($statusLabel)")
            write(CMD_BOLD_OFF)
            divider(cols)
            write(CMD_ALIGN_LEFT)
            line("Staff:  ${payout.staffName}")
            line("ID:     ${payout.staffId} (${payout.roleTier})")
            line("Period: ${payout.periodKey}")
            line("Paid:   ${payout.dateKey}")
            line("Method: $methodLabel")
            divider(cols)
            line("Duty: ${payout.presentDays}P / ${payout.halfDays}HD / ${payout.absentDays}A / ${payout.dayOffDays}OFF")
            divider(cols)
            line(twoCol("Base Salary:", formatPkr(payout.baseAmountPkr), cols))
            if (payout.bonusPkr > 0L) {
                line(twoCol("Bonus (+):", formatPkr(payout.bonusPkr), cols))
            }
            if (payout.advanceOrDeductionPkr > 0L) {
                line(twoCol("Adv/Deduct (-):", formatPkr(payout.advanceOrDeductionPkr), cols))
            }
            divider(cols)
            write(CMD_BOLD_ON)
            line(twoCol("NET PAID:", formatPkr(payout.netPaidPkr), cols))
            write(CMD_BOLD_OFF)
            if (payout.notes.isNotBlank()) {
                divider(cols)
                wrapLines("Note: ${payout.notes}", cols).forEach { line(it) }
            }
            divider(cols)
            line("Authorized: ${payout.paidByRole}")
            line("Sign: ______________________")
            write(CMD_ALIGN_CENTER)
            line("Printed Offline · ${SimpleDateFormat("dd MMM hh:mm a", Locale.US).format(Date())}")
        }
        return sendRawBytes(context, printer.address, bytes)
    }

    suspend fun printPayrollSummary(
        context: Context,
        title: String,
        periodLabel: String,
        linesData: List<Pair<String, String>>,
        totalEarnedPkr: Long,
        totalPaidPkr: Long,
        totalBalancePkr: Long,
        printerOverride: SavedThermalPrinter? = null
    ): Result<Unit> {
        val printer = printerOverride ?: OfflinePosVault.loadPrinterPreference(context)
            ?: return Result.failure(IllegalStateException("No Bluetooth thermal printer selected. Tap Printer Setup first."))
        val cols = columnsForWidthMm(printer.paperWidthMm)
        val bytes = buildEscPosPayload {
            write(CMD_ALIGN_CENTER)
            write(CMD_BOLD_ON)
            write(CMD_DOUBLE_SIZE)
            line("PAYROLL SHEET")
            write(CMD_NORMAL_SIZE)
            line("OAK & SMOKE HASILPUR")
            line(title.uppercase(Locale.US))
            line(periodLabel)
            write(CMD_BOLD_OFF)
            divider(cols)
            write(CMD_ALIGN_LEFT)
            line(twoCol("Total Earned:", formatPkr(totalEarnedPkr), cols))
            line(twoCol("Total Paid:", formatPkr(totalPaidPkr), cols))
            write(CMD_BOLD_ON)
            line(twoCol("Balance Due:", formatPkr(totalBalancePkr), cols))
            write(CMD_BOLD_OFF)
            divider(cols)
            linesData.forEach { (left, right) ->
                line(twoCol(left.take((cols - right.length - 1).coerceAtLeast(8)), right, cols))
            }
            divider(cols)
            write(CMD_ALIGN_CENTER)
            line("Printed Offline · ${SimpleDateFormat("dd MMM hh:mm a", Locale.US).format(Date())}")
        }
        return sendRawBytes(context, printer.address, bytes)
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendRawBytes(context: Context, macAddress: String, payload: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!hasBluetoothConnectPermission(context)) {
                return@withContext Result.failure(SecurityException("Grant Bluetooth permission in Printer Setup to print."))
            }
            val adapter = getBluetoothAdapter(context)
                ?: return@withContext Result.failure(IllegalStateException("Bluetooth unavailable on this device."))
            if (!adapter.isEnabled) {
                return@withContext Result.failure(IllegalStateException("Turn on Bluetooth to print to your thermal printer."))
            }
            var socket: android.bluetooth.BluetoothSocket? = null
            try {
                val device = adapter.getRemoteDevice(macAddress)
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket.connect()
                val out = socket.outputStream
                out.write(payload)
                out.flush()
                Result.success(Unit)
            } catch (e: Exception) {
                Result.failure(IllegalStateException("Thermal printer connection failed: ${e.localizedMessage ?: "Ensure printer is powered on and paired."}"))
            } finally {
                try {
                    socket?.close()
                } catch (_: Exception) {
                }
            }
        }

    private class EscPosBuilder {
        private val out = ByteArrayOutputStream()
        init {
            out.write(CMD_INIT)
        }
        fun write(cmd: ByteArray) = out.write(cmd)
        fun line(text: String) {
            val asciiSafe = text
                .replace("·", "-")
                .replace("—", "-")
                .replace("–", "-")
                .replace("Rs.", "Rs.")
            out.write(asciiSafe.toByteArray(Charsets.US_ASCII))
            out.write(0x0A)
        }
        fun divider(cols: Int) = line("-".repeat(cols))
        fun toByteArray(): ByteArray {
            out.write(CMD_FEED_AND_CUT)
            return out.toByteArray()
        }
    }

    private fun buildEscPosPayload(block: EscPosBuilder.() -> Unit): ByteArray {
        val builder = EscPosBuilder()
        builder.block()
        return builder.toByteArray()
    }

    private fun twoCol(left: String, right: String, cols: Int): String {
        val cleanLeft = left.trim()
        val cleanRight = right.trim()
        val spaces = (cols - cleanLeft.length - cleanRight.length).coerceAtLeast(1)
        return cleanLeft.take((cols - cleanRight.length - 1).coerceAtLeast(1)) + " ".repeat(spaces) + cleanRight
    }

    private fun wrapLines(text: String, cols: Int): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (candidate.length <= cols) {
                current = candidate
            } else {
                if (current.isNotEmpty()) lines.add(current)
                current = word.take(cols)
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }
}
