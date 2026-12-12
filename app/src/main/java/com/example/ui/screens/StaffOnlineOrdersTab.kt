package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.formatCoordinates
import com.example.data.formatPkr
import com.example.data.formatTimestampShort
import com.example.services.LocationHelper
import com.example.services.OrderPrintService
import com.example.ui.components.AnimatedPrimaryButton
import com.example.ui.components.CallWhatsAppOrderDialog
import com.example.ui.components.EditOrderLocationContactDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OrderChannelBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmokedCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper
import com.example.viewmodel.RestaurantViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffOnlineOrdersTab(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val menuItems by viewModel.menuItems.collectAsStateWithLifecycle()
    val categories by viewModel.menuCategories.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf("ACTIVE") }
    var createDialogChannel by remember { mutableStateOf<OrderChannel?>(null) }
    var editingOrderLocation by remember { mutableStateOf<OrderRecord?>(null) }

    val onlineDeliveryOrders = remember(allOrders) {
        allOrders.filter {
            it.orderType == OrderType.COD_DELIVERY.name ||
                it.orderChannel == OrderChannel.CALL.name ||
                it.orderChannel == OrderChannel.WHATSAPP.name
        }
    }

    val filtered = remember(onlineDeliveryOrders, filter) {
        when (filter) {
            "ACTIVE" -> onlineDeliveryOrders.filter {
                it.status != OrderStatus.DELIVERED.name && it.status != OrderStatus.CANCELLED.name
            }
            "CALL" -> onlineDeliveryOrders.filter { it.orderChannel == OrderChannel.CALL.name }
            "WHATSAPP" -> onlineDeliveryOrders.filter { it.orderChannel == OrderChannel.WHATSAPP.name }
            "APP" -> onlineDeliveryOrders.filter {
                it.orderChannel.isBlank() || it.orderChannel == OrderChannel.APP.name
            }
            "COMPLETED" -> onlineDeliveryOrders.filter { it.status == OrderStatus.DELIVERED.name }
            else -> onlineDeliveryOrders
        }
    }

    val activeCount = remember(onlineDeliveryOrders) {
        onlineDeliveryOrders.count {
            it.status != OrderStatus.DELIVERED.name && it.status != OrderStatus.CANCELLED.name
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Online, Call & WhatsApp Orders",
                subtitle = "$activeCount active delivery orders · Attach location links & alert all riders"
            )
        }

        // Quick Creation Card for Personal Number Call / WhatsApp Orders
        item {
            SmokedCard(borderColor = SmokedAmber.copy(alpha = 0.7f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Restaurant Phone / WhatsApp Order Desk",
                        style = MaterialTheme.typography.titleSmall,
                        color = SmokedAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Received an order on call or WhatsApp? Log dishes, paste customer's location link or type address & mobile, and notify all available riders for pickup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedPrimaryButton(
                            onClick = { createDialogChannel = OrderChannel.CALL },
                            pulse = true,
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_new_call_order_btn")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Call Order", fontWeight = FontWeight.Bold)
                        }
                        AnimatedPrimaryButton(
                            onClick = { createDialogChannel = OrderChannel.WHATSAPP },
                            colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_new_whatsapp_order_btn")
                        ) {
                            Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("WhatsApp Order", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "ACTIVE" to "Active ($activeCount)",
                    "CALL" to "Phone Call",
                    "WHATSAPP" to "WhatsApp",
                    "APP" to "App Online",
                    "COMPLETED" to "Delivered"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SmokedAmber,
                            selectedLabelColor = CharcoalDeep
                        ),
                        modifier = Modifier.testTag("online_orders_filter_${key.lowercase()}")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.LocalShipping,
                    title = "No online delivery orders here",
                    subtitle = "Tap Call Order or WhatsApp Order above to create a delivery order and broadcast pickup alerts to all riders."
                )
            }
        } else {
            items(filtered, key = { "online_${it.id}" }) { order ->
                OnlineOrderDispatchCard(
                    order = order,
                    isBusy = isBusy,
                    onCallCustomer = {
                        LocationHelper.dialPhoneNumber(context, order.customerPhone).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to open phone dialer")
                        }
                    },
                    onOpenLocation = {
                        LocationHelper.openOrderLocation(
                            context = context,
                            locationLink = order.locationLink,
                            hasLocation = order.hasLocation,
                            lat = order.customerLat,
                            lng = order.customerLng,
                            addressFallback = order.deliveryAddress
                        ).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to open map or link")
                        }
                    },
                    onEditLocation = { editingOrderLocation = order },
                    onNotifyAllRiders = { viewModel.notifyAllAvailableRidersForPickup(order) },
                    onAdvance = { next -> viewModel.advanceOrderStatus(order, next) },
                    onPrintKot = {
                        OrderPrintService.printKitchenTicket(context, order).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to print KOT")
                        }
                    },
                    onPrintBill = {
                        OrderPrintService.printCustomerBill(context, order).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to print Bill")
                        }
                    }
                )
            }
        }
    }

    createDialogChannel?.let { initialCh ->
        CallWhatsAppOrderDialog(
            initialChannel = initialCh,
            menuItems = menuItems,
            categories = categories,
            config = config,
            isBusy = isBusy,
            onDismiss = { createDialogChannel = null },
            onSubmit = { ch, name, phone, addr, locInput, lines, notes, delFee, taxLbl, taxPct, taxPkr, notifyNow ->
                viewModel.createStaffOrderDirectToKitchen(
                    orderType = OrderType.COD_DELIVERY,
                    tableLabel = "",
                    customerName = name,
                    customerPhone = phone,
                    deliveryAddress = addr,
                    cartLines = lines,
                    notes = notes,
                    deliveryFeePkr = delFee,
                    taxLabel = taxLbl,
                    taxPercent = taxPct,
                    taxPkr = taxPkr,
                    orderChannel = ch,
                    locationLink = locInput,
                    notifyAllRidersNow = notifyNow
                ) { _, _ ->
                    createDialogChannel = null
                }
            }
        )
    }

    editingOrderLocation?.let { target ->
        EditOrderLocationContactDialog(
            order = target,
            isBusy = isBusy,
            onDismiss = { editingOrderLocation = null },
            onSave = { name, phone, addr, locInput, ch ->
                viewModel.updateOrderLocationAndContact(
                    order = target,
                    customerName = name,
                    customerPhone = phone,
                    deliveryAddress = addr,
                    rawLocationInput = locInput,
                    orderChannel = ch,
                    onDone = { editingOrderLocation = null }
                )
            }
        )
    }
}

