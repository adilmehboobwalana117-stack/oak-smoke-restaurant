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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Link
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.SalaryCycle
import com.example.data.StaffMember
import com.example.data.UserRoleTier
import com.example.data.formatCoordinates
import com.example.data.formatPakistaniCnic
import com.example.data.formatPkr
import com.example.data.formatTimestampShort
import com.example.data.isValidPakistaniCnic
import com.example.services.LocationHelper
import com.example.services.OrderPrintService
import com.example.ui.components.AnimatedPrimaryButton
import com.example.ui.components.CallWhatsAppOrderDialog
import com.example.ui.components.EditOrderLocationContactDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.OrderChannelBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmokedCard
import com.example.ui.components.StaffIdCardViewerDialog
import com.example.ui.components.StaffPhotoAvatar
import com.example.ui.components.StaffPhotoUploadTile
import com.example.ui.components.StatusPill
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper
import com.example.viewmodel.RestaurantViewModel

@Composable
fun OwnerRidersTab(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val riders by viewModel.allRiders.collectAsStateWithLifecycle()
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val menuItems by viewModel.menuItems.collectAsStateWithLifecycle()
    val menuCategories by viewModel.menuCategories.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var showCreateRider by remember { mutableStateOf(false) }
    var editingRider by remember { mutableStateOf<StaffMember?>(null) }
    var viewingCnicRider by remember { mutableStateOf<StaffMember?>(null) }
    var assigningOrder by remember { mutableStateOf<OrderRecord?>(null) }
    var showCreateCallWhatsAppOrder by remember { mutableStateOf(false) }
    var editingOrderLocation by remember { mutableStateOf<OrderRecord?>(null) }

    val activeCodOrders = remember(allOrders) {
        allOrders.filter {
            it.orderType == OrderType.COD_DELIVERY.name &&
                it.status != OrderStatus.DELIVERED.name &&
                it.status != OrderStatus.CANCELLED.name
        }
    }
    val activeRiders = remember(riders) { riders.filter { it.active } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Delivery Riders Fleet",
                subtitle = "${activeRiders.size} active riders · Manage Rider IDs, Bikes & GPS Dispatch",
                trailing = {
                    if (effectiveRole == UserRoleTier.OWNER) {
                        Button(
                            onClick = { showCreateRider = true },
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                            modifier = Modifier.testTag("add_rider_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add Rider", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rider")
                        }
                    }
                }
            )
        }

        if (riders.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.TwoWheeler,
                    title = "No delivery riders added yet",
                    subtitle = "Tap + Rider to create Rider IDs & Passcodes (e.g., RD-101). Riders sign in to receive Order Ready sound alerts and navigate to customer GPS pins."
                )
            }
        } else {
            items(riders, key = { it.id }) { rider ->
                SmokedCard(borderColor = if (rider.active) SmokedAmber.copy(alpha = 0.5f) else CrimsonEmber) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                StaffPhotoAvatar(
                                    fullName = rider.fullName,
                                    photoBase64 = rider.profilePhotoBase64,
                                    size = 44.dp
                                )
                                Column {
                                    Text("${rider.fullName} · ${rider.staffId}", style = MaterialTheme.typography.titleSmall)
                                    val vehicleLine = listOfNotNull(
                                        rider.vehicleInfo.takeIf { it.isNotBlank() },
                                        rider.phone.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    Text(
                                        text = vehicleLine.ifBlank { "${rider.shiftSummary} (${rider.scheduleDays})" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (rider.cnicNumber.isNotBlank()) "CNIC: ${rider.cnicNumber}" else "CNIC: Not uploaded yet",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rider.cnicNumber.isNotBlank()) CorianderGreen else CrimsonEmber
                                    )
                                }
                            }
                            StatusPill(
                                label = if (rider.active) "ACTIVE" else "OFFLINE",
                                color = if (rider.active) CorianderGreen else CrimsonEmber
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val cycle = SalaryCycle.fromRaw(rider.salaryCycle)
                            Text(
                                text = "Deliveries: ${rider.ordersHandledCount} · ${cycle.displayLabel}: ${
                                    if (cycle == SalaryCycle.DAILY) "${formatPkr(rider.effectiveDailyRatePkr())}/day"
                                    else "${formatPkr(rider.effectiveMonthlyEstimatePkr())}/mo"
                                }",
                                style = MaterialTheme.typography.bodySmall,
                                color = SmokedAmber,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = { viewingCnicRider = rider },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("view_rider_cnic_${rider.id}")
                                ) {
                                    Icon(Icons.Filled.Badge, contentDescription = "View CNIC & Photos", tint = CorianderGreen)
                                }
                                if (rider.phone.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            LocationHelper.dialPhoneNumber(context, rider.phone).onFailure {
                                                viewModel.showMessage(it.message ?: "Cannot open dialer")
                                            }
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = "Call ${rider.fullName}", tint = CorianderGreen)
                                    }
                                }
                                if (effectiveRole == UserRoleTier.OWNER) {
                                    IconButton(
                                        onClick = { editingRider = rider },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit ${rider.fullName}", tint = SmokedAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = "Live COD Dispatch & Customer GPS",
                subtitle = "${activeCodOrders.size} active delivery orders · Paste location links & alert all riders",
                trailing = {
                    AnimatedPrimaryButton(
                        onClick = { showCreateCallWhatsAppOrder = true },
                        colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("owner_new_call_whatsapp_order_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Call/WA Order", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            )
        }

        if (activeCodOrders.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.LocationOn,
                    title = "No active COD deliveries right now",
                    subtitle = "Incoming Cash on Delivery or Call/WhatsApp orders with location links or GPS pins appear here for instant Rider dispatch."
                )
            }
        } else {
            items(activeCodOrders, key = { "dispatch_${it.id}" }) { order ->
                AdminCodDispatchCard(
                    order = order,
                    hasRiders = activeRiders.isNotEmpty(),
                    onOpenMap = {
                        LocationHelper.openOrderLocation(
                            context = context,
                            locationLink = order.locationLink,
                            hasLocation = order.hasLocation,
                            lat = order.customerLat,
                            lng = order.customerLng,
                            addressFallback = order.deliveryAddress
                        ).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to launch Maps or Link")
                        }
                    },
                    onEditLocation = { editingOrderLocation = order },
                    onNotifyAllRiders = { viewModel.notifyAllAvailableRidersForPickup(order) },
                    onAssignRider = { assigningOrder = order },
                    onMarkReadyAndAlert = { viewModel.advanceOrderStatus(order, OrderStatus.READY) },
                    onPrintBill = {
                        OrderPrintService.printCustomerBill(context, order).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to print bill")
                        }
                    }
                )
            }
        }
    }

    if (showCreateCallWhatsAppOrder) {
        CallWhatsAppOrderDialog(
            initialChannel = OrderChannel.CALL,
            menuItems = menuItems,
            categories = menuCategories,
            config = config,
            isBusy = isBusy,
            onDismiss = { showCreateCallWhatsAppOrder = false },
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
                    showCreateCallWhatsAppOrder = false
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

    if (showCreateRider || editingRider != null) {
        RiderEditorDialog(
            existing = editingRider,
            onDismiss = {
                showCreateRider = false
                editingRider = null
            },
            onSave = { draft ->
                viewModel.saveStaffMember(
                    existing = editingRider,
                    staffId = draft.riderId,
                    fullName = draft.fullName,
                    newPasscode = draft.passcode,
                    roleTier = UserRoleTier.RIDER,
                    monthlySalaryPkr = draft.monthlySalaryPkr,
                    shiftSummary = draft.shiftSummary,
                    scheduleDays = draft.scheduleDays,
                    loyaltyPoints = editingRider?.loyaltyPoints ?: 0L,
                    active = draft.active,
                    phone = draft.phone,
                    vehicleInfo = draft.vehicleInfo,
                    dailyWagePkr = draft.dailyWagePkr,
                    salaryCycle = draft.salaryCycle,
                    cnicNumber = draft.cnicNumber,
                    profilePhotoBase64 = draft.profilePhotoBase64,
                    cnicFrontPhotoBase64 = draft.cnicFrontPhotoBase64,
                    cnicBackPhotoBase64 = draft.cnicBackPhotoBase64
                )
                showCreateRider = false
                editingRider = null
            }
        )
    }

    viewingCnicRider?.let { rider ->
        StaffIdCardViewerDialog(
            staff = rider,
            onDismiss = { viewingCnicRider = null }
        )
    }

    assigningOrder?.let { targetOrder ->
        AlertDialog(
            onDismissRequest = { assigningOrder = null },
            title = { Text("Assign Rider · ${targetOrder.orderNumber}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Select an active Rider to dispatch. Both the Rider and ${targetOrder.customerName} will receive an immediate sound alert.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (activeRiders.isEmpty()) {
                        Text(
                            text = "No active Riders available. Add a Rider first above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CrimsonEmber
                        )
                    } else {
                        activeRiders.forEach { r ->
                            OutlinedButton(
                                onClick = {
                                    viewModel.assignRiderToOrder(targetOrder, r)
                                    assigningOrder = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pick_rider_${r.id}"),
                                border = BorderStroke(1.dp, SmokedAmber)
                            ) {
                                Icon(Icons.Filled.TwoWheeler, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${r.fullName} (${r.staffId})", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    val sub = listOfNotNull(
                                        r.vehicleInfo.takeIf { it.isNotBlank() },
                                        r.phone.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { assigningOrder = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun AdminCodDispatchCard(
    order: OrderRecord,
    hasRiders: Boolean,
    onOpenMap: () -> Unit,
    onEditLocation: () -> Unit,
    onNotifyAllRiders: () -> Unit,
    onAssignRider: () -> Unit,
    onMarkReadyAndAlert: () -> Unit,
    onPrintBill: () -> Unit
) {
    val status = OrderStatus.fromRaw(order.status)
    val hasLocationData = order.locationLink.isNotBlank() || order.hasLocation
    val badgeColor = when (status) {
        OrderStatus.READY -> CorianderGreen
        OrderStatus.OUT_FOR_DELIVERY -> TandoorCopper
        else -> SmokedAmber
    }

    SmokedCard(borderColor = if (status == OrderStatus.READY || order.riderAlertRequested) CorianderGreen else MaterialTheme.colorScheme.outline) {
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
                        text = "${formatTimestampShort(order.createdAt)} · ${order.customerPhone}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OrderChannelBadge(orderChannel = order.orderChannel)
                    StatusPill(label = status.displayLabel, color = badgeColor)
                }
            }

            Text(order.itemsSummary, style = MaterialTheme.typography.bodySmall)
            Text(
                text = "COD: ${formatPkr(order.totalPkr)} · ${order.deliveryAddress}",
                style = MaterialTheme.typography.bodySmall,
                color = SmokedAmber
            )

            // Customer Location Link / GPS Pin Row
            Surface(
                color = if (hasLocationData) CorianderGreen.copy(alpha = 0.12f) else SmokedAmber.copy(alpha = 0.10f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (hasLocationData) CorianderGreen.copy(alpha = 0.5f) else SmokedAmber.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (order.locationLink.isNotBlank()) Icons.Filled.Link else Icons.Filled.LocationOn,
                                contentDescription = "Customer Location",
                                tint = if (hasLocationData) CorianderGreen else SmokedAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = when {
                                        order.locationLink.isNotBlank() -> "Customer Location Link Attached"
                                        order.hasLocation -> "Customer GPS Attached"
                                        else -> "Manual Address (Attach Location Link)"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (hasLocationData) CorianderGreen else SmokedAmber
                                )
                                if (order.locationLink.isNotBlank()) {
                                    Text(
                                        text = order.locationLink,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else if (order.hasLocation) {
                                    Text(
                                        text = order.locationLabel.ifBlank { formatCoordinates(order.customerLat, order.customerLng) },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = onEditLocation,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("owner_edit_order_location_${order.id}")
                        ) {
                            Icon(Icons.Filled.EditLocationAlt, contentDescription = "Attach Link or Edit Address", tint = SmokedAmber, modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenMap,
                            border = BorderStroke(1.dp, CorianderGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Navigation, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (order.locationLink.isNotBlank()) "Open Link" else "Open Map", color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onEditLocation,
                            border = BorderStroke(1.dp, SmokedAmber),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (order.locationLink.isBlank()) "Paste Link / Edit" else "Edit Details", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            if (order.assignedRiderName.isNotBlank()) {
                Text(
                    text = "Assigned Rider: ${order.assignedRiderName} (${order.assignedRiderId})${if (order.assignedRiderPhone.isNotBlank()) " · ${order.assignedRiderPhone}" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CorianderGreen
                )
            } else if (order.riderAlertCount > 0L) {
                StatusPill(label = "PICKUP ALERT SENT TO ALL RIDERS (×${order.riderAlertCount})", color = CorianderGreen)
            }

            if (status != OrderStatus.OUT_FOR_DELIVERY) {
                AnimatedPrimaryButton(
                    onClick = onNotifyAllRiders,
                    colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_notify_all_riders_${order.id}")
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (order.riderAlertCount > 0L) "Re-Notify All Available Riders" else "Notify All Available Riders for Pickup",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (status != OrderStatus.READY && status != OrderStatus.OUT_FOR_DELIVERY) {
                    Button(
                        onClick = onMarkReadyAndAlert,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_ready_alert_${order.id}"),
                        colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Mark Ready", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onAssignRider,
                    enabled = hasRiders,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assign_rider_btn_${order.id}"),
                    border = BorderStroke(1.dp, SmokedAmber)
                ) {
                    Icon(Icons.Filled.PersonAdd, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (order.assignedRiderId.isBlank()) "Assign Rider" else "Change Rider", color = SmokedAmber)
                }
                IconButton(
                    onClick = onPrintBill,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.ReceiptLong, contentDescription = "Print Bill", tint = SmokedAmber)
                }
            }
        }
    }
}

private data class RiderEditorDraft(
    val riderId: String,
    val fullName: String,
    val passcode: String,
    val phone: String,
    val vehicleInfo: String,
    val monthlySalaryPkr: Long,
    val dailyWagePkr: Long,
    val salaryCycle: SalaryCycle,
    val cnicNumber: String,
    val profilePhotoBase64: String,
    val cnicFrontPhotoBase64: String,
    val cnicBackPhotoBase64: String,
    val shiftSummary: String,
    val scheduleDays: String,
    val active: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RiderEditorDialog(
    existing: StaffMember?,
    onDismiss: () -> Unit,
    onSave: (RiderEditorDraft) -> Unit
) {
    var riderId by remember { mutableStateOf(existing?.staffId ?: "RD-101") }
    var fullName by remember { mutableStateOf(existing?.fullName.orEmpty()) }
    var passcode by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(existing?.phone.orEmpty()) }
    var vehicleInfo by remember { mutableStateOf(existing?.vehicleInfo ?: "Honda CD-70") }
    var salaryCycle by remember { mutableStateOf(SalaryCycle.fromRaw(existing?.salaryCycle ?: SalaryCycle.MONTHLY.name)) }
    var salaryText by remember { mutableStateOf((existing?.monthlySalaryPkr ?: 28000L).toString()) }
    var dailyWageText by remember {
        mutableStateOf(
            (existing?.dailyWagePkr?.takeIf { it > 0L } ?: existing?.effectiveDailyRatePkr() ?: 1000L).toString()
        )
    }
    var cnicText by remember { mutableStateOf(existing?.cnicNumber.orEmpty()) }
    var profilePhoto by remember { mutableStateOf(existing?.profilePhotoBase64.orEmpty()) }
    var cnicFrontPhoto by remember { mutableStateOf(existing?.cnicFrontPhotoBase64.orEmpty()) }
    var cnicBackPhoto by remember { mutableStateOf(existing?.cnicBackPhotoBase64.orEmpty()) }
    var shiftSummary by remember { mutableStateOf(existing?.shiftSummary ?: "Evening 5 PM - 1 AM") }
    var scheduleDays by remember { mutableStateOf(existing?.scheduleDays ?: "Mon - Sun") }
    var active by remember { mutableStateOf(existing?.active ?: true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Delivery Rider" else "Edit Delivery Rider") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = riderId,
                    onValueChange = { riderId = it; errorText = null },
                    label = { Text("Rider ID (e.g. RD-101)") },
                    singleLine = true,
                    modifier = Modifier.testTag("rider_id_input")
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; errorText = null },
                    label = { Text("Rider Full Name") },
                    singleLine = true,
                    modifier = Modifier.testTag("rider_name_input")
                )
                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it; errorText = null },
                    label = { Text(if (existing == null) "Rider Passcode (min 4 chars)" else "New Passcode (blank to keep)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.testTag("rider_passcode_input")
                )
                OutlinedTextField(
                    value = cnicText,
                    onValueChange = {
                        cnicText = formatPakistaniCnic(it)
                        errorText = null
                    },
                    label = { Text("CNIC ID Number (13 digits) *") },
                    placeholder = { Text("31203-1234567-1") },
                    singleLine = true,
                    modifier = Modifier.testTag("rider_cnic_input")
                )
                StaffPhotoUploadTile(
                    title = "Rider Profile Photo",
                    required = existing == null,
                    photoBase64 = profilePhoto,
                    onPhotoChanged = { profilePhoto = it; errorText = null },
                    onError = { errorText = it },
                    testTagPrefix = "rider_profile_photo"
                )
                StaffPhotoUploadTile(
                    title = "CNIC Front Photo",
                    required = existing == null,
                    photoBase64 = cnicFrontPhoto,
                    onPhotoChanged = { cnicFrontPhoto = it; errorText = null },
                    onError = { errorText = it },
                    testTagPrefix = "rider_cnic_front"
                )
                StaffPhotoUploadTile(
                    title = "CNIC Back Photo",
                    required = false,
                    photoBase64 = cnicBackPhoto,
                    onPhotoChanged = { cnicBackPhoto = it; errorText = null },
                    onError = { errorText = it },
                    testTagPrefix = "rider_cnic_back"
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Rider Mobile Number (e.g. 0300-1234567)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = vehicleInfo,
                    onValueChange = { vehicleInfo = it },
                    label = { Text("Bike / Vehicle (e.g. CD-70 BWL-4521)") },
                    singleLine = true
                )
                Text("Pay Cycle (Monthly / Daily)", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SalaryCycle.entries.forEach { cycle ->
                        FilterChip(
                            selected = salaryCycle == cycle,
                            onClick = { salaryCycle = cycle },
                            label = { Text(cycle.displayLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = salaryText,
                    onValueChange = { salaryText = it.filter { c -> c.isDigit() } },
                    label = { Text("Monthly Salary (PKR)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = dailyWageText,
                    onValueChange = { dailyWageText = it.filter { c -> c.isDigit() } },
                    label = { Text("Daily Wage (PKR / Day)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = shiftSummary,
                    onValueChange = { shiftSummary = it },
                    label = { Text("Shift Hours") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = scheduleDays,
                    onValueChange = { scheduleDays = it },
                    label = { Text("Work Days") },
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = active, onCheckedChange = { active = it })
                    Text("Active Rider Access")
                }
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sal = salaryText.toLongOrNull() ?: 0L
                    val daily = dailyWageText.toLongOrNull() ?: 0L
                    val cleanId = riderId.trim().uppercase()
                    val formattedCnic = formatPakistaniCnic(cnicText)
                    val changedId = existing != null && !cleanId.equals(existing.staffId, ignoreCase = true)
                    when {
                        cleanId.length < 2 -> errorText = "Enter a valid Rider ID (e.g., RD-101)."
                        fullName.trim().length < 2 -> errorText = "Enter the rider's full name."
                        existing == null && passcode.trim().length < 4 -> errorText = "Passcode must be at least 4 characters."
                        changedId && passcode.trim().length < 4 -> errorText = "Enter a new passcode (min 4 chars) when changing Rider ID."
                        existing == null && !isValidPakistaniCnic(formattedCnic) -> errorText = "Valid 13-digit CNIC ID number is required (XXXXX-XXXXXXX-X)."
                        formattedCnic.isNotBlank() && !isValidPakistaniCnic(formattedCnic) -> errorText = "CNIC must be 13 digits (XXXXX-XXXXXXX-X)."
                        existing == null && profilePhoto.isBlank() -> errorText = "Rider profile photo is required."
                        existing == null && cnicFrontPhoto.isBlank() -> errorText = "CNIC front photo is required."
                        else -> onSave(
                            RiderEditorDraft(
                                riderId = riderId,
                                fullName = fullName,
                                passcode = passcode,
                                phone = phone,
                                vehicleInfo = vehicleInfo,
                                monthlySalaryPkr = sal,
                                dailyWagePkr = daily,
                                salaryCycle = salaryCycle,
                                cnicNumber = formattedCnic,
                                profilePhotoBase64 = profilePhoto,
                                cnicFrontPhotoBase64 = cnicFrontPhoto,
                                cnicBackPhotoBase64 = cnicBackPhoto,
                                shiftSummary = shiftSummary,
                                scheduleDays = scheduleDays,
                                active = active
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                modifier = Modifier.testTag("save_rider_confirm_btn")
            ) {
                Text("Save Rider", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
