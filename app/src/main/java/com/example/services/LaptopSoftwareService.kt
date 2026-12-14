package com.example.services

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.DiningTable
import com.example.data.MenuCategoryRecord
import com.example.data.MenuItem
import com.example.data.OfflinePosVault
import com.example.data.PrinterPaperSize
import com.example.data.RestaurantConfig
import com.example.data.parsedVarieties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream

/**
 * Exports, shares, and previews the standalone, self-contained Oak & Smoke Laptop / PC
 * Restaurant Software (`OakAndSmoke_Laptop_POS.html`) bundled directly inside the app's assets.
 *
 * Works 100% offline & online on Windows, Mac, Chromebook, and Linux laptops — no external web
 * server required. Injects the restaurant's live menu, categories, tables, phone numbers,
 * tax/service settings, and printer paper size directly into the exported file.
 */
object LaptopSoftwareService {

    const val ASSET_FILE_NAME = "OakAndSmoke_Laptop_POS.html"
    const val EXPORT_FILE_NAME = "OakAndSmoke_Laptop_POS.html"
    private const val LIVE_SEED_MARKER = "/*__OAK_SMOKE_LIVE_SEED__*/null"

    fun buildPersonalizedLaptopHtml(
        context: Context,
        menuItems: List<MenuItem> = emptyList(),
        categories: List<MenuCategoryRecord> = emptyList(),
        tables: List<DiningTable> = emptyList(),
        config: RestaurantConfig? = null,
        paperSize: PrinterPaperSize = OfflinePosVault.loadPrinterPaperSize(context)
    ): Result<String> {
        return runCatching {
            val template = context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val seedJson = buildLiveSeedJson(
                context = context,
                menuItems = menuItems,
                categories = categories,
                tables = tables,
                config = config,
                paperSize = paperSize
            )
            // Escape `</script` defensively so dish descriptions cannot break out of the script tag
            val safeSeedJson = seedJson.replace("</", "<\\/")
            if (template.contains(LIVE_SEED_MARKER)) {
                template.replace(LIVE_SEED_MARKER, safeSeedJson)
            } else {
                template
            }
        }
    }

