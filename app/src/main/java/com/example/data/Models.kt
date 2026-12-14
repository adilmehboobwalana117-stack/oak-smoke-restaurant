package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.MessageDigest
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class UserRoleTier(val displayLabel: String) {
    CUSTOMER("Customer"),
    RIDER("Rider"),
    STAFF("Staff"),
    MANAGER("Manager"),
    OWNER("Owner");

    companion object {
        fun fromRaw(raw: String?): UserRoleTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CUSTOMER
    }
}

enum class MenuCategory(val displayLabel: String) {
    KARAHI("Karahi"),
    BBQ("Smoked BBQ"),
    PLATTERS("Platters"),
    NAAN_SIDES("Naan & Sides"),
    BEVERAGES("Beverages");

    companion object {
        fun fromRaw(raw: String?): MenuCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: KARAHI
    }
}

enum class SpiceLevel(val displayLabel: String) {
    MILD("Mild"),
    MEDIUM("Medium"),
    SPICY("Spicy");

    companion object {
        fun fromRaw(raw: String?): SpiceLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class OrderType(val displayLabel: String) {
    COD_DELIVERY("COD Delivery"),
    DINE_IN("Dine-In"),
    TAKEAWAY("Takeaway");

    companion object {
        fun fromRaw(raw: String?): OrderType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COD_DELIVERY
    }
}

enum class OrderChannel(val displayLabel: String, val badgeLabel: String) {
    APP("Online App", "APP"),
    CALL("Phone Call", "CALL"),
    WHATSAPP("WhatsApp", "WHATSAPP"),
    COUNTER("Counter POS", "COUNTER");

    companion object {
        fun fromRaw(raw: String?): OrderChannel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: APP
    }
}

enum class OrderStatus(val displayLabel: String, val stepIndex: Int) {
    PLACED("Order Placed", 0),
    CONFIRMED("Confirmed", 1),
    GRILLING("In Kitchen", 2),
    READY("Ready to Serve", 3),
    OUT_FOR_DELIVERY("Out for Delivery", 4),
    DELIVERED("Completed & Paid", 5),
    CANCELLED("Cancelled", -1);

    fun nextStaffStatus(orderType: OrderType = OrderType.COD_DELIVERY): OrderStatus? = when (this) {
        PLACED -> CONFIRMED
        CONFIRMED -> GRILLING
        GRILLING -> READY
        READY -> if (orderType == OrderType.COD_DELIVERY) OUT_FOR_DELIVERY else DELIVERED
        OUT_FOR_DELIVERY -> DELIVERED
        DELIVERED, CANCELLED -> null
    }

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PLACED
    }
}

enum class ReservationStatus(val displayLabel: String) {
    PENDING("Pending"),
    CONFIRMED("Confirmed"),
    SEATED("Seated"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): ReservationStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class SeatingZone(val displayLabel: String) {
    CHARCOAL_HALL("Charcoal Main Hall"),
    FAMILY_CABIN("Family Cabin"),
    OUTDOOR_LAWN("Outdoor Grill Lawn");

    companion object {
        fun fromRaw(raw: String?): SeatingZone =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CHARCOAL_HALL
    }
}

enum class InventoryCategory(val displayLabel: String) {
    MEAT("Meat & Poultry"),
    FUEL_CHARCOAL("Oak & Charcoal"),
    SPICES_OIL("Spices & Oil"),
    BREAD_DAIRY("Flour & Dairy"),
    PACKAGING("Packaging"),
    BEVERAGES("Beverages");

    companion object {
        fun fromRaw(raw: String?): InventoryCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEAT
    }
}

enum class ExpenseCategory(val displayLabel: String) {
    INGREDIENTS("Ingredients"),
    CHARCOAL_FUEL("Oak & Charcoal"),
    UTILITIES("Utilities"),
    SALARIES("Staff Salaries"),
    MAINTENANCE("Maintenance"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): ExpenseCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INGREDIENTS
    }
}

enum class FeedbackCategory(val displayLabel: String) {
    FOOD("Food & Taste"),
    SERVICE("Service"),
    DELIVERY("COD Delivery"),
    AMBIANCE("Ambiance");

    companion object {
        fun fromRaw(raw: String?): FeedbackCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FOOD
    }
}

enum class ExpensePaymentStatus(val displayLabel: String) {
    PAID("Paid"),
    CREDIT("Credit / Unpaid"),
    PARTIAL("Partial Paid");

    companion object {
        fun fromRaw(raw: String?): ExpensePaymentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PAID
    }
}

enum class VendorPaymentMethod(val displayLabel: String) {
    CASH("Cash"),
    BANK_TRANSFER("Bank Transfer"),
    EASYPAISA("EasyPaisa"),
    JAZZCASH("JazzCash"),
    RAAST("Raast"),
    CHEQUE("Cheque"),
    CREDIT_ACCOUNT("Vendor Credit");

    companion object {
        fun fromRaw(raw: String?): VendorPaymentMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
    }
}

enum class StaffShiftType(val displayLabel: String, val hoursLabel: String) {
    MORNING("Morning", "8:00 AM – 4:00 PM"),
    EVENING("Evening", "4:00 PM – 12:00 AM"),
    NIGHT("Night", "12:00 AM – 8:00 AM"),
    FULL_DAY("Full Day", "12:00 PM – 12:00 AM"),
    SPLIT("Split Shift", "12 PM–4 PM & 7 PM–11 PM");

    companion object {
        fun fromRaw(raw: String?): StaffShiftType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EVENING
    }
}

enum class DutyAttendanceStatus(val displayLabel: String, val shortCode: String) {
    PRESENT("Present", "P"),
    LATE("Late", "L"),
    HALF_DAY("Half Day", "HD"),
    ABSENT("Absent", "A"),
    DAY_OFF("Day Off", "OFF");

    companion object {
        fun fromRaw(raw: String?): DutyAttendanceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PRESENT
    }
}

enum class SalaryCycle(val displayLabel: String) {
    MONTHLY("Monthly Salary"),
    DAILY("Daily Wage");

    companion object {
        fun fromRaw(raw: String?): SalaryCycle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MONTHLY
    }
}

enum class SalaryPaymentMethod(val displayLabel: String) {
    CASH("Cash Counter"),
    BANK_TRANSFER("Bank Transfer"),
    EASYPAISA_JAZZCASH("EasyPaisa / JazzCash");

    companion object {
        fun fromRaw(raw: String?): SalaryPaymentMethod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
    }
}

enum class SalaryPayoutStatus(val displayLabel: String) {
    PAID("Paid"),
    ADVANCE("Advance"),
    PARTIAL("Partial");

