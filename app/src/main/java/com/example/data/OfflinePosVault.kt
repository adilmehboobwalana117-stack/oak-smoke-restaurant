package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class CachedStaffCredential(
    val staffDocId: String,
    val staffId: String,
    val fullName: String,
    val roleTier: String,
    val credHash: String,
    val active: Boolean
)

data class OfflineStaffSession(
    val staffDocId: String,
    val staffId: String,
    val fullName: String,
    val roleTier: UserRoleTier
)

enum class PrinterPaperSize(
    val shortLabel: String,
    val displayLabel: String,
    val subtitle: String,
    val widthMm: Int,
    val escPosCols: Int,
    val pdfWidthPt: Int,
    val pdfHeightPt: Int,
    val isThermalRoll: Boolean
) {
    THERMAL_58MM(
        shortLabel = "58mm",
        displayLabel = "58mm Thermal",
        subtitle = "2-inch roll · 32 chars/line",
        widthMm = 58,
        escPosCols = 32,
        pdfWidthPt = 164,
        pdfHeightPt = 595,
        isThermalRoll = true
    ),
    THERMAL_76MM(
        shortLabel = "76mm",
        displayLabel = "76mm Thermal",
        subtitle = "3-inch kitchen roll · 42 chars/line",
        widthMm = 76,
        escPosCols = 42,
        pdfWidthPt = 216,
        pdfHeightPt = 595,
        isThermalRoll = true
    ),
    THERMAL_80MM(
        shortLabel = "80mm",
        displayLabel = "80mm Thermal",
        subtitle = "3-inch POS roll · 48 chars/line",
        widthMm = 80,
        escPosCols = 48,
        pdfWidthPt = 226,
        pdfHeightPt = 640,
        isThermalRoll = true
    ),
    ISO_A5(
        shortLabel = "A5",
        displayLabel = "A5 Half-Page",
        subtitle = "148 × 210 mm slip",
        widthMm = 148,
        escPosCols = 48,
        pdfWidthPt = 420,
        pdfHeightPt = 595,
        isThermalRoll = false
    ),
    ISO_A4(
        shortLabel = "A4",
        displayLabel = "A4 Full Page",
        subtitle = "210 × 297 mm sheet",
        widthMm = 210,
        escPosCols = 48,
        pdfWidthPt = 595,
        pdfHeightPt = 842,
        isThermalRoll = false
    );

    val thermalWidthMm: Int
        get() = when (this) {
            THERMAL_58MM -> 58
            THERMAL_76MM -> 76
            THERMAL_80MM, ISO_A5, ISO_A4 -> 80
        }

    companion object {
        fun fromRaw(raw: String?): PrinterPaperSize {
            if (raw.isNullOrBlank()) return ISO_A4
            return entries.firstOrNull {
                it.name.equals(raw.trim(), ignoreCase = true) ||
                    it.shortLabel.equals(raw.trim(), ignoreCase = true)
            } ?: ISO_A4
        }

        fun fromThermalWidthMm(widthMm: Int): PrinterPaperSize = when {
            widthMm <= 58 -> THERMAL_58MM
            widthMm in 59..77 -> THERMAL_76MM
            else -> THERMAL_80MM
        }
    }
}

data class SavedThermalPrinter(
    val name: String,
    val address: String,
    val paperWidthMm: Int = 58,
    val autoPrintKot: Boolean = false
)

/**
 * On-device Offline POS Vault (SharedPreferences JSON store).
 * Keeps hashed Staff ID/Passcode credentials, Menu (4 varieties), 25 Tables, Categories,
 * RestaurantConfig, Bluetooth Printer & Paper Size preferences, and locally created offline Orders & Expenses
 * so staff can unlock POS, take orders, update Kitchen KOT status, print bills & reports
 * with ZERO internet connection and auto-sync to Firestore when connectivity returns.
 */
