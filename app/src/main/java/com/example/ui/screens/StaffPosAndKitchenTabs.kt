package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Checkbox
import androidx.compose.ui.platform.LocalClipboardManager
import com.example.data.CartLine
import com.example.data.DiningTable
import com.example.data.MenuCategoryRecord
import com.example.data.MenuItem
import com.example.data.OakAndSmokeSeeds
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.SeatingZone
import com.example.data.UserRoleTier
import com.example.data.cartItemKey
import com.example.data.computeOrderBilling
import com.example.data.formatCoordinates
import com.example.data.formatPkr
import com.example.data.formatTimestampShort
import com.example.data.parsedLineItems
import com.example.data.parsedVarieties
import com.example.data.resolveCartLines
import com.example.data.resolveCategoryDisplayLabel
import com.example.services.BluetoothThermalPrinterService
import com.example.services.LocationHelper
import com.example.services.OrderPrintService
import com.example.ui.components.BluetoothPrinterDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SmokedCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.CrimsonEmber
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoMetricStyle
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper
import com.example.viewmodel.RestaurantViewModel
import kotlinx.coroutines.launch

@Composable
fun StaffTakeOrderTab(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val menuItems by viewModel.menuItems.collectAsStateWithLifecycle()
    val menuCategories by viewModel.menuCategories.collectAsStateWithLifecycle()
    val diningTables by viewModel.diningTables.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedThermalPrinter.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncIds by viewModel.pendingSyncOrderIds.collectAsStateWithLifecycle()

    val effectiveMenu = remember(menuItems) {
        if (menuItems.isNotEmpty()) menuItems else OakAndSmokeSeeds.starterMenu
    }
    val activeTables = remember(diningTables) {
        val liveActive = diningTables.filter { it.available }
        if (liveActive.isNotEmpty()) liveActive else OakAndSmokeSeeds.starterTables
    }
    val canManageTables = effectiveRole == UserRoleTier.OWNER || effectiveRole == UserRoleTier.MANAGER

    val clipboard = LocalClipboardManager.current
    var orderType by remember { mutableStateOf(OrderType.DINE_IN) }
    var deliveryChannel by remember { mutableStateOf(OrderChannel.CALL) }
    var tableLabel by remember { mutableStateOf(activeTables.firstOrNull()?.label ?: "Table 1") }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var deliveryAddress by remember { mutableStateOf("") }
    var locationLinkInput by remember { mutableStateOf("") }
    var notifyAllRidersOnCreate by remember { mutableStateOf(true) }
    var kitchenNotes by remember { mutableStateOf("") }
    var counterDiscountPctInput by remember { mutableStateOf("0") }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryCode by remember { mutableStateOf<String?>(null) }
    var quantities by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    var showTablePickerDialog by remember { mutableStateOf(false) }
    var showOrderDetailsDialog by remember { mutableStateOf(false) }
    var showDeliveryInfoDialog by remember { mutableStateOf(false) }
    var createdOrderDialog by remember { mutableStateOf<Pair<OrderRecord, Boolean>?>(null) }
    var showQuickAddTableDialog by remember { mutableStateOf(false) }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val availableMenu = remember(effectiveMenu, searchQuery, selectedCategoryCode) {
        effectiveMenu.filter { dish ->
            dish.available &&
                (selectedCategoryCode == null || dish.category.equals(selectedCategoryCode, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    dish.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    dish.varietiesDetail.contains(searchQuery.trim(), ignoreCase = true))
        }
    }

    val selectedLines = remember(effectiveMenu, quantities) {
        resolveCartLines(effectiveMenu, quantities)
    }
    val totalCount = selectedLines.sumOf { it.quantity }
    val subtotalAmountPkr = selectedLines.sumOf { it.unitPricePkr * it.quantity }
    val counterDiscountPct = (counterDiscountPctInput.toLongOrNull() ?: 0L).coerceIn(0L, 80L)
    val counterDiscountPkr = (subtotalAmountPkr * counterDiscountPct) / 100L
    val billing = computeOrderBilling(
        subtotalPkr = subtotalAmountPkr,
        discountPkr = counterDiscountPkr,
        orderType = orderType,
        config = config
    )
    val totalAmountPkr = billing.totalPkr

    val parsedLocationLink = remember(locationLinkInput) {
        LocationHelper.extractLocationFromPastedText(locationLinkInput)
    }
    val hasValidPastedLocation = parsedLocationLink.locationLink.isNotBlank() ||
        (parsedLocationLink.lat != null && parsedLocationLink.lng != null)

    val deliveryReady = orderType != OrderType.COD_DELIVERY ||
        (customerPhone.trim().length >= 7 &&
            (deliveryAddress.trim().length >= 4 || hasValidPastedLocation) &&
            (locationLinkInput.isBlank() || hasValidPastedLocation))

    fun incrementItem(key: String) {
        quantities = quantities.toMutableMap().apply { put(key, (get(key) ?: 0) + 1) }
    }

    fun decrementItem(key: String) {
        quantities = quantities.toMutableMap().apply {
            val next = (get(key) ?: 0) - 1
            if (next <= 0) remove(key) else put(key, next)
        }
    }

    fun submitOrder() {
        if (isBusy || selectedLines.isEmpty()) return
        if (orderType == OrderType.COD_DELIVERY && !deliveryReady) {
            showDeliveryInfoDialog = true
            return
        }
        viewModel.createStaffOrderDirectToKitchen(
            orderType = orderType,
            tableLabel = if (orderType == OrderType.DINE_IN) tableLabel else "",
            customerName = customerName,
            customerPhone = customerPhone,
            deliveryAddress = if (orderType == OrderType.COD_DELIVERY) deliveryAddress else "",
            cartLines = selectedLines,
            notes = kitchenNotes,
            discountPkr = counterDiscountPkr,
            discountLabel = if (counterDiscountPkr > 0L) "Counter Discount ($counterDiscountPct%)" else "",
            deliveryFeePkr = billing.deliveryFeePkr,
            serviceChargePercent = billing.serviceChargePercent,
            serviceChargePkr = billing.serviceChargePkr,
            taxLabel = billing.taxLabel,
            taxPercent = billing.taxPercent,
            taxPkr = billing.taxPkr,
            orderChannel = if (orderType == OrderType.COD_DELIVERY) deliveryChannel else OrderChannel.COUNTER,
            locationLink = if (orderType == OrderType.COD_DELIVERY) locationLinkInput.trim() else "",
            notifyAllRidersNow = orderType == OrderType.COD_DELIVERY && notifyAllRidersOnCreate
        ) { created, syncedOnline ->
            createdOrderDialog = created to syncedOnline
            quantities = emptyMap()
            customerName = ""
            customerPhone = ""
            deliveryAddress = ""
            locationLinkInput = ""
            kitchenNotes = ""
            counterDiscountPctInput = "0"
            val printer = savedPrinter
            if (printer != null && printer.autoPrintKot) {
                scope.launch {
                    BluetoothThermalPrinterService.printKitchenTicket(context, created, printer)
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideDesktop = maxWidth >= 840.dp

        if (isWideDesktop) {
            // Wide Tablet / PC Two-Pane Simple POS
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.45f)
                        .fillMaxHeight()
                ) {
                    SimpleOrderTopBar(
                        orderType = orderType,
                        onOrderTypeChange = {
                            orderType = it
                            if (it == OrderType.COD_DELIVERY && !deliveryReady) {
                                showDeliveryInfoDialog = true
                            }
                        },
                        tableLabel = tableLabel,
                        onOpenTablePicker = { showTablePickerDialog = true },
                        deliverySummary = if (deliveryReady) "$customerPhone · ${deliveryAddress.take(18)}" else "Add Phone & Address",
                        onOpenDeliveryInfo = { showDeliveryInfoDialog = true },
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        categories = menuCategories,
                        selectedCategoryCode = selectedCategoryCode,
                        onCategoryChange = { selectedCategoryCode = it },
                        isOnline = isOnline,
                        pendingSyncCount = pendingSyncIds.size,
                        hasPrinter = savedPrinter != null,
                        onSetupPrinter = { showPrinterDialog = true }
                    )

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (availableMenu.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Filled.Restaurant,
                                    title = "No matching dishes",
                                    subtitle = "Clear search or pick another category."
                                )
                            }
                        } else {
                            items(availableMenu, key = { it.id }) { dish ->
                                SimpleQuickDishCard(
                                    dish = dish,
                                    quantities = quantities,
                                    onIncrement = ::incrementItem,
                                    onDecrement = ::decrementItem
                                )
                            }
                        }
                    }
                }

                // Right Pane: Clean Live Order Ticket
                Surface(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, EmberBorder),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Order Ticket", style = MaterialTheme.typography.titleMedium, color = SmokedAmber, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (orderType == OrderType.DINE_IN) "Dine-In · $tableLabel" else orderType.displayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { showOrderDetailsDialog = true }) {
                                    Text(
                                        text = if (kitchenNotes.isNotBlank() || counterDiscountPct > 0L) "Notes/Disc ✓" else "+ Notes/Disc",
                                        color = SmokedAmber
                                    )
                                }
                                if (selectedLines.isNotEmpty()) {
                                    TextButton(onClick = { quantities = emptyMap() }) {
                                        Text("Clear", color = TandoorCopper)
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = EmberBorder)

                        if (selectedLines.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Tap any dish variety on the left to add it instantly.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                selectedLines.forEach { line ->
                                    val key = cartItemKey(line.item.id, line.varietyLabel)
                                    SimpleTicketLineRow(
                                        line = line,
                                        onDecrement = { decrementItem(key) },
                                        onIncrement = { incrementItem(key) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = EmberBorder)

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (counterDiscountPkr > 0L || billing.taxPkr > 0L || billing.serviceChargePkr > 0L || billing.deliveryFeePkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Subtotal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatPkr(subtotalAmountPkr), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (counterDiscountPkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Discount ($counterDiscountPct%)", style = MaterialTheme.typography.labelSmall, color = CorianderGreen)
                                    Text("-${formatPkr(counterDiscountPkr)}", style = MaterialTheme.typography.labelSmall, color = CorianderGreen)
                                }
                            }
                            if (billing.taxPkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${billing.taxLabel.ifBlank { "Tax" }} (${billing.taxPercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("+${formatPkr(billing.taxPkr)}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (billing.serviceChargePkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Service Charges (${billing.serviceChargePercent}%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("+${formatPkr(billing.serviceChargePkr)}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (billing.deliveryFeePkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Delivery Charges", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("+${formatPkr(billing.deliveryFeePkr)}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Grand Total ($totalCount items)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(formatPkr(totalAmountPkr), style = MonoMetricStyle, color = SmokedAmber)
                            }
                        }

                        Button(
                            onClick = { submitOrder() },
                            enabled = !isBusy && selectedLines.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("send_direct_to_kitchen_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                        ) {
                            Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isOnline) "Send Order to Kitchen" else "Save Offline & Print KOT",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else {
            // Mobile Ultra-Simple Single-Pane POS: Menu Visible Immediately!
            Column(modifier = Modifier.fillMaxSize()) {
                SimpleOrderTopBar(
                    orderType = orderType,
                    onOrderTypeChange = {
                        orderType = it
                        if (it == OrderType.COD_DELIVERY && !deliveryReady) {
                            showDeliveryInfoDialog = true
                        }
                    },
                    tableLabel = tableLabel,
                    onOpenTablePicker = { showTablePickerDialog = true },
                    deliverySummary = if (deliveryReady) "$customerPhone · ${deliveryAddress.take(16)}" else "Add Phone & Address",
                    onOpenDeliveryInfo = { showDeliveryInfoDialog = true },
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    categories = menuCategories,
                    selectedCategoryCode = selectedCategoryCode,
                    onCategoryChange = { selectedCategoryCode = it },
                    isOnline = isOnline,
                    pendingSyncCount = pendingSyncIds.size,
                    hasPrinter = savedPrinter != null,
                    onSetupPrinter = { showPrinterDialog = true },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (availableMenu.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.Restaurant,
                                title = "No matching dishes",
                                subtitle = "Clear search or pick another category."
                            )
                        }
                    } else {
                        items(availableMenu, key = { it.id }) { dish ->
                            SimpleQuickDishCard(
                                dish = dish,
                                quantities = quantities,
                                onIncrement = ::incrementItem,
                                onDecrement = ::decrementItem
                            )
                        }
                    }
                }

                // Clean Sticky Bottom Checkout Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (totalCount > 0) SmokedAmber.copy(alpha = 0.7f) else EmberBorder),
                    shadowElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { showOrderDetailsDialog = true },
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmberBorder),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("review_order_bar_btn")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = if (totalCount == 0) {
                                        if (orderType == OrderType.DINE_IN) "$tableLabel · Tap dishes" else "${orderType.displayLabel} · Tap dishes"
                                    } else {
                                        val ctxLabel = if (orderType == OrderType.DINE_IN) tableLabel else orderType.displayLabel
                                        "$totalCount items · $ctxLabel"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SmokedAmber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatPkr(totalAmountPkr),
                                        style = MonoPriceStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (kitchenNotes.isNotBlank() || counterDiscountPct > 0L) "· Edit ✓" else "· Notes/Edit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { submitOrder() },
                            enabled = !isBusy && selectedLines.isNotEmpty(),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("send_direct_to_kitchen_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                        ) {
                            Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isOnline) "Send Order" else "Save Offline",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    // Fast 25-Table Grid Picker Modal
    if (showTablePickerDialog) {
        SimpleTablePickerDialog(
            tables = activeTables,
            selectedTable = tableLabel,
            canAddTable = canManageTables,
            onSelect = {
                tableLabel = it
                showTablePickerDialog = false
            },
            onAddTable = {
                showTablePickerDialog = false
                showQuickAddTableDialog = true
            },
            onDismiss = { showTablePickerDialog = false }
        )
    }

    // Quick Delivery Call/WhatsApp, Phone, Address & Location Link Dialog
    if (showDeliveryInfoDialog) {
        AlertDialog(
            onDismissRequest = { showDeliveryInfoDialog = false },
            title = { Text("Call / WhatsApp Delivery Details") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = deliveryChannel == OrderChannel.CALL,
                            onClick = { deliveryChannel = OrderChannel.CALL },
                            leadingIcon = { Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Phone Call") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = deliveryChannel == OrderChannel.WHATSAPP,
                            onClick = { deliveryChannel = OrderChannel.WHATSAPP },
                            leadingIcon = { Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("WhatsApp") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it.take(60) },
                        label = { Text("Customer Name (Optional)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_customer_name_input")
                    )
                    OutlinedTextField(
                        value = customerPhone,
                        onValueChange = { customerPhone = it.take(24) },
                        label = { Text("Customer Mobile Number *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_customer_phone_input")
                    )
                    OutlinedTextField(
                        value = deliveryAddress,
                        onValueChange = { deliveryAddress = it.take(180) },
                        label = { Text("Manual Delivery Address") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_delivery_address_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Customer Location Link", style = MaterialTheme.typography.labelMedium, color = SmokedAmber)
                        OutlinedButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text.orEmpty().trim()
                                if (pasted.isNotBlank()) locationLinkInput = pasted.take(500)
                            },
                            border = BorderStroke(1.dp, SmokedAmber),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", color = SmokedAmber, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    OutlinedTextField(
                        value = locationLinkInput,
                        onValueChange = { locationLinkInput = it.take(500) },
                        label = { Text("Paste Google Maps / WhatsApp Link") },
                        placeholder = { Text("https://maps.app.goo.gl/...") },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_location_link_input")
                    )
                    if (locationLinkInput.isNotBlank()) {
                        Text(
                            text = when {
                                parsedLocationLink.lat != null && parsedLocationLink.lng != null ->
                                    "GPS extracted: ${formatCoordinates(parsedLocationLink.lat, parsedLocationLink.lng)}"
                                parsedLocationLink.locationLink.isNotBlank() -> "Location link attached ✓"
                                else -> "Enter a valid https://... link or coordinates"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasValidPastedLocation) CorianderGreen else CrimsonEmber
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = notifyAllRidersOnCreate,
                            onCheckedChange = { notifyAllRidersOnCreate = it }
                        )
                        Text("Notify all available riders for pickup", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showDeliveryInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        )
    }

    // Clean Review Cart + Optional Notes / Discount / Guest Name Dialog
    if (showOrderDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showOrderDetailsDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (orderType == OrderType.DINE_IN) "Order · $tableLabel" else "Order · ${orderType.displayLabel}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (selectedLines.isNotEmpty()) {
                        TextButton(onClick = { quantities = emptyMap() }) {
                            Text("Clear All", color = TandoorCopper)
                        }
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedLines.isEmpty()) {
                        Text(
                            "No items added yet. Tap any dish to add it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        selectedLines.forEach { line ->
                            val key = cartItemKey(line.item.id, line.varietyLabel)
                            SimpleTicketLineRow(
                                line = line,
                                onDecrement = { decrementItem(key) },
                                onIncrement = { incrementItem(key) }
                            )
                        }
                        HorizontalDivider(color = EmberBorder)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                                Text(formatPkr(subtotalAmountPkr), style = MaterialTheme.typography.bodySmall)
                            }
                            if (counterDiscountPkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Discount ($counterDiscountPct%)", style = MaterialTheme.typography.bodySmall, color = CorianderGreen)
                                    Text("-${formatPkr(counterDiscountPkr)}", style = MaterialTheme.typography.bodySmall, color = CorianderGreen)
                                }
                            }
                            if (billing.taxPkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${billing.taxLabel.ifBlank { "Tax" }} (${billing.taxPercent}%)", style = MaterialTheme.typography.bodySmall)
                                    Text("+${formatPkr(billing.taxPkr)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (billing.serviceChargePkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Service Charges (${billing.serviceChargePercent}%)", style = MaterialTheme.typography.bodySmall)
                                    Text("+${formatPkr(billing.serviceChargePkr)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (billing.deliveryFeePkr > 0L) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Delivery Charges", style = MaterialTheme.typography.bodySmall)
                                    Text("+${formatPkr(billing.deliveryFeePkr)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Grand Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(formatPkr(totalAmountPkr), style = MonoPriceStyle, color = SmokedAmber)
                            }
                        }
                        HorizontalDivider(color = EmberBorder)
                    }

                    OutlinedTextField(
                        value = kitchenNotes,
                        onValueChange = { kitchenNotes = it.take(200) },
                        label = { Text("Kitchen Note (Spice, No Onion, etc.)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_kitchen_notes_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { customerName = it.take(60) },
                            label = { Text("Guest Name (Opt)") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("staff_customer_name_input")
                        )
                        OutlinedTextField(
                            value = counterDiscountPctInput,
                            onValueChange = { counterDiscountPctInput = it.filter(Char::isDigit).take(2) },
                            label = { Text("Disc %") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.7f)
                                .testTag("staff_counter_discount_input")
                        )
                    }
                    if (orderType == OrderType.COD_DELIVERY) {
                        OutlinedTextField(
                            value = customerPhone,
                            onValueChange = { customerPhone = it.take(24) },
                            label = { Text("Delivery Phone *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = deliveryAddress,
                            onValueChange = { deliveryAddress = it.take(180) },
                            label = { Text("Delivery Address *") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (selectedLines.isNotEmpty()) {
                    Button(
                        onClick = {
                            showOrderDetailsDialog = false
                            submitOrder()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                    ) {
                        Text("Send · ${formatPkr(totalAmountPkr)}", fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(onClick = { showOrderDetailsDialog = false }) { Text("Close") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showOrderDetailsDialog = false }) { Text("Back to Menu") }
            }
        )
    }

    // Post-Send Print Dialog (Instant Print KOT or Print Full Customer Bill — works Online & Offline)
    createdOrderDialog?.let { (order, syncedOnline) ->
        AlertDialog(
            onDismissRequest = { createdOrderDialog = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (syncedOnline) Icons.Filled.CheckCircle else Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = if (syncedOnline) CorianderGreen else TandoorCopper
                    )
                    Text(
                        if (syncedOnline) "Sent: ${order.orderNumber}"
                        else "Saved Offline: ${order.orderNumber}"
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val label = if (order.tableLabel.isNotBlank()) {
                        "${OrderType.fromRaw(order.orderType).displayLabel} · ${order.tableLabel}"
                    } else {
                        OrderType.fromRaw(order.orderType).displayLabel
                    }
                    Text(label, style = MaterialTheme.typography.titleSmall, color = SmokedAmber)
                    Text(order.itemsSummary, style = MaterialTheme.typography.bodyMedium)
                    val chargesSummary = buildList {
                        if (order.taxPkr > 0L) add("${order.taxLabel.ifBlank { "Tax" }} ${order.taxPercent}%: +${formatPkr(order.taxPkr)}")
                        if (order.serviceChargePkr > 0L) add("Service ${order.serviceChargePercent}%: +${formatPkr(order.serviceChargePkr)}")
                        if (order.deliveryFeePkr > 0L) add("Delivery: +${formatPkr(order.deliveryFeePkr)}")
                    }.joinToString(" · ")
                    if (chargesSummary.isNotBlank()) {
                        Text(chargesSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = "Grand Total: ${formatPkr(order.totalPkr)}",
                        style = MonoPriceStyle,
                        color = CorianderGreen
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                OrderPrintService.printKitchenTicket(context, order).onFailure {
                                    viewModel.showMessage(it.message ?: "Unable to print KOT")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_print_kot_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = TandoorCopper, contentColor = CharcoalDeep)
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("KOT", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                OrderPrintService.printCustomerBill(context, order).onFailure {
                                    viewModel.showMessage(it.message ?: "Unable to print Bill")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_print_bill_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                        ) {
                            Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bill", fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val printer = savedPrinter
                                if (printer == null) {
                                    showPrinterDialog = true
                                } else {
                                    scope.launch {
                                        BluetoothThermalPrinterService.printKitchenTicket(context, order, printer)
                                            .onSuccess { viewModel.showMessage("Printed KOT on ${printer.name}") }
                                            .onFailure { viewModel.showMessage(it.message ?: "Bluetooth KOT failed") }
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, CorianderGreen),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_bt_kot_btn")
                        ) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = CorianderGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("BT KOT", color = CorianderGreen)
                        }
                        OutlinedButton(
                            onClick = {
                                val printer = savedPrinter
                                if (printer == null) {
                                    showPrinterDialog = true
                                } else {
                                    scope.launch {
                                        BluetoothThermalPrinterService.printCustomerBill(context, order, printer)
                                            .onSuccess { viewModel.showMessage("Printed Bill on ${printer.name}") }
                                            .onFailure { viewModel.showMessage(it.message ?: "Bluetooth Bill failed") }
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, SmokedAmber),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_bt_bill_btn")
                        ) {
                            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("BT Bill", color = SmokedAmber)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { createdOrderDialog = null }) {
                    Text("New Order", color = SmokedAmber, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onDismiss = { showPrinterDialog = false },
            onSavePrinter = {
                viewModel.updateThermalPrinter(it)
                showPrinterDialog = false
            },
            onMessage = { viewModel.showMessage(it) }
        )
    }

    if (showQuickAddTableDialog) {
        DiningTableEditorDialog(
            existing = null,
            existingLabels = diningTables.map { it.label },
            suggestedNextNumber = diningTables.size + 1,
            onDismiss = { showQuickAddTableDialog = false },
            onSave = { label, zone, capacity, available ->
                viewModel.saveDiningTable(null, label, zone, capacity, available)
                tableLabel = label
                showQuickAddTableDialog = false
            }
        )
    }
}

@Composable
private fun SimpleOrderTopBar(
    orderType: OrderType,
    onOrderTypeChange: (OrderType) -> Unit,
    tableLabel: String,
    onOpenTablePicker: () -> Unit,
    deliverySummary: String,
    onOpenDeliveryInfo: () -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    categories: List<MenuCategoryRecord>,
    selectedCategoryCode: String?,
    onCategoryChange: (String?) -> Unit,
    isOnline: Boolean,
    pendingSyncCount: Int,
    hasPrinter: Boolean,
    onSetupPrinter: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Order Type (Dine-In / Takeaway / Delivery) + Tiny Online & Printer Icons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OrderType.entries.forEach { type ->
                val selected = orderType == type
                val shortLabel = when (type) {
                    OrderType.DINE_IN -> "Dine-In"
                    OrderType.TAKEAWAY -> "Takeaway"
                    OrderType.COD_DELIVERY -> "Delivery"
                }
                Surface(
                    onClick = { onOrderTypeChange(type) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) SmokedAmber else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (selected) SmokedAmber else EmberBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("staff_order_type_${type.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) CharcoalDeep else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            IconButton(
                onClick = onSetupPrinter,
                modifier = Modifier
                    .size(42.dp)
                    .testTag("staff_pos_bt_printer_btn")
            ) {
                Icon(
                    imageVector = if (!isOnline) Icons.Filled.CloudOff else Icons.Filled.Bluetooth,
                    contentDescription = "Thermal Printer & Status",
                    tint = when {
                        !isOnline -> TandoorCopper
                        hasPrinter -> CorianderGreen
                        else -> SmokedAmber
                    }
                )
            }
        }

        // Row 2: Tappable Table Pill (or Delivery Pill) + Compact Search Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (orderType == OrderType.DINE_IN) {
                Surface(
                    onClick = onOpenTablePicker,
                    shape = RoundedCornerShape(12.dp),
                    color = TandoorCopper.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, SmokedAmber),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("staff_table_picker_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "$tableLabel ▾",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SmokedAmber,
                            maxLines = 1
                        )
                    }
                }
            } else if (orderType == OrderType.COD_DELIVERY) {
                Surface(
                    onClick = onOpenDeliveryInfo,
                    shape = RoundedCornerShape(12.dp),
                    color = TandoorCopper.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, SmokedAmber),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("staff_delivery_info_btn")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = deliverySummary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SmokedAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search dish...", maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("staff_menu_search_input")
            )
        }

        // Row 3: Single-line Horizontal Category Strip
        androidx.compose.foundation.lazy.LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                FilterChip(
                    selected = selectedCategoryCode == null,
                    onClick = { onCategoryChange(null) },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SmokedAmber,
                        selectedLabelColor = CharcoalDeep
                    )
                )
            }
            items(categories, key = { it.id }) { cat ->
                FilterChip(
                    selected = selectedCategoryCode.equals(cat.code, ignoreCase = true),
                    onClick = { onCategoryChange(cat.code) },
                    label = { Text(cat.displayLabel) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SmokedAmber,
                        selectedLabelColor = CharcoalDeep
                    )
                )
            }
            if (pendingSyncCount > 0) {
                item {
                    StatusPill(label = "$pendingSyncCount offline", color = TandoorCopper)
                }
            }
        }
    }
}

/**
 * Super-simple 1-tap dish card:
 * - Tapping any variety tile adds +1 immediately (no 2-step select-then-add!)
 * - Active varieties highlight with inline `- qty +` buttons right on the tile.
 */
@Composable
internal fun SimpleQuickDishCard(
    dish: MenuItem,
    quantities: Map<String, Int>,
    onIncrement: (String) -> Unit,
    onDecrement: (String) -> Unit
) {
    val varieties = remember(dish.id, dish.varietiesDetail, dish.pricePkr) { dish.parsedVarieties() }
    val dishTotalQty = varieties.sumOf { quantities[cartItemKey(dish.id, it.label)] ?: 0 }

    SmokedCard(
        borderColor = if (dishTotalQty > 0) SmokedAmber else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (varieties.size == 1) {
                val v = varieties.first()
                val key = cartItemKey(dish.id, v.label)
                val qty = quantities[key] ?: 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dish.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(formatPkr(v.pricePkr), style = MonoPriceStyle, color = SmokedAmber)
                    }
                    if (qty == 0) {
                        Button(
                            onClick = { onIncrement(key) },
                            colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("staff_pos_inc_${dish.id}")
                        ) {
                            Text("+ Add", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { onDecrement(key) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("staff_pos_dec_${dish.id}")
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Remove", tint = SmokedAmber)
                            }
                            Text("$qty", style = MonoPriceStyle, fontWeight = FontWeight.Bold)
                            IconButton(
                                onClick = { onIncrement(key) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("staff_pos_inc_${dish.id}")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Add", tint = CorianderGreen)
                            }
                        }
                    }
                }
            } else {
                // Multi-variety dish: Name header + clean 2-column 1-tap tiles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dish.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (dishTotalQty > 0) {
                        StatusPill(label = "$dishTotalQty added", color = CorianderGreen)
                    }
                }

                varieties.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        pair.forEachIndexed { colIdx, variety ->
                            val vKey = cartItemKey(dish.id, variety.label)
                            val vQty = quantities[vKey] ?: 0
                            Surface(
                                onClick = { onIncrement(vKey) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (vQty > 0) SmokedAmber.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    width = if (vQty > 0) 1.5.dp else 1.dp,
                                    color = if (vQty > 0) SmokedAmber else EmberBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(if (colIdx == 0) "staff_pos_inc_${dish.id}" else "staff_pos_v_${dish.id}_${variety.label}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = variety.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = formatPkr(variety.pricePkr),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SmokedAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (vQty > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onDecrement(vKey) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Filled.Remove, contentDescription = "Less", tint = SmokedAmber, modifier = Modifier.size(16.dp))
                                            }
                                            Text(
                                                text = "$vQty",
                                                style = MonoPriceStyle,
                                                color = CorianderGreen,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = "Add ${variety.label}",
                                            tint = CorianderGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleTicketLineRow(
    line: CartLine,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, EmberBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = line.displayNameWithVariety(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatPkr(line.lineTotalPkr),
                    style = MonoPriceStyle,
                    color = SmokedAmber
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecrement, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.Remove, contentDescription = "Decrease", tint = SmokedAmber)
                }
                Text("${line.quantity}", style = MonoPriceStyle)
                IconButton(onClick = onIncrement, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.Add, contentDescription = "Increase", tint = CorianderGreen)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SimpleTablePickerDialog(
    tables: List<DiningTable>,
    selectedTable: String,
    canAddTable: Boolean,
    onSelect: (String) -> Unit,
    onAddTable: () -> Unit,
    onDismiss: () -> Unit
) {
    var zoneFilter by remember { mutableStateOf<SeatingZone?>(null) }
    val filtered = remember(tables, zoneFilter) {
        if (zoneFilter == null) tables else tables.filter { it.zone == zoneFilter?.name }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Table (${tables.size})")
                if (canAddTable) {
                    TextButton(
                        onClick = onAddTable,
                        modifier = Modifier.testTag("pos_quick_add_table_btn")
                    ) {
                        Text("+ Add", color = SmokedAmber)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = zoneFilter == null,
                            onClick = { zoneFilter = null },
                            label = { Text("All") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SmokedAmber, selectedLabelColor = CharcoalDeep)
                        )
                    }
                    items(SeatingZone.entries) { z ->
                        FilterChip(
                            selected = zoneFilter == z,
                            onClick = { zoneFilter = z },
                            label = { Text(z.displayLabel.substringBefore(" ")) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SmokedAmber, selectedLabelColor = CharcoalDeep)
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filtered.forEach { tbl ->
                        val isSel = selectedTable == tbl.label
                        Surface(
                            onClick = { onSelect(tbl.label) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) SmokedAmber else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (isSel) SmokedAmber else EmberBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = tbl.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) CharcoalDeep else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${tbl.capacity}p",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSel) CharcoalDeep.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = SmokedAmber) }
        }
    )
}

@Composable
private fun StaffSyncStatusBanner(
    isOnline: Boolean,
    pendingSyncCount: Int,
    printerLabel: String? = null,
    onSetupPrinter: (() -> Unit)? = null
) {
    val accent = when {
        !isOnline -> TandoorCopper
        pendingSyncCount > 0 -> SmokedAmber
        else -> CorianderGreen
    }
    val icon = when {
        !isOnline -> Icons.Filled.CloudOff
        pendingSyncCount > 0 -> Icons.Filled.Sync
        else -> Icons.Filled.CloudDone
    }
    val title = when {
        !isOnline -> "Offline Mode · Saving Locally"
        pendingSyncCount > 0 -> "Syncing $pendingSyncCount Offline Order(s)..."
        else -> "Online · Kitchen Synced"
    }
    val subtitle = when {
        !isOnline -> "KOT & Bills print offline via Bluetooth or PDF."
        pendingSyncCount > 0 -> "Queued offline orders are uploading automatically."
        else -> if (!printerLabel.isNullOrBlank()) "Printer: $printerLabel" else "Live sync across Staff, Kitchen & Owner."
    }

    SmokedCard(borderColor = accent.copy(alpha = 0.7f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = title, tint = accent, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = accent)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (pendingSyncCount > 0) {
                StatusPill(label = "$pendingSyncCount QUEUED", color = TandoorCopper)
            }
            if (onSetupPrinter != null) {
                IconButton(
                    onClick = onSetupPrinter,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bluetooth,
                        contentDescription = "Setup Bluetooth Thermal Printer",
                        tint = if (!printerLabel.isNullOrBlank()) CorianderGreen else SmokedAmber
                    )
                }
            }
        }
    }
}

/**
 * Kitchen Display (KOT): STRICTLY displays order preparation details ONLY.
 * No prices, no totals, no discounts, and no customer phone/billing address are shown here.
 */
@Composable
fun KitchenDisplayTab(viewModel: RestaurantViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allOrders by viewModel.allOrders.collectAsStateWithLifecycle()
    val pendingSyncIds by viewModel.pendingSyncOrderIds.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedThermalPrinter.collectAsStateWithLifecycle()
    var showPrinterDialog by remember { mutableStateOf(false) }

    val kitchenOrders = remember(allOrders) {
        allOrders.filter {
            it.status == OrderStatus.PLACED.name ||
                it.status == OrderStatus.CONFIRMED.name ||
                it.status == OrderStatus.GRILLING.name ||
                it.status == OrderStatus.READY.name
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StaffSyncStatusBanner(
                isOnline = isOnline,
                pendingSyncCount = pendingSyncIds.size,
                printerLabel = savedPrinter?.name,
                onSetupPrinter = { showPrinterDialog = true }
            )
        }
        item {
            SectionHeader(
                title = "Kitchen Display (KOT Only)",
                subtitle = "${kitchenOrders.size} active tickets · Works Online & Offline · Bluetooth & Wi-Fi KOT"
            )
        }

        if (kitchenOrders.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.LocalFireDepartment,
                    title = "Kitchen queue is clear",
                    subtitle = "Orders taken by staff (online or offline) or placed by customers appear here with item varieties, quantities, and notes only."
                )
            }
        } else {
            items(kitchenOrders, key = { it.id }) { order ->
                KitchenTicketCard(
                    order = order,
                    isPendingSync = order.id in pendingSyncIds,
                    onStartGrilling = { viewModel.advanceOrderStatus(order, OrderStatus.GRILLING) },
                    onMarkReady = { viewModel.advanceOrderStatus(order, OrderStatus.READY) },
                    onPrintKot = {
                        OrderPrintService.printKitchenTicket(context, order).onFailure {
                            viewModel.showMessage(it.message ?: "Unable to print KOT")
                        }
                    },
                    onPrintBtKot = {
                        val printer = savedPrinter
                        if (printer == null) {
                            showPrinterDialog = true
                        } else {
                            scope.launch {
                                BluetoothThermalPrinterService.printKitchenTicket(context, order, printer)
                                    .onSuccess { viewModel.showMessage("Printed KOT ${order.orderNumber} on ${printer.name}") }
                                    .onFailure { viewModel.showMessage(it.message ?: "Bluetooth print failed") }
                            }
                        }
                    }
                )
            }
        }
    }

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onDismiss = { showPrinterDialog = false },
            onSavePrinter = {
                viewModel.updateThermalPrinter(it)
                showPrinterDialog = false
            },
            onMessage = { viewModel.showMessage(it) }
        )
    }
}

@Composable
private fun KitchenTicketCard(
    order: OrderRecord,
    isPendingSync: Boolean,
    onStartGrilling: () -> Unit,
    onMarkReady: () -> Unit,
    onPrintKot: () -> Unit,
    onPrintBtKot: () -> Unit = {}
) {
    val status = OrderStatus.fromRaw(order.status)
    val orderType = OrderType.fromRaw(order.orderType)
    val lineItems = remember(order.itemsDetail, order.itemsSummary) { order.parsedLineItems() }
    val borderAccent = when (status) {
        OrderStatus.GRILLING -> TandoorCopper
        OrderStatus.READY -> CorianderGreen
        else -> SmokedAmber
    }

    SmokedCard(borderColor = borderAccent) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.orderNumber,
                        style = MonoMetricStyle,
                        color = SmokedAmber
                    )
                    val typeLine = if (order.tableLabel.isNotBlank()) {
                        "${orderType.displayLabel} · ${order.tableLabel}"
                    } else {
                        orderType.displayLabel
                    }
                    Text(
                        text = "$typeLine · ${formatTimestampShort(order.createdAt)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isPendingSync) {
                        StatusPill(label = "PENDING SYNC", color = TandoorCopper)
                    }
                    StatusPill(label = status.displayLabel, color = borderAccent)
                }
            }

            if (order.handledByStaffId.isNotBlank()) {
                Text(
                    text = "Staff ID: ${order.handledByStaffId} · ${order.itemCount} total items",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = EmberBorder)

            // Itemized Dishes — Quantities & Dish/Variety Names ONLY (zero prices!)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lineItems.forEach { line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(SmokedAmber.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${line.qty}x",
                                style = MonoPriceStyle,
                                color = SmokedAmber
                            )
                        }
                        Text(
                            text = line.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (order.notes.isNotBlank()) {
                Surface(
                    color = TandoorCopper.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Kitchen Note: ${order.notes}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SmokedAmber,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (status) {
                    OrderStatus.PLACED, OrderStatus.CONFIRMED -> {
                        Button(
                            onClick = onStartGrilling,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kot_start_grill_${order.id}"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = TandoorCopper, contentColor = CharcoalDeep)
                        ) {
                            Text("Start Grilling", fontWeight = FontWeight.Bold)
                        }
                    }
                    OrderStatus.GRILLING -> {
                        Button(
                            onClick = onMarkReady,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("kot_mark_ready_${order.id}"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CorianderGreen, contentColor = CharcoalDeep)
                        ) {
                            Text("Mark Ready", fontWeight = FontWeight.Bold)
                        }
                    }
                    else -> {
                        StatusPill(label = "Ready for Pickup / Serve", color = CorianderGreen)
                        Spacer(Modifier.weight(1f))
                    }
                }

                OutlinedButton(
                    onClick = onPrintKot,
                    border = BorderStroke(1.dp, SmokedAmber),
                    modifier = Modifier.testTag("kot_print_btn_${order.id}")
                ) {
                    Icon(Icons.Filled.Print, contentDescription = "Print KOT ${order.orderNumber}", tint = SmokedAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("KOT", color = SmokedAmber)
                }
                IconButton(
                    onClick = onPrintBtKot,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("kot_bt_print_btn_${order.id}")
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = "Bluetooth Thermal KOT", tint = CorianderGreen)
                }
            }
        }
    }
}
