package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MenuCategoryRecord
import com.example.data.MenuItem
import com.example.data.OakAndSmokeSeeds
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderType
import com.example.data.RestaurantConfig
import com.example.data.cartItemKey
import com.example.data.computeOrderBilling
import com.example.data.formatCoordinates
import com.example.data.formatPkr
import com.example.data.parsedVarieties
import com.example.data.resolveCartLines
import com.example.services.LocationHelper
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper

@Composable
fun OrderChannelBadge(orderChannel: String, modifier: Modifier = Modifier) {
    val ch = OrderChannel.fromRaw(orderChannel)
    val color = when (ch) {
        OrderChannel.CALL -> SmokedAmber
        OrderChannel.WHATSAPP -> CorianderGreen
        OrderChannel.APP -> TandoorCopper
        OrderChannel.COUNTER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    StatusPill(label = ch.badgeLabel, color = color, modifier = modifier)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallWhatsAppOrderDialog(
    initialChannel: OrderChannel = OrderChannel.CALL,
    menuItems: List<MenuItem>,
    categories: List<MenuCategoryRecord>,
    config: RestaurantConfig?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        channel: OrderChannel,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        rawLocationInput: String,
        cartLines: List<com.example.data.CartLine>,
        notes: String,
        deliveryFeePkr: Long,
        taxLabel: String,
        taxPercent: Long,
        taxPkr: Long,
        notifyAllRidersNow: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val effectiveMenu = remember(menuItems) {
        val avail = menuItems.filter { it.available }
        if (avail.isNotEmpty()) avail else OakAndSmokeSeeds.starterMenu
    }

    var channel by remember(initialChannel) {
        mutableStateOf(if (initialChannel == OrderChannel.WHATSAPP) OrderChannel.WHATSAPP else OrderChannel.CALL)
    }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var deliveryAddress by remember { mutableStateOf("") }
    var locationLinkInput by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var notifyAllRiders by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var quantities by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsedLocation = remember(locationLinkInput) {
        LocationHelper.extractLocationFromPastedText(locationLinkInput)
    }
    val hasValidLocation = parsedLocation.locationLink.isNotBlank() ||
        (parsedLocation.lat != null && parsedLocation.lng != null)

    val filteredDishes = remember(effectiveMenu, searchQuery, selectedCategory) {
        effectiveMenu.filter { dish ->
            (selectedCategory == null || dish.category.equals(selectedCategory, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    dish.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    dish.varietiesDetail.contains(searchQuery.trim(), ignoreCase = true))
        }
    }

    val selectedLines = remember(effectiveMenu, quantities) {
        resolveCartLines(effectiveMenu, quantities)
    }
    val subtotal = selectedLines.sumOf { it.unitPricePkr * it.quantity }
    val billing = computeOrderBilling(
        subtotalPkr = subtotal,
        discountPkr = 0L,
        orderType = OrderType.COD_DELIVERY,
        config = config
    )

    fun increment(key: String) {
        quantities = quantities.toMutableMap().apply { put(key, (get(key) ?: 0) + 1) }
        errorText = null
    }

    fun decrement(key: String) {
        quantities = quantities.toMutableMap().apply {
            val next = (get(key) ?: 0) - 1
            if (next <= 0) remove(key) else put(key, next)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("New Call / WhatsApp Order", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Log restaurant personal number orders & alert all riders",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Order Channel Selector (Phone Call vs WhatsApp)
                Text("Order Source", style = MaterialTheme.typography.labelMedium, color = SmokedAmber)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilterChip(
                        selected = channel == OrderChannel.CALL,
                        onClick = { channel = OrderChannel.CALL },
                        leadingIcon = { Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Phone Call") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SmokedAmber,
                            selectedLabelColor = CharcoalDeep,
                            selectedLeadingIconColor = CharcoalDeep
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("channel_chip_call")
                    )
                    FilterChip(
                        selected = channel == OrderChannel.WHATSAPP,
                        onClick = { channel = OrderChannel.WHATSAPP },
                        leadingIcon = { Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("WhatsApp") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CorianderGreen,
                            selectedLabelColor = CharcoalDeep,
                            selectedLeadingIconColor = CharcoalDeep
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("channel_chip_whatsapp")
                    )
                }

                // 2. Customer Contact & Manual Address
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it.take(28); errorText = null },
                    label = { Text("Customer Mobile Number *") },
                    placeholder = { Text("0300-1234567") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_wa_phone_input")
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it.take(60) },
                    label = { Text("Customer Name (Optional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_wa_name_input")
                )
                OutlinedTextField(
                    value = deliveryAddress,
                    onValueChange = { deliveryAddress = it.take(220); errorText = null },
                    label = { Text("Manual Delivery Address") },
                    placeholder = { Text("Street, Mohalla, Landmark in Hasilpur") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_wa_address_input")
                )

                // 3. Attach / Paste Customer Location Link
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(
                        1.dp,
                        if (hasValidLocation) CorianderGreen.copy(alpha = 0.65f) else EmberBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    Icons.Filled.Link,
                                    contentDescription = "Customer Location Link",
                                    tint = if (hasValidLocation) CorianderGreen else SmokedAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Customer Location Link",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val pasted = clipboard.getText()?.text.orEmpty()
                                    if (pasted.isNotBlank()) {
                                        locationLinkInput = pasted.trim().take(500)
                                        errorText = null
                                    } else {
                                        errorText = "Clipboard is empty — copy the customer's location link first."
                                    }
                                },
                                border = BorderStroke(1.dp, SmokedAmber),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("call_wa_paste_link_btn")
                            ) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Paste Link", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        OutlinedTextField(
                            value = locationLinkInput,
                            onValueChange = { locationLinkInput = it.take(500); errorText = null },
                            label = { Text("Paste Google Maps / WhatsApp Link or GPS") },
                            placeholder = { Text("https://maps.app.goo.gl/... or 29.6922, 72.5457") },
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("call_wa_location_link_input")
                        )

                        if (locationLinkInput.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        parsedLocation.lat != null && parsedLocation.lng != null ->
                                            "GPS extracted: ${formatCoordinates(parsedLocation.lat, parsedLocation.lng)}"
                                        parsedLocation.locationLink.isNotBlank() ->
                                            "Location link attached ✓"
                                        else -> "Invalid link — paste https://... or lat, lng"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasValidLocation) CorianderGreen else CrimsonEmber,
                                    modifier = Modifier.weight(1f)
                                )
                                if (hasValidLocation) {
                                    TextButton(
                                        onClick = {
                                            LocationHelper.openOrderLocation(
                                                context = context,
                                                locationLink = parsedLocation.locationLink,
                                                hasLocation = parsedLocation.lat != null && parsedLocation.lng != null,
                                                lat = parsedLocation.lat ?: 0.0,
                                                lng = parsedLocation.lng ?: 0.0,
                                                addressFallback = deliveryAddress
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Filled.Navigation, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Test Map", color = CorianderGreen, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = EmberBorder)

                // 4. Select Dishes
                Text(
                    text = "Select Dishes (${selectedLines.sumOf { it.quantity }} items · ${formatPkr(billing.totalPkr)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = SmokedAmber,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search dishes...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("call_wa_search_dish_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                    categories.take(6).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.code,
                            onClick = { selectedCategory = if (selectedCategory == cat.code) null else cat.code },
                            label = { Text(cat.displayLabel) }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filteredDishes.take(18).forEach { dish ->
                        val varieties = dish.parsedVarieties()
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, EmberBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = dish.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                varieties.forEach { v ->
                                    val key = cartItemKey(dish.id, v.label)
                                    val qty = quantities[key] ?: 0
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${v.label} · ${formatPkr(v.pricePkr)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SmokedAmber,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (qty > 0) {
                                                IconButton(
                                                    onClick = { decrement(key) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(Icons.Filled.Remove, contentDescription = "Remove ${dish.name}", tint = CrimsonEmber, modifier = Modifier.size(16.dp))
                                                }
                                                Text("$qty", style = MonoPriceStyle)
                                            }
                                            IconButton(
                                                onClick = { increment(key) },
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .testTag("call_wa_add_${dish.id}_${v.label}")
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = "Add ${dish.name}", tint = CorianderGreen, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (selectedLines.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SmokedAmber.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, SmokedAmber.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = selectedLines.joinToString(", ") { "${it.quantity}x ${it.displayNameWithVariety()}" },
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (billing.deliveryFeePkr > 0L) {
                                Text("Delivery Fee: +${formatPkr(billing.deliveryFeePkr)}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (billing.taxPkr > 0L) {
                                Text("${billing.taxLabel}: +${formatPkr(billing.taxPkr)}", style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                text = "COD Grand Total: ${formatPkr(billing.totalPkr)}",
                                style = MonoPriceStyle,
                                color = SmokedAmber
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(240) },
                    label = { Text("Kitchen / Rider Note (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // 5. Broadcast Pickup Notification to All Available Riders
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CorianderGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CorianderGreen.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(20.dp))
                            Column {
                                Text("Notify All Available Riders", style = MaterialTheme.typography.labelMedium, color = CorianderGreen, fontWeight = FontWeight.Bold)
                                Text("Send instant sound alert for pickup now", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Switch(
                            checked = notifyAllRiders,
                            onCheckedChange = { notifyAllRiders = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = CharcoalDeep, checkedTrackColor = CorianderGreen),
                            modifier = Modifier.testTag("call_wa_notify_riders_switch")
                        )
                    }
                }

                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            AnimatedPrimaryButton(
                onClick = {
                    val cleanPhone = customerPhone.trim()
                    val cleanAddr = deliveryAddress.trim()
                    when {
                        selectedLines.isEmpty() -> errorText = "Add at least one dish to create the order."
                        cleanPhone.length < 7 -> errorText = "Enter customer mobile number (at least 7 digits)."
                        locationLinkInput.isNotBlank() && !hasValidLocation ->
                            errorText = "Paste a valid https:// Google Maps / WhatsApp link or coordinates."
                        cleanAddr.length < 4 && !hasValidLocation ->
                            errorText = "Enter a manual delivery address or paste a customer location link."
                        else -> onSubmit(
                            channel,
                            customerName,
                            cleanPhone,
                            cleanAddr,
                            locationLinkInput.trim(),
                            selectedLines,
                            notes,
                            billing.deliveryFeePkr,
                            billing.taxLabel,
                            billing.taxPercent,
                            billing.taxPkr,
                            notifyAllRiders
                        )
                    }
                },
                enabled = !isBusy,
                pulse = selectedLines.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (channel == OrderChannel.WHATSAPP) CorianderGreen else SmokedAmber,
                    contentColor = CharcoalDeep
                ),
                modifier = Modifier.testTag("call_wa_create_order_confirm_btn")
            ) {
                Text(
                    text = if (notifyAllRiders) "Create & Alert Riders" else "Create Order",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EditOrderLocationContactDialog(
    order: OrderRecord,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        rawLocationInput: String,
        orderChannel: OrderChannel
    ) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var channel by remember(order.id) { mutableStateOf(OrderChannel.fromRaw(order.orderChannel)) }
    var customerName by remember(order.id) { mutableStateOf(order.customerName) }
    var customerPhone by remember(order.id) { mutableStateOf(order.customerPhone) }
    var deliveryAddress by remember(order.id) { mutableStateOf(order.deliveryAddress) }
    var rawLocationInput by remember(order.id) {
        mutableStateOf(
            order.locationLink.ifBlank {
                if (order.hasLocation) formatCoordinates(order.customerLat, order.customerLng) else ""
            }
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    val parsed = remember(rawLocationInput) { LocationHelper.extractLocationFromPastedText(rawLocationInput) }
    val hasValidLoc = parsed.locationLink.isNotBlank() || (parsed.lat != null && parsed.lng != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Location & Contact · ${order.orderNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Attach/paste customer location link or edit address & mobile",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(OrderChannel.CALL, OrderChannel.WHATSAPP, OrderChannel.APP).forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch.badgeLabel) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it.take(80); errorText = null },
                    label = { Text("Customer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customerPhone,
                    onValueChange = { customerPhone = it.take(28); errorText = null },
                    label = { Text("Customer Mobile Number *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_order_phone_input")
                )
                OutlinedTextField(
                    value = deliveryAddress,
                    onValueChange = { deliveryAddress = it.take(220); errorText = null },
                    label = { Text("Manual Delivery Address") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_order_address_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                        Text("Customer Location Link / GPS", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotBlank()) {
                                rawLocationInput = clip.trim().take(500)
                                errorText = null
                            } else {
                                errorText = "Clipboard is empty."
                            }
                        },
                        border = BorderStroke(1.dp, SmokedAmber),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("edit_order_paste_link_btn")
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                    }
                }

                OutlinedTextField(
                    value = rawLocationInput,
                    onValueChange = { rawLocationInput = it.take(500); errorText = null },
                    label = { Text("Paste Google Maps / WhatsApp Location Link") },
                    placeholder = { Text("https://maps.app.goo.gl/...") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_order_location_link_input")
                )

                if (rawLocationInput.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                parsed.lat != null && parsed.lng != null ->
                                    "GPS: ${formatCoordinates(parsed.lat, parsed.lng)}"
                                parsed.locationLink.isNotBlank() -> "Valid location link ready ✓"
                                else -> "Invalid link format"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasValidLoc) CorianderGreen else CrimsonEmber,
                            modifier = Modifier.weight(1f)
                        )
                        if (hasValidLoc) {
                            TextButton(
                                onClick = {
                                    LocationHelper.openOrderLocation(
                                        context = context,
                                        locationLink = parsed.locationLink,
                                        hasLocation = parsed.lat != null && parsed.lng != null,
                                        lat = parsed.lat ?: 0.0,
                                        lng = parsed.lng ?: 0.0,
                                        addressFallback = deliveryAddress
                                    )
                                }
                            ) {
                                Text("Open Map", color = CorianderGreen)
                            }
                        }
                    }
                }

                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = CrimsonEmber)
                }
            }
        },
        confirmButton = {
            AnimatedPrimaryButton(
                onClick = {
                    val cleanPhone = customerPhone.trim()
                    val cleanAddr = deliveryAddress.trim()
                    when {
                        cleanPhone.length < 7 -> errorText = "Enter valid mobile number (min 7 digits)."
                        rawLocationInput.isNotBlank() && !hasValidLoc ->
                            errorText = "Paste a valid http/https location link or GPS coordinates."
                        cleanAddr.length < 4 && !hasValidLoc ->
                            errorText = "Provide manual address or paste a location link."
                        else -> onSave(customerName, cleanPhone, cleanAddr, rawLocationInput.trim(), channel)
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.testTag("edit_order_save_location_btn")
            ) {
                Text("Save Details", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
