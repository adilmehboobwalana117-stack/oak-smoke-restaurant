package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.MenuItem
import com.example.data.OfflinePosVault
import com.example.data.OrderRecord
import com.example.data.PrinterPaperSize
import com.example.data.RestaurantConfig
import com.example.data.VendorPaymentMethod
import com.example.data.currentMonthKey
import com.example.data.todayDateKey
import com.example.services.AppDownloadTarget
import com.example.services.AppPwaQrService
import com.example.services.EndDayWhatsAppService
import com.example.services.FinancialReportService
import com.example.services.LaptopSoftwareService
import com.example.services.ReportPeriod
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EndDayAndQrUpdateTest {

    @Test
    fun normalizeWhatsAppPhone_handlesPakistaniAndInternationalFormats() {
        assertEquals("923001234567", EndDayWhatsAppService.normalizeWhatsAppPhone("0300-1234567"))
        assertEquals("923001234567", EndDayWhatsAppService.normalizeWhatsAppPhone("+92 300 1234567"))
        assertEquals("923001234567", EndDayWhatsAppService.normalizeWhatsAppPhone("0092 300 1234567"))
        assertEquals("923001234567", EndDayWhatsAppService.normalizeWhatsAppPhone("3001234567"))
        assertEquals("", EndDayWhatsAppService.normalizeWhatsAppPhone("12345"))
        assertEquals("", EndDayWhatsAppService.normalizeWhatsAppPhone(""))
    }

    @Test
    fun buildEndOfDayWhatsAppReport_includesSalesExpensesProfitVendorAndPaymentDetails() {
        val today = todayDateKey()
        val month = currentMonthKey()
        val orders = listOf(
            OrderRecord(
                id = "ord-1",
                status = "DELIVERED",
                orderType = "DINE_IN",
                orderChannel = "APP",
                totalPkr = 4500L,
                dateKey = today,
                monthKey = month
            ),
            OrderRecord(
                id = "ord-2",
                status = "DELIVERED",
                orderType = "COD_DELIVERY",
                orderChannel = "WHATSAPP",
                totalPkr = 2500L,
                dateKey = today,
                monthKey = month
            )
        )
        val expenses = listOf(
            ExpenseEntry(
                id = "exp-1",
                title = "Fresh Chicken & Mutton",
                category = ExpenseCategory.INGREDIENTS.name,
                amountPkr = 1800L,
                vendorName = "Al-Madina Meat House",
                paymentMethod = VendorPaymentMethod.EASYPAISA.name,
                paymentStatus = "PAID",
                paymentDescription = "Morning kitchen supply",
                dateKey = today,
                monthKey = month
            ),
            ExpenseEntry(
                id = "exp-2",
                title = "Charcoal Sacks",
                category = ExpenseCategory.UTILITIES.name,
                amountPkr = 700L,
                vendorName = "Hasilpur Coal Depot",
                paymentMethod = VendorPaymentMethod.CREDIT_ACCOUNT.name,
                paymentStatus = "CREDIT",
                paymentDescription = "Pay next Tuesday",
                dateKey = today,
                monthKey = month
            )
        )

        val snapshot = FinancialReportService.buildSnapshot(
            period = ReportPeriod.DAILY,
            orders = orders,
            expenses = expenses,
            staff = emptyList()
        )

        val message = EndDayWhatsAppService.buildEndOfDayWhatsAppReport(
            snapshot = snapshot,
            todayOrders = orders,
            closedByLabel = "Manager Ali",
            lowStockCount = 2,
            closingNotes = "Cash drawer balanced."
        )

        assertTrue(message.contains("END OF DAY CLOSING REPORT"))
        assertTrue(message.contains("Gross Sales: Rs. 7,000"))
        assertTrue(message.contains("Total Expenses: Rs. 2,500"))
        assertTrue(message.contains("NET PROFIT: Rs. 4,500"))
        assertTrue(message.contains("Al-Madina Meat House"))
        assertTrue(message.contains("EasyPaisa"))
        assertTrue(message.contains("UNPAID VENDOR CREDIT"))
        assertTrue(message.contains("Hasilpur Coal Depot"))
        assertTrue(message.contains("LOW STOCK ALERTS:* 2"))
        assertTrue(message.contains("Cash drawer balanced."))

        val url = EndDayWhatsAppService.buildWhatsAppUrl("0300-1234567", message)
        assertTrue(url.startsWith("https://wa.me/923001234567?text="))
    }

    @Test
    fun appendVersionTag_updatesExistingVersionPreservesQueryAndFragmentAndSkipsPlayStore() {
        assertEquals(
            "https://example.com/download.html?v=6",
            AppPwaQrService.appendVersionTag("https://example.com/download.html", 6)
        )
        assertEquals(
            "https://example.com/download.html?v=7",
            AppPwaQrService.appendVersionTag("https://example.com/download.html?v=5", 7)
        )
        assertEquals(
            "https://example.com/download.html?portal=staff&v=8#pos",
            AppPwaQrService.appendVersionTag("https://example.com/download.html?portal=staff&v=5#pos", 8)
        )
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.aistudio.oakandsmoke.hsplrk",
            AppPwaQrService.appendVersionTag(
                "https://play.google.com/store/apps/details?id=com.aistudio.oakandsmoke.hsplrk",
                9
            )
        )
    }

    @Test
    fun resolveTargetUrl_autoUpdatesQrLinkWhenRemoteAppVersionIncreases() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val currentCode = BuildConfig.VERSION_CODE
        val nextCode = currentCode + 1

        val urlCurrent = AppPwaQrService.resolveTargetUrl(
            context = context,
            target = AppDownloadTarget.PUBLIC_DOWNLOAD,
            latestVersionCode = currentCode
        )
        AppPwaQrService.cacheLatestAppVersion(context, nextCode, "${nextCode}.0")
        val urlNext = AppPwaQrService.resolveTargetUrl(
            context = context,
            target = AppDownloadTarget.PUBLIC_DOWNLOAD,
            latestVersionCode = nextCode
        )

        assertTrue(urlCurrent.contains("v=$currentCode"))
        assertTrue(urlNext.contains("v=$nextCode"))
        assertNotEquals(urlCurrent, urlNext)
        assertEquals("${nextCode}.0", AppPwaQrService.getEffectiveVersionName(context, nextCode, "${nextCode}.0"))

        val playUrl = AppPwaQrService.resolveTargetUrl(
            context = context,
            target = AppDownloadTarget.ANDROID_PLAY,
            latestVersionCode = nextCode
        )
        assertFalse(playUrl.contains("v=$nextCode"))
    }

    @Test
    fun restaurantAndOwnerPhoneNumbers_defaultSeparatelyAndUpdateIndependently() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val cfg = RestaurantConfig()
        assertEquals("+923064621122", cfg.restaurantPhoneNumber)
        assertEquals("+923070666586", cfg.ownerWhatsAppNumber)
        assertNotEquals(cfg.restaurantPhoneNumber, cfg.ownerWhatsAppNumber)

        assertEquals("+923064621122", OfflinePosVault.loadRestaurantPhoneNumber(context))
        assertEquals("+923070666586", OfflinePosVault.loadOwnerWhatsAppNumber(context))

        OfflinePosVault.saveRestaurantPhoneNumber(context, "+923061112233")
        OfflinePosVault.saveOwnerWhatsAppNumber(context, "+923079998877")

        assertEquals("+923061112233", OfflinePosVault.loadRestaurantPhoneNumber(context))
        assertEquals("+923079998877", OfflinePosVault.loadOwnerWhatsAppNumber(context))
    }

    @Test
    fun laptopSoftwareService_bundlesSelfContainedHtmlWithLiveMenuNumbersAndPaperSize() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val testDish = MenuItem(
            id = "dish-smoke-karahi",
            name = "Smoked Mutton Karahi Special",
            category = "KARAHI",
            description = "Signature charcoal karahi",
            pricePkr = 2600L,
            available = true,
            dailySpecial = true
        )
        val testCfg = RestaurantConfig(
            restaurantPhoneNumber = "+923064621122",
            ownerWhatsAppNumber = "+923070666586"
        )

        val result = LaptopSoftwareService.buildPersonalizedLaptopHtml(
            context = context,
            menuItems = listOf(testDish),
            config = testCfg,
            paperSize = PrinterPaperSize.THERMAL_58MM
        )
        assertTrue(result.isSuccess)
        val html = result.getOrThrow()
        assertTrue(html.contains("<!DOCTYPE html>"))
        assertTrue(html.contains("Oak & Smoke"))
        assertTrue(html.contains("Smoked Mutton Karahi Special"))
        assertTrue(html.contains("+923064621122"))
        assertTrue(html.contains("+923070666586"))
        assertTrue(html.contains("\"printerPaperSize\":\"58mm\""))
        assertFalse(html.contains("/*__OAK_SMOKE_LIVE_SEED__*/null"))

        val baos = ByteArrayOutputStream()
        val writeRes = LaptopSoftwareService.writeToOutputStream(html, baos)
        assertTrue(writeRes.isSuccess)
        assertTrue(baos.size() > 50_000)
    }
}
