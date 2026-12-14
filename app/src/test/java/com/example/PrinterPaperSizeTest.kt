package com.example

import android.content.Context
import android.print.PrintAttributes
import androidx.test.core.app.ApplicationProvider
import com.example.data.OfflinePosVault
import com.example.data.PrinterPaperSize
import com.example.data.SavedThermalPrinter
import com.example.services.BluetoothThermalPrinterService
import com.example.services.OrderPrintService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrinterPaperSizeTest {

    @Test
    fun columnsForWidthMm_maps58_76_and_80mmAccurately() {
        assertEquals(32, BluetoothThermalPrinterService.columnsForWidthMm(58))
        assertEquals(42, BluetoothThermalPrinterService.columnsForWidthMm(76))
        assertEquals(48, BluetoothThermalPrinterService.columnsForWidthMm(80))
    }

    @Test
    fun resolvePrintMediaSize_returnsExpectedSizesForThermalAndSheets() {
        val m58 = OrderPrintService.resolvePrintMediaSize(PrinterPaperSize.THERMAL_58MM)
        val m76 = OrderPrintService.resolvePrintMediaSize(PrinterPaperSize.THERMAL_76MM)
        val m80 = OrderPrintService.resolvePrintMediaSize(PrinterPaperSize.THERMAL_80MM)
        assertTrue(m58.widthMils < m76.widthMils)
        assertTrue(m76.widthMils < m80.widthMils)
        assertEquals(PrintAttributes.MediaSize.ISO_A5, OrderPrintService.resolvePrintMediaSize(PrinterPaperSize.ISO_A5))
        assertEquals(PrintAttributes.MediaSize.ISO_A4, OrderPrintService.resolvePrintMediaSize(PrinterPaperSize.ISO_A4))
    }

    @Test
    fun offlinePosVault_persistsPaperSizeAndSyncsSavedBluetoothPrinterWidth() {
        val context: Context = ApplicationProvider.getApplicationContext()
        OfflinePosVault.savePrinterPreference(
            context,
            SavedThermalPrinter(
                name = "Counter POS",
                address = "00:11:22:33:44:55",
                paperWidthMm = 58,
                autoPrintKot = true
            )
        )

        OfflinePosVault.savePrinterPaperSize(context, PrinterPaperSize.THERMAL_76MM)
        assertEquals(PrinterPaperSize.THERMAL_76MM, OfflinePosVault.loadPrinterPaperSize(context))
        assertEquals(76, OfflinePosVault.loadPrinterPreference(context)?.paperWidthMm)

        OfflinePosVault.savePrinterPaperSize(context, PrinterPaperSize.ISO_A5)
        assertEquals(PrinterPaperSize.ISO_A5, OfflinePosVault.loadPrinterPaperSize(context))
        assertEquals(80, OfflinePosVault.loadPrinterPreference(context)?.paperWidthMm)
    }
}
