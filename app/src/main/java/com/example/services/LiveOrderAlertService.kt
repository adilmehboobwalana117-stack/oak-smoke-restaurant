package com.example.services

import android.content.Context
import android.os.PowerManager
import com.example.BuildConfig
import com.example.data.FirestoreProvider
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.RestaurantConfig
import com.example.data.UserRoleTier
import com.example.data.formatPkr
import com.google.firebase.firestore.ListenerRegistration
import java.util.concurrent.ConcurrentHashMap

/**
 * Play-Policy-compliant in-process live alert monitor (no FOREGROUND_SERVICE permission required).
 * Keeps real-time Firestore order, rider dispatch, customer status, and app-update listeners active:
 *
 * - Owner / Manager / Staff: rings continuous alarm + high-priority notification on every new PLACED order.
 * - Rider: rings continuous alarm + high-priority notification when any COD delivery is READY or assigned.
 * - Customer: delivers instant high-priority sound notifications for every order status update & alert.
 * - All Devices: notifies immediately when the Owner publishes a newer app version.
 */
object LiveOrderAlertService {

    private const val UPDATE_NOTIFICATION_ID = 4299

    @Volatile
    var isServiceRunning: Boolean = false
        private set

    private var appContext: Context? = null
    private var activeUserId: String = ""
    private var activeRole: UserRoleTier = UserRoleTier.CUSTOMER
    private var activeStaffId: String = ""

    private var ordersListener: ListenerRegistration? = null
    private var notificationsListener: ListenerRegistration? = null
    private var riderNotificationsListener: ListenerRegistration? = null
    private var configListener: ListenerRegistration? = null

    private var initializedOrders = false
    private var initializedNotifications = false
    private var initializedRiderNotifications = false
    private var lastNotifiedUpdateVersionCode: Int = BuildConfig.VERSION_CODE
    private var configuredAlarmEnabled: Boolean = true
    private var configuredAlarmSeconds: Int = IncomingOrderAlarmController.DEFAULT_ALARM_DURATION_SECONDS

    private val seenPlacedOrderIds = ConcurrentHashMap.newKeySet<String>()
    private val seenRiderAlertOrderKeys = ConcurrentHashMap.newKeySet<String>()
    private val seenNotificationIds = ConcurrentHashMap.newKeySet<String>()
    private val seenRiderNotificationIds = ConcurrentHashMap.newKeySet<String>()
    private val lastCustomerOrderStatuses = ConcurrentHashMap<String, String>()
    private val silencedOrderIds = ConcurrentHashMap.newKeySet<String>()

    fun markOrderHandledOrSilenced(orderId: String) {
        if (orderId.isNotBlank()) silencedOrderIds.add(orderId)
    }

    fun clearSilencedOrders() {
        silencedOrderIds.clear()
    }

    @Synchronized
    fun startOrUpdate(
        context: Context,
        userId: String,
        roleTier: UserRoleTier,
        staffId: String
    ) {
        val uid = userId.trim()
        val trimmedStaff = staffId.trim()
        if (uid.isBlank()) {
            stop(context)
            return
        }

        val ctx = context.applicationContext
        appContext = ctx
        LocalNotificationHelper.ensureChannel(ctx)

        val changedSession = uid != activeUserId || roleTier != activeRole || trimmedStaff != activeStaffId
        if (changedSession || ordersListener == null) {
            activeUserId = uid
            activeRole = roleTier
            activeStaffId = trimmedStaff
            attachLiveListeners(ctx)
        }
        isServiceRunning = true
    }

    @Synchronized
    fun stop(context: Context) {
        silencedOrderIds.clear()
        IncomingOrderAlarmController.stopAlarm()
        detachAllListeners()
        activeUserId = ""
        activeStaffId = ""
        isServiceRunning = false
    }

    private fun detachAllListeners() {
        ordersListener?.remove()
        ordersListener = null
        notificationsListener?.remove()
        notificationsListener = null
        riderNotificationsListener?.remove()
        riderNotificationsListener = null
        configListener?.remove()
        configListener = null
        initializedOrders = false
        initializedNotifications = false
        initializedRiderNotifications = false
        seenPlacedOrderIds.clear()
        seenRiderAlertOrderKeys.clear()
        seenNotificationIds.clear()
        seenRiderNotificationIds.clear()
        lastCustomerOrderStatuses.clear()
    }

