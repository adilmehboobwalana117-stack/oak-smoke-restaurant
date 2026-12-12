package com.example

import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.ExpensePaymentStatus
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.PermanentVendor
import com.example.data.VendorPaymentMethod
import com.example.data.currentMonthKey
import com.example.data.todayDateKey
import com.example.services.FinancialReportService
import com.example.services.ReportPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VendorExpenseReportTest {

    @Test
    fun permanentVendor_formatsBankAndWalletSummaryCleanly() {
        val vendor = PermanentVendor(
            id = "v1",
            vendorName = "Hasilpur Fresh Meats",
            bankName = "Meezan Bank",
            accountTitle = "Tariq Mahmood",
            accountNumber = "01020104556677",
            iban = "PK36MEZN0001020104556677",
            mobileWalletNumber = "0300-7711223"
        )
        val summary = vendor.formattedBankSummary()
        assertTrue(summary.contains("Meezan Bank"))
        assertTrue(summary.contains("Tariq Mahmood"))
        assertTrue(summary.contains("A/C: 01020104556677"))
        assertTrue(summary.contains("IBAN: PK36MEZN0001020104556677"))
        assertTrue(summary.contains("Wallet: 0300-7711223"))
    }

    @Test
    fun vendorPaymentMethod_defaultsToCashOnBlankOrUnknown() {
        assertEquals(VendorPaymentMethod.CASH, VendorPaymentMethod.fromRaw(""))
        assertEquals(VendorPaymentMethod.CASH, VendorPaymentMethod.fromRaw("UNKNOWN_MODE"))
        assertEquals(VendorPaymentMethod.BANK_TRANSFER, VendorPaymentMethod.fromRaw("BANK_TRANSFER"))
        assertEquals(VendorPaymentMethod.EASYPAISA, VendorPaymentMethod.fromRaw("easypaisa"))
        assertEquals(VendorPaymentMethod.RAAST, VendorPaymentMethod.fromRaw("RAAST"))
    }

    @Test
    fun dailyReportSnapshot_aggregatesPaymentMethodsAndPermanentVendorBankDetails() {
        val today = todayDateKey()
        val month = currentMonthKey()
        val permanent = PermanentVendor(
            id = "v_meats",
            vendorName = "Al-Madina Meat House",
            phone = "0301-1234567",
            address = "Main Sabzi Mandi Hasilpur",
            bankName = "HBL",
            accountTitle = "Al-Madina Traders",
            accountNumber = "112233445566",
            defaultPaymentMethod = VendorPaymentMethod.BANK_TRANSFER.name
        )
        val orders = listOf(
            OrderRecord(
                id = "ord1",
                status = OrderStatus.DELIVERED.name,
                totalPkr = 25000L,
                dateKey = today,
                monthKey = month
            )
        )
        val expenses = listOf(
            ExpenseEntry(
                id = "exp1",
                title = "Fresh Mutton 10kg",
                category = ExpenseCategory.INGREDIENTS.name,
                amountPkr = 16000L,
                vendorId = "v_meats",
                vendorName = "Al-Madina Meat House",
                paymentMethod = VendorPaymentMethod.BANK_TRANSFER.name,
                paymentDescription = "HBL online transfer for morning meat supply",
                paymentReference = "TXN-889911",
                paymentStatus = ExpensePaymentStatus.PAID.name,
                dateKey = today,
                monthKey = month
            ),
            ExpenseEntry(
                id = "exp2",
                title = "Oak Charcoal 2 Bags",
                category = ExpenseCategory.CHARCOAL_FUEL.name,
                amountPkr = 4000L,
                vendorName = "Bahawalpur Coal Depot",
                paymentMethod = VendorPaymentMethod.EASYPAISA.name,
                paymentDescription = "EasyPaisa to depot driver",
                paymentStatus = ExpensePaymentStatus.CREDIT.name,
                dateKey = today,
                monthKey = month
            )
        )

        val snapshot = FinancialReportService.buildSnapshot(
            period = ReportPeriod.DAILY,
            orders = orders,
            expenses = expenses,
            staff = emptyList(),
            permanentVendors = listOf(permanent)
        )

        assertEquals(25000L, snapshot.grossSalesPkr)
        assertEquals(20000L, snapshot.totalExpensesPkr)
        assertEquals(5000L, snapshot.netProfitPkr)
        assertEquals(4000L, snapshot.totalVendorCreditPendingPkr)
        assertEquals(16000L, snapshot.expensesByPaymentMethod[VendorPaymentMethod.BANK_TRANSFER])
        assertEquals(4000L, snapshot.expensesByPaymentMethod[VendorPaymentMethod.EASYPAISA])
        assertEquals(0L, snapshot.expensesByPaymentMethod[VendorPaymentMethod.CASH])

        val meatSummary = snapshot.vendorSummary.first { it.vendorName == "Al-Madina Meat House" }
        assertEquals("0301-1234567", meatSummary.vendorPhone)
        assertEquals("Main Sabzi Mandi Hasilpur", meatSummary.vendorAddress)
        assertTrue(meatSummary.vendorBankDetails.contains("HBL"))
        assertEquals("Bank Transfer", meatSummary.paymentMethodsSummary)
        assertEquals(1, snapshot.permanentVendors.size)
    }
}