    companion object {
        fun fromRaw(raw: String?): SalaryPayoutStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PAID
    }
}

@Keep
@IgnoreExtraProperties
data class RestaurantConfig(
    @DocumentId val id: String = "",
    val restaurantName: String = "Oak & Smoke Restaurant Hasilpur",
    val currency: String = "PKR",
    val ownerUid: String = "",
    val ownerInitialized: Boolean = false,
    val autoPrintDailyReport: Boolean = false,
    val loyaltyEnabled: Boolean = true,
    val loyaltyEarnPer100Pkr: Long = 1L,
    val loyaltyPointValuePkr: Long = 5L,
    val minOrderForLoyaltyPkr: Long = 500L,
    val maxLoyaltyRedeemPercent: Long = 50L,
    val staffLoyaltyPerOrder: Long = 2L,
    val globalDiscountEnabled: Boolean = false,
    val globalDiscountPercent: Long = 0L,
    val globalDiscountLabel: String = "Special Offer",
    val promoCode: String = "",
    val promoDiscountPercent: Long = 0L,
    val promoMinOrderPkr: Long = 0L,
    val storeOpen: Boolean = true,
    val storeNoticeBanner: String = "",
    val codDeliveryEnabled: Boolean = true,
    val tableQrOrderingEnabled: Boolean = true,
    val takeawayEnabled: Boolean = true,
    val reservationsEnabled: Boolean = true,
    val deliveryFeeEnabled: Boolean = true,
    val deliveryFeePkr: Long = 0L,
    val freeDeliveryThresholdPkr: Long = 2500L,
    val minOrderPkr: Long = 0L,
    val taxLabel: String = "GST",
    val dineInTaxEnabled: Boolean = false,
    val dineInTaxPercent: Long = 0L,
    val dineInServiceChargeEnabled: Boolean = true,
    val serviceChargePercent: Long = 0L,
    val deliveryTaxEnabled: Boolean = false,
    val deliveryTaxPercent: Long = 0L,
    val takeawayTaxEnabled: Boolean = false,
    val takeawayTaxPercent: Long = 0L,
    val incomingOrderAlarmEnabled: Boolean = true,
    val incomingOrderAlarmSeconds: Long = 180L,
    val publicDownloadUrl: String = "",
    val latestAppVersionCode: Long = 5L,
    val minSupportedVersionCode: Long = 1L,
    val latestAppVersionName: String = "5.0",
    val updateReleaseNotes: String = "",
    val forceUpdateRequired: Boolean = false,
    val restaurantOpenMinutes: Long = 720L,       // 12:00 PM
    val restaurantCloseMinutes: Long = 1410L,     // 11:30 PM
    val deliveryStartMinutes: Long = 720L,        // 12:00 PM
    val deliveryEndMinutes: Long = 1380L,         // 11:00 PM
    val deliveryTimeEnforced: Boolean = true,
    val staffAutoLockEnabled: Boolean = true,
    val staffAutoLockGraceMinutes: Long = 60L,    // Auto-lock 1 hour after close
    val staffRequireOwnerTimePermission: Boolean = false,
    val restaurantPhoneNumber: String = DEFAULT_RESTAURANT_PHONE_NUMBER,
    val ownerWhatsAppNumber: String = DEFAULT_OWNER_WHATSAPP_NUMBER,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_RESTAURANT_PHONE_NUMBER: String = "+923064621122"
        const val DEFAULT_OWNER_WHATSAPP_NUMBER: String = "+923070666586"
    }
}