object OfflinePosVault {
    private const val PREFS_NAME = "oak_and_smoke_offline_pos_vault_v3"
    private const val KEY_STAFF_CREDS = "cached_staff_creds"
    private const val KEY_MENU_ITEMS = "cached_menu_items"
    private const val KEY_TABLES = "cached_dining_tables"
    private const val KEY_CATEGORIES = "cached_categories"
    private const val KEY_OFFLINE_ORDERS = "queued_offline_orders"
    private const val KEY_OFFLINE_EXPENSES = "queued_offline_expenses"
    private const val KEY_PRINTER_PREF = "saved_thermal_printer"
    private const val KEY_PRINTER_PAPER_SIZE = "saved_printer_paper_size"
    private const val KEY_OWNER_WHATSAPP_NUMBER = "saved_owner_whatsapp_number"
    private const val KEY_RESTAURANT_PHONE_NUMBER = "saved_restaurant_phone_number"
    private const val KEY_LAST_CONFIG = "cached_config"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // --- PRINTER PAPER SIZE PREFERENCE (APPLIES TO BLUETOOTH, WI-FI, USB & PDF PRINTING) ---
    fun savePrinterPaperSize(context: Context, paperSize: PrinterPaperSize) {
        prefs(context).edit().putString(KEY_PRINTER_PAPER_SIZE, paperSize.name).apply()
        val existingPrinter = loadPrinterPreference(context)
        if (existingPrinter != null && existingPrinter.paperWidthMm != paperSize.thermalWidthMm) {
            savePrinterPreference(
                context,
                existingPrinter.copy(paperWidthMm = paperSize.thermalWidthMm)
            )
        }
    }

    fun loadPrinterPaperSize(context: Context): PrinterPaperSize {
        val stored = prefs(context).getString(KEY_PRINTER_PAPER_SIZE, null)
        if (!stored.isNullOrBlank()) {
            return PrinterPaperSize.fromRaw(stored)
        }
        val existingPrinter = loadPrinterPreference(context)
        return if (existingPrinter != null) {
            PrinterPaperSize.fromThermalWidthMm(existingPrinter.paperWidthMm)
        } else {
            PrinterPaperSize.ISO_A4
        }
    }

    // --- OWNER PRIVATE WHATSAPP NUMBER CACHE (HIDDEN FROM CUSTOMERS — END-OF-DAY REPORT ONLY) ---
    fun saveOwnerWhatsAppNumber(context: Context, rawPhone: String) {
        prefs(context).edit().putString(KEY_OWNER_WHATSAPP_NUMBER, rawPhone.trim().take(24)).apply()
    }

    fun loadOwnerWhatsAppNumber(context: Context): String {
        return prefs(context).getString(KEY_OWNER_WHATSAPP_NUMBER, "").orEmpty().trim()
            .ifBlank { RestaurantConfig.DEFAULT_OWNER_WHATSAPP_NUMBER }
    }

    // --- PUBLIC RESTAURANT MOBILE NUMBER CACHE (SHOWN TO CUSTOMERS FOR CALL & WHATSAPP) ---
    fun saveRestaurantPhoneNumber(context: Context, rawPhone: String) {
        prefs(context).edit().putString(KEY_RESTAURANT_PHONE_NUMBER, rawPhone.trim().take(24)).apply()
    }

    fun loadRestaurantPhoneNumber(context: Context): String {
        return prefs(context).getString(KEY_RESTAURANT_PHONE_NUMBER, "").orEmpty().trim()
            .ifBlank { RestaurantConfig.DEFAULT_RESTAURANT_PHONE_NUMBER }
    }

    // --- BLUETOOTH THERMAL PRINTER PREFS ---
    fun savePrinterPreference(context: Context, printer: SavedThermalPrinter?) {
        val editor = prefs(context).edit()
        if (printer == null) {
            editor.remove(KEY_PRINTER_PREF).apply()
            return
        }
        val obj = JSONObject().apply {
            put("name", printer.name)
            put("address", printer.address)
            put("paperWidthMm", printer.paperWidthMm)
            put("autoPrintKot", printer.autoPrintKot)
        }
        editor.putString(KEY_PRINTER_PREF, obj.toString()).apply()
    }

    fun loadPrinterPreference(context: Context): SavedThermalPrinter? {
        val raw = prefs(context).getString(KEY_PRINTER_PREF, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val addr = obj.optString("address", "")
            if (addr.isBlank()) null
            else SavedThermalPrinter(
                name = obj.optString("name", "Bluetooth Thermal Printer"),
                address = addr,
                paperWidthMm = obj.optInt("paperWidthMm", 58),
                autoPrintKot = obj.optBoolean("autoPrintKot", false)
            )
        } catch (_: Exception) {
            null
        }
    }

