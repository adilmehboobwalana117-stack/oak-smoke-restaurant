package com.example.data

import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import com.example.services.LocationHelper
import java.util.Locale
import kotlin.random.Random

data class StaffOrderSubmission(
    val order: OrderRecord,
    val syncedOnline: Boolean
)

class AdminFinanceRepository(private val db: FirebaseFirestore) {
    private val auth = Firebase.auth

    private suspend fun awaitWriteSupportingOffline(task: Task<*>, isOnline: Boolean): Boolean {
        if (!isOnline) {
            // Firestore persistent cache commits locally immediately and auto-syncs when online.
            return false
        }
        val completed = withTimeoutOrNull(4500L) {
            task.await()
            true
        }
        return completed == true
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logAndRethrow(op: OperationType, path: String, expectedUid: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    fun observeInventory(uid: String): Flow<List<InventoryItem>> = flow {
        val path = "inventory"
        emitAll(
            db.collection("inventory")
                .snapshots()
                .map { snap ->
                    snap.toObjects(InventoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<InventoryItem> { it.isLowStock() }.thenBy { it.name })
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeAllStaffMembers(uid: String): Flow<List<StaffMember>> = flow {
        val path = "staffMembers"
        emitAll(
            db.collection("staffMembers")
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.staffId }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeOwnStaffRecord(uid: String): Flow<StaffMember?> = flow {
        val path = "staffMembers"
        emitAll(
            db.collection("staffMembers")
                .whereEqualTo("linkedUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeExpenses(uid: String): Flow<List<ExpenseEntry>> = flow {
        val path = "expenses"
        emitAll(
            db.collection("expenses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ExpenseEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeVendors(uid: String): Flow<List<PermanentVendor>> = flow {
        val path = "vendors"
        emitAll(
            db.collection("vendors")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PermanentVendor::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<PermanentVendor> { it.active }.thenBy { it.vendorName.lowercase(Locale.US) })
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeAllUsers(uid: String): Flow<List<UserProfile>> = flow {
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.loyaltyPoints }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun initializeOwnerAndSeed(
        ownerName: String,
        ownerStaffId: String,
        ownerPasscode: String,
        seedStarterCatalog: Boolean
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            val uid = requireUserId()
            val cleanStaffId = ownerStaffId.trim().uppercase(Locale.US)
            require(cleanStaffId.length in 2..32) { "Enter an Owner Staff ID (e.g., OS-001)." }
            require(ownerPasscode.trim().length >= 4) { "Passcode must be at least 4 characters." }

            val credHash = computeStaffCredHash(cleanStaffId, ownerPasscode)
            val batch = db.batch()

            batch.set(
                db.collection("restaurantConfig").document("oak_and_smoke"),
                mapOf(
                    "restaurantName" to "Oak & Smoke Restaurant Hasilpur",
                    "currency" to "PKR",
                    "ownerUid" to uid,
                    "ownerInitialized" to true,
                    "autoPrintDailyReport" to false,
                    "loyaltyEarnPer100Pkr" to 1L,
                    "loyaltyPointValuePkr" to 5L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("roleGrants").document(uid),
                mapOf(
                    "userId" to uid,
                    "role" to UserRoleTier.OWNER.name,
                    "staffDocId" to "owner_master",
                    "staffId" to cleanStaffId,
                    "credHash" to credHash,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("staffCredentials").document(credHash),
                mapOf(
                    "staffDocId" to "owner_master",
                    "staffId" to cleanStaffId,
                    "roleTier" to UserRoleTier.OWNER.name,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("staffMembers").document("owner_master"),
                mapOf(
                    "staffId" to cleanStaffId,
                    "fullName" to ownerName.trim().ifBlank { "Oak & Smoke Owner" }.take(80),
                    "roleTier" to UserRoleTier.OWNER.name,
                    "credHash" to credHash,
                    "linkedUid" to uid,
                    "monthlySalaryPkr" to 0L,
                    "salaryStatus" to "PAID",
                    "loyaltyPoints" to 0L,
                    "shiftSummary" to "Full Restaurant Oversight",
                    "scheduleDays" to "Mon - Sun",
                    "ordersHandledCount" to 0L,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (seedStarterCatalog) {
                defaultMenuCategories().forEach { cat ->
                    batch.set(
                        db.collection("menuCategories").document(cat.id),
                        mapOf(
                            "catalogType" to "CATEGORY",
                            "code" to cat.code,
                            "displayLabel" to cat.displayLabel,
                            "displayOrder" to cat.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                OakAndSmokeSeeds.starterMenu.forEach { dish ->
                    batch.set(
                        db.collection("menuItems").document(dish.id),
                        mapOf(
                            "catalogType" to "MENU",
                            "name" to dish.name,
                            "category" to dish.category,
                            "description" to dish.description,
                            "pricePkr" to dish.pricePkr,
                            "varietiesDetail" to dish.varietiesDetail,
                            "imageKey" to dish.imageKey,
                            "dailySpecial" to dish.dailySpecial,
                            "available" to dish.available,
                            "spiceLevel" to dish.spiceLevel,
                            "prepMinutes" to dish.prepMinutes,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                OakAndSmokeSeeds.starterInventory.forEach { stock ->
                    batch.set(
                        db.collection("inventory").document(stock.id),
                        mapOf(
                            "name" to stock.name,
                            "category" to stock.category,
                            "quantity" to stock.quantity,
                            "unit" to stock.unit,
                            "minThreshold" to stock.minThreshold,
                            "unitCostPkr" to stock.unitCostPkr,
                            "updatedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                OakAndSmokeSeeds.starterTables.forEach { tbl ->
                    batch.set(
                        db.collection("diningTables").document(tbl.id),
                        mapOf(
                            "catalogType" to "TABLE",
                            "label" to tbl.label,
                            "zone" to tbl.zone,
                            "capacity" to tbl.capacity,
                            "available" to tbl.available,
                            "displayOrder" to tbl.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createStaffDirectToKitchenOrder(
        orderType: OrderType,
        tableLabel: String,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        cartLines: List<CartLine>,
        staffId: String,
        notes: String,
        discountPkr: Long = 0L,
        discountLabel: String = "",
        deliveryFeePkr: Long = 0L,
        serviceChargePercent: Long = 0L,
        serviceChargePkr: Long = 0L,
        taxLabel: String = "",
        taxPercent: Long = 0L,
        taxPkr: Long = 0L,
        orderChannel: OrderChannel = OrderChannel.COUNTER,
        locationLink: String = "",
        customerLat: Double = 0.0,
        customerLng: Double = 0.0,
        locationLabel: String = "",
        hasLocation: Boolean = false,
        notifyAllRidersNow: Boolean = false,
        isOnline: Boolean = true
    ): Result<StaffOrderSubmission> {
        var path = "orders"
        return try {
            val uid = requireUserId()
            require(cartLines.isNotEmpty()) { "Add at least one dish to send to the kitchen." }
            val cleanTable = tableLabel.trim().take(40)
            if (orderType == OrderType.DINE_IN) {
                require(cleanTable.isNotBlank()) { "Select or enter a Table / Cabin label for Dine-In." }
            }
            val cleanPhone = customerPhone.trim().take(30)
            val parsedLoc = LocationHelper.extractLocationFromPastedText(locationLink)
            if (locationLink.isNotBlank() && parsedLoc.locationLink.isBlank() && parsedLoc.lat == null) {
                throw IllegalArgumentException("Paste a valid Google Maps / WhatsApp location link (https://...) or GPS coordinates.")
            }
            val finalLocationLink = parsedLoc.locationLink.take(500)
            val finalLat = parsedLoc.lat ?: if (hasLocation) customerLat else 0.0
            val finalLng = parsedLoc.lng ?: if (hasLocation) customerLng else 0.0
            val finalHasLocation = (parsedLoc.lat != null && parsedLoc.lng != null) || hasLocation
            val finalLocationLabel = when {
                locationLabel.isNotBlank() -> locationLabel.trim().take(200)
                finalHasLocation && finalLocationLink.isNotBlank() -> "Pasted Location Pin (${formatCoordinates(finalLat, finalLng)})"
                finalHasLocation -> "GPS Pin (${formatCoordinates(finalLat, finalLng)})"
                finalLocationLink.isNotBlank() -> "Attached Customer Location Link"
                else -> ""
            }
            val rawAddress = deliveryAddress.trim().take(240)
            if (orderType == OrderType.COD_DELIVERY) {
                require(cleanPhone.length >= 7) { "Enter customer mobile number for delivery." }
                require(rawAddress.length >= 4 || finalLocationLink.isNotBlank() || finalHasLocation) {
                    "Enter customer address or paste a location link for delivery."
                }
            }
            val cleanAddress = if (rawAddress.isBlank() && (finalLocationLink.isNotBlank() || finalHasLocation)) {
                "Pinned Location Link"
            } else {
                rawAddress
            }

            val subtotal = cartLines.sumOf { it.unitPricePkr * it.quantity }
            val safeDiscount = discountPkr.coerceIn(0L, subtotal)
            val safeDelivery = deliveryFeePkr.coerceIn(0L, 50000L)
            val safeServicePct = serviceChargePercent.coerceIn(0L, 30L)
            val safeService = serviceChargePkr.coerceIn(0L, 200000L)
            val safeTaxPct = taxPercent.coerceIn(0L, 50L)
            val safeTax = taxPkr.coerceIn(0L, 500000L)
            val cleanTaxLabel = if (safeTax > 0L || safeTaxPct > 0L) taxLabel.trim().ifBlank { "GST" }.take(40) else ""
            val total = (subtotal - safeDiscount + safeTax + safeService + safeDelivery).coerceAtLeast(0L)
            val cleanDiscountLabel = if (safeDiscount > 0L) {
                discountLabel.trim().ifBlank { "Counter Discount" }.take(60)
            } else ""
            val itemCount = cartLines.sumOf { it.quantity }.toLong().coerceIn(1L, 100L)
            val summary = cartLines.joinToString(", ") { "${it.quantity}x ${it.displayNameWithVariety()}" }.take(1000)
            val detail = encodeOrderLines(cartLines)
            val orderNum = "OS-${Random.nextInt(1000, 9999)}"
            val cleanStaffId = staffId.trim().ifBlank { "STAFF" }.take(32)
            val cleanCustomerName = customerName.trim().ifBlank {
                when (orderType) {
                    OrderType.DINE_IN -> "Dine-In ($cleanTable)"
                    OrderType.TAKEAWAY -> "Takeaway Guest"
                    OrderType.COD_DELIVERY -> "${orderChannel.displayLabel} Guest"
                }
            }.take(80)
            val paymentMethod = if (orderType == OrderType.COD_DELIVERY) "COD" else "CASH_COUNTER"
            val cleanNotes = notes.trim().take(300)
            val dateKey = todayDateKey()
            val monthKey = currentMonthKey()
            val shouldAlertRiders = orderType == OrderType.COD_DELIVERY && notifyAllRidersNow
            val initialRiderAlertCount = if (shouldAlertRiders) 1L else 0L

            val orderRef = db.collection("orders").document()
            path = orderRef.path
            val batch = db.batch()
            batch.set(
                orderRef,
                mapOf(
                    "orderNumber" to orderNum,
                    "userId" to uid,
                    "orderType" to orderType.name,
                    "orderChannel" to orderChannel.name,
                    "tableLabel" to cleanTable,
                    "customerName" to cleanCustomerName,
                    "customerPhone" to cleanPhone,
                    "deliveryAddress" to cleanAddress,
                    "locationLink" to finalLocationLink,
                    "customerLat" to finalLat,
                    "customerLng" to finalLng,
                    "locationLabel" to finalLocationLabel,
                    "hasLocation" to finalHasLocation,
                    "assignedRiderId" to "",
                    "assignedRiderName" to "",
                    "assignedRiderPhone" to "",
                    "riderAlertRequested" to shouldAlertRiders,
                    "riderAlertCount" to initialRiderAlertCount,
                    "itemsSummary" to summary,
                    "itemsDetail" to detail,
                    "itemCount" to itemCount,
                    "subtotalPkr" to subtotal,
                    "loyaltyPointsRedeemed" to 0L,
                    "discountPkr" to safeDiscount,
                    "discountLabel" to cleanDiscountLabel,
                    "promoCode" to "",
                    "deliveryFeePkr" to safeDelivery,
                    "serviceChargePercent" to safeServicePct,
                    "serviceChargePkr" to safeService,
                    "taxLabel" to cleanTaxLabel,
                    "taxPercent" to safeTaxPct,
                    "taxPkr" to safeTax,
                    "totalPkr" to total,
                    "paymentMethod" to paymentMethod,
                    "status" to OrderStatus.GRILLING.name,
                    "handledByStaffId" to cleanStaffId,
                    "notes" to cleanNotes,
                    "dateKey" to dateKey,
                    "monthKey" to monthKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Kitchen/Staff live notification (order details ONLY — no billing/prices!)
            val kitchenLocation = when {
                cleanTable.isNotBlank() -> " · $cleanTable"
                orderChannel == OrderChannel.CALL || orderChannel == OrderChannel.WHATSAPP -> " · ${orderChannel.displayLabel}"
                else -> ""
            }
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "targetUid" to "ROLE_STAFF",
                    "audience" to "STAFF",
                    "title" to "KOT Direct to Kitchen: $orderNum",
                    "message" to "${orderType.displayLabel}$kitchenLocation — $summary".take(400),
                    "type" to "ORDER",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            // Broadcast pickup alert to ALL available riders when requested
            if (shouldAlertRiders) {
                val locTag = when {
                    finalLocationLink.isNotBlank() -> "Location Link Attached"
                    finalHasLocation -> "GPS: ${formatCoordinates(finalLat, finalLng)}"
                    else -> "Address: $cleanAddress"
                }
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "targetUid" to "ROLE_RIDER",
                        "audience" to "RIDER",
                        "title" to "PICKUP ALERT (${orderChannel.badgeLabel}): $orderNum".take(120),
                        "message" to "$cleanCustomerName ($cleanPhone) · ${formatPkr(total)} COD · $locTag · $cleanAddress".take(400),
                        "type" to "RIDER_READY",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val syncedOnline = awaitWriteSupportingOffline(batch.commit(), isOnline)

            val created = OrderRecord(
                id = orderRef.id,
                orderNumber = orderNum,
                userId = uid,
                orderType = orderType.name,
                orderChannel = orderChannel.name,
                tableLabel = cleanTable,
                customerName = cleanCustomerName,
                customerPhone = cleanPhone,
                deliveryAddress = cleanAddress,
                locationLink = finalLocationLink,
                customerLat = finalLat,
                customerLng = finalLng,
                locationLabel = finalLocationLabel,
                hasLocation = finalHasLocation,
                riderAlertRequested = shouldAlertRiders,
                riderAlertCount = initialRiderAlertCount,
                itemsSummary = summary,
                itemsDetail = detail,
                itemCount = itemCount,
                subtotalPkr = subtotal,
                loyaltyPointsRedeemed = 0L,
                discountPkr = safeDiscount,
                discountLabel = cleanDiscountLabel,
                promoCode = "",
                deliveryFeePkr = safeDelivery,
                serviceChargePercent = safeServicePct,
                serviceChargePkr = safeService,
                taxLabel = cleanTaxLabel,
                taxPercent = safeTaxPct,
                taxPkr = safeTax,
                totalPkr = total,
                paymentMethod = paymentMethod,
                status = OrderStatus.GRILLING.name,
                handledByStaffId = cleanStaffId,
                notes = cleanNotes,
                dateKey = dateKey,
                monthKey = monthKey,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            Result.success(StaffOrderSubmission(order = created, syncedOnline = syncedOnline))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun notifyAllAvailableRidersForPickup(
        order: OrderRecord,
        staffId: String,
        customNote: String = ""
    ): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            require(order.id.isNotBlank()) { "Order reference missing." }
            val channel = OrderChannel.fromRaw(order.orderChannel)
            val locSummary = when {
                order.locationLink.isNotBlank() -> "Location Link Attached"
                order.hasLocation -> "GPS (${formatCoordinates(order.customerLat, order.customerLng)})"
                order.deliveryAddress.isNotBlank() -> order.deliveryAddress
                else -> "Hasilpur Delivery"
            }
            val noteSuffix = if (customNote.trim().isNotBlank()) " · Note: ${customNote.trim()}" else ""
            val phonePart = if (order.customerPhone.isNotBlank()) " (${order.customerPhone})" else ""
            val batch = db.batch()
            batch.update(
                db.collection("orders").document(order.id),
                mapOf(
                    "riderAlertRequested" to true,
                    "riderAlertCount" to FieldValue.increment(1L),
                    "handledByStaffId" to staffId.trim().ifBlank { "STAFF" }.take(32),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "targetUid" to "ROLE_RIDER",
                    "audience" to "RIDER",
                    "title" to "PICKUP ALERT: ${order.orderNumber} (${channel.badgeLabel})".take(120),
                    "message" to "${order.customerName}$phonePart · ${formatPkr(order.totalPkr)} COD · $locSummary · ${order.deliveryAddress}$noteSuffix".take(400),
                    "type" to "RIDER_READY",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderCustomerLocationAndContact(
        order: OrderRecord,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        rawLocationInput: String,
        orderChannel: OrderChannel,
        staffId: String
    ): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            requireUserId()
            require(order.id.isNotBlank()) { "Order reference missing." }
            val cleanName = customerName.trim().ifBlank { order.customerName.ifBlank { "${orderChannel.displayLabel} Guest" } }.take(80)
            val cleanPhone = customerPhone.trim().take(30)
            val rawAddress = deliveryAddress.trim().take(240)
            val parsed = LocationHelper.extractLocationFromPastedText(rawLocationInput)
            if (rawLocationInput.isNotBlank() && parsed.locationLink.isBlank() && parsed.lat == null) {
                throw IllegalArgumentException("Paste a valid Google Maps / WhatsApp location link (https://...) or GPS coordinates.")
            }
            val finalLink = parsed.locationLink.take(500)
            val finalLat = parsed.lat ?: if (rawLocationInput.isBlank()) 0.0 else order.customerLat
            val finalLng = parsed.lng ?: if (rawLocationInput.isBlank()) 0.0 else order.customerLng
            val finalHasLocation = (parsed.lat != null && parsed.lng != null) ||
                (rawLocationInput.isNotBlank() && finalLink.isBlank() && order.hasLocation)
            val finalLocationLabel = when {
                parsed.lat != null && parsed.lng != null && finalLink.isNotBlank() ->
                    "Pasted Location Pin (${formatCoordinates(parsed.lat, parsed.lng)})"
                parsed.lat != null && parsed.lng != null ->
                    "GPS Coordinates (${formatCoordinates(parsed.lat, parsed.lng)})"
                finalLink.isNotBlank() -> "Attached Customer Location Link"
                else -> ""
            }

            if (order.orderType == OrderType.COD_DELIVERY.name) {
                require(cleanPhone.length >= 7) { "Enter customer mobile number (at least 7 digits)." }
                require(rawAddress.length >= 4 || finalLink.isNotBlank() || finalHasLocation) {
                    "Enter manual delivery address or attach a customer location link."
                }
            }
            val finalAddress = if (rawAddress.isBlank() && (finalLink.isNotBlank() || finalHasLocation)) {
                "Pinned Location Link"
            } else {
                rawAddress
            }

            db.collection("orders").document(order.id).update(
                mapOf(
                    "customerName" to cleanName,
                    "customerPhone" to cleanPhone,
                    "deliveryAddress" to finalAddress,
                    "locationLink" to finalLink,
                    "customerLat" to finalLat,
                    "customerLng" to finalLng,
                    "locationLabel" to finalLocationLabel,
                    "hasLocation" to finalHasLocation,
                    "orderChannel" to orderChannel.name,
                    "handledByStaffId" to staffId.trim().ifBlank { "STAFF" }.take(32),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun advanceOrderStatus(
        order: OrderRecord,
        nextStatus: OrderStatus,
        staffId: String,
        staffDocId: String,
        earnPer100Pkr: Long,
        loyaltyEnabled: Boolean = true,
        minOrderForLoyaltyPkr: Long = 500L,
        staffLoyaltyPerOrder: Long = 2L,
        riderName: String = "",
        riderPhone: String = "",
        isOnline: Boolean = true
    ): Result<Boolean> {
        val path = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            val updateFields = mutableMapOf<String, Any>(
                "status" to nextStatus.name,
                "handledByStaffId" to staffId.ifBlank { "STAFF" }.take(32),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // If a Rider picks up an unassigned order to start delivery, attach their Rider details
            if (nextStatus == OrderStatus.OUT_FOR_DELIVERY && order.assignedRiderId.isBlank() && riderName.isNotBlank()) {
                updateFields["assignedRiderId"] = staffId.ifBlank { "RIDER" }.take(32)
                updateFields["assignedRiderName"] = riderName.trim().take(80)
                updateFields["assignedRiderPhone"] = riderPhone.trim().take(30)
            }

            val isCodDelivery = order.orderType == OrderType.COD_DELIVERY.name
            val isCustomerOrder = order.userId.isNotBlank() && order.userId != uid
            val earnedPts = if (
                nextStatus == OrderStatus.DELIVERED &&
                loyaltyEnabled &&
                isCustomerOrder &&
                earnPer100Pkr > 0L &&
                order.totalPkr >= minOrderForLoyaltyPkr
            ) {
                (order.totalPkr / 100L) * earnPer100Pkr
            } else 0L

            val customerNotifType = if (nextStatus == OrderStatus.READY) "RIDER_READY" else "ORDER"
            val customerTitle = when (nextStatus) {
                OrderStatus.READY -> "Order ${order.orderNumber} is READY!"
                OrderStatus.OUT_FOR_DELIVERY -> "Rider On The Way · ${order.orderNumber}"
                else -> "Order ${order.orderNumber}: ${nextStatus.displayLabel}"
            }
            val customerMsg = when {
                nextStatus == OrderStatus.READY && isCodDelivery ->
                    "Your Oak & Smoke order ${order.orderNumber} is hot and READY! Our Rider has been alerted with your pinned GPS location for COD delivery (${formatPkr(order.totalPkr)})."
                nextStatus == OrderStatus.READY ->
                    "Order ${order.orderNumber} is fresh off the grill and READY to serve!"
                nextStatus == OrderStatus.OUT_FOR_DELIVERY -> {
                    val activeRider = order.assignedRiderName.ifBlank { riderName }
                    val rInfo = if (activeRider.isNotBlank()) "Rider $activeRider" else "Our Rider"
                    "$rInfo is on the way with Order ${order.orderNumber} (${formatPkr(order.totalPkr)} COD)."
                }
                earnedPts > 0L ->
                    "Order ${order.orderNumber} is now ${nextStatus.displayLabel}. You earned +$earnedPts Loyalty Points!"
                else ->
                    "Order ${order.orderNumber} status updated to ${nextStatus.displayLabel}."
            }

            val batch = db.batch()
            batch.update(db.collection("orders").document(order.id), updateFields)
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "targetUid" to order.userId,
                    "audience" to "USER",
                    "title" to customerTitle.take(120),
                    "message" to customerMsg.take(400),
                    "type" to customerNotifType,
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (nextStatus == OrderStatus.READY && isCodDelivery) {
                val gpsTag = when {
                    order.locationLink.isNotBlank() -> "Location Link Attached"
                    order.hasLocation -> "GPS: ${formatCoordinates(order.customerLat, order.customerLng)}"
                    else -> "Address: ${order.deliveryAddress}"
                }
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "targetUid" to "ROLE_RIDER",
                        "audience" to "RIDER",
                        "title" to "ORDER READY FOR PICKUP: ${order.orderNumber}",
                        "message" to "${order.customerName} (${formatPkr(order.totalPkr)} COD) · $gpsTag · ${order.deliveryAddress}".take(400),
                        "type" to "RIDER_READY",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val syncedOnline = awaitWriteSupportingOffline(batch.commit(), isOnline)

            // Award customer loyalty points & increment staff/rider handled orders + staff bonus loyalty on DELIVERED
            if (nextStatus == OrderStatus.DELIVERED) {
                if (earnedPts > 0L && order.userId.isNotBlank()) {
                    try {
                        awaitWriteSupportingOffline(
                            db.collection("users").document(order.userId).update(
                                mapOf(
                                    "loyaltyPoints" to FieldValue.increment(earnedPts),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ),
                            isOnline
                        )
                    } catch (e: Exception) {
                        handleFirestoreError(e, OperationType.UPDATE, "users/${order.userId}")
                    }
                }
                if (staffDocId.isNotBlank()) {
                    try {
                        val staffUpdates = mutableMapOf<String, Any>(
                            "ordersHandledCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (loyaltyEnabled && staffLoyaltyPerOrder > 0L) {
                            staffUpdates["loyaltyPoints"] = FieldValue.increment(staffLoyaltyPerOrder.coerceIn(1L, 100L))
                        }
                        awaitWriteSupportingOffline(
                            db.collection("staffMembers").document(staffDocId).update(staffUpdates),
                            isOnline
                        )
                    } catch (e: Exception) {
                        handleFirestoreError(e, OperationType.UPDATE, "staffMembers/$staffDocId")
                    }
                }
            }
            Result.success(syncedOnline)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun assignRiderToOrder(order: OrderRecord, rider: StaffMember): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("orders").document(order.id),
                mapOf(
                    "assignedRiderId" to rider.staffId.take(32),
                    "assignedRiderName" to rider.fullName.take(80),
                    "assignedRiderPhone" to rider.phone.take(30),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val gpsTag = if (order.hasLocation) {
                "GPS pinned (${formatCoordinates(order.customerLat, order.customerLng)})"
            } else {
                "Address: ${order.deliveryAddress}"
            }
            // Sound notification to Rider fleet (or linked rider)
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "targetUid" to rider.linkedUid.ifBlank { "ROLE_RIDER" },
                    "audience" to "RIDER",
                    "title" to "Delivery Assigned to ${rider.fullName}: ${order.orderNumber}",
                    "message" to "Customer: ${order.customerName} (${formatPkr(order.totalPkr)} COD) · $gpsTag · ${order.deliveryAddress}".take(400),
                    "type" to "RIDER_READY",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            // Notify Customer that a Rider has been assigned
            val riderContact = if (rider.phone.isNotBlank()) " (${rider.phone})" else ""
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "targetUid" to order.userId,
                    "audience" to "USER",
                    "title" to "Rider Assigned: ${order.orderNumber}",
                    "message" to "Rider ${rider.fullName}$riderContact has been assigned to deliver your order to your pinned location.".take(400),
                    "type" to "RIDER_READY",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReservationStatus(reservation: ReservationRecord, newStatus: ReservationStatus): Result<Unit> {
        val path = "reservations/${reservation.id}"
        return try {
            val uid = requireUserId()
            db.collection("reservations").document(reservation.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("notifications").document().set(
                mapOf(
                    "targetUid" to reservation.userId,
                    "audience" to "USER",
                    "title" to "Table Booking ${newStatus.displayLabel}",
                    "message" to "Your table for ${reservation.partySize} on ${reservation.dateLabel} (${reservation.timeSlot}) is ${newStatus.displayLabel}.",
                    "type" to "RESERVATION",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun replyToFeedback(feedback: FeedbackEntry, reply: String): Result<Unit> {
        val path = "feedback/${feedback.id}"
        return try {
            val uid = requireUserId()
            val cleanReply = reply.trim()
            require(cleanReply.isNotEmpty()) { "Enter a reply message." }
            db.collection("feedback").document(feedback.id).update(
                mapOf(
                    "staffReply" to cleanReply.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("notifications").document().set(
                mapOf(
                    "targetUid" to feedback.userId,
                    "audience" to "USER",
                    "title" to "Oak & Smoke Replied to Your Review",
                    "message" to cleanReply.take(380),
                    "type" to "ORDER",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMenuItem(
        existingId: String?,
        name: String,
        categoryCode: String,
        description: String,
        pricePkr: Long,
        varieties: List<DishVariety> = emptyList(),
        imageKey: String,
        photoBase64: String = "",
        dailySpecial: Boolean,
        available: Boolean,
        spiceLevel: SpiceLevel,
        prepMinutes: Long,
        broadcastSpecialAlert: Boolean
    ): Result<Unit> {
        var path = "menuItems"
        return try {
            val uid = requireUserId()
            require(name.trim().length in 2..80) { "Dish name must be 2-80 characters." }
            val normalizedCategory = normalizeCategoryCode(categoryCode).ifBlank { MenuCategory.KARAHI.name }
            val cleanVarieties = varieties.filter { it.label.isNotBlank() && it.pricePkr in 50L..250000L }.take(4)
            val effectivePrice = cleanVarieties.firstOrNull()?.pricePkr ?: pricePkr
            require(effectivePrice in 50L..250000L) { "Price must be between Rs. 50 and Rs. 250,000." }
            val encodedVarieties = encodeDishVarieties(cleanVarieties)
            val cleanPhoto = photoBase64.trim().take(740000)
            if (existingId.isNullOrBlank()) {
                val ref = db.collection("menuItems").document()
                path = ref.path
                ref.set(
                    mapOf(
                        "catalogType" to "MENU",
                        "name" to name.trim().take(80),
                        "category" to normalizedCategory,
                        "description" to description.trim().take(300),
                        "pricePkr" to effectivePrice,
                        "varietiesDetail" to encodedVarieties,
                        "imageKey" to imageKey.ifBlank { "karahi" }.take(60),
                        "photoBase64" to cleanPhoto,
                        "dailySpecial" to dailySpecial,
                        "available" to available,
                        "spiceLevel" to spiceLevel.name,
                        "prepMinutes" to prepMinutes.coerceIn(5L, 180L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                path = "menuItems/$existingId"
                db.collection("menuItems").document(existingId).update(
                    mapOf(
                        "name" to name.trim().take(80),
                        "category" to normalizedCategory,
                        "description" to description.trim().take(300),
                        "pricePkr" to effectivePrice,
                        "varietiesDetail" to encodedVarieties,
                        "imageKey" to imageKey.ifBlank { "karahi" }.take(60),
                        "photoBase64" to cleanPhoto,
                        "dailySpecial" to dailySpecial,
                        "available" to available,
                        "spiceLevel" to spiceLevel.name,
                        "prepMinutes" to prepMinutes.coerceIn(5L, 180L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            if (dailySpecial && broadcastSpecialAlert) {
                db.collection("notifications").document().set(
                    mapOf(
                        "targetUid" to "BROADCAST_ALL",
                        "audience" to "BROADCAST",
                        "title" to "Today's Special: ${name.trim().take(60)}",
                        "message" to "Fresh from Oak & Smoke Hasilpur from ${formatPkr(effectivePrice)}! ${description.trim().take(200)}",
                        "type" to "SPECIAL",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuItem(itemId: String): Result<Unit> {
        val path = "menuItems/$itemId"
        return try {
            requireUserId()
            db.collection("menuItems").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustInventoryQuantity(item: InventoryItem, delta: Long): Result<Unit> {
        val path = "inventory/${item.id}"
        return try {
            val uid = requireUserId()
            val newQty = (item.quantity + delta).coerceIn(0L, 100000L)
            db.collection("inventory").document(item.id).update(
                mapOf(
                    "quantity" to newQty,
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addInventoryItem(
        name: String,
        category: InventoryCategory,
        quantity: Long,
        unit: String,
        minThreshold: Long,
        unitCostPkr: Long
    ): Result<Unit> {
        var path = "inventory"
        return try {
            val uid = requireUserId()
            require(name.trim().length >= 2) { "Enter stock item name." }
            val ref = db.collection("inventory").document()
            path = ref.path
            ref.set(
                mapOf(
                    "name" to name.trim().take(80),
                    "category" to category.name,
                    "quantity" to quantity.coerceIn(0L, 100000L),
                    "unit" to unit.trim().ifBlank { "kg" }.take(24),
                    "minThreshold" to minThreshold.coerceIn(0L, 10000L),
                    "unitCostPkr" to unitCostPkr.coerceIn(0L, 500000L),
                    "updatedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrUpdateStaffMember(
        existing: StaffMember?,
        staffId: String,
        fullName: String,
        newPasscode: String,
        roleTier: UserRoleTier,
        monthlySalaryPkr: Long,
        shiftSummary: String,
        scheduleDays: String,
        loyaltyPoints: Long,
        active: Boolean,
        phone: String = "",
        vehicleInfo: String = "",
        dailyWagePkr: Long = 0L,
        salaryCycle: SalaryCycle = SalaryCycle.MONTHLY,
        cnicNumber: String = "",
        profilePhotoBase64: String = "",
        cnicFrontPhotoBase64: String = "",
        cnicBackPhotoBase64: String = ""
    ): Result<Unit> {
        var path = "staffMembers"
        return try {
            val uid = requireUserId()
            val cleanStaffId = staffId.trim().uppercase(Locale.US)
            require(cleanStaffId.length in 2..32) { "Staff/Rider ID must be 2-32 characters (e.g. OS-102 or RD-101)." }
            require(fullName.trim().length in 2..80) { "Full name is required." }
            val validTier = if (roleTier == UserRoleTier.CUSTOMER) UserRoleTier.STAFF else roleTier
            val cleanPhone = phone.trim().take(30)
            val cleanVehicle = vehicleInfo.trim().take(80)
            val formattedCnic = formatPakistaniCnic(cnicNumber)
            val cleanProfilePhoto = profilePhotoBase64.trim().take(215000)
            val cleanCnicFront = cnicFrontPhotoBase64.trim().take(215000)
            val cleanCnicBack = cnicBackPhotoBase64.trim().take(215000)

            val batch = db.batch()
            if (existing == null) {
                require(newPasscode.trim().length >= 4) { "Passcode must be at least 4 characters." }
                require(isValidPakistaniCnic(formattedCnic)) { "Valid 13-digit CNIC ID number is required (e.g. 31203-1234567-1)." }
                require(cleanProfilePhoto.isNotBlank()) { "Staff profile photo is required." }
                require(cleanCnicFront.isNotBlank()) { "CNIC front photo is required." }
                val docRef = db.collection("staffMembers").document()
                val credHash = computeStaffCredHash(cleanStaffId, newPasscode)
                path = docRef.path
                batch.set(
                    docRef,
                    mapOf(
                        "staffId" to cleanStaffId,
                        "fullName" to fullName.trim().take(80),
                        "roleTier" to validTier.name,
                        "credHash" to credHash,
                        "linkedUid" to "",
                        "monthlySalaryPkr" to monthlySalaryPkr.coerceIn(0L, 5000000L),
                        "dailyWagePkr" to dailyWagePkr.coerceIn(0L, 500000L),
                        "salaryCycle" to salaryCycle.name,
                        "salaryStatus" to "PENDING",
                        "loyaltyPoints" to loyaltyPoints.coerceIn(0L, 1000000L),
                        "shiftSummary" to shiftSummary.trim().ifBlank { "Evening 4 PM - 12 AM" }.take(120),
                        "scheduleDays" to scheduleDays.trim().ifBlank { "Mon - Sat" }.take(160),
                        "ordersHandledCount" to 0L,
                        "phone" to cleanPhone,
                        "cnicNumber" to formattedCnic,
                        "profilePhotoBase64" to cleanProfilePhoto,
                        "cnicFrontPhotoBase64" to cleanCnicFront,
                        "cnicBackPhotoBase64" to cleanCnicBack,
                        "vehicleInfo" to cleanVehicle,
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("staffCredentials").document(credHash),
                    mapOf(
                        "staffDocId" to docRef.id,
                        "staffId" to cleanStaffId,
                        "roleTier" to validTier.name,
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                path = "staffMembers/${existing.id}"
                if (cleanStaffId != existing.staffId && newPasscode.trim().length < 4) {
                    return Result.failure(
                        IllegalArgumentException("Enter a new passcode (min 4 chars) when changing Staff/Rider ID.")
                    )
                }
                val newHash = if (newPasscode.trim().length >= 4) {
                    computeStaffCredHash(cleanStaffId, newPasscode)
                } else existing.credHash

                batch.update(
                    db.collection("staffMembers").document(existing.id),
                    mapOf(
                        "staffId" to cleanStaffId,
                        "fullName" to fullName.trim().take(80),
                        "roleTier" to validTier.name,
                        "credHash" to newHash,
                        "monthlySalaryPkr" to monthlySalaryPkr.coerceIn(0L, 5000000L),
                        "dailyWagePkr" to dailyWagePkr.coerceIn(0L, 500000L),
                        "salaryCycle" to salaryCycle.name,
                        "shiftSummary" to shiftSummary.trim().take(120),
                        "scheduleDays" to scheduleDays.trim().take(160),
                        "loyaltyPoints" to loyaltyPoints.coerceIn(0L, 1000000L),
                        "phone" to cleanPhone,
                        "cnicNumber" to formattedCnic.ifBlank { existing.cnicNumber },
                        "profilePhotoBase64" to cleanProfilePhoto.ifBlank { existing.profilePhotoBase64 },
                        "cnicFrontPhotoBase64" to cleanCnicFront.ifBlank { existing.cnicFrontPhotoBase64 },
                        "cnicBackPhotoBase64" to cleanCnicBack.ifBlank { existing.cnicBackPhotoBase64 },
                        "vehicleInfo" to cleanVehicle,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (newHash != existing.credHash) {
                    if (existing.credHash.isNotBlank()) {
                        batch.delete(db.collection("staffCredentials").document(existing.credHash))
                    }
                    batch.set(
                        db.collection("staffCredentials").document(newHash),
                        mapOf(
                            "staffDocId" to existing.id,
                            "staffId" to cleanStaffId,
                            "roleTier" to validTier.name,
                            "active" to active,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else if (existing.credHash.isNotBlank()) {
                    batch.update(
                        db.collection("staffCredentials").document(existing.credHash),
                        mapOf(
                            "roleTier" to validTier.name,
                            "active" to active,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (existing.linkedUid.isNotBlank()) {
                    if (!active) {
                        batch.delete(db.collection("roleGrants").document(existing.linkedUid))
                    }
                    batch.set(
                        db.collection("notifications").document(),
                        mapOf(
                            "targetUid" to existing.linkedUid,
                            "audience" to "USER",
                            "title" to "Staff Schedule & Profile Updated",
                            "message" to "Shift: ${shiftSummary.trim()} | Loyalty: $loyaltyPoints pts | Salary: ${formatPkr(monthlySalaryPkr)}",
                            "type" to "STAFF",
                            "read" to false,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun recordStaffSalaryPayout(staff: StaffMember, alsoLogExpense: Boolean): Result<Unit> {
        val path = "staffMembers/${staff.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("staffMembers").document(staff.id),
                mapOf(
                    "salaryStatus" to "PAID",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (alsoLogExpense && staff.monthlySalaryPkr > 0L) {
                batch.set(
                    db.collection("expenses").document(),
                    mapOf(
                        "title" to "Salary: ${staff.fullName} (${staff.staffId})".take(100),
                        "category" to ExpenseCategory.SALARIES.name,
                        "amountPkr" to staff.monthlySalaryPkr,
                        "dateKey" to todayDateKey(),
                        "monthKey" to currentMonthKey(),
                        "notes" to "Monthly salary payout logged from Oak & Smoke Payroll.",
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (staff.linkedUid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "targetUid" to staff.linkedUid,
                        "audience" to "USER",
                        "title" to "Salary Marked Paid",
                        "message" to "Your monthly salary of ${formatPkr(staff.monthlySalaryPkr)} has been marked Paid.",
                        "type" to "STAFF",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminEditCustomerLoyalty(customer: UserProfile, newPoints: Long, reason: String): Result<Unit> {
        val path = "users/${customer.userId}"
        return try {
            val uid = requireUserId()
            val safePts = newPoints.coerceIn(0L, 1000000L)
            val batch = db.batch()
            batch.update(
                db.collection("users").document(customer.userId),
                mapOf(
                    "loyaltyPoints" to safePts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "targetUid" to customer.userId,
                    "audience" to "USER",
                    "title" to "Loyalty Balance Updated",
                    "message" to "Your Oak & Smoke loyalty balance is now $safePts pts. ${reason.trim().ifBlank { "Updated by Management." }}",
                    "type" to "LOYALTY",
                    "read" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminEditStaffLoyalty(staff: StaffMember, newPoints: Long, reason: String): Result<Unit> {
        val path = "staffMembers/${staff.id}"
        return try {
            val uid = requireUserId()
            val safePts = newPoints.coerceIn(0L, 1000000L)
            val batch = db.batch()
            batch.update(
                db.collection("staffMembers").document(staff.id),
                mapOf(
                    "loyaltyPoints" to safePts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (staff.linkedUid.isNotBlank()) {
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "targetUid" to staff.linkedUid,
                        "audience" to "USER",
                        "title" to "Staff Loyalty Points Updated",
                        "message" to "Your staff reward balance is now $safePts pts. ${reason.trim().ifBlank { "Updated by Owner." }}",
                        "type" to "LOYALTY",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addExpense(
        title: String,
        category: ExpenseCategory,
        amountPkr: Long,
        notes: String,
        vendorName: String = "",
        vendorPhone: String = "",
        vendorId: String = "",
        vendorAddress: String = "",
        vendorBankDetails: String = "",
        invoiceNumber: String = "",
        paymentMethod: VendorPaymentMethod = VendorPaymentMethod.CASH,
        paymentDescription: String = "",
        paymentReference: String = "",
        paymentStatus: ExpensePaymentStatus = ExpensePaymentStatus.PAID,
        dateKey: String = todayDateKey(),
        monthKey: String = currentMonthKey(),
        isOnline: Boolean = true
    ): Result<Boolean> {
        var path = "expenses"
        return try {
            val uid = requireUserId()
            require(title.trim().length >= 2) { "Enter expense title." }
            require(amountPkr in 1L..10000000L) { "Enter a valid PKR amount." }
            val ref = db.collection("expenses").document()
            path = ref.path
            val synced = awaitWriteSupportingOffline(
                ref.set(
                    mapOf(
                        "title" to title.trim().take(100),
                        "category" to category.name,
                        "amountPkr" to amountPkr,
                        "dateKey" to dateKey.take(10),
                        "monthKey" to monthKey.take(7),
                        "vendorId" to vendorId.trim().take(80),
                        "vendorName" to vendorName.trim().take(80),
                        "vendorPhone" to vendorPhone.trim().take(30),
                        "vendorAddress" to vendorAddress.trim().take(180),
                        "vendorBankDetails" to vendorBankDetails.trim().take(240),
                        "invoiceNumber" to invoiceNumber.trim().take(40),
                        "paymentMethod" to paymentMethod.name,
                        "paymentDescription" to paymentDescription.trim().take(240),
                        "paymentReference" to paymentReference.trim().take(80),
                        "paymentStatus" to paymentStatus.name,
                        "notes" to notes.trim().take(300),
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ),
                isOnline
            )
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateExpensePaymentStatus(
        expenseId: String,
        status: ExpensePaymentStatus,
        paymentMethod: VendorPaymentMethod? = null,
        paymentDescription: String? = null,
        paymentReference: String? = null
    ): Result<Unit> {
        val path = "expenses/$expenseId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "paymentStatus" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (paymentMethod != null) {
                updates["paymentMethod"] = paymentMethod.name
            }
            if (paymentDescription != null) {
                updates["paymentDescription"] = paymentDescription.trim().take(240)
            }
            if (paymentReference != null) {
                updates["paymentReference"] = paymentReference.trim().take(80)
            }
            db.collection("expenses").document(expenseId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        val path = "expenses/$expenseId"
        return try {
            requireUserId()
            db.collection("expenses").document(expenseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveVendor(
        existing: PermanentVendor?,
        vendorName: String,
        businessCategory: ExpenseCategory,
        contactPerson: String,
        phone: String,
        address: String,
        bankName: String,
        accountTitle: String,
        accountNumber: String,
        iban: String,
        mobileWalletNumber: String,
        defaultPaymentMethod: VendorPaymentMethod,
        notes: String,
        active: Boolean = true,
        isOnline: Boolean = true
    ): Result<String> {
        var path = if (existing == null) "vendors" else "vendors/${existing.id}"
        return try {
            val uid = requireUserId()
            val cleanName = vendorName.trim().take(100)
            require(cleanName.length >= 2) { "Enter permanent vendor name (at least 2 characters)." }

            if (existing == null) {
                val ref = db.collection("vendors").document()
                path = ref.path
                awaitWriteSupportingOffline(
                    ref.set(
                        mapOf(
                            "vendorName" to cleanName,
                            "businessCategory" to businessCategory.name,
                            "contactPerson" to contactPerson.trim().take(80),
                            "phone" to phone.trim().take(30),
                            "address" to address.trim().take(200),
                            "bankName" to bankName.trim().take(80),
                            "accountTitle" to accountTitle.trim().take(100),
                            "accountNumber" to accountNumber.trim().take(50),
                            "iban" to iban.trim().uppercase(Locale.US).take(40),
                            "mobileWalletNumber" to mobileWalletNumber.trim().take(30),
                            "defaultPaymentMethod" to defaultPaymentMethod.name,
                            "notes" to notes.trim().take(300),
                            "active" to active,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    isOnline
                )
                Result.success(ref.id)
            } else {
                val ref = db.collection("vendors").document(existing.id)
                path = ref.path
                awaitWriteSupportingOffline(
                    ref.update(
                        mapOf(
                            "vendorName" to cleanName,
                            "businessCategory" to businessCategory.name,
                            "contactPerson" to contactPerson.trim().take(80),
                            "phone" to phone.trim().take(30),
                            "address" to address.trim().take(200),
                            "bankName" to bankName.trim().take(80),
                            "accountTitle" to accountTitle.trim().take(100),
                            "accountNumber" to accountNumber.trim().take(50),
                            "iban" to iban.trim().uppercase(Locale.US).take(40),
                            "mobileWalletNumber" to mobileWalletNumber.trim().take(30),
                            "defaultPaymentMethod" to defaultPaymentMethod.name,
                            "notes" to notes.trim().take(300),
                            "active" to active,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ),
                    isOnline
                )
                Result.success(existing.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existing == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteVendor(vendorId: String): Result<Unit> {
        val path = "vendors/$vendorId"
        return try {
            requireUserId()
            db.collection("vendors").document(vendorId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleAutoPrintSetting(enabled: Boolean): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "autoPrintDailyReport" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDiningTable(
        existingId: String?,
        label: String,
        zone: SeatingZone,
        capacity: Long,
        available: Boolean,
        displayOrder: Long
    ): Result<Unit> {
        var path = "diningTables"
        return try {
            requireUserId()
            val cleanLabel = label.trim()
            require(cleanLabel.length in 2..40) { "Table name must be 2–40 characters (e.g. Table 9 or VIP Cabin 3)." }
            val safeCap = capacity.coerceIn(1L, 30L)
            val safeOrder = displayOrder.coerceIn(0L, 1000L)
            if (existingId.isNullOrBlank()) {
                val ref = db.collection("diningTables").document()
                path = ref.path
                ref.set(
                    mapOf(
                        "catalogType" to "TABLE",
                        "label" to cleanLabel,
                        "zone" to zone.name,
                        "capacity" to safeCap,
                        "available" to available,
                        "displayOrder" to safeOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                path = "diningTables/$existingId"
                db.collection("diningTables").document(existingId).update(
                    mapOf(
                        "label" to cleanLabel,
                        "zone" to zone.name,
                        "capacity" to safeCap,
                        "available" to available,
                        "displayOrder" to safeOrder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleDiningTableAvailability(table: DiningTable, available: Boolean): Result<Unit> {
        val path = "diningTables/${table.id}"
        return try {
            requireUserId()
            db.collection("diningTables").document(table.id).update(
                mapOf(
                    "available" to available,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDiningTable(tableId: String): Result<Unit> {
        val path = "diningTables/$tableId"
        return try {
            requireUserId()
            db.collection("diningTables").document(tableId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterTables(): Result<Unit> {
        val path = "diningTables"
        return try {
            requireUserId()
            val existingIds = try {
                db.collection("diningTables")
                    .whereEqualTo("catalogType", "TABLE")
                    .get()
                    .await()
                    .documents
                    .map { it.id }
                    .toSet()
            } catch (_: Exception) {
                emptySet()
            }
            val batch = db.batch()
            OakAndSmokeSeeds.starterTables.forEach { tbl ->
                val ref = db.collection("diningTables").document(tbl.id)
                if (tbl.id in existingIds) {
                    batch.update(
                        ref,
                        mapOf(
                            "label" to tbl.label,
                            "zone" to tbl.zone,
                            "capacity" to tbl.capacity,
                            "available" to tbl.available,
                            "displayOrder" to tbl.displayOrder,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        ref,
                        mapOf(
                            "catalogType" to "TABLE",
                            "label" to tbl.label,
                            "zone" to tbl.zone,
                            "capacity" to tbl.capacity,
                            "available" to tbl.available,
                            "displayOrder" to tbl.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMenuItemPrice(
        itemId: String,
        newPricePkr: Long,
        updatedVarietiesDetail: String? = null
    ): Result<Unit> {
        val path = "menuItems/$itemId"
        return try {
            requireUserId()
            require(newPricePkr in 50L..250000L) { "Dish rate must be between Rs. 50 and Rs. 250,000." }
            val fields = mutableMapOf<String, Any>(
                "pricePkr" to newPricePkr,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (updatedVarietiesDetail != null) {
                fields["varietiesDetail"] = updatedVarietiesDetail.take(600)
            }
            db.collection("menuItems").document(itemId).update(fields).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMenuItemFlags(itemId: String, available: Boolean, dailySpecial: Boolean): Result<Unit> {
        val path = "menuItems/$itemId"
        return try {
            requireUserId()
            db.collection("menuItems").document(itemId).update(
                mapOf(
                    "available" to available,
                    "dailySpecial" to dailySpecial,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterMenu(): Result<Unit> {
        val path = "menuItems"
        return try {
            requireUserId()
            val existingIds = try {
                db.collection("menuItems")
                    .whereEqualTo("catalogType", "MENU")
                    .get()
                    .await()
                    .documents
                    .map { it.id }
                    .toSet()
            } catch (_: Exception) {
                emptySet()
            }
            val batch = db.batch()
            OakAndSmokeSeeds.starterMenu.forEach { dish ->
                val ref = db.collection("menuItems").document(dish.id)
                if (dish.id in existingIds) {
                    batch.update(
                        ref,
                        mapOf(
                            "name" to dish.name,
                            "category" to dish.category,
                            "description" to dish.description,
                            "pricePkr" to dish.pricePkr,
                            "varietiesDetail" to dish.varietiesDetail,
                            "imageKey" to dish.imageKey,
                            "dailySpecial" to dish.dailySpecial,
                            "available" to dish.available,
                            "spiceLevel" to dish.spiceLevel,
                            "prepMinutes" to dish.prepMinutes,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.set(
                        ref,
                        mapOf(
                            "catalogType" to "MENU",
                            "name" to dish.name,
                            "category" to dish.category,
                            "description" to dish.description,
                            "pricePkr" to dish.pricePkr,
                            "varietiesDetail" to dish.varietiesDetail,
                            "imageKey" to dish.imageKey,
                            "dailySpecial" to dish.dailySpecial,
                            "available" to dish.available,
                            "spiceLevel" to dish.spiceLevel,
                            "prepMinutes" to dish.prepMinutes,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLoyaltyProgramSettings(
        earnPer100Pkr: Long,
        pointValuePkr: Long
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            require(earnPer100Pkr in 0L..100L) { "Earn rate must be between 0 and 100 points per Rs. 100." }
            require(pointValuePkr in 1L..500L) { "Point value must be between Rs. 1 and Rs. 500 per point." }
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "loyaltyEarnPer100Pkr" to earnPer100Pkr,
                    "loyaltyPointValuePkr" to pointValuePkr,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMenuCategory(
        displayLabel: String,
        displayOrder: Long,
        photoBase64: String = ""
    ): Result<String> {
        var path = "menuCategories"
        return try {
            requireUserId()
            val cleanLabel = displayLabel.trim()
            require(cleanLabel.length in 2..40) { "Category name must be 2–40 characters." }
            val code = normalizeCategoryCode(cleanLabel)
            require(code.length in 2..40) { "Use letters or numbers for the category name." }
            val cleanPhoto = photoBase64.trim().take(740000)
            val docId = "cat_${code.lowercase(Locale.US)}"
            path = "menuCategories/$docId"
            val docRef = db.collection("menuCategories").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayLabel" to cleanLabel,
                        "displayOrder" to displayOrder.coerceIn(0L, 500L),
                        "photoBase64" to cleanPhoto,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "catalogType" to "CATEGORY",
                        "code" to code,
                        "displayLabel" to cleanLabel,
                        "displayOrder" to displayOrder.coerceIn(0L, 500L),
                        "photoBase64" to cleanPhoto,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(cleanLabel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMenuCategory(
        category: MenuCategoryRecord,
        newDisplayLabel: String,
        newPhotoBase64: String
    ): Result<String> {
        val cleanLabel = newDisplayLabel.trim()
        val code = category.code.ifBlank { normalizeCategoryCode(cleanLabel) }
        val docId = category.id.ifBlank { "cat_${code.lowercase(Locale.US)}" }
        val path = "menuCategories/$docId"
        return try {
            requireUserId()
            require(cleanLabel.length in 2..40) { "Category name must be 2–40 characters." }
            val cleanPhoto = newPhotoBase64.trim().take(740000)
            val docRef = db.collection("menuCategories").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayLabel" to cleanLabel,
                        "photoBase64" to cleanPhoto,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "catalogType" to "CATEGORY",
                        "code" to code,
                        "displayLabel" to cleanLabel,
                        "displayOrder" to category.displayOrder.coerceIn(0L, 500L),
                        "photoBase64" to cleanPhoto,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(cleanLabel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMenuCategory(categoryId: String): Result<Unit> {
        val path = "menuCategories/$categoryId"
        return try {
            requireUserId()
            require(categoryId.isNotBlank())
            db.collection("menuCategories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterCategoriesIfNeeded(existingCategories: List<MenuCategoryRecord>): Result<Unit> {
        val path = "menuCategories"
        return try {
            requireUserId()
            val existingIds = existingCategories.map { it.id }.toSet()
            val batch = db.batch()
            var ops = 0
            defaultMenuCategories().forEach { cat ->
                if (cat.id !in existingIds) {
                    batch.set(
                        db.collection("menuCategories").document(cat.id),
                        mapOf(
                            "catalogType" to "CATEGORY",
                            "code" to cat.code,
                            "displayLabel" to cat.displayLabel,
                            "displayOrder" to cat.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    ops++
                }
            }
            if (ops > 0) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePublicDownloadUrl(rawUrl: String): Result<String> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            val clean = rawUrl.trim()
            if (clean.isNotEmpty()) {
                require(clean.startsWith("https://") && clean.length <= 300) {
                    "Download link must start with https:// (max 300 characters)."
                }
            }
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "publicDownloadUrl" to clean,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(clean)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAppControlConfig(
        storeOpen: Boolean,
        storeNoticeBanner: String,
        codDeliveryEnabled: Boolean,
        tableQrOrderingEnabled: Boolean,
        takeawayEnabled: Boolean,
        reservationsEnabled: Boolean,
        deliveryFeePkr: Long,
        freeDeliveryThresholdPkr: Long,
        minOrderPkr: Long,
        serviceChargePercent: Long,
        incomingOrderAlarmEnabled: Boolean,
        incomingOrderAlarmSeconds: Long,
        autoPrintDailyReport: Boolean,
        publicDownloadUrl: String,
        latestAppVersionCode: Long = 5L,
        minSupportedVersionCode: Long = 1L,
        latestAppVersionName: String = "5.0",
        updateReleaseNotes: String = "",
        forceUpdateRequired: Boolean = false,
        includeOwnerWhatsAppNumber: Boolean = false,
        restaurantPhoneNumber: String = "",
        ownerWhatsAppNumber: String = ""
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            val cleanUrl = publicDownloadUrl.trim()
            if (cleanUrl.isNotEmpty()) {
                require(cleanUrl.startsWith("https://") && cleanUrl.length <= 300) {
                    "Download link must start with https:// (max 300 chars)."
                }
            }
            val payload = mutableMapOf<String, Any>(
                "storeOpen" to storeOpen,
                "storeNoticeBanner" to storeNoticeBanner.trim().take(200),
                "codDeliveryEnabled" to codDeliveryEnabled,
                "tableQrOrderingEnabled" to tableQrOrderingEnabled,
                "takeawayEnabled" to takeawayEnabled,
                "reservationsEnabled" to reservationsEnabled,
                "deliveryFeePkr" to deliveryFeePkr.coerceIn(0L, 50000L),
                "freeDeliveryThresholdPkr" to freeDeliveryThresholdPkr.coerceIn(0L, 500000L),
                "minOrderPkr" to minOrderPkr.coerceIn(0L, 100000L),
                "serviceChargePercent" to serviceChargePercent.coerceIn(0L, 30L),
                "incomingOrderAlarmEnabled" to incomingOrderAlarmEnabled,
                "incomingOrderAlarmSeconds" to incomingOrderAlarmSeconds.coerceIn(30L, 600L),
                "autoPrintDailyReport" to autoPrintDailyReport,
                "publicDownloadUrl" to cleanUrl,
                "latestAppVersionCode" to latestAppVersionCode.coerceIn(1L, 1000000L),
                "minSupportedVersionCode" to minSupportedVersionCode.coerceIn(1L, 1000000L),
                "latestAppVersionName" to latestAppVersionName.trim().ifBlank { "5.0" }.take(32),
                "updateReleaseNotes" to updateReleaseNotes.trim().take(300),
                "forceUpdateRequired" to forceUpdateRequired,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (includeOwnerWhatsAppNumber) {
                payload["restaurantPhoneNumber"] = restaurantPhoneNumber.trim().take(24)
                payload["ownerWhatsAppNumber"] = ownerWhatsAppNumber.trim().take(24)
            }
            db.collection("restaurantConfig").document("oak_and_smoke").update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateContactPhoneNumbers(
        restaurantPhoneNumber: String,
        ownerWhatsAppNumber: String
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "restaurantPhoneNumber" to restaurantPhoneNumber.trim().take(24),
                    "ownerWhatsAppNumber" to ownerWhatsAppNumber.trim().take(24),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOwnerWhatsAppNumber(phone: String): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "ownerWhatsAppNumber" to phone.trim().take(24),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setStoreOpenStatus(storeOpen: Boolean): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "storeOpen" to storeOpen,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOperatingAndDeliveryHours(
        restaurantOpenMinutes: Long,
        restaurantCloseMinutes: Long,
        deliveryStartMinutes: Long,
        deliveryEndMinutes: Long,
        deliveryTimeEnforced: Boolean,
        includeOwnerStaffLockFields: Boolean,
        staffAutoLockEnabled: Boolean,
        staffAutoLockGraceMinutes: Long,
        staffRequireOwnerTimePermission: Boolean
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "restaurantOpenMinutes" to restaurantOpenMinutes.coerceIn(0L, 1439L),
                "restaurantCloseMinutes" to restaurantCloseMinutes.coerceIn(0L, 1439L),
                "deliveryStartMinutes" to deliveryStartMinutes.coerceIn(0L, 1439L),
                "deliveryEndMinutes" to deliveryEndMinutes.coerceIn(0L, 1439L),
                "deliveryTimeEnforced" to deliveryTimeEnforced,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (includeOwnerStaffLockFields) {
                payload["staffAutoLockEnabled"] = staffAutoLockEnabled
                payload["staffAutoLockGraceMinutes"] = staffAutoLockGraceMinutes.coerceIn(0L, 360L)
                payload["staffRequireOwnerTimePermission"] = staffRequireOwnerTimePermission
            }
            db.collection("restaurantConfig").document("oak_and_smoke").update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setCustomerBlocked(
        userId: String,
        blocked: Boolean,
        reason: String = ""
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireUserId()
            require(userId.isNotBlank()) { "Invalid customer account." }
            db.collection("users").document(userId).update(
                mapOf(
                    "blocked" to blocked,
                    "blockedReason" to if (blocked) reason.trim().take(200) else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setStaffBlocked(
        staff: StaffMember,
        blocked: Boolean,
        reason: String = ""
    ): Result<Unit> {
        val path = "staffMembers/${staff.id}"
        return try {
            requireUserId()
            require(staff.id.isNotBlank()) { "Invalid staff member." }
            val batch = db.batch()
            batch.update(
                db.collection("staffMembers").document(staff.id),
                mapOf(
                    "blocked" to blocked,
                    "blockedReason" to if (blocked) reason.trim().take(200) else "",
                    "active" to !blocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (staff.credHash.isNotBlank()) {
                val credRef = db.collection("staffCredentials").document(staff.credHash)
                if (credRef.get().await().exists()) {
                    batch.update(
                        credRef,
                        mapOf(
                            "active" to !blocked,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun grantStaffTimedAccess(
        staff: StaffMember,
        startMillis: Long,
        untilMillis: Long,
        allowedStartMinutes: Long,
        allowedEndMinutes: Long,
        note: String
    ): Result<Unit> {
        val path = "staffMembers/${staff.id}"
        return try {
            requireUserId()
            require(staff.id.isNotBlank()) { "Invalid staff member." }
            db.collection("staffMembers").document(staff.id).update(
                mapOf(
                    "accessGrantStartMillis" to startMillis.coerceAtLeast(0L),
                    "accessGrantUntilMillis" to untilMillis.coerceAtLeast(0L),
                    "allowedStartMinutes" to allowedStartMinutes.coerceIn(-1L, 1439L),
                    "allowedEndMinutes" to allowedEndMinutes.coerceIn(-1L, 1439L),
                    "accessGrantedByNote" to note.trim().take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeStaffTimedAccess(staff: StaffMember): Result<Unit> {
        return grantStaffTimedAccess(
            staff = staff,
            startMillis = 0L,
            untilMillis = 0L,
            allowedStartMinutes = -1L,
            allowedEndMinutes = -1L,
            note = ""
        )
    }

    suspend fun updateTaxAndChargesConfig(
        taxLabel: String,
        dineInTaxEnabled: Boolean,
        dineInTaxPercent: Long,
        dineInServiceChargeEnabled: Boolean,
        serviceChargePercent: Long,
        deliveryFeeEnabled: Boolean,
        deliveryFeePkr: Long,
        freeDeliveryThresholdPkr: Long,
        deliveryTaxEnabled: Boolean,
        deliveryTaxPercent: Long,
        takeawayTaxEnabled: Boolean,
        takeawayTaxPercent: Long
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            val cleanTaxLabel = taxLabel.trim().ifBlank { "GST" }.take(40)
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "taxLabel" to cleanTaxLabel,
                    "dineInTaxEnabled" to dineInTaxEnabled,
                    "dineInTaxPercent" to dineInTaxPercent.coerceIn(0L, 50L),
                    "dineInServiceChargeEnabled" to dineInServiceChargeEnabled,
                    "serviceChargePercent" to serviceChargePercent.coerceIn(0L, 30L),
                    "deliveryFeeEnabled" to deliveryFeeEnabled,
                    "deliveryFeePkr" to deliveryFeePkr.coerceIn(0L, 50000L),
                    "freeDeliveryThresholdPkr" to freeDeliveryThresholdPkr.coerceIn(0L, 500000L),
                    "deliveryTaxEnabled" to deliveryTaxEnabled,
                    "deliveryTaxPercent" to deliveryTaxPercent.coerceIn(0L, 50L),
                    "takeawayTaxEnabled" to takeawayTaxEnabled,
                    "takeawayTaxPercent" to takeawayTaxPercent.coerceIn(0L, 50L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLoyaltyAndDiscountSettings(
        loyaltyEnabled: Boolean,
        earnPer100Pkr: Long,
        pointValuePkr: Long,
        minOrderForLoyaltyPkr: Long,
        maxLoyaltyRedeemPercent: Long,
        staffLoyaltyPerOrder: Long,
        globalDiscountEnabled: Boolean,
        globalDiscountPercent: Long,
        globalDiscountLabel: String,
        promoCode: String,
        promoDiscountPercent: Long,
        promoMinOrderPkr: Long
    ): Result<Unit> {
        val path = "restaurantConfig/oak_and_smoke"
        return try {
            requireUserId()
            val cleanPromo = promoCode.trim().uppercase(Locale.US).take(32)
            val cleanGlobalLabel = globalDiscountLabel.trim().ifBlank { "Special Discount" }.take(60)
            db.collection("restaurantConfig").document("oak_and_smoke").update(
                mapOf(
                    "loyaltyEnabled" to loyaltyEnabled,
                    "loyaltyEarnPer100Pkr" to earnPer100Pkr.coerceIn(0L, 100L),
                    "loyaltyPointValuePkr" to pointValuePkr.coerceIn(1L, 500L),
                    "minOrderForLoyaltyPkr" to minOrderForLoyaltyPkr.coerceIn(0L, 50000L),
                    "maxLoyaltyRedeemPercent" to maxLoyaltyRedeemPercent.coerceIn(0L, 100L),
                    "staffLoyaltyPerOrder" to staffLoyaltyPerOrder.coerceIn(0L, 100L),
                    "globalDiscountEnabled" to globalDiscountEnabled,
                    "globalDiscountPercent" to globalDiscountPercent.coerceIn(0L, 80L),
                    "globalDiscountLabel" to cleanGlobalLabel,
                    "promoCode" to cleanPromo,
                    "promoDiscountPercent" to promoDiscountPercent.coerceIn(0L, 80L),
                    "promoMinOrderPkr" to promoMinOrderPkr.coerceIn(0L, 100000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun batchRenumberHallTables(
        tablesInHall: List<DiningTable>,
        zone: SeatingZone,
        prefix: String,
        startNumber: Int
    ): Result<Int> {
        val path = "diningTables"
        return try {
            requireUserId()
            require(tablesInHall.isNotEmpty()) { "No tables found in ${zone.displayLabel}." }
            val cleanPrefix = prefix.trim().ifBlank { "Table " }.take(28)
            val start = startNumber.coerceIn(1, 500)
            val batch = db.batch()
            tablesInHall.sortedBy { it.displayOrder }.forEachIndexed { idx, table ->
                val newNumber = start + idx
                val separator = if (cleanPrefix.endsWith(" ") || cleanPrefix.endsWith("-")) "" else " "
                val newLabel = "$cleanPrefix$separator$newNumber".take(40)
                batch.update(
                    db.collection("diningTables").document(table.id),
                    mapOf(
                        "label" to newLabel,
                        "zone" to zone.name,
                        "displayOrder" to (idx + 1).toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(tablesInHall.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun standardizeFourVarietiesForAllDishes(dishes: List<MenuItem>): Result<Int> {
        val path = "menuItems"
        return try {
            requireUserId()
            val needingUpdate = dishes.filter { it.parsedVarieties().size < 4 }
            if (needingUpdate.isEmpty()) return Result.success(0)
            val batch = db.batch()
            needingUpdate.forEach { dish ->
                val basePrice = dish.pricePkr.coerceIn(50L, 250000L)
                val defaults = defaultFourVarietiesForCategory(dish.category, basePrice)
                val existing = dish.parsedVarieties()
                val merged = if (existing.isEmpty()) {
                    defaults
                } else {
                    (existing + defaults.drop(existing.size)).take(4)
                }
                batch.update(
                    db.collection("menuItems").document(dish.id),
                    mapOf(
                        "varietiesDetail" to encodeDishVarieties(merged),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(needingUpdate.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 1-MONTH STAFF DUTY & ATTENDANCE SYSTEM ---

    fun observeAllDutyLogsForMonth(uid: String, monthKey: String): Flow<List<StaffDutyLog>> = flow {
        val path = "staffDutyLogs"
        emitAll(
            db.collection("staffDutyLogs")
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffDutyLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<StaffDutyLog> { it.dateKey }.thenBy { it.staffId })
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeOwnDutyLogsForMonth(uid: String, monthKey: String): Flow<List<StaffDutyLog>> = flow {
        val path = "staffDutyLogs"
        emitAll(
            db.collection("staffDutyLogs")
                .whereEqualTo("linkedUid", uid)
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffDutyLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dateKey }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveStaffDutyLog(
        staffDocId: String,
        staffId: String,
        staffName: String,
        linkedUid: String,
        roleTier: String,
        dateKey: String,
        shiftType: StaffShiftType,
        status: DutyAttendanceStatus,
        clockInTime: String,
        clockOutTime: String,
        notes: String,
        markedByRole: UserRoleTier,
        isOnline: Boolean = true
    ): Result<Boolean> {
        val cleanDate = dateKey.trim().take(10)
        val monthKey = cleanDate.take(7)
        val docId = staffDutyLogDocId(staffDocId, cleanDate)
        val path = "staffDutyLogs/$docId"
        return try {
            val uid = requireUserId()
            require(cleanDate.length == 10 && monthKey.length == 7) { "Invalid duty date format." }
            val cleanIn = if (status == DutyAttendanceStatus.ABSENT || status == DutyAttendanceStatus.DAY_OFF) "" else clockInTime.trim().take(16)
            val cleanOut = if (status == DutyAttendanceStatus.ABSENT || status == DutyAttendanceStatus.DAY_OFF) "" else clockOutTime.trim().take(16)
            val workedMins = if (cleanIn.isNotBlank() && cleanOut.isNotBlank()) {
                computeWorkedMinutes(cleanIn, cleanOut)
            } else 0L

            val docRef = db.collection("staffDutyLogs").document(docId)
            val existingSnap = try {
                withTimeoutOrNull(2500L) { docRef.get().await() }
            } catch (_: Exception) {
                null
            }

            val task = if (existingSnap != null && existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "staffName" to staffName.trim().ifBlank { staffId }.take(80),
                        "linkedUid" to linkedUid.trim().take(64),
                        "roleTier" to roleTier.ifBlank { UserRoleTier.STAFF.name },
                        "shiftType" to shiftType.name,
                        "status" to status.name,
                        "clockInTime" to cleanIn,
                        "clockOutTime" to cleanOut,
                        "workedMinutes" to workedMins.coerceIn(0L, 1440L),
                        "notes" to notes.trim().take(240),
                        "markedByUid" to uid,
                        "markedByRole" to markedByRole.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "staffDocId" to staffDocId.trim().take(64),
                        "staffId" to staffId.trim().take(32),
                        "staffName" to staffName.trim().ifBlank { staffId }.take(80),
                        "linkedUid" to linkedUid.trim().take(64),
                        "roleTier" to roleTier.ifBlank { UserRoleTier.STAFF.name },
                        "dateKey" to cleanDate,
                        "monthKey" to monthKey,
                        "shiftType" to shiftType.name,
                        "status" to status.name,
                        "clockInTime" to cleanIn,
                        "clockOutTime" to cleanOut,
                        "workedMinutes" to workedMins.coerceIn(0L, 1440L),
                        "notes" to notes.trim().take(240),
                        "markedByUid" to uid,
                        "markedByRole" to markedByRole.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val synced = awaitWriteSupportingOffline(task, isOnline)
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStaffDutyLog(logId: String): Result<Unit> {
        val path = "staffDutyLogs/$logId"
        return try {
            requireUserId()
            db.collection("staffDutyLogs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- MONTHLY & DAILY STAFF SALARY SYSTEM ---

    fun observeAllSalaryPayouts(uid: String): Flow<List<StaffSalaryPayout>> = flow {
        val path = "staffSalaryPayouts"
        emitAll(
            db.collection("staffSalaryPayouts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffSalaryPayout::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    fun observeOwnSalaryPayouts(uid: String): Flow<List<StaffSalaryPayout>> = flow {
        val path = "staffSalaryPayouts"
        emitAll(
            db.collection("staffSalaryPayouts")
                .whereEqualTo("linkedUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffSalaryPayout::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .logAndRethrow(OperationType.LIST, path, uid)
        )
    }

    suspend fun disburseStaffSalary(
        staff: StaffMember,
        payCycle: SalaryCycle,
        periodKey: String,
        baseAmountPkr: Long,
        presentDays: Int,
        halfDays: Int,
        absentDays: Int,
        dayOffDays: Int,
        bonusPkr: Long,
        advanceOrDeductionPkr: Long,
        netPaidPkr: Long,
        paymentMethod: SalaryPaymentMethod,
        paymentStatus: SalaryPayoutStatus,
        notes: String,
        paidByRole: UserRoleTier,
        alsoLogExpense: Boolean,
        isOnline: Boolean = true
    ): Result<StaffSalaryPayout> {
        var path = "staffSalaryPayouts"
        return try {
            val uid = requireUserId()
            val safeNet = netPaidPkr.coerceIn(1L, 10000000L)
            val safeBase = baseAmountPkr.coerceIn(0L, 10000000L)
            val safeBonus = bonusPkr.coerceIn(0L, 5000000L)
            val safeDeduct = advanceOrDeductionPkr.coerceIn(0L, 5000000L)
            val dateKey = todayDateKey()
            val cleanPeriod = periodKey.trim().let {
                if (it.length == 7 || it.length == 10) it else if (payCycle == SalaryCycle.DAILY) dateKey else currentMonthKey()
            }
            val monthKey = cleanPeriod.take(7)
            val effectiveRoleStr = if (paidByRole == UserRoleTier.MANAGER) UserRoleTier.MANAGER.name else UserRoleTier.OWNER.name
            val cleanNotes = notes.trim().take(300)

            val docRef = db.collection("staffSalaryPayouts").document()
            path = docRef.path
            val batch = db.batch()
            batch.set(
                docRef,
                mapOf(
                    "staffDocId" to staff.id.take(64),
                    "staffId" to staff.staffId.take(32),
                    "staffName" to staff.fullName.trim().ifBlank { staff.staffId }.take(80),
                    "roleTier" to staff.roleTier.ifBlank { UserRoleTier.STAFF.name },
                    "linkedUid" to staff.linkedUid.take(128),
                    "payCycle" to payCycle.name,
                    "periodKey" to cleanPeriod,
                    "dateKey" to dateKey,
                    "monthKey" to monthKey,
                    "baseAmountPkr" to safeBase,
                    "presentDays" to presentDays.coerceIn(0, 31).toLong(),
                    "halfDays" to halfDays.coerceIn(0, 31).toLong(),
                    "absentDays" to absentDays.coerceIn(0, 31).toLong(),
                    "dayOffDays" to dayOffDays.coerceIn(0, 31).toLong(),
                    "bonusPkr" to safeBonus,
                    "advanceOrDeductionPkr" to safeDeduct,
                    "netPaidPkr" to safeNet,
                    "paymentMethod" to paymentMethod.name,
                    "paymentStatus" to paymentStatus.name,
                    "notes" to cleanNotes,
                    "paidByUid" to uid,
                    "paidByRole" to effectiveRoleStr,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (payCycle == SalaryCycle.MONTHLY && paymentStatus == SalaryPayoutStatus.PAID && staff.id.isNotBlank()) {
                batch.update(
                    db.collection("staffMembers").document(staff.id),
                    mapOf(
                        "salaryStatus" to "PAID",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (alsoLogExpense) {
                val cycleTag = if (payCycle == SalaryCycle.DAILY) "Daily Wage" else "Monthly Salary"
                val statusTag = if (paymentStatus == SalaryPayoutStatus.ADVANCE) "Advance" else cycleTag
                val mappedMethod = when (paymentMethod) {
                    SalaryPaymentMethod.BANK_TRANSFER -> VendorPaymentMethod.BANK_TRANSFER
                    SalaryPaymentMethod.EASYPAISA_JAZZCASH -> VendorPaymentMethod.EASYPAISA
                    SalaryPaymentMethod.CASH -> VendorPaymentMethod.CASH
                }
                batch.set(
                    db.collection("expenses").document(),
                    mapOf(
                        "title" to "$statusTag: ${staff.fullName} (${staff.staffId}) · $cleanPeriod".take(100),
                        "category" to ExpenseCategory.SALARIES.name,
                        "amountPkr" to safeNet,
                        "vendorName" to staff.fullName.trim().take(80),
                        "vendorPhone" to staff.phone.trim().take(30),
                        "invoiceNumber" to "PAY-$cleanPeriod".take(40),
                        "paymentMethod" to mappedMethod.name,
                        "paymentDescription" to "$statusTag paid via ${paymentMethod.displayLabel}${if (cleanNotes.isNotBlank()) " · $cleanNotes" else ""}".take(240),
                        "paymentStatus" to ExpensePaymentStatus.PAID.name,
                        "dateKey" to dateKey,
                        "monthKey" to monthKey,
                        "notes" to "${paymentMethod.displayLabel}${if (cleanNotes.isNotBlank()) " · $cleanNotes" else ""}".take(300),
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (staff.linkedUid.isNotBlank()) {
                val titleText = when {
                    paymentStatus == SalaryPayoutStatus.ADVANCE -> "Salary Advance Paid"
                    payCycle == SalaryCycle.DAILY -> "Daily Wage Paid ($cleanPeriod)"
                    else -> "Monthly Salary Paid ($cleanPeriod)"
                }
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "targetUid" to staff.linkedUid,
                        "audience" to "USER",
                        "title" to titleText.take(100),
                        "message" to "${formatPkr(safeNet)} paid via ${paymentMethod.displayLabel} for $cleanPeriod. View your slip in Oak & Smoke.".take(400),
                        "type" to "STAFF",
                        "read" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            awaitWriteSupportingOffline(batch.commit(), isOnline)

            val saved = StaffSalaryPayout(
                id = docRef.id,
                staffDocId = staff.id,
                staffId = staff.staffId,
                staffName = staff.fullName,
                roleTier = staff.roleTier,
                linkedUid = staff.linkedUid,
                payCycle = payCycle.name,
                periodKey = cleanPeriod,
                dateKey = dateKey,
                monthKey = monthKey,
                baseAmountPkr = safeBase,
                presentDays = presentDays.toLong(),
                halfDays = halfDays.toLong(),
                absentDays = absentDays.toLong(),
                dayOffDays = dayOffDays.toLong(),
                bonusPkr = safeBonus,
                advanceOrDeductionPkr = safeDeduct,
                netPaidPkr = safeNet,
                paymentMethod = paymentMethod.name,
                paymentStatus = paymentStatus.name,
                notes = cleanNotes,
                paidByUid = uid,
                paidByRole = effectiveRoleStr,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSalaryPayout(payoutId: String): Result<Unit> {
        val path = "staffSalaryPayouts/$payoutId"
        return try {
            requireUserId()
            db.collection("staffSalaryPayouts").document(payoutId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- OFFLINE VAULT CLOUD SYNC ---

    suspend fun syncOfflineOrderToCloud(order: OrderRecord): Result<Unit> {
        val path = "orders/${order.id}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("orders").document(order.id)
            ref.set(
                mapOf(
                    "orderNumber" to order.orderNumber.take(32),
                    "userId" to uid,
                    "orderType" to order.orderType.ifBlank { OrderType.DINE_IN.name },
                    "orderChannel" to order.orderChannel.ifBlank { OrderChannel.COUNTER.name },
                    "tableLabel" to order.tableLabel.take(40),
                    "customerName" to order.customerName.ifBlank { "Walk-In Guest" }.take(80),
                    "customerPhone" to order.customerPhone.take(30),
                    "deliveryAddress" to order.deliveryAddress.take(240),
                    "locationLink" to order.locationLink.take(500),
                    "customerLat" to order.customerLat,
                    "customerLng" to order.customerLng,
                    "locationLabel" to order.locationLabel.take(200),
                    "hasLocation" to order.hasLocation,
                    "assignedRiderId" to order.assignedRiderId.take(32),
                    "assignedRiderName" to order.assignedRiderName.take(80),
                    "assignedRiderPhone" to order.assignedRiderPhone.take(30),
                    "riderAlertRequested" to order.riderAlertRequested,
                    "riderAlertCount" to order.riderAlertCount.coerceIn(0L, 1000L),
                    "itemsSummary" to order.itemsSummary.take(1000),
                    "itemsDetail" to order.itemsDetail.take(4000),
                    "itemCount" to order.itemCount.coerceIn(1L, 100L),
                    "subtotalPkr" to order.subtotalPkr.coerceAtLeast(0L),
                    "loyaltyPointsRedeemed" to order.loyaltyPointsRedeemed.coerceAtLeast(0L),
                    "discountPkr" to order.discountPkr.coerceAtLeast(0L),
                    "discountLabel" to order.discountLabel.take(60),
                    "promoCode" to order.promoCode.take(32),
                    "deliveryFeePkr" to order.deliveryFeePkr.coerceAtLeast(0L),
                    "serviceChargePercent" to order.serviceChargePercent.coerceIn(0L, 30L),
                    "serviceChargePkr" to order.serviceChargePkr.coerceAtLeast(0L),
                    "taxLabel" to order.taxLabel.take(40),
                    "taxPercent" to order.taxPercent.coerceIn(0L, 50L),
                    "taxPkr" to order.taxPkr.coerceAtLeast(0L),
                    "totalPkr" to order.totalPkr.coerceAtLeast(0L),
                    "paymentMethod" to order.paymentMethod.ifBlank { "CASH_COUNTER" },
                    "status" to order.status.ifBlank { OrderStatus.GRILLING.name },
                    "handledByStaffId" to order.handledByStaffId.ifBlank { "STAFF" }.take(32),
                    "notes" to order.notes.take(300),
                    "dateKey" to order.dateKey.ifBlank { todayDateKey() },
                    "monthKey" to order.monthKey.ifBlank { currentMonthKey() },
                    "createdAt" to (order.createdAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncOfflineExpenseToCloud(expense: ExpenseEntry): Result<Unit> {
        val path = "expenses/${expense.id}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("expenses").document(expense.id)
            ref.set(
                mapOf(
                    "title" to expense.title.take(100),
                    "category" to expense.category.ifBlank { ExpenseCategory.OTHER.name },
                    "amountPkr" to expense.amountPkr.coerceIn(1L, 10000000L),
                    "dateKey" to expense.dateKey.ifBlank { todayDateKey() },
                    "monthKey" to expense.monthKey.ifBlank { currentMonthKey() },
                    "vendorId" to expense.vendorId.take(80),
                    "vendorName" to expense.vendorName.take(80),
                    "vendorPhone" to expense.vendorPhone.take(30),
                    "vendorAddress" to expense.vendorAddress.take(180),
                    "vendorBankDetails" to expense.vendorBankDetails.take(240),
                    "invoiceNumber" to expense.invoiceNumber.take(40),
                    "paymentMethod" to VendorPaymentMethod.fromRaw(expense.paymentMethod).name,
                    "paymentDescription" to expense.paymentDescription.take(240),
                    "paymentReference" to expense.paymentReference.take(80),
                    "paymentStatus" to expense.paymentStatus.ifBlank { ExpensePaymentStatus.PAID.name },
                    "notes" to expense.notes.take(300),
                    "recordedByUid" to uid,
                    "createdAt" to (expense.createdAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