    private fun attachLiveListeners(ctx: Context) {
        detachAllListeners()
        val db = FirestoreProvider.getInstance(ctx)

        // 1. Live Config Listener (alarm duration + live app version broadcast)
        configListener = db.collection("restaurantConfig")
            .document("oak_and_smoke")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
                val cfg = snap.toObject(RestaurantConfig::class.java) ?: return@addSnapshotListener
                configuredAlarmEnabled = cfg.incomingOrderAlarmEnabled
                configuredAlarmSeconds = cfg.incomingOrderAlarmSeconds.toInt().coerceIn(30, 600)

                val remoteLatest = cfg.latestAppVersionCode.toInt()
                if (remoteLatest > BuildConfig.VERSION_CODE && remoteLatest > lastNotifiedUpdateVersionCode) {
                    lastNotifiedUpdateVersionCode = remoteLatest
                    val versionLabel = cfg.latestAppVersionName.ifBlank { "$remoteLatest.0" }
                    val notes = cfg.updateReleaseNotes.ifBlank { "Tap to update Oak & Smoke to the latest version." }
                    LocalNotificationHelper.showNotification(
                        context = ctx,
                        id = UPDATE_NOTIFICATION_ID,
                        title = "App Update Available (v$versionLabel)",
                        message = notes,
                        withSoundAlert = true
                    )
                }
            }