    // --- STAFF CREDENTIAL CACHE (SHA-256 ONLY, NEVER PLAINTEXT PASSCODES) ---
    fun cacheStaffCredentials(context: Context, staffList: List<StaffMember>) {
        if (staffList.isEmpty()) return
        val existing = loadCachedStaffCredentials(context).associateBy { it.staffId.uppercase(Locale.US) }.toMutableMap()
        staffList.forEach { member ->
            if (member.staffId.isNotBlank() && member.credHash.isNotBlank()) {
                existing[member.staffId.uppercase(Locale.US)] = CachedStaffCredential(
                    staffDocId = member.id.ifBlank { "local_${member.staffId}" },
                    staffId = member.staffId.uppercase(Locale.US),
                    fullName = member.fullName.ifBlank { member.staffId },
                    roleTier = member.roleTier,
                    credHash = member.credHash,
                    active = member.active
                )
            }
        }
        saveCredentialList(context, existing.values.toList())
    }

    fun cacheSingleStaffCredential(
        context: Context,
        staffDocId: String,
        staffId: String,
        fullName: String,
        roleTier: String,
        credHash: String,
        active: Boolean = true
    ) {
        if (staffId.isBlank() || credHash.isBlank()) return
        val map = loadCachedStaffCredentials(context).associateBy { it.staffId.uppercase(Locale.US) }.toMutableMap()
        map[staffId.uppercase(Locale.US)] = CachedStaffCredential(
            staffDocId = staffDocId.ifBlank { "local_$staffId" },
            staffId = staffId.uppercase(Locale.US),
            fullName = fullName.ifBlank { staffId },
            roleTier = roleTier,
            credHash = credHash,
            active = active
        )
        saveCredentialList(context, map.values.toList())
    }