@Keep
@IgnoreExtraProperties
data class MenuCategoryRecord(
    @DocumentId val id: String = "",
    val catalogType: String = "CATEGORY",
    val code: String = "KARAHI",
    val displayLabel: String = "Karahi",
    val displayOrder: Long = 1L,
    val photoBase64: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun normalizeCategoryCode(rawLabel: String): String {
    val cleaned = rawLabel.trim()
        .uppercase(Locale.US)
        .replace(Regex("[^A-Z0-9]+"), "_")
        .trim('_')
        .take(40)
    return if (cleaned.length >= 2) cleaned else ""
}

fun defaultMenuCategories(): List<MenuCategoryRecord> =
    MenuCategory.entries.mapIndexed { idx, cat ->
        MenuCategoryRecord(
            id = "cat_${cat.name.lowercase(Locale.US)}",
            catalogType = "CATEGORY",
            code = cat.name,
            displayLabel = cat.displayLabel,
            displayOrder = (idx + 1).toLong()
        )
    }

fun resolveCategoryDisplayLabel(code: String, categories: List<MenuCategoryRecord>): String {
    categories.firstOrNull { it.code.equals(code, ignoreCase = true) }?.let { return it.displayLabel }
    MenuCategory.entries.firstOrNull { it.name.equals(code, ignoreCase = true) }?.let { return it.displayLabel }
    return code.replace('_', ' ')
        .lowercase(Locale.US)
        .split(' ')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
        .ifBlank { "Special" }
}

@Keep
@IgnoreExtraProperties
data class DiningTable(
    @DocumentId val id: String = "",
    val catalogType: String = "TABLE",
    val label: String = "",
    val zone: String = "CHARCOAL_HALL",
    val capacity: Long = 4L,
    val available: Boolean = true,
    val displayOrder: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoleGrant(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "STAFF",
    val staffDocId: String = "",
    val staffId: String = "",
    val credHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val deliveryAddress: String = "",
    val roleLabel: String = "CUSTOMER",
    val loyaltyPoints: Long = 0L,
    val notificationsEnabled: Boolean = true,
    val blocked: Boolean = false,
    val blockedReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MenuItem(
    @DocumentId val id: String = "",
    val catalogType: String = "MENU",
    val name: String = "",
    val category: String = "KARAHI",
    val description: String = "",
    val pricePkr: Long = 0L,
    val varietiesDetail: String = "",
    val imageKey: String = "karahi",
    val photoBase64: String = "",
    val dailySpecial: Boolean = false,
    val available: Boolean = true,
    val spiceLevel: String = "MEDIUM",
    val prepMinutes: Long = 20L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrderRecord(
    @DocumentId val id: String = "",
    val orderNumber: String = "",
    val userId: String = "",
    val orderType: String = "COD_DELIVERY",
    val orderChannel: String = "APP",
    val tableLabel: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val itemsSummary: String = "",
    val itemsDetail: String = "",
    val itemCount: Long = 1L,
    val subtotalPkr: Long = 0L,
    val loyaltyPointsRedeemed: Long = 0L,
    val discountPkr: Long = 0L,
    val discountLabel: String = "",
    val promoCode: String = "",
    val deliveryFeePkr: Long = 0L,
    val serviceChargePercent: Long = 0L,
    val serviceChargePkr: Long = 0L,
    val taxLabel: String = "",
    val taxPercent: Long = 0L,
    val taxPkr: Long = 0L,
    val totalPkr: Long = 0L,
    val paymentMethod: String = "COD",
    val status: String = "PLACED",
    val handledByStaffId: String = "",
    val notes: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val customerLat: Double = 0.0,
    val customerLng: Double = 0.0,
    val locationLabel: String = "",
    val locationLink: String = "",
    val hasLocation: Boolean = false,
    val riderAlertRequested: Boolean = false,
    val riderAlertCount: Long = 0L,
    val assignedRiderId: String = "",
    val assignedRiderName: String = "",
    val assignedRiderPhone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReservationRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val dateLabel: String = "",
    val timeSlot: String = "",
    val partySize: Long = 2L,
    val seatingZone: String = "CHARCOAL_HALL",
    val specialNotes: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "MEAT",
    val quantity: Long = 0L,
    val unit: String = "kg",
    val minThreshold: Long = 5L,
    val unitCostPkr: Long = 0L,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isLowStock(): Boolean = quantity <= minThreshold
}

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val staffId: String = "",
    val fullName: String = "",
    val roleTier: String = "STAFF",
    val credHash: String = "",
    val linkedUid: String = "",
    val monthlySalaryPkr: Long = 0L,
    val dailyWagePkr: Long = 0L,
    val salaryCycle: String = "MONTHLY",
    val salaryStatus: String = "PENDING",
    val loyaltyPoints: Long = 0L,
    val shiftSummary: String = "",
    val scheduleDays: String = "",
    val ordersHandledCount: Long = 0L,
    val phone: String = "",
    val cnicNumber: String = "",
    val profilePhotoBase64: String = "",
    val cnicFrontPhotoBase64: String = "",
    val cnicBackPhotoBase64: String = "",
    val vehicleInfo: String = "",
    val active: Boolean = true,
    val blocked: Boolean = false,
    val blockedReason: String = "",
    val accessGrantStartMillis: Long = 0L,
    val accessGrantUntilMillis: Long = 0L,
    val allowedStartMinutes: Long = -1L,
    val allowedEndMinutes: Long = -1L,
    val accessGrantedByNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveSalaryCycle(): SalaryCycle = SalaryCycle.fromRaw(salaryCycle)

    fun effectiveDailyRatePkr(daysInCurrentMonth: Int = 30): Long = when {
        dailyWagePkr > 0L -> dailyWagePkr
        monthlySalaryPkr > 0L -> (monthlySalaryPkr / daysInCurrentMonth.coerceAtLeast(28)).coerceAtLeast(1L)
        else -> 0L
    }

    fun effectiveMonthlyEstimatePkr(daysInCurrentMonth: Int = 30): Long = when {
        monthlySalaryPkr > 0L -> monthlySalaryPkr
        dailyWagePkr > 0L -> dailyWagePkr * daysInCurrentMonth.coerceAtLeast(28)
        else -> 0L
    }
}

fun formatPakistaniCnic(raw: String): String {
    val digits = raw.filter { it.isDigit() }.take(13)
    return buildString {
        digits.forEachIndexed { idx, ch ->
            if (idx == 5 || idx == 12) append('-')
            append(ch)
        }
    }
}

fun isValidPakistaniCnic(raw: String): Boolean {
    val digits = raw.filter { it.isDigit() }
    return digits.length == 13
}

@Keep
@IgnoreExtraProperties
data class PermanentVendor(
    @DocumentId val id: String = "",
    val vendorName: String = "",
    val businessCategory: String = "INGREDIENTS",
    val contactPerson: String = "",
    val phone: String = "",
    val address: String = "",
    val bankName: String = "",
    val accountTitle: String = "",
    val accountNumber: String = "",
    val iban: String = "",
    val mobileWalletNumber: String = "",
    val defaultPaymentMethod: String = "CASH",
    val notes: String = "",
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formattedBankSummary(): String = buildList {
        if (bankName.isNotBlank()) add(bankName.trim())
        if (accountTitle.isNotBlank()) add("Title: ${accountTitle.trim()}")
        if (accountNumber.isNotBlank()) add("A/C: ${accountNumber.trim()}")
        if (iban.isNotBlank()) add("IBAN: ${iban.trim()}")
        if (mobileWalletNumber.isNotBlank()) add("Wallet: ${mobileWalletNumber.trim()}")
    }.joinToString(" · ").take(240)
}

@Keep
@IgnoreExtraProperties
data class ExpenseEntry(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = "INGREDIENTS",
    val amountPkr: Long = 0L,
    val vendorId: String = "",
    val vendorName: String = "",
    val vendorPhone: String = "",
    val vendorAddress: String = "",
    val vendorBankDetails: String = "",
    val invoiceNumber: String = "",
    val paymentMethod: String = "CASH",
    val paymentStatus: String = "PAID",
    val paymentDescription: String = "",
    val paymentReference: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val notes: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffDutyLog(
    @DocumentId val id: String = "",
    val staffDocId: String = "",
    val staffId: String = "",
    val staffName: String = "",
    val roleTier: String = "STAFF",
    val linkedUid: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val shiftType: String = "EVENING",
    val status: String = "PRESENT",
    val clockInTime: String = "",
    val clockOutTime: String = "",
    val workedMinutes: Long = 0L,
    val notes: String = "",
    val markedByUid: String = "",
    val markedByRole: String = "MANAGER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

fun staffDutyLogDocId(staffDocId: String, dateKey: String): String {
    val cleanStaff = staffDocId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
    val cleanDate = dateKey.replace(Regex("[^0-9\\-]"), "").take(10)
    return "${cleanStaff}_${cleanDate}"
}

@Keep
@IgnoreExtraProperties
data class StaffSalaryPayout(
    @DocumentId val id: String = "",
    val staffDocId: String = "",
    val staffId: String = "",
    val staffName: String = "",
    val roleTier: String = "STAFF",
    val linkedUid: String = "",
    val payCycle: String = "MONTHLY",
    val periodKey: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val baseAmountPkr: Long = 0L,
    val presentDays: Long = 0L,
    val halfDays: Long = 0L,
    val absentDays: Long = 0L,
    val dayOffDays: Long = 0L,
    val bonusPkr: Long = 0L,
    val advanceOrDeductionPkr: Long = 0L,
    val netPaidPkr: Long = 0L,
    val paymentMethod: String = "CASH",
    val paymentStatus: String = "PAID",
    val notes: String = "",
    val paidByUid: String = "",
    val paidByRole: String = "OWNER",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MonthlyPayrollSummaryRow(
    val staff: StaffMember,
    val monthKey: String,
    val daysInMonthCount: Int,
    val presentDays: Int,
    val halfDays: Int,
    val absentDays: Int,
    val dayOffDays: Int,
    val workedMinutes: Long,
    val perDayRatePkr: Long,
    val earnedPkr: Long,
    val alreadyPaidPkr: Long,
    val remainingDuePkr: Long
)

data class DailyPayrollSummaryRow(
    val staff: StaffMember,
    val dateKey: String,
    val dutyLog: StaffDutyLog?,
    val dailyRatePkr: Long,
    val suggestedPayPkr: Long,
    val paidTodayPkr: Long,
    val remainingTodayPkr: Long
)

fun computeMonthlyPayrollRow(
    staff: StaffMember,
    monthKey: String,
    monthDutyLogs: List<StaffDutyLog>,
    monthPayouts: List<StaffSalaryPayout>,
    deductAbsencesForMonthly: Boolean = true
): MonthlyPayrollSummaryRow {
    val totalDays = daysInMonth(monthKey).coerceAtLeast(28)
    val myLogs = monthDutyLogs.filter { it.staffDocId == staff.id }
    val present = myLogs.count {
        it.status == DutyAttendanceStatus.PRESENT.name || it.status == DutyAttendanceStatus.LATE.name
    }
    val half = myLogs.count { it.status == DutyAttendanceStatus.HALF_DAY.name }
    val absent = myLogs.count { it.status == DutyAttendanceStatus.ABSENT.name }
    val dayOff = myLogs.count { it.status == DutyAttendanceStatus.DAY_OFF.name }
    val workedMins = myLogs.sumOf { it.workedMinutes }
    val perDay = staff.effectiveDailyRatePkr(totalDays)

    val earned = if (staff.effectiveSalaryCycle() == SalaryCycle.DAILY) {
        (present * perDay) + ((half * perDay) / 2L)
    } else {
        val baseMonthly = staff.monthlySalaryPkr.coerceAtLeast(0L)
        if (deductAbsencesForMonthly && baseMonthly > 0L) {
            val deduction = (absent * perDay) + ((half * perDay) / 2L)
            (baseMonthly - deduction).coerceAtLeast(0L)
        } else {
            baseMonthly
        }
    }

    val myPayouts = monthPayouts.filter { it.staffDocId == staff.id && it.monthKey == monthKey }
    val paid = myPayouts.sumOf { it.netPaidPkr }
    val balance = (earned - paid).coerceAtLeast(0L)

    return MonthlyPayrollSummaryRow(
        staff = staff,
        monthKey = monthKey,
        daysInMonthCount = totalDays,
        presentDays = present,
        halfDays = half,
        absentDays = absent,
        dayOffDays = dayOff,
        workedMinutes = workedMins,
        perDayRatePkr = perDay,
        earnedPkr = earned,
        alreadyPaidPkr = paid,
        remainingDuePkr = balance
    )
}

fun computeDailyPayrollRow(
    staff: StaffMember,
    dateKey: String,
    dayDutyLogs: List<StaffDutyLog>,
    allPayouts: List<StaffSalaryPayout>
): DailyPayrollSummaryRow {
    val monthKey = dateKey.take(7)
    val totalDays = if (monthKey.length == 7) daysInMonth(monthKey).coerceAtLeast(28) else 30
    val log = dayDutyLogs.firstOrNull { it.staffDocId == staff.id && it.dateKey == dateKey }
    val dailyRate = staff.effectiveDailyRatePkr(totalDays)
    val suggested = when (log?.let { DutyAttendanceStatus.fromRaw(it.status) }) {
        DutyAttendanceStatus.PRESENT, DutyAttendanceStatus.LATE -> dailyRate
        DutyAttendanceStatus.HALF_DAY -> dailyRate / 2L
        DutyAttendanceStatus.ABSENT, DutyAttendanceStatus.DAY_OFF -> 0L
        null -> dailyRate // Default full day rate when manager pays directly
    }
    val paidToday = allPayouts
        .filter { it.staffDocId == staff.id && it.payCycle == SalaryCycle.DAILY.name && (it.periodKey == dateKey || it.dateKey == dateKey) }
        .sumOf { it.netPaidPkr }
    return DailyPayrollSummaryRow(
        staff = staff,
        dateKey = dateKey,
        dutyLog = log,
        dailyRatePkr = dailyRate,
        suggestedPayPkr = suggested,
        paidTodayPkr = paidToday,
        remainingTodayPkr = (suggested - paidToday).coerceAtLeast(0L)
    )
}

@Keep
@IgnoreExtraProperties
data class FeedbackEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val customerName: String = "",
    val rating: Long = 5L,
    val category: String = "FOOD",
    val comment: String = "",
    val staffReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val targetUid: String = "",
    val audience: String = "USER",
    val title: String = "",
    val message: String = "",
    val type: String = "ORDER",
    val read: Boolean = false,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DishVariety(
    val label: String,
    val pricePkr: Long
)

fun encodeDishVarieties(varieties: List<DishVariety>): String =
    varieties
        .filter { it.label.isNotBlank() && it.pricePkr in 50L..250000L }
        .take(4)
        .joinToString("\n") { v ->
            val cleanLabel = v.label.replace("||", " ").replace("\n", " ").trim().take(40)
            "$cleanLabel||${v.pricePkr}"
        }
        .take(600)

fun MenuItem.parsedVarieties(): List<DishVariety> {
    if (varietiesDetail.isNotBlank()) {
        val parsed = varietiesDetail.lines().mapNotNull { row ->
            val parts = row.split("||")
            if (parts.size >= 2) {
                val lbl = parts[0].trim()
                val rate = parts[1].trim().toLongOrNull()
                if (lbl.isNotBlank() && rate != null && rate in 50L..250000L) {
                    DishVariety(lbl, rate)
                } else null
            } else null
        }.take(4)
        if (parsed.isNotEmpty()) return parsed
    }
    val base = pricePkr.coerceIn(50L, 250000L)
    return listOf(DishVariety("Standard", base))
}

fun defaultFourVarietiesForPrice(basePricePkr: Long): List<DishVariety> =
    defaultFourVarietiesForCategory("DEFAULT", basePricePkr)

fun defaultFourVarietiesForCategory(categoryCode: String, basePricePkr: Long): List<DishVariety> {
    val safeBase = basePricePkr.coerceIn(50L, 250000L)
    fun scaled(multPercent: Long): Long =
        (((safeBase * multPercent) / 100L) / 10L * 10L).coerceIn(50L, 250000L)

    val code = categoryCode.trim().uppercase(Locale.US)
    return when {
        code.contains("KARAHI") || code.contains("HANDI") || code.contains("CURRY") -> listOf(
            DishVariety("Quarter (0.25kg)", safeBase),
            DishVariety("Half (0.5kg)", scaled(155L)),
            DishVariety("Full (1kg)", scaled(270L)),
            DishVariety("Family Special (1.5kg)", scaled(385L))
        )
        code.contains("BBQ") || code.contains("TIKKA") || code.contains("KEBAB") -> listOf(
            DishVariety("Single (1 Skewer)", safeBase),
            DishVariety("Half (4 Pcs)", scaled(145L)),
            DishVariety("Full (8 Pcs)", scaled(250L)),
            DishVariety("Jumbo Party (12 Pcs)", scaled(350L))
        )
        code.contains("PLATTER") || code.contains("DEAL") || code.contains("COMBO") -> listOf(
            DishVariety("Solo (2P)", safeBase),
            DishVariety("Standard (4P)", scaled(175L)),
            DishVariety("Large (6P)", scaled(255L)),
            DishVariety("Royal Feast (8P)", scaled(330L))
        )
        code.contains("NAAN") || code.contains("SIDE") || code.contains("BREAD") -> listOf(
            DishVariety("Single (1 Pc)", safeBase),
            DishVariety("Pair (2 Pcs)", scaled(190L)),
            DishVariety("Basket (4 Pcs)", scaled(360L)),
            DishVariety("Family Pack (6 Pcs)", scaled(520L))
        )
        code.contains("BEVERAGE") || code.contains("DRINK") || code.contains("JUICE") || code.contains("SHAKE") -> listOf(
            DishVariety("Regular Glass", safeBase),
            DishVariety("Large Glass", scaled(145L)),
            DishVariety("1.5L Bottle", scaled(210L)),
            DishVariety("Family Pitcher", scaled(310L))
        )
        code.contains("PIZZA") -> listOf(
            DishVariety("Small (7\")", safeBase),
            DishVariety("Medium (10\")", scaled(155L)),
            DishVariety("Large (13\")", scaled(220L)),
            DishVariety("Party XL (16\")", scaled(295L))
        )
        code.contains("FAST") || code.contains("BURGER") || code.contains("ROLL") -> listOf(
            DishVariety("Regular", safeBase),
            DishVariety("Cheese Special", scaled(130L)),
            DishVariety("Double Jumbo", scaled(175L)),
            DishVariety("Combo Meal", scaled(225L))
        )
        code.contains("RICE") || code.contains("BIRYANI") || code.contains("PULAO") -> listOf(
            DishVariety("Single Plate", safeBase),
            DishVariety("Half Tray", scaled(170L)),
            DishVariety("Full Tray", scaled(290L)),
            DishVariety("Family Handi", scaled(420L))
        )
        else -> listOf(
            DishVariety("Regular", safeBase),
            DishVariety("Medium", scaled(140L)),
            DishVariety("Large", scaled(190L)),
            DishVariety("Family Pack", scaled(260L))
        )
    }
}

fun currentTimeHHmm(): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date())

fun computeWorkedMinutes(clockIn: String, clockOut: String): Long {
    val inParts = clockIn.trim().split(":")
    val outParts = clockOut.trim().split(":")
    if (inParts.size != 2 || outParts.size != 2) return 0L
    val inH = inParts[0].toIntOrNull() ?: return 0L
    val inM = inParts[1].toIntOrNull() ?: return 0L
    val outH = outParts[0].toIntOrNull() ?: return 0L
    val outM = outParts[1].toIntOrNull() ?: return 0L
    val startMin = inH * 60 + inM
    var endMin = outH * 60 + outM
    if (endMin < startMin) endMin += 24 * 60 // Overnight evening/night shift
    return (endMin - startMin).toLong().coerceIn(0L, 1440L)
}

fun daysInMonth(monthKey: String): Int {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.YEAR, year)
    cal.set(java.util.Calendar.MONTH, (month - 1).coerceIn(0, 11))
    cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
    return cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
}

fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.YEAR, year)
    cal.set(java.util.Calendar.MONTH, (month - 1).coerceIn(0, 11))
    cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
    cal.add(java.util.Calendar.MONTH, deltaMonths)
    return SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
}

fun formatMonthTitle(monthKey: String): String {
    val parts = monthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.YEAR, year)
    cal.set(java.util.Calendar.MONTH, (month - 1).coerceIn(0, 11))
    cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
    return SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
}

fun formatWorkedHoursShort(totalMinutes: Long): String {
    val h = totalMinutes / 60L
    val m = totalMinutes % 60L
    return if (m == 0L) "${h}h" else "${h}h ${m}m"
}

fun cartItemKey(dishId: String, varietyLabel: String = ""): String =
    if (varietyLabel.isBlank()) dishId else "$dishId::${varietyLabel.trim()}"

data class CartLine(
    val item: MenuItem,
    val quantity: Int,
    val varietyLabel: String = "",
    val unitPricePkr: Long = item.pricePkr
) {
    val lineTotalPkr: Long get() = unitPricePkr * quantity
    fun displayNameWithVariety(): String =
        if (varietyLabel.isBlank()) item.name else "${item.name} ($varietyLabel)"
}

fun resolveCartLines(items: List<MenuItem>, quantities: Map<String, Int>): List<CartLine> {
    if (quantities.isEmpty()) return emptyList()
    val itemMap = items.associateBy { it.id }
    val result = mutableListOf<CartLine>()
    quantities.forEach { (key, qty) ->
        if (qty <= 0) return@forEach
        val sepIdx = key.indexOf("::")
        val dishId = if (sepIdx >= 0) key.substring(0, sepIdx) else key
        val requestedLabel = if (sepIdx >= 0) key.substring(sepIdx + 2) else ""
        val dish = itemMap[dishId] ?: return@forEach
        if (!dish.available) return@forEach
        val varieties = dish.parsedVarieties()
        val matched = if (requestedLabel.isNotBlank()) {
            varieties.firstOrNull { it.label.equals(requestedLabel, ignoreCase = true) }
        } else {
            varieties.firstOrNull()
        }
        val finalLabel = when {
            matched != null && varieties.size > 1 -> matched.label
            requestedLabel.isNotBlank() -> requestedLabel
            else -> ""
        }
        val finalPrice = matched?.pricePkr ?: dish.pricePkr
        result.add(
            CartLine(
                item = dish,
                quantity = qty,
                varietyLabel = finalLabel,
                unitPricePkr = finalPrice
            )
        )
    }
    return result
}

data class OrderLineItem(
    val qty: Int,
    val name: String,
    val unitPricePkr: Long,
    val lineTotalPkr: Long
)

fun encodeOrderLines(lines: List<CartLine>): String =
    lines.joinToString("\n") { line ->
        val cleanName = line.displayNameWithVariety().replace("||", " ").replace("\n", " ").trim()
        val lineTotal = line.unitPricePkr * line.quantity
        "${line.quantity}||$cleanName||${line.unitPricePkr}||$lineTotal"
    }.take(2000)

fun OrderRecord.parsedLineItems(): List<OrderLineItem> {
    if (itemsDetail.isNotBlank()) {
        val parsed = itemsDetail.lines().mapNotNull { row ->
            val parts = row.split("||")
            if (parts.size >= 2) {
                val qty = parts[0].trim().toIntOrNull()?.coerceAtLeast(1) ?: 1
                val name = parts[1].trim()
                val unitPrice = parts.getOrNull(2)?.trim()?.toLongOrNull() ?: 0L
                val lineTotal = parts.getOrNull(3)?.trim()?.toLongOrNull() ?: (unitPrice * qty)
                if (name.isNotBlank()) OrderLineItem(qty, name, unitPrice, lineTotal) else null
            } else null
        }
        if (parsed.isNotEmpty()) return parsed
    }
    if (itemsSummary.isBlank()) return emptyList()
    return itemsSummary.split(", ").mapNotNull { segment ->
        val trimmed = segment.trim()
        if (trimmed.isBlank()) return@mapNotNull null
        val xIdx = trimmed.indexOf('x')
        val qty = if (xIdx > 0) trimmed.substring(0, xIdx).trim().toIntOrNull() else null
        if (qty != null && qty > 0) {
            OrderLineItem(qty, trimmed.substring(xIdx + 1).trim(), 0L, 0L)
        } else {
            OrderLineItem(1, trimmed, 0L, 0L)
        }
    }
}

data class OrderBillingBreakdown(
    val subtotalPkr: Long,
    val discountPkr: Long,
    val taxableBasePkr: Long,
    val taxLabel: String,
    val taxPercent: Long,
    val taxPkr: Long,
    val serviceChargePercent: Long,
    val serviceChargePkr: Long,
    val deliveryFeePkr: Long,
    val totalPkr: Long
)

fun computeOrderBilling(
    subtotalPkr: Long,
    discountPkr: Long,
    orderType: OrderType,
    config: RestaurantConfig?
): OrderBillingBreakdown {
    val cfg = config ?: RestaurantConfig()
    val safeSub = subtotalPkr.coerceAtLeast(0L)
    val safeDisc = discountPkr.coerceIn(0L, safeSub)
    val base = (safeSub - safeDisc).coerceAtLeast(0L)
    val cleanTaxLabel = cfg.taxLabel.trim().ifBlank { "GST" }.take(32)

    val taxPct: Long = when (orderType) {
        OrderType.DINE_IN -> if (cfg.dineInTaxEnabled) cfg.dineInTaxPercent.coerceIn(0L, 50L) else 0L
        OrderType.COD_DELIVERY -> if (cfg.deliveryTaxEnabled) cfg.deliveryTaxPercent.coerceIn(0L, 50L) else 0L
        OrderType.TAKEAWAY -> if (cfg.takeawayTaxEnabled) cfg.takeawayTaxPercent.coerceIn(0L, 50L) else 0L
    }
    val servicePct: Long = when (orderType) {
        OrderType.DINE_IN -> if (cfg.dineInServiceChargeEnabled) cfg.serviceChargePercent.coerceIn(0L, 30L) else 0L
        else -> 0L
    }
    val deliveryFee: Long = when (orderType) {
        OrderType.COD_DELIVERY -> {
            if (!cfg.deliveryFeeEnabled || cfg.deliveryFeePkr <= 0L) 0L
            else if (cfg.freeDeliveryThresholdPkr > 0L && safeSub >= cfg.freeDeliveryThresholdPkr) 0L
            else cfg.deliveryFeePkr.coerceIn(0L, 50000L)
        }
        else -> 0L
    }
    val taxPkr = (base * taxPct) / 100L
    val servicePkr = (base * servicePct) / 100L
    val total = (base + taxPkr + servicePkr + deliveryFee).coerceAtLeast(0L)

    return OrderBillingBreakdown(
        subtotalPkr = safeSub,
        discountPkr = safeDisc,
        taxableBasePkr = base,
        taxLabel = if (taxPkr > 0L || taxPct > 0L) cleanTaxLabel else "",
        taxPercent = taxPct,
        taxPkr = taxPkr,
        serviceChargePercent = servicePct,
        serviceChargePkr = servicePkr,
        deliveryFeePkr = deliveryFee,
        totalPkr = total
    )
}

fun formatPkr(amount: Long): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US)
    return "Rs. ${formatter.format(amount)}"
}