        // 2. Personal Notifications Listener (Customer, Rider, Staff, Manager & Owner)
        notificationsListener = db.collection("notifications")
            .whereEqualTo("targetUid", activeUserId)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                if (!initializedNotifications) {
                    snap.documents.forEach { seenNotificationIds.add(it.id) }
                    initializedNotifications = true
                    return@addSnapshotListener
                }
                snap.documents.forEach { doc ->
                    val id = doc.id
                    val alreadyRead = doc.getBoolean("read") == true
                    if (alreadyRead || !seenNotificationIds.add(id)) return@forEach

                    val title = doc.getString("title").orEmpty().ifBlank { "Oak & Smoke Update" }
                    val message = doc.getString("message").orEmpty()
                    val type = doc.getString("type").orEmpty()
                    val isUrgentRider = activeRole == UserRoleTier.RIDER &&
                        (type.equals("RIDER_READY", ignoreCase = true) ||
                            title.contains("READY", ignoreCase = true) ||
                            title.contains("PICKUP", ignoreCase = true) ||
                            title.contains("ASSIGNED", ignoreCase = true))

                    acquireBriefWakeLock(ctx)
                    if (isUrgentRider) {
                        LocalNotificationHelper.showUrgentOrderNotification(
                            context = ctx,
                            id = id.hashCode(),
                            title = title,
                            message = message,
                            ringContinuousAlarm = true,
                            alarmDurationSeconds = configuredAlarmSeconds
                        )
                    } else {
                        LocalNotificationHelper.showNotification(
                            context = ctx,
                            id = id.hashCode(),
                            title = title,
                            message = message,
                            withSoundAlert = true
                        )
                    }
                }
            }

        // 2b. Fleet-Wide Rider Broadcast Notifications Listener (audience == "RIDER")
        if (activeRole == UserRoleTier.RIDER) {
            riderNotificationsListener = db.collection("notifications")
                .whereEqualTo("audience", "RIDER")
                .addSnapshotListener { snap, err ->
                    if (err != null || snap == null) return@addSnapshotListener
                    if (!initializedRiderNotifications) {
                        snap.documents.forEach { seenRiderNotificationIds.add(it.id) }
                        initializedRiderNotifications = true
                        return@addSnapshotListener
                    }
                    snap.documents.forEach { doc ->
                        val id = doc.id
                        val alreadyRead = doc.getBoolean("read") == true
                        if (alreadyRead || !seenRiderNotificationIds.add(id)) return@forEach
                        val title = doc.getString("title").orEmpty().ifBlank { "RIDER PICKUP ALERT" }
                        val message = doc.getString("message").orEmpty()
                        acquireBriefWakeLock(ctx)
                        LocalNotificationHelper.showUrgentOrderNotification(
                            context = ctx,
                            id = ("rider_bcast_$id").hashCode(),
                            title = title,
                            message = message,
                            ringContinuousAlarm = true,
                            alarmDurationSeconds = configuredAlarmSeconds
                        )
                    }
                }
        }

        // 3. Role-Specific Real-Time Order Listener
        when (activeRole) {
            UserRoleTier.OWNER, UserRoleTier.MANAGER, UserRoleTier.STAFF -> {
                ordersListener = db.collection("orders")
                    .whereEqualTo("status", OrderStatus.PLACED.name)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) return@addSnapshotListener
                        val placedOrders = snap.documents.mapNotNull { it.toObject(OrderRecord::class.java) }
                        val activeIds = placedOrders.map { it.id }.toSet()

                        if (!initializedOrders) {
                            seenPlacedOrderIds.addAll(activeIds)
                            initializedOrders = true
                            val nowSec = System.currentTimeMillis() / 1000L
                            val recentUnseen = placedOrders.firstOrNull { ord ->
                                ord.id !in silencedOrderIds &&
                                    (nowSec - (ord.createdAt?.seconds ?: nowSec)) in 0..configuredAlarmSeconds
                            }
                            if (recentUnseen != null && configuredAlarmEnabled) {
                                triggerStaffNewOrderRing(ctx, recentUnseen)
                            }
                            return@addSnapshotListener
                        }

                        val unsilencedRemaining = placedOrders.any { it.id !in silencedOrderIds }
                        if (!unsilencedRemaining && placedOrders.isEmpty()) {
                            IncomingOrderAlarmController.stopAlarm()
                        }

                        placedOrders.forEach { order ->
                            if (seenPlacedOrderIds.add(order.id) && order.id !in silencedOrderIds) {
                                triggerStaffNewOrderRing(ctx, order)
                            }
                        }
                    }
            }

            UserRoleTier.RIDER -> {
                ordersListener = db.collection("orders")
                    .whereEqualTo("orderType", OrderType.COD_DELIVERY.name)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) return@addSnapshotListener
                        val codOrders = snap.documents.mapNotNull { it.toObject(OrderRecord::class.java) }

                        val relevantOrders = codOrders.filter { order ->
                            val isAssignedToMe = activeStaffId.isNotBlank() &&
                                order.assignedRiderId.equals(activeStaffId, ignoreCase = true)
                            val isReadyForDispatch = order.status == OrderStatus.READY.name &&
                                (order.assignedRiderId.isBlank() || isAssignedToMe)
                            val isPickupRequested = order.riderAlertRequested &&
                                order.status in listOf(
                                    OrderStatus.PLACED.name,
                                    OrderStatus.CONFIRMED.name,
                                    OrderStatus.GRILLING.name,
                                    OrderStatus.READY.name
                                ) &&
                                (order.assignedRiderId.isBlank() || isAssignedToMe)
                            val isFreshAssigned = isAssignedToMe &&
                                order.status in listOf(
                                    OrderStatus.PLACED.name,
                                    OrderStatus.CONFIRMED.name,
                                    OrderStatus.GRILLING.name,
                                    OrderStatus.READY.name
                                )
                            isReadyForDispatch || isPickupRequested || isFreshAssigned
                        }

                        if (!initializedOrders) {
                            relevantOrders.forEach { ord ->
                                seenRiderAlertOrderKeys.add("${ord.id}:${ord.status}:${ord.assignedRiderId}:${ord.riderAlertCount}")
                            }
                            initializedOrders = true
                            return@addSnapshotListener
                        }

                        relevantOrders.forEach { order ->
                            val key = "${order.id}:${order.status}:${order.assignedRiderId}:${order.riderAlertCount}"
                            if (seenRiderAlertOrderKeys.add(key) && order.id !in silencedOrderIds) {
                                triggerRiderOrderRing(ctx, order)
                            }
                        }

                        if (relevantOrders.none { it.id !in silencedOrderIds }) {
                            IncomingOrderAlarmController.stopAlarm()
                        }
                    }
            }

            UserRoleTier.CUSTOMER -> {
                ordersListener = db.collection("orders")
                    .whereEqualTo("userId", activeUserId)
                    .addSnapshotListener { snap, err ->
                        if (err != null || snap == null) return@addSnapshotListener
                        val myOrders = snap.documents.mapNotNull { it.toObject(OrderRecord::class.java) }

                        if (!initializedOrders) {
                            myOrders.forEach { lastCustomerOrderStatuses[it.id] = it.status }
                            initializedOrders = true
                            return@addSnapshotListener
                        }

                        myOrders.forEach { order ->
                            val previous = lastCustomerOrderStatuses.put(order.id, order.status)
                            if (previous != null && previous != order.status) {
                                val statusObj = OrderStatus.fromRaw(order.status)
                                acquireBriefWakeLock(ctx)
                                LocalNotificationHelper.showNotification(
                                    context = ctx,
                                    id = ("cust_${order.id}_${order.status}").hashCode(),
                                    title = "Order ${order.orderNumber}: ${statusObj.displayLabel}",
                                    message = when (statusObj) {
                                        OrderStatus.CONFIRMED -> "Your Oak & Smoke order has been confirmed."
                                        OrderStatus.GRILLING -> "Kitchen has accepted your order and started cooking!"
                                        OrderStatus.READY -> "Your order is freshly prepared and ready!"
                                        OrderStatus.OUT_FOR_DELIVERY -> "Our rider is on the way with your COD order (${formatPkr(order.totalPkr)})."
                                        OrderStatus.DELIVERED -> "Order completed! Thank you for dining with Oak & Smoke."
                                        OrderStatus.CANCELLED -> "Your order ${order.orderNumber} was cancelled."
                                        OrderStatus.PLACED -> "Order ${order.orderNumber} received."
                                    },
                                    withSoundAlert = true
                                )
                            }
                        }
                    }
            }
        }
    }

    private fun triggerStaffNewOrderRing(ctx: Context, order: OrderRecord) {
        acquireBriefWakeLock(ctx)
        val originLabel = when {
            order.tableLabel.isNotBlank() -> order.tableLabel
            order.orderType == OrderType.TAKEAWAY.name -> "Takeaway"
            else -> "COD Delivery"
        }
        LocalNotificationHelper.showUrgentOrderNotification(
            context = ctx,
            id = ("staff_order_${order.id}").hashCode(),
            title = "NEW ORDER ${order.orderNumber} · $originLabel",
            message = "${order.customerName.ifBlank { "Guest" }} · ${formatPkr(order.totalPkr)} · Tap to Accept or Reject.",
            ringContinuousAlarm = configuredAlarmEnabled,
            alarmDurationSeconds = configuredAlarmSeconds
        )
    }

    private fun triggerRiderOrderRing(ctx: Context, order: OrderRecord) {
        acquireBriefWakeLock(ctx)
        val isReady = order.status == OrderStatus.READY.name
        val channel = OrderChannel.fromRaw(order.orderChannel)
        val channelTag = if (channel == OrderChannel.CALL || channel == OrderChannel.WHATSAPP) " (${channel.badgeLabel})" else ""
        val title = when {
            isReady -> "RIDER PICKUP READY: ${order.orderNumber}$channelTag"
            order.riderAlertRequested -> "PICKUP ALERT: ${order.orderNumber}$channelTag"
            else -> "NEW DELIVERY ASSIGNED: ${order.orderNumber}$channelTag"
        }
        val addressLine = order.deliveryAddress.ifBlank { order.locationLabel.ifBlank { "Hasilpur COD" } }
        val linkHint = if (order.locationLink.isNotBlank()) " · Location Link Attached" else ""
        LocalNotificationHelper.showUrgentOrderNotification(
            context = ctx,
            id = ("rider_order_${order.id}_${order.status}_${order.riderAlertCount}").hashCode(),
            title = title,
            message = "${order.customerName} · $addressLine$linkHint · Collect ${formatPkr(order.totalPkr)} COD.",
            ringContinuousAlarm = true,
            alarmDurationSeconds = configuredAlarmSeconds
        )
    }

    private fun acquireBriefWakeLock(ctx: Context) {
        try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OakAndSmoke::LiveOrderAlertWake")
            wl.setReferenceCounted(false)
            wl.acquire(8_000L)
        } catch (_: Exception) {
        }
    }
}