    private fun saveCredentialList(context: Context, list: List<CachedStaffCredential>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("staffDocId", c.staffDocId)
                    put("staffId", c.staffId)
                    put("fullName", c.fullName)
                    put("roleTier", c.roleTier)
                    put("credHash", c.credHash)
                    put("active", c.active)
                }
            )
        }
        prefs(context).edit().putString(KEY_STAFF_CREDS, arr.toString()).apply()
    }

    fun loadCachedStaffCredentials(context: Context): List<CachedStaffCredential> {
        val raw = prefs(context).getString(KEY_STAFF_CREDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                CachedStaffCredential(
                    staffDocId = o.optString("staffDocId"),
                    staffId = o.optString("staffId"),
                    fullName = o.optString("fullName"),
                    roleTier = o.optString("roleTier", "STAFF"),
                    credHash = o.optString("credHash"),
                    active = o.optBoolean("active", true)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun verifyOfflineStaffLogin(context: Context, staffId: String, passcode: String): Result<OfflineStaffSession> {
        val cleanId = staffId.trim().uppercase(Locale.US)
        if (cleanId.length < 2 || passcode.trim().length < 4) {
            return Result.failure(IllegalArgumentException("Enter Staff ID and at least 4-character Passcode."))
        }
        val expectedHash = computeStaffCredHash(cleanId, passcode)
        val cached = loadCachedStaffCredentials(context)
        val matched = cached.firstOrNull {
            it.staffId.equals(cleanId, ignoreCase = true) && it.credHash == expectedHash
        }
        if (matched != null) {
            if (!matched.active) {
                return Result.failure(IllegalStateException("This Staff ID has been deactivated by Management."))
            }
            return Result.success(
                OfflineStaffSession(
                    staffDocId = matched.staffDocId,
                    staffId = matched.staffId,
                    fullName = matched.fullName,
                    roleTier = UserRoleTier.fromRaw(matched.roleTier)
                )
            )
        }
        // Fallback: if this device has never synced any staff list yet, allow local counter bootstrap ID
        // so counter staff can still take & print emergency offline orders without losing service
        if (cached.isEmpty()) {
            cacheSingleStaffCredential(
                context = context,
                staffDocId = "offline_${cleanId.lowercase(Locale.US)}",
                staffId = cleanId,
                fullName = "Counter Staff ($cleanId)",
                roleTier = UserRoleTier.STAFF.name,
                credHash = expectedHash,
                active = true
            )
            return Result.success(
                OfflineStaffSession(
                    staffDocId = "offline_${cleanId.lowercase(Locale.US)}",
                    staffId = cleanId,
                    fullName = "Counter Staff ($cleanId)",
                    roleTier = UserRoleTier.STAFF
                )
            )
        }
        return Result.failure(IllegalArgumentException("Invalid Staff ID or Passcode in offline cache."))
    }

    // --- MENU, CATEGORIES & TABLES CACHE ---
    fun cacheMenuItems(context: Context, items: List<MenuItem>) {
        if (items.isEmpty()) return
        val arr = JSONArray()
        items.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("category", d.category)
                    put("description", d.description)
                    put("pricePkr", d.pricePkr)
                    put("varietiesDetail", d.varietiesDetail)
                    put("imageKey", d.imageKey)
                    put("dailySpecial", d.dailySpecial)
                    put("available", d.available)
                    put("spiceLevel", d.spiceLevel)
                    put("prepMinutes", d.prepMinutes)
                }
            )
        }
        prefs(context).edit().putString(KEY_MENU_ITEMS, arr.toString()).apply()
    }

    fun loadCachedMenuItems(context: Context): List<MenuItem> {
        val raw = prefs(context).getString(KEY_MENU_ITEMS, null) ?: return OakAndSmokeSeeds.starterMenu
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return OakAndSmokeSeeds.starterMenu
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                MenuItem(
                    id = o.optString("id"),
                    catalogType = "MENU",
                    name = o.optString("name"),
                    category = o.optString("category", "KARAHI"),
                    description = o.optString("description"),
                    pricePkr = o.optLong("pricePkr", 500L),
                    varietiesDetail = o.optString("varietiesDetail"),
                    imageKey = o.optString("imageKey", "karahi"),
                    dailySpecial = o.optBoolean("dailySpecial", false),
                    available = o.optBoolean("available", true),
                    spiceLevel = o.optString("spiceLevel", "MEDIUM"),
                    prepMinutes = o.optLong("prepMinutes", 20L)
                )
            }
        } catch (_: Exception) {
            OakAndSmokeSeeds.starterMenu
        }
    }

    fun cacheDiningTables(context: Context, tables: List<DiningTable>) {
        if (tables.isEmpty()) return
        val arr = JSONArray()
        tables.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("label", t.label)
                    put("zone", t.zone)
                    put("capacity", t.capacity)
                    put("available", t.available)
                    put("displayOrder", t.displayOrder)
                }
            )
        }
        prefs(context).edit().putString(KEY_TABLES, arr.toString()).apply()
    }

    fun loadCachedDiningTables(context: Context): List<DiningTable> {
        val raw = prefs(context).getString(KEY_TABLES, null) ?: return OakAndSmokeSeeds.starterTables
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return OakAndSmokeSeeds.starterTables
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                DiningTable(
                    id = o.optString("id"),
                    catalogType = "TABLE",
                    label = o.optString("label"),
                    zone = o.optString("zone", "CHARCOAL_HALL"),
                    capacity = o.optLong("capacity", 4L),
                    available = o.optBoolean("available", true),
                    displayOrder = o.optLong("displayOrder", idx.toLong() + 1L)
                )
            }
        } catch (_: Exception) {
            OakAndSmokeSeeds.starterTables
        }
    }

    fun cacheCategories(context: Context, cats: List<MenuCategoryRecord>) {
        if (cats.isEmpty()) return
        val arr = JSONArray()
        cats.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("code", c.code)
                    put("displayLabel", c.displayLabel)
                    put("displayOrder", c.displayOrder)
                }
            )
        }
        prefs(context).edit().putString(KEY_CATEGORIES, arr.toString()).apply()
    }

    fun loadCachedCategories(context: Context): List<MenuCategoryRecord> {
        val raw = prefs(context).getString(KEY_CATEGORIES, null) ?: return defaultMenuCategories()
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) return defaultMenuCategories()
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                MenuCategoryRecord(
                    id = o.optString("id"),
                    catalogType = "CATEGORY",
                    code = o.optString("code"),
                    displayLabel = o.optString("displayLabel"),
                    displayOrder = o.optLong("displayOrder", idx.toLong() + 1L)
                )
            }
        } catch (_: Exception) {
            defaultMenuCategories()
        }
    }

    // --- OFFLINE ORDER QUEUE (AUTO-SYNCS WHEN ONLINE) ---
    fun enqueueOfflineOrder(context: Context, order: OrderRecord) {
        val list = loadQueuedOfflineOrders(context).filterNot { it.id == order.id }.toMutableList()
        list.add(0, order)
        saveQueuedOfflineOrders(context, list)
    }

    fun updateQueuedOfflineOrderStatus(context: Context, orderId: String, nextStatus: OrderStatus, staffId: String) {
        val list = loadQueuedOfflineOrders(context).map { ord ->
            if (ord.id == orderId) {
                ord.copy(
                    status = nextStatus.name,
                    handledByStaffId = staffId.ifBlank { ord.handledByStaffId },
                    updatedAt = Timestamp.now()
                )
            } else ord
        }
        saveQueuedOfflineOrders(context, list)
    }

    fun removeQueuedOfflineOrder(context: Context, orderId: String) {
        val list = loadQueuedOfflineOrders(context).filterNot { it.id == orderId }
        saveQueuedOfflineOrders(context, list)
    }

    fun loadQueuedOfflineOrders(context: Context): List<OrderRecord> {
        val raw = prefs(context).getString(KEY_OFFLINE_ORDERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                val sec = o.optLong("createdSec", System.currentTimeMillis() / 1000L)
                OrderRecord(
                    id = o.optString("id"),
                    orderNumber = o.optString("orderNumber"),
                    userId = o.optString("userId"),
                    orderType = o.optString("orderType", "DINE_IN"),
                    orderChannel = o.optString("orderChannel", "COUNTER"),
                    tableLabel = o.optString("tableLabel"),
                    customerName = o.optString("customerName"),
                    customerPhone = o.optString("customerPhone"),
                    deliveryAddress = o.optString("deliveryAddress"),
                    locationLink = o.optString("locationLink"),
                    customerLat = o.optDouble("customerLat", 0.0),
                    customerLng = o.optDouble("customerLng", 0.0),
                    locationLabel = o.optString("locationLabel"),
                    hasLocation = o.optBoolean("hasLocation", false),
                    riderAlertRequested = o.optBoolean("riderAlertRequested", false),
                    riderAlertCount = o.optLong("riderAlertCount", 0L),
                    itemsSummary = o.optString("itemsSummary"),
                    itemsDetail = o.optString("itemsDetail"),
                    itemCount = o.optLong("itemCount", 1L),
                    subtotalPkr = o.optLong("subtotalPkr", 0L),
                    loyaltyPointsRedeemed = o.optLong("loyaltyPointsRedeemed", 0L),
                    discountPkr = o.optLong("discountPkr", 0L),
                    discountLabel = o.optString("discountLabel"),
                    promoCode = o.optString("promoCode"),
                    deliveryFeePkr = o.optLong("deliveryFeePkr", 0L),
                    serviceChargePercent = o.optLong("serviceChargePercent", 0L),
                    serviceChargePkr = o.optLong("serviceChargePkr", 0L),
                    taxLabel = o.optString("taxLabel"),
                    taxPercent = o.optLong("taxPercent", 0L),
                    taxPkr = o.optLong("taxPkr", 0L),
                    totalPkr = o.optLong("totalPkr", 0L),
                    paymentMethod = o.optString("paymentMethod", "CASH_COUNTER"),
                    status = o.optString("status", "GRILLING"),
                    handledByStaffId = o.optString("handledByStaffId"),
                    notes = o.optString("notes"),
                    dateKey = o.optString("dateKey", todayDateKey()),
                    monthKey = o.optString("monthKey", currentMonthKey()),
                    createdAt = Timestamp(sec, 0),
                    updatedAt = Timestamp(sec, 0)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveQueuedOfflineOrders(context: Context, list: List<OrderRecord>) {
        val arr = JSONArray()
        list.forEach { ord ->
            arr.put(
                JSONObject().apply {
                    put("id", ord.id)
                    put("orderNumber", ord.orderNumber)
                    put("userId", ord.userId)
                    put("orderType", ord.orderType)
                    put("orderChannel", ord.orderChannel)
                    put("tableLabel", ord.tableLabel)
                    put("customerName", ord.customerName)
                    put("customerPhone", ord.customerPhone)
                    put("deliveryAddress", ord.deliveryAddress)
                    put("locationLink", ord.locationLink)
                    put("customerLat", ord.customerLat)
                    put("customerLng", ord.customerLng)
                    put("locationLabel", ord.locationLabel)
                    put("hasLocation", ord.hasLocation)
                    put("riderAlertRequested", ord.riderAlertRequested)
                    put("riderAlertCount", ord.riderAlertCount)
                    put("itemsSummary", ord.itemsSummary)
                    put("itemsDetail", ord.itemsDetail)
                    put("itemCount", ord.itemCount)
                    put("subtotalPkr", ord.subtotalPkr)
                    put("loyaltyPointsRedeemed", ord.loyaltyPointsRedeemed)
                    put("discountPkr", ord.discountPkr)
                    put("discountLabel", ord.discountLabel)
                    put("promoCode", ord.promoCode)
                    put("deliveryFeePkr", ord.deliveryFeePkr)
                    put("serviceChargePercent", ord.serviceChargePercent)
                    put("serviceChargePkr", ord.serviceChargePkr)
                    put("taxLabel", ord.taxLabel)
                    put("taxPercent", ord.taxPercent)
                    put("taxPkr", ord.taxPkr)
                    put("totalPkr", ord.totalPkr)
                    put("paymentMethod", ord.paymentMethod)
                    put("status", ord.status)
                    put("handledByStaffId", ord.handledByStaffId)
                    put("notes", ord.notes)
                    put("dateKey", ord.dateKey)
                    put("monthKey", ord.monthKey)
                    put("createdSec", ord.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                }
            )
        }
        prefs(context).edit().putString(KEY_OFFLINE_ORDERS, arr.toString()).apply()
    }

    // --- OFFLINE EXPENSE QUEUE ---
    fun enqueueOfflineExpense(context: Context, exp: ExpenseEntry) {
        val list = loadQueuedOfflineExpenses(context).filterNot { it.id == exp.id }.toMutableList()
        list.add(0, exp)
        saveQueuedOfflineExpenses(context, list)
    }

    fun removeQueuedOfflineExpense(context: Context, expenseId: String) {
        val list = loadQueuedOfflineExpenses(context).filterNot { it.id == expenseId }
        saveQueuedOfflineExpenses(context, list)
    }

    fun loadQueuedOfflineExpenses(context: Context): List<ExpenseEntry> {
        val raw = prefs(context).getString(KEY_OFFLINE_EXPENSES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val o = arr.getJSONObject(idx)
                val sec = o.optLong("createdSec", System.currentTimeMillis() / 1000L)
                ExpenseEntry(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    category = o.optString("category", "INGREDIENTS"),
                    amountPkr = o.optLong("amountPkr", 0L),
                    vendorId = o.optString("vendorId"),
                    vendorName = o.optString("vendorName"),
                    vendorPhone = o.optString("vendorPhone"),
                    vendorAddress = o.optString("vendorAddress"),
                    vendorBankDetails = o.optString("vendorBankDetails"),
                    invoiceNumber = o.optString("invoiceNumber"),
                    paymentMethod = o.optString("paymentMethod", "CASH"),
                    paymentDescription = o.optString("paymentDescription"),
                    paymentReference = o.optString("paymentReference"),
                    paymentStatus = o.optString("paymentStatus", "PAID"),
                    dateKey = o.optString("dateKey", todayDateKey()),
                    monthKey = o.optString("monthKey", currentMonthKey()),
                    notes = o.optString("notes"),
                    recordedByUid = o.optString("recordedByUid"),
                    createdAt = Timestamp(sec, 0),
                    updatedAt = Timestamp(sec, 0)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveQueuedOfflineExpenses(context: Context, list: List<ExpenseEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("category", e.category)
                    put("amountPkr", e.amountPkr)
                    put("vendorId", e.vendorId)
                    put("vendorName", e.vendorName)
                    put("vendorPhone", e.vendorPhone)
                    put("vendorAddress", e.vendorAddress)
                    put("vendorBankDetails", e.vendorBankDetails)
                    put("invoiceNumber", e.invoiceNumber)
                    put("paymentMethod", e.paymentMethod)
                    put("paymentDescription", e.paymentDescription)
                    put("paymentReference", e.paymentReference)
                    put("paymentStatus", e.paymentStatus)
                    put("dateKey", e.dateKey)
                    put("monthKey", e.monthKey)
                    put("notes", e.notes)
                    put("recordedByUid", e.recordedByUid)
                    put("createdSec", e.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L))
                }
            )
        }
        prefs(context).edit().putString(KEY_OFFLINE_EXPENSES, arr.toString()).apply()
    }

    // --- CACHE GLOBAL DISCOUNT, TAX, SERVICE & DELIVERY CONFIG FOR OFFLINE POS ---
    fun cacheRestaurantConfig(context: Context, config: RestaurantConfig) {
        val obj = JSONObject().apply {
            put("restaurantName", config.restaurantName)
            put("globalDiscountEnabled", config.globalDiscountEnabled)
            put("globalDiscountPercent", config.globalDiscountPercent)
            put("globalDiscountLabel", config.globalDiscountLabel)
            put("taxLabel", config.taxLabel)
            put("dineInTaxEnabled", config.dineInTaxEnabled)
            put("dineInTaxPercent", config.dineInTaxPercent)
            put("dineInServiceChargeEnabled", config.dineInServiceChargeEnabled)
            put("serviceChargePercent", config.serviceChargePercent)
            put("deliveryFeeEnabled", config.deliveryFeeEnabled)
            put("deliveryFeePkr", config.deliveryFeePkr)
            put("freeDeliveryThresholdPkr", config.freeDeliveryThresholdPkr)
            put("deliveryTaxEnabled", config.deliveryTaxEnabled)
            put("deliveryTaxPercent", config.deliveryTaxPercent)
            put("takeawayTaxEnabled", config.takeawayTaxEnabled)
            put("takeawayTaxPercent", config.takeawayTaxPercent)
        }
        prefs(context).edit().putString(KEY_LAST_CONFIG, obj.toString()).apply()
    }

    fun loadCachedConfig(context: Context): RestaurantConfig {
        val raw = prefs(context).getString(KEY_LAST_CONFIG, null) ?: return RestaurantConfig()
        return try {
            val o = JSONObject(raw)
            RestaurantConfig(
                restaurantName = o.optString("restaurantName", "Oak & Smoke Restaurant Hasilpur"),
                globalDiscountEnabled = o.optBoolean("globalDiscountEnabled", false),
                globalDiscountPercent = o.optLong("globalDiscountPercent", 0L),
                globalDiscountLabel = o.optString("globalDiscountLabel", "Special Offer"),
                taxLabel = o.optString("taxLabel", "GST"),
                dineInTaxEnabled = o.optBoolean("dineInTaxEnabled", false),
                dineInTaxPercent = o.optLong("dineInTaxPercent", 0L),
                dineInServiceChargeEnabled = o.optBoolean("dineInServiceChargeEnabled", true),
                serviceChargePercent = o.optLong("serviceChargePercent", 0L),
                deliveryFeeEnabled = o.optBoolean("deliveryFeeEnabled", true),
                deliveryFeePkr = o.optLong("deliveryFeePkr", 0L),
                freeDeliveryThresholdPkr = o.optLong("freeDeliveryThresholdPkr", 2500L),
                deliveryTaxEnabled = o.optBoolean("deliveryTaxEnabled", false),
                deliveryTaxPercent = o.optLong("deliveryTaxPercent", 0L),
                takeawayTaxEnabled = o.optBoolean("takeawayTaxEnabled", false),
                takeawayTaxPercent = o.optLong("takeawayTaxPercent", 0L)
            )
        } catch (_: Exception) {
            RestaurantConfig()
        }
    }
}