@Composable
private fun OnlineOrderDispatchCard(
    order: OrderRecord,
    isBusy: Boolean,
    onCallCustomer: () -> Unit,
    onOpenLocation: () -> Unit,
    onEditLocation: () -> Unit,
    onNotifyAllRiders: () -> Unit,
    onAdvance: (OrderStatus) -> Unit,
    onPrintKot: () -> Unit,
    onPrintBill: () -> Unit
) {
    val status = OrderStatus.fromRaw(order.status)
    val orderType = OrderType.fromRaw(order.orderType)
    val next = status.nextStaffStatus(orderType)
    val isActive = status != OrderStatus.DELIVERED && status != OrderStatus.CANCELLED
    val hasLocationData = order.locationLink.isNotBlank() || order.hasLocation

    val pillColor = when (status) {
        OrderStatus.DELIVERED, OrderStatus.READY -> CorianderGreen
        OrderStatus.CANCELLED -> CrimsonEmber
        OrderStatus.GRILLING, OrderStatus.OUT_FOR_DELIVERY -> TandoorCopper
        else -> SmokedAmber
    }

    SmokedCard(
        borderColor = when {
            order.riderAlertRequested && isActive -> CorianderGreen.copy(alpha = 0.75f)
            else -> MaterialTheme.colorScheme.outline
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${order.orderNumber} · ${order.customerName}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = formatTimestampShort(order.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OrderChannelBadge(orderChannel = order.orderChannel)
                    StatusPill(label = status.displayLabel, color = pillColor)
                }
            }

            Text(order.itemsSummary, style = MaterialTheme.typography.bodyMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "COD: ${formatPkr(order.totalPkr)}",
                    style = MonoPriceStyle,
                    color = SmokedAmber
                )
                if (order.customerPhone.isNotBlank()) {
                    OutlinedButton(
                        onClick = onCallCustomer,
                        border = BorderStroke(1.dp, CorianderGreen),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = "Call Customer", tint = CorianderGreen, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(order.customerPhone, color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Location Link / GPS / Manual Address Box
            Surface(
                color = if (hasLocationData) CorianderGreen.copy(alpha = 0.12f) else SmokedAmber.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (hasLocationData) CorianderGreen.copy(alpha = 0.55f) else SmokedAmber.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (order.locationLink.isNotBlank()) Icons.Filled.Link else Icons.Filled.LocationOn,
                                contentDescription = "Customer Location",
                                tint = if (hasLocationData) CorianderGreen else SmokedAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = when {
                                    order.locationLink.isNotBlank() -> "Customer Location Link Attached"
                                    order.hasLocation -> "Customer GPS Pin (${formatCoordinates(order.customerLat, order.customerLng)})"
                                    else -> "Manual Address (Attach Location Link)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasLocationData) CorianderGreen else SmokedAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (isActive) {
                            IconButton(
                                onClick = onEditLocation,
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("online_edit_location_${order.id}")
                            ) {
                                Icon(Icons.Filled.EditLocationAlt, contentDescription = "Edit Location or Link", tint = SmokedAmber, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (order.deliveryAddress.isNotBlank()) {
                        Text(
                            text = order.deliveryAddress,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (order.locationLink.isNotBlank()) {
                        Text(
                            text = order.locationLink,
                            style = MaterialTheme.typography.labelSmall,
                            color = CorianderGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenLocation,
                            border = BorderStroke(1.dp, CorianderGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Navigation, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (order.locationLink.isNotBlank()) "Open Link" else "Open Map", color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                        }
                        if (isActive) {
                            OutlinedButton(
                                onClick = onEditLocation,
                                border = BorderStroke(1.dp, SmokedAmber),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (order.locationLink.isBlank()) "Paste Link / Edit" else "Edit Details", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            if (order.assignedRiderName.isNotBlank()) {
                Text(
                    text = "Assigned Rider: ${order.assignedRiderName} (${order.assignedRiderId})",
                    style = MaterialTheme.typography.labelSmall,
                    color = CorianderGreen
                )
            } else if (order.riderAlertCount > 0L) {
                StatusPill(
                    label = "PICKUP ALERT SENT TO ALL RIDERS (×${order.riderAlertCount})",
                    color = CorianderGreen
                )
            }

            // Broadcast Notify All Available Riders Button
            if (isActive && status != OrderStatus.OUT_FOR_DELIVERY) {
                AnimatedPrimaryButton(
                    onClick = onNotifyAllRiders,
                    enabled = !isBusy,
                    pulse = !order.riderAlertRequested,
                    colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notify_all_riders_${order.id}")
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (order.riderAlertCount > 0L) "Re-Notify All Available Riders for Pickup" else "Notify All Available Riders for Pickup",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Print KOT & Bill + Status Advance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPrintKot,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, TandoorCopper)
                ) {
                    Icon(Icons.Filled.Print, contentDescription = null, tint = TandoorCopper, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("KOT", color = TandoorCopper)
                }
                OutlinedButton(
                    onClick = onPrintBill,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, SmokedAmber)
                ) {
                    Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bill", color = SmokedAmber)
                }
            }

            if (next != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onAdvance(next) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                    ) {
                        Text("Move to ${next.displayLabel}", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { onAdvance(OrderStatus.CANCELLED) },
                        border = BorderStroke(1.dp, CrimsonEmber)
                    ) {
                        Text("Cancel", color = CrimsonEmber)
                    }
                }
            }
        }
    }
}