    private fun buildLiveSeedJson(
        context: Context,
        menuItems: List<MenuItem>,
        categories: List<MenuCategoryRecord>,
        tables: List<DiningTable>,
        config: RestaurantConfig?,
        paperSize: PrinterPaperSize
    ): String {
        val root = JSONObject()

        val effectiveCategories = categories.ifEmpty {
            runCatching { OfflinePosVault.loadCachedCategories(context) }.getOrDefault(emptyList())
        }
        val effectiveMenu = menuItems.ifEmpty {
            runCatching { OfflinePosVault.loadCachedMenuItems(context) }.getOrDefault(emptyList())
        }
        val effectiveTables = tables.ifEmpty {
            runCatching { OfflinePosVault.loadCachedDiningTables(context) }.getOrDefault(emptyList())
        }

        if (effectiveCategories.isNotEmpty()) {
            val catArr = JSONArray()
            effectiveCategories.sortedBy { it.displayOrder }.forEach { cat ->
                catArr.put(
                    JSONObject().apply {
                        put("code", cat.code)
                        put("label", cat.displayLabel)
                    }
                )
            }
            root.put("categories", catArr)
        }

        if (effectiveMenu.isNotEmpty()) {
            val menuArr = JSONArray()
            effectiveMenu.forEach { dish ->
                val varArr = JSONArray()
                dish.parsedVarieties().forEach { v ->
                    varArr.put(
                        JSONObject().apply {
                            put("label", v.label)
                            put("price", v.pricePkr)
                        }
                    )
                }
                menuArr.put(
                    JSONObject().apply {
                        put("id", dish.id)
                        put("name", dish.name)
                        put("category", dish.category)
                        put("desc", dish.description)
                        put("available", dish.available)
                        put("special", dish.dailySpecial)
                        put("varieties", varArr)
                    }
                )
            }
            root.put("menu", menuArr)
        }

        if (effectiveTables.isNotEmpty()) {
            val tblArr = JSONArray()
            effectiveTables.forEach { t ->
                tblArr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("label", t.label)
                        put("zone", t.zone)
                        put("capacity", t.capacity)
                        put("available", t.available)
                    }
                )
            }
            root.put("tables", tblArr)
        }

        val effectiveCfg = config
            ?: runCatching { OfflinePosVault.loadCachedConfig(context) }.getOrElse { RestaurantConfig() }
        val publicPhone = effectiveCfg.restaurantPhoneNumber
            .ifBlank { OfflinePosVault.loadRestaurantPhoneNumber(context) }
        val ownerPhone = effectiveCfg.ownerWhatsAppNumber
            .ifBlank { OfflinePosVault.loadOwnerWhatsAppNumber(context) }

        val mappedPaperSize = when (paperSize) {
            PrinterPaperSize.THERMAL_58MM -> "58mm"
            PrinterPaperSize.THERMAL_76MM -> "76mm"
            PrinterPaperSize.THERMAL_80MM -> "80mm"
            PrinterPaperSize.ISO_A5 -> "A5"
            PrinterPaperSize.ISO_A4 -> "A4"
        }

        val cfgObj = JSONObject().apply {
            put("storeOpen", effectiveCfg.storeOpen)
            put("storeNoticeBanner", effectiveCfg.storeNoticeBanner)
            put("deliveryFeeEnabled", effectiveCfg.deliveryFeeEnabled)
            put("deliveryFeePkr", effectiveCfg.deliveryFeePkr)
            put("freeDeliveryThresholdPkr", effectiveCfg.freeDeliveryThresholdPkr)
            put("taxLabel", effectiveCfg.taxLabel.ifBlank { "GST" })
            put("dineInTaxEnabled", effectiveCfg.dineInTaxEnabled)
            put("dineInTaxPercent", effectiveCfg.dineInTaxPercent)
            put("dineInServiceChargeEnabled", effectiveCfg.dineInServiceChargeEnabled)
            put("serviceChargePercent", effectiveCfg.serviceChargePercent)
            put("deliveryTaxEnabled", effectiveCfg.deliveryTaxEnabled)
            put("deliveryTaxPercent", effectiveCfg.deliveryTaxPercent)
            put("takeawayTaxEnabled", effectiveCfg.takeawayTaxEnabled)
            put("takeawayTaxPercent", effectiveCfg.takeawayTaxPercent)
            put("loyaltyEnabled", effectiveCfg.loyaltyEnabled)
            put("loyaltyEarnPer100", effectiveCfg.loyaltyEarnPer100Pkr)
            put("loyaltyPointValuePkr", effectiveCfg.loyaltyPointValuePkr)
            put("globalDiscountEnabled", effectiveCfg.globalDiscountEnabled)
            put("globalDiscountPercent", effectiveCfg.globalDiscountPercent)
            put("globalDiscountLabel", effectiveCfg.globalDiscountLabel)
            put("promoCode", effectiveCfg.promoCode)
            put("promoDiscountPercent", effectiveCfg.promoDiscountPercent)
            put("restaurantPhoneNumber", publicPhone)
            put("ownerWhatsAppNumber", ownerPhone)
            put("printerPaperSize", mappedPaperSize)
        }
        root.put("config", cfgObj)

        return root.toString()
    }

    fun writeToOutputStream(html: String, outputStream: OutputStream): Result<Unit> {
        return runCatching {
            outputStream.use { out ->
                out.write(html.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    /**
     * Writes the standalone Laptop Restaurant Software file into cache and returns a
     * FileProvider content URI ready for WhatsApp, Email, Quick Share, Bluetooth, or USB transfer.
     */
    fun writeShareableFile(context: Context, html: String): Result<Uri> {
        return runCatching {
            val dir = File(context.cacheDir, "laptop_software").apply { mkdirs() }
            val file = File(dir, EXPORT_FILE_NAME)
            file.writeText(html, Charsets.UTF_8)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
    }

    /**
     * Launches the Android Share Sheet with the actual `OakAndSmoke_Laptop_POS.html` file attached
     * so the Owner can send it directly to their laptop (WhatsApp / Email / Quick Share / Bluetooth)
     * and double-click it to run the full restaurant POS & menu software immediately.
     */
    fun shareLaptopSoftwareFile(context: Context, html: String): Result<Unit> {
        return writeShareableFile(context, html).mapCatching { uri ->
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Oak & Smoke Laptop Restaurant Software (POS & Menu)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Download & double-click OakAndSmoke_Laptop_POS.html on your laptop (Windows, Mac, or Chromebook) to run full Oak & Smoke Restaurant POS, Digital Menu, Kitchen KOT, Thermal/A4 Printing & End-of-Day WhatsApp Reports — works online & offline!"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Send Laptop Restaurant Software File").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