fun todayDateKey(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun currentMonthKey(): String =
    SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

fun formatTimestampShort(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(date)
}

fun computeStaffCredHash(staffId: String, passcode: String): String {
    val normalized = "${staffId.trim().uppercase(Locale.US)}:${passcode.trim()}"
    val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

fun formatCoordinates(lat: Double, lng: Double): String =
    String.format(Locale.US, "%.5f, %.5f", lat, lng)

fun currentMinuteOfDay(nowMillis: Long = System.currentTimeMillis()): Int {
    val cal = java.util.Calendar.getInstance()
    cal.timeInMillis = nowMillis
    return cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
}

fun formatMinutesTo12Hour(minutes: Long): String {
    val safe = ((minutes % 1440L) + 1440L) % 1440L
    val hour24 = (safe / 60L).toInt()
    val min = (safe % 60L).toInt()
    val amPm = if (hour24 < 12) "AM" else "PM"
    val hour12 = when {
        hour24 == 0 -> 12
        hour24 > 12 -> hour24 - 12
        else -> hour24
    }
    return String.format(Locale.US, "%d:%02d %s", hour12, min, amPm)
}

fun formatMillisTimeShort(millis: Long): String {
    if (millis <= 0L) return ""
    return SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(millis))
}

fun isMinuteInWindow(nowMin: Int, startMin: Int, endMin: Int): Boolean {
    val n = ((nowMin % 1440) + 1440) % 1440
    val s = ((startMin % 1440) + 1440) % 1440
    val e = ((endMin % 1440) + 1440) % 1440
    return if (s == e) true
    else if (e > s) n in s..e
    else n >= s || n <= e
}

data class RestaurantOpenStatus(
    val openNow: Boolean,
    val hoursLabel: String,
    val autoLockTimeLabel: String
)

fun evaluateRestaurantOpenStatus(
    config: RestaurantConfig?,
    nowMin: Int = currentMinuteOfDay()
): RestaurantOpenStatus {
    val cfg = config ?: RestaurantConfig()
    val openM = cfg.restaurantOpenMinutes.coerceIn(0L, 1439L).toInt()
    val closeM = cfg.restaurantCloseMinutes.coerceIn(0L, 1439L).toInt()
    val grace = cfg.staffAutoLockGraceMinutes.coerceIn(0L, 360L).toInt()
    val lockM = (closeM + grace) % 1440
    val withinHours = isMinuteInWindow(nowMin, openM, closeM)
    return RestaurantOpenStatus(
        openNow = cfg.storeOpen && withinHours,
        hoursLabel = "${formatMinutesTo12Hour(openM.toLong())} – ${formatMinutesTo12Hour(closeM.toLong())}",
        autoLockTimeLabel = formatMinutesTo12Hour(lockM.toLong())
    )
}

data class DeliveryWindowStatus(
    val allowed: Boolean,
    val windowLabel: String,
    val reason: String
)

fun evaluateDeliveryAvailability(
    config: RestaurantConfig?,
    nowMin: Int = currentMinuteOfDay()
): DeliveryWindowStatus {
    val cfg = config ?: RestaurantConfig()
    val startM = cfg.deliveryStartMinutes.coerceIn(0L, 1439L).toInt()
    val endM = cfg.deliveryEndMinutes.coerceIn(0L, 1439L).toInt()
    val label = "${formatMinutesTo12Hour(startM.toLong())} – ${formatMinutesTo12Hour(endM.toLong())}"
    if (!cfg.storeOpen) {
        return DeliveryWindowStatus(
            allowed = false,
            windowLabel = label,
            reason = "Restaurant is currently closed for orders."
        )
    }
    if (!cfg.codDeliveryEnabled) {
        return DeliveryWindowStatus(
            allowed = false,
            windowLabel = label,
            reason = "Online COD delivery is currently paused by the restaurant."
        )
    }
    if (!cfg.deliveryTimeEnforced) {
        return DeliveryWindowStatus(
            allowed = true,
            windowLabel = label,
            reason = "Delivery open"
        )
    }
    val inWindow = isMinuteInWindow(nowMin, startM, endM)
    return if (inWindow) {
        DeliveryWindowStatus(
            allowed = true,
            windowLabel = label,
            reason = "Delivery available ($label)"
        )
    } else {
        DeliveryWindowStatus(
            allowed = false,
            windowLabel = label,
            reason = "Delivery orders are accepted only between $label."
        )
    }
}

enum class StaffAccessLockReason {
    ALLOWED,
    USER_BLOCKED,
    STAFF_BLOCKED,
    AUTO_LOCKED_AFTER_CLOSE,
    OWNER_PERMISSION_REQUIRED
}

data class StaffAccessDecision(
    val allowed: Boolean,
    val reason: StaffAccessLockReason,
    val headline: String,
    val detail: String,
    val activeGrantLabel: String = ""
)

fun evaluateStaffAppAccess(
    role: UserRoleTier,
    config: RestaurantConfig?,
    userProfile: UserProfile?,
    staffMember: StaffMember?,
    nowMillis: Long = System.currentTimeMillis(),
    nowMin: Int = currentMinuteOfDay(nowMillis)
): StaffAccessDecision {
    // Owner can never be locked out
    if (role == UserRoleTier.OWNER) {
        return StaffAccessDecision(
            allowed = true,
            reason = StaffAccessLockReason.ALLOWED,
            headline = "Owner Access",
            detail = "Full unrestricted access."
        )
    }

    if (userProfile?.blocked == true) {
        val why = userProfile.blockedReason.ifBlank { "Your account has been suspended by the restaurant Owner." }
        return StaffAccessDecision(
            allowed = false,
            reason = StaffAccessLockReason.USER_BLOCKED,
            headline = "Account Blocked by Owner",
            detail = why
        )
    }

    if (role == UserRoleTier.CUSTOMER) {
        return StaffAccessDecision(
            allowed = true,
            reason = StaffAccessLockReason.ALLOWED,
            headline = "Customer Access",
            detail = ""
        )
    }

    // Staff / Rider / Manager checks
    if (staffMember != null && (staffMember.blocked || !staffMember.active)) {
        val why = staffMember.blockedReason.ifBlank {
            "Your staff access has been blocked or deactivated by the Owner."
        }
        return StaffAccessDecision(
            allowed = false,
            reason = StaffAccessLockReason.STAFF_BLOCKED,
            headline = "Staff Access Blocked",
            detail = why
        )
    }

    val cfg = config ?: RestaurantConfig()

    val hasActiveEpochGrant = staffMember != null &&
        staffMember.accessGrantUntilMillis > nowMillis &&
        (staffMember.accessGrantStartMillis <= 0L || nowMillis >= staffMember.accessGrantStartMillis)

    val hasDailyWindowGrant = staffMember != null &&
        staffMember.allowedStartMinutes in 0L..1439L &&
        staffMember.allowedEndMinutes in 0L..1439L

    val inDailyGrantWindow = hasDailyWindowGrant && isMinuteInWindow(
        nowMin = nowMin,
        startMin = staffMember!!.allowedStartMinutes.toInt(),
        endMin = staffMember.allowedEndMinutes.toInt()
    )

    val activeGrantSummary = when {
        hasActiveEpochGrant -> "Owner permission active until ${formatMillisTimeShort(staffMember!!.accessGrantUntilMillis)}"
        inDailyGrantWindow -> "Daily Owner schedule ${formatMinutesTo12Hour(staffMember!!.allowedStartMinutes)} – ${formatMinutesTo12Hour(staffMember.allowedEndMinutes)}"
        else -> ""
    }

    // Mode 1: Owner requires explicit time-based permission for staff to use app
    if (cfg.staffRequireOwnerTimePermission) {
        return if (hasActiveEpochGrant || inDailyGrantWindow) {
            StaffAccessDecision(
                allowed = true,
                reason = StaffAccessLockReason.ALLOWED,
                headline = "Owner Timed Access Active",
                detail = activeGrantSummary,
                activeGrantLabel = activeGrantSummary
            )
        } else {
            val extra = if (hasDailyWindowGrant) {
                " Your scheduled Owner window is ${formatMinutesTo12Hour(staffMember!!.allowedStartMinutes)} – ${formatMinutesTo12Hour(staffMember.allowedEndMinutes)}."
            } else ""
            StaffAccessDecision(
                allowed = false,
                reason = StaffAccessLockReason.OWNER_PERMISSION_REQUIRED,
                headline = "Owner Time Permission Required",
                detail = "The Owner must grant time-based permission before staff can use the app.$extra"
            )
        }
    }

    // Mode 2: Auto-lock N minutes (default 60m = 1 hour) after restaurant closing time, unless Owner granted timed access
    if (cfg.staffAutoLockEnabled && !hasActiveEpochGrant && !inDailyGrantWindow) {
        val openM = cfg.restaurantOpenMinutes.coerceIn(0L, 1439L).toInt()
        val closeM = cfg.restaurantCloseMinutes.coerceIn(0L, 1439L).toInt()
        val grace = cfg.staffAutoLockGraceMinutes.coerceIn(0L, 360L).toInt()
        val openDuration = ((closeM - openM) + 1440) % 1440
        val effectiveOpenDuration = if (openDuration == 0) 1440 else openDuration
        val allowedSpan = (effectiveOpenDuration + grace).coerceAtMost(1440)
        val elapsedSinceOpen = ((nowMin - openM) + 1440) % 1440
        if (allowedSpan < 1440 && elapsedSinceOpen > allowedSpan) {
            val lockTimeLabel = formatMinutesTo12Hour(((closeM + grace) % 1440).toLong())
            val openTimeLabel = formatMinutesTo12Hour(openM.toLong())
            val graceText = if (grace == 60) "1 hour" else "$grace min"
            return StaffAccessDecision(
                allowed = false,
                reason = StaffAccessLockReason.AUTO_LOCKED_AFTER_CLOSE,
                headline = "Staff App Locked After Closing",
                detail = "Staff workspace auto-locks $graceText after restaurant close ($lockTimeLabel). Unlocks at $openTimeLabel, or ask the Owner to grant timed access."
            )
        }
    }

    return StaffAccessDecision(
        allowed = true,
        reason = StaffAccessLockReason.ALLOWED,
        headline = "Staff Access Active",
        detail = activeGrantSummary,
        activeGrantLabel = activeGrantSummary
    )
}

object OakAndSmokeSeeds {
    val starterMenu: List<MenuItem> = listOf(
        MenuItem(
            id = "mutton_shahi_karahi",
            name = "Oak-Smoked Mutton Karahi",
            category = MenuCategory.KARAHI.name,
            description = "Fresh Hasilpur mutton simmered in vine tomatoes, desi ghee, crushed black pepper, and julienned ginger.",
            pricePkr = 1950L,
            varietiesDetail = "Half (500g)||1950\nFull (1 Kg)||3600\nDesi Ghee Full||4100\nFamily Handi (1.5 Kg)||5200",
            imageKey = "karahi",
            dailySpecial = true,
            available = true,
            spiceLevel = SpiceLevel.MEDIUM.name,
            prepMinutes = 35L
        ),
        MenuItem(
            id = "chicken_makhni_karahi",
            name = "Charcoal Chicken Makhni Karahi",
            category = MenuCategory.KARAHI.name,
            description = "Tender boneless chicken finished with smoky butter, green chilies, and hand-ground garam masala.",
            pricePkr = 1250L,
            varietiesDetail = "Half (500g)||1250\nFull (1 Kg)||2250\nBoneless Handi||2550\nFamily Pot (1.5 Kg)||3300",
            imageKey = "karahi",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.MEDIUM.name,
            prepMinutes = 25L
        ),
        MenuItem(
            id = "hasilpur_special_platter",
            name = "Oak & Smoke Royal BBQ Platter",
            category = MenuCategory.PLATTERS.name,
            description = "Chicken Tikka, Beef Seekh Kebabs, Malai Boti, Reshmi Kabab, Garlic Naan, Mint Raita & Salad.",
            pricePkr = 2450L,
            varietiesDetail = "Duo (2 Persons)||2450\nStandard (4 Persons)||4450\nLarge (6 Persons)||6450\nRoyal Feast (8 Persons)||8400",
            imageKey = "platter",
            dailySpecial = true,
            available = true,
            spiceLevel = SpiceLevel.MEDIUM.name,
            prepMinutes = 30L
        ),
        MenuItem(
            id = "family_karahi_bbq_feast",
            name = "Family Karahi & Grill Feast",
            category = MenuCategory.PLATTERS.name,
            description = "Mutton Karahi, Chicken Karahi, Seekh Kebabs, Malai Boti, Roghni Naan & Chilled Drinks.",
            pricePkr = 4600L,
            varietiesDetail = "4 Persons||4600\n6 Persons||7800\n8 Persons||9900\nGrand 12 Persons||14200",
            imageKey = "platter",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.SPICY.name,
            prepMinutes = 40L
        ),
        MenuItem(
            id = "beef_seekh_kebabs",
            name = "Smoked Beef Seekh Kebabs",
            category = MenuCategory.BBQ.name,
            description = "Hand-minced spiced beef skewers seared over glowing oak charcoal with roasted chili chutney.",
            pricePkr = 520L,
            varietiesDetail = "2 Skewers||520\n4 Skewers||980\n6 Skewers||1420\nDozen Box (12)||2750",
            imageKey = "kebabs",
            dailySpecial = true,
            available = true,
            spiceLevel = SpiceLevel.SPICY.name,
            prepMinutes = 18L
        ),
        MenuItem(
            id = "chicken_malai_boti",
            name = "Creamy Chicken Malai Boti",
            category = MenuCategory.BBQ.name,
            description = "Velvety yogurt-and-cream marinated chicken cubes flame-kissed for a delicate smoky char.",
            pricePkr = 650L,
            varietiesDetail = "Half Plate (6 Pcs)||650\nFull Plate (12 Pcs)||1150\nCheese Malai||1380\nFamily Tray (24 Pcs)||2150",
            imageKey = "kebabs",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.MILD.name,
            prepMinutes = 20L
        ),
        MenuItem(
            id = "charcoal_chicken_tikka",
            name = "Hasilpur Charcoal Chicken Tikka",
            category = MenuCategory.BBQ.name,
            description = "Quarter leg or chest piece marinated 12 hours in traditional red spices and basted with lemon butter.",
            pricePkr = 620L,
            varietiesDetail = "Leg Piece||620\nChest Piece||680\nHalf Chicken (2 Pcs)||1240\nFull Sajji Tikka||2380",
            imageKey = "kebabs",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.SPICY.name,
            prepMinutes = 20L
        ),
        MenuItem(
            id = "roghni_garlic_naan",
            name = "Tandoori Garlic Butter Naan",
            category = MenuCategory.NAAN_SIDES.name,
            description = "Crisp clay-oven flatbread brushed with roasted garlic, fresh coriander, and desi butter.",
            pricePkr = 100L,
            varietiesDetail = "Plain Roghni||100\nGarlic Butter||140\nCheese Naan||280\nFamily Basket (6)||750",
            imageKey = "platter",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.MILD.name,
            prepMinutes = 8L
        ),
        MenuItem(
            id = "mint_margarita",
            name = "Fresh Mint Margarita",
            category = MenuCategory.BEVERAGES.name,
            description = "Chilled crushed mint, fresh lime, black salt, and sparkling soda.",
            pricePkr = 260L,
            varietiesDetail = "Regular Glass||260\nLarge Glass||360\nStrawberry Mint||420\nTable Pitcher (1.5L)||980",
            imageKey = "hero",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.MILD.name,
            prepMinutes = 5L
        ),
        MenuItem(
            id = "kashmiri_chai",
            name = "Smoked Pistachio Kashmiri Chai",
            category = MenuCategory.BEVERAGES.name,
            description = "Slow-brewed pink tea topped with crushed pistachios and cardamom.",
            pricePkr = 240L,
            varietiesDetail = "Regular Cup||240\nSpecial Dry Fruit||320\nKulhad Mug||380\nKettle (4 Cups)||950",
            imageKey = "hero",
            dailySpecial = false,
            available = true,
            spiceLevel = SpiceLevel.MILD.name,
            prepMinutes = 10L
        )
    )

    val starterInventory: List<InventoryItem> = listOf(
        InventoryItem(id = "inv_mutton", name = "Fresh Local Mutton", category = InventoryCategory.MEAT.name, quantity = 28L, unit = "kg", minThreshold = 10L, unitCostPkr = 2200L),
        InventoryItem(id = "inv_chicken", name = "Fresh Chicken (Cut & Boneless)", category = InventoryCategory.MEAT.name, quantity = 45L, unit = "kg", minThreshold = 15L, unitCostPkr = 680L),
        InventoryItem(id = "inv_oak_charcoal", name = "Seasoned Oak & Kikar Charcoal", category = InventoryCategory.FUEL_CHARCOAL.name, quantity = 60L, unit = "kg", minThreshold = 20L, unitCostPkr = 160L),
        InventoryItem(id = "inv_tomatoes", name = "Fresh Karahi Tomatoes & Ginger", category = InventoryCategory.SPICES_OIL.name, quantity = 22L, unit = "kg", minThreshold = 8L, unitCostPkr = 240L),
        InventoryItem(id = "inv_desi_ghee", name = "Cooking Oil & Desi Ghee", category = InventoryCategory.SPICES_OIL.name, quantity = 18L, unit = "L", minThreshold = 6L, unitCostPkr = 580L),
        InventoryItem(id = "inv_naan_flour", name = "Fine Tandoori Flour", category = InventoryCategory.BREAD_DAIRY.name, quantity = 35L, unit = "kg", minThreshold = 12L, unitCostPkr = 150L),
        InventoryItem(id = "inv_takeaway_boxes", name = "Insulated COD Food Boxes", category = InventoryCategory.PACKAGING.name, quantity = 120L, unit = "pcs", minThreshold = 40L, unitCostPkr = 45L)
    )

    // 25 Dining Tables across Charcoal Main Hall (1-15), Family Cabins (16-20), and Outdoor Grill Lawn (21-25)
    val starterTables: List<DiningTable> = buildList {
        for (i in 1..15) {
            val seats = if (i <= 8) 4L else 6L
            add(
                DiningTable(
                    id = "tbl_$i",
                    label = "Table $i",
                    zone = SeatingZone.CHARCOAL_HALL.name,
                    capacity = seats,
                    available = true,
                    displayOrder = i.toLong()
                )
            )
        }
        val cabinCapacities = listOf(6L, 8L, 8L, 10L, 12L)
        cabinCapacities.forEachIndexed { idx, seats ->
            val tableNo = 16 + idx
            val cabinNo = idx + 1
            add(
                DiningTable(
                    id = "tbl_$tableNo",
                    label = "Table $tableNo · Family Cabin $cabinNo",
                    zone = SeatingZone.FAMILY_CABIN.name,
                    capacity = seats,
                    available = true,
                    displayOrder = tableNo.toLong()
                )
            )
        }
        val lawnCapacities = listOf(4L, 6L, 6L, 8L, 8L)
        lawnCapacities.forEachIndexed { idx, seats ->
            val tableNo = 21 + idx
            val lawnNo = idx + 1
            add(
                DiningTable(
                    id = "tbl_$tableNo",
                    label = "Table $tableNo · Outdoor Lawn $lawnNo",
                    zone = SeatingZone.OUTDOOR_LAWN.name,
                    capacity = seats,
                    available = true,
                    displayOrder = tableNo.toLong()
                )
            )
        }
    }
}
