package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.ui.theme.TandoorCopper
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.ExpensePaymentStatus
import com.example.data.OfflinePosVault
import com.example.data.OfflineStaffSession
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.RestaurantConfig
import com.example.data.cartItemKey
import com.example.data.computeOrderBilling
import com.example.data.currentMonthKey
import com.example.data.encodeOrderLines
import com.example.data.formatPkr
import com.example.data.parsedVarieties
import com.example.data.resolveCartLines
import com.example.data.todayDateKey
import com.example.services.BluetoothThermalPrinterService
import com.example.services.EndDayWhatsAppService
import com.example.services.FinancialReportService
import com.example.services.OrderPrintService
import com.example.services.ReportPeriod
import com.example.ui.components.BluetoothPrinterDialog
import com.example.ui.components.EndDayClosingCard
import com.example.ui.components.EndDayClosingDialog
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

/**
 * 100% Zero-Internet Offline Staff POS, Kitchen Queue & Offline Reports Workspace.
 * Accessible directly from the Public screen when there is no internet connection at all:
 * - Unlocks via cached SHA-256 Staff ID + Passcode (OfflinePosVault)
 * - Takes Dine-In (25 tables), Takeaway & COD orders with 4 varieties per dish + Counter Discount
 * - Prints KOTs, Customer Bills & Daily/Monthly Vendor Reports offline via Bluetooth 58mm/80mm Thermal
 *   OR Android Wi-Fi/USB System Print & PDF/Excel
 * - Auto-syncs all offline orders & expenses to Firestore once staff signs in online.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineStaffPosScreen(
    onBack: () -> Unit,
    onSignInOnlineToSync: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var session by remember { mutableStateOf<OfflineStaffSession?>(null) }
    var savedPrinter by remember { mutableStateOf(OfflinePosVault.loadPrinterPreference(context)) }
    var showPrinterDialog by remember { mutableStateOf(false) }

    val menuItems = remember { OfflinePosVault.loadCachedMenuItems(context) }
    val diningTables = remember { OfflinePosVault.loadCachedDiningTables(context) }
    val categories = remember { OfflinePosVault.loadCachedCategories(context) }
    val cachedConfig = remember { OfflinePosVault.loadCachedConfig(context) }

    var queuedOrders by remember { mutableStateOf(OfflinePosVault.loadQueuedOfflineOrders(context)) }
    var queuedExpenses by remember { mutableStateOf(OfflinePosVault.loadQueuedOfflineExpenses(context)) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }

    fun showToast(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onSavePrinter = {
                OfflinePosVault.savePrinterPreference(context, it)
                savedPrinter = it
            },
            onMessage = { showToast(it) },
            onDismiss = { showPrinterDialog = false }
        )
    }

    if (showAddExpenseDialog) {
        OfflineAddExpenseDialog(
            onSave = { title, cat, amount, vName, vPhone, inv, payMethod, payDesc, payStatus, notes ->
                val exp = ExpenseEntry(
                    id = "offexp_${UUID.randomUUID().toString().take(12)}",
                    title = title,
                    category = cat.name,
                    amountPkr = amount,
                    vendorName = vName,
                    vendorPhone = vPhone,
                    invoiceNumber = inv,
                    paymentMethod = payMethod.name,
                    paymentDescription = payDesc,
                    paymentStatus = payStatus.name,
                    dateKey = todayDateKey(),
                    monthKey = currentMonthKey(),
                    notes = notes,
                    recordedByUid = session?.staffId ?: "OFFLINE_STAFF",
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
                OfflinePosVault.enqueueOfflineExpense(context, exp)
                queuedExpenses = OfflinePosVault.loadQueuedOfflineExpenses(context)
                showAddExpenseDialog = false
                showToast("Saved offline daily expense (${formatPkr(amount)} · ${payMethod.displayLabel})!")
            },
            onDismiss = { showAddExpenseDialog = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (session == null) "Offline Staff POS Unlock" else "Offline POS · ${session!!.staffId}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Zero-Internet Mode · Auto-Syncs Later (${queuedOrders.size} ord)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("offline_pos_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showPrinterDialog = true },
                        modifier = Modifier.testTag("offline_pos_printer_btn")
                    ) {
                        Icon(
                            Icons.Default.Bluetooth,
                            contentDescription = "Setup Bluetooth Thermal Printer",
                            tint = if (savedPrinter != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(onClick = onSignInOnlineToSync) {
                        Text("Sync Online")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (session == null) {
            OfflineStaffUnlockView(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                onUnlocked = { unlocked ->
                    session = unlocked
                    showToast("Offline POS unlocked for ${unlocked.fullName} (${unlocked.roleTier.displayLabel})!")
                },
                onError = { showToast(it) }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                val canViewOfflineReports = session!!.roleTier == com.example.data.UserRoleTier.OWNER ||
                    session!!.roleTier == com.example.data.UserRoleTier.MANAGER
                val effectiveSelectedTab = if (!canViewOfflineReports && selectedTab >= 2) 0 else selectedTab
                TabRow(selectedTabIndex = effectiveSelectedTab) {
                    Tab(
                        selected = effectiveSelectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Take Order") },
                        modifier = Modifier.testTag("offline_tab_pos")
                    )
                    Tab(
                        selected = effectiveSelectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Kitchen (${queuedOrders.size})") },
                        modifier = Modifier.testTag("offline_tab_kitchen")
                    )
                    if (canViewOfflineReports) {
                        Tab(
                            selected = effectiveSelectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("Reports & Expenses") },
                            modifier = Modifier.testTag("offline_tab_reports")
                        )
                    }
                }

                when (effectiveSelectedTab) {
                    0 -> OfflineTakeOrderTab(
                        menuItems = menuItems,
                        diningTables = diningTables,
                        categories = categories,
                        config = cachedConfig,
                        staffId = session!!.staffId,
                        onCreateOrder = { newOrder ->
                            OfflinePosVault.enqueueOfflineOrder(context, newOrder)
                            queuedOrders = OfflinePosVault.loadQueuedOfflineOrders(context)
                            showToast("Offline Order ${newOrder.orderNumber} saved! Ready to print.")
                            val printer = savedPrinter
                            if (printer != null && printer.autoPrintKot) {
                                scope.launch {
                                    BluetoothThermalPrinterService.printKitchenTicket(context, newOrder, printer)
                                        .onSuccess { showToast("Auto-printed KOT on ${printer.name}!") }
                                        .onFailure { e -> showToast(e.message ?: "Thermal auto-print failed.") }
                                }
                            }
                            selectedTab = 1
                        }
                    )
                    1 -> OfflineKitchenQueueTab(
                        orders = queuedOrders,
                        savedPrinter = savedPrinter,
                        onAdvanceStatus = { ord, next ->
                            OfflinePosVault.updateQueuedOfflineOrderStatus(context, ord.id, next, session!!.staffId)
                            queuedOrders = OfflinePosVault.loadQueuedOfflineOrders(context)
                            showToast("${ord.orderNumber} -> ${next.displayLabel} (Offline)")
                        },
                        onThermalPrintKot = { ord ->
                            val pr = savedPrinter
                            if (pr == null) {
                                showPrinterDialog = true
                                showToast("Select a paired Bluetooth thermal printer first.")
                            } else {
                                scope.launch {
                                    BluetoothThermalPrinterService.printKitchenTicket(context, ord, pr)
                                        .onSuccess { showToast("Thermal KOT printed for ${ord.orderNumber}!") }
                                        .onFailure { showToast(it.message ?: "Bluetooth KOT print failed.") }
                                }
                            }
                        },
                        onThermalPrintBill = { ord ->
                            val pr = savedPrinter
                            if (pr == null) {
                                showPrinterDialog = true
                                showToast("Select a paired Bluetooth thermal printer first.")
                            } else {
                                scope.launch {
                                    BluetoothThermalPrinterService.printCustomerBill(context, ord, pr)
                                        .onSuccess { showToast("Thermal Bill printed for ${ord.orderNumber}!") }
                                        .onFailure { showToast(it.message ?: "Bluetooth Bill print failed.") }
                                }
                            }
                        },
                        onSystemPrintKot = { ord ->
                            OrderPrintService.printKitchenTicket(context, ord)
                                .onFailure { showToast(it.message ?: "System KOT print failed.") }
                        },
                        onSystemPrintBill = { ord ->
                            OrderPrintService.printCustomerBill(context, ord)
                                .onFailure { showToast(it.message ?: "System Bill print failed.") }
                        }
                    )
                    else -> OfflineReportsTab(
                        orders = queuedOrders,
                        expenses = queuedExpenses,
                        savedPrinter = savedPrinter,
                        onOpenAddExpense = { showAddExpenseDialog = true },
                        onSetupPrinter = { showPrinterDialog = true },
                        onMessage = { showToast(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineStaffUnlockView(
    modifier: Modifier,
    onUnlocked: (OfflineStaffSession) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    var staffId by remember { mutableStateOf("") }
    var passcode by remember { mutableStateOf("") }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(12.dp))
        Icon(
            Icons.Default.CloudOff,
            contentDescription = "Offline Mode",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Text("Zero-Internet Staff Counter POS", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Take Dine-In/Takeaway orders, manage the Kitchen Queue, log Vendor Expenses, and print KOTs, Bills & Reports via Bluetooth Thermal or Wi-Fi/PDF with NO internet connection.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = staffId,
                    onValueChange = { staffId = it.take(32) },
                    label = { Text("Staff / Manager ID (e.g., OS-101)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_staff_id_input")
                )
                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it.take(32) },
                    label = { Text("Staff Passcode") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_staff_pass_input")
                )
                Button(
                    onClick = {
                        OfflinePosVault.verifyOfflineStaffLogin(context, staffId, passcode)
                            .onSuccess(onUnlocked)
                            .onFailure { onError(it.message ?: "Offline unlock failed.") }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("offline_staff_unlock_btn")
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock Offline POS", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfflineTakeOrderTab(
    menuItems: List<com.example.data.MenuItem>,
    diningTables: List<com.example.data.DiningTable>,
    categories: List<com.example.data.MenuCategoryRecord>,
    config: RestaurantConfig,
    staffId: String,
    onCreateOrder: (OrderRecord) -> Unit
) {
    var orderType by remember { mutableStateOf(OrderType.DINE_IN) }
    var selectedTable by remember { mutableStateOf(diningTables.firstOrNull()?.label ?: "Table 1") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var discountPercentInput by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    var cartQtys by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var showTablePicker by remember { mutableStateOf(false) }
    var showOptionsDialog by remember { mutableStateOf(false) }

    val filteredDishes = remember(menuItems, selectedCategory, searchQuery) {
        menuItems.filter { dish ->
            dish.available &&
                (selectedCategory == "ALL" || dish.category == selectedCategory) &&
                (searchQuery.isBlank() ||
                    dish.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    dish.varietiesDetail.contains(searchQuery.trim(), ignoreCase = true))
        }
    }
    val cartLines = remember(menuItems, cartQtys) { resolveCartLines(menuItems, cartQtys) }
    val totalCount = cartLines.sumOf { it.quantity }
    val subtotal = cartLines.sumOf { it.unitPricePkr * it.quantity }
    val discPct = (discountPercentInput.toLongOrNull() ?: 0L).coerceIn(0L, 80L)
    val discountPkr = (subtotal * discPct) / 100L
    val billing = computeOrderBilling(
        subtotalPkr = subtotal,
        discountPkr = discountPkr,
        orderType = orderType,
        config = config
    )
    val total = billing.totalPkr

    fun submitOfflineOrder() {
        if (cartLines.isEmpty()) return
        val orderNum = "OS-OFF-${Random.nextInt(100, 999)}"
        val summary = cartLines.joinToString(", ") { "${it.quantity}x ${it.displayNameWithVariety()}" }
        val ord = OrderRecord(
            id = "offord_${UUID.randomUUID().toString().take(12)}",
            orderNumber = orderNum,
            userId = "offline_$staffId",
            orderType = orderType.name,
            tableLabel = if (orderType == OrderType.DINE_IN) selectedTable else "",
            customerName = customerName.trim().ifBlank {
                if (orderType == OrderType.DINE_IN) "Dine-In ($selectedTable)" else "Walk-In Guest"
            },
            itemsSummary = summary,
            itemsDetail = encodeOrderLines(cartLines),
            itemCount = totalCount.toLong(),
            subtotalPkr = subtotal,
            discountPkr = discountPkr,
            discountLabel = if (discountPkr > 0L) "Counter $discPct% Off" else "",
            deliveryFeePkr = billing.deliveryFeePkr,
            serviceChargePercent = billing.serviceChargePercent,
            serviceChargePkr = billing.serviceChargePkr,
            taxLabel = billing.taxLabel,
            taxPercent = billing.taxPercent,
            taxPkr = billing.taxPkr,
            totalPkr = total,
            paymentMethod = if (orderType == OrderType.COD_DELIVERY) "COD" else "CASH_COUNTER",
            status = OrderStatus.GRILLING.name,
            handledByStaffId = staffId,
            notes = notes.trim(),
            dateKey = todayDateKey(),
            monthKey = currentMonthKey(),
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        cartQtys = emptyMap()
        notes = ""
        customerName = ""
        discountPercentInput = "0"
        onCreateOrder(ord)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Ultra-compact top bar: Order Type + Table Pill + Search + Category Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OrderType.entries.forEach { t ->
                    val isSel = orderType == t
                    val label = when (t) {
                        OrderType.DINE_IN -> "Dine-In"
                        OrderType.TAKEAWAY -> "Takeaway"
                        OrderType.COD_DELIVERY -> "Delivery"
                    }
                    Surface(
                        onClick = { orderType = t },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) SmokedAmber else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, if (isSel) SmokedAmber else EmberBorder),
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isSel) CharcoalDeep else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (orderType == OrderType.DINE_IN) {
                    Surface(
                        onClick = { showTablePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        color = TandoorCopper.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, SmokedAmber),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text("$selectedTable ▾", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = SmokedAmber)
                        }
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search dish...", maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == "ALL",
                    onClick = { selectedCategory = "ALL" },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SmokedAmber, selectedLabelColor = CharcoalDeep)
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.code,
                        onClick = { selectedCategory = cat.code },
                        label = { Text(cat.displayLabel) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SmokedAmber, selectedLabelColor = CharcoalDeep)
                    )
                }
            }
        }

        // Instant 1-Tap Menu List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredDishes, key = { it.id }) { dish ->
                SimpleQuickDishCard(
                    dish = dish,
                    quantities = cartQtys,
                    onIncrement = { key ->
                        cartQtys = cartQtys.toMutableMap().apply { put(key, (get(key) ?: 0) + 1) }
                    },
                    onDecrement = { key ->
                        cartQtys = cartQtys.toMutableMap().apply {
                            val next = (get(key) ?: 0) - 1
                            if (next <= 0) remove(key) else put(key, next)
                        }
                    }
                )
            }
        }

        // Sticky Bottom Checkout Bar (Always reachable in 1 tap!)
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
                    onClick = { showOptionsDialog = true },
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, EmberBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = if (totalCount == 0) {
                                if (orderType == OrderType.DINE_IN) "$selectedTable · Tap dishes" else "${orderType.displayLabel} · Tap dishes"
                            } else {
                                "$totalCount items · ${if (orderType == OrderType.DINE_IN) selectedTable else orderType.displayLabel}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = SmokedAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(formatPkr(total), style = MonoPriceStyle)
                            Text(
                                text = if (notes.isNotBlank() || discPct > 0L) "· Notes ✓" else "· Notes/Disc",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Button(
                    onClick = { submitOfflineOrder() },
                    enabled = cartLines.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("offline_send_kitchen_btn")
                ) {
                    Icon(Icons.Default.Restaurant, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save & KOT", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showTablePicker) {
        SimpleTablePickerDialog(
            tables = diningTables,
            selectedTable = selectedTable,
            canAddTable = false,
            onSelect = {
                selectedTable = it
                showTablePicker = false
            },
            onAddTable = {},
            onDismiss = { showTablePicker = false }
        )
    }

    if (showOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showOptionsDialog = false },
            title = { Text("Order Notes & Discount") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(240) },
                        label = { Text("Kitchen Notes (Spice, No Onion, etc.)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { customerName = it.take(60) },
                            label = { Text("Guest Name (Opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = discountPercentInput,
                            onValueChange = { discountPercentInput = it.filter(Char::isDigit).take(2) },
                            label = { Text("Disc %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    if (cartLines.isNotEmpty()) {
                        HorizontalDivider(color = EmberBorder)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                            Text(formatPkr(subtotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        }
                        if (discountPkr > 0L) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Discount ($discPct%)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                                Text("-${formatPkr(discountPkr)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                        if (billing.serviceChargePkr > 0L) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Service Charge (${billing.serviceChargePercent}%)", style = MaterialTheme.typography.bodySmall)
                                Text("+${formatPkr(billing.serviceChargePkr)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (billing.deliveryFeePkr > 0L) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Delivery Charges", style = MaterialTheme.typography.bodySmall)
                                Text("+${formatPkr(billing.deliveryFeePkr)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (billing.taxPkr > 0L) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${billing.taxLabel.ifBlank { "Tax" }} (${billing.taxPercent}%)", style = MaterialTheme.typography.bodySmall)
                                Text("+${formatPkr(billing.taxPkr)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Grand Total", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(formatPkr(total), style = MonoPriceStyle, color = SmokedAmber)
                        }
                        TextButton(onClick = { cartQtys = emptyMap(); showOptionsDialog = false }) {
                            Text("Clear Order Items", color = TandoorCopper)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showOptionsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep)
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        )
    }
}

@Composable
private fun OfflineKitchenQueueTab(
    orders: List<OrderRecord>,
    savedPrinter: com.example.data.SavedThermalPrinter?,
    onAdvanceStatus: (OrderRecord, OrderStatus) -> Unit,
    onThermalPrintKot: (OrderRecord) -> Unit,
    onThermalPrintBill: (OrderRecord) -> Unit,
    onSystemPrintKot: (OrderRecord) -> Unit,
    onSystemPrintBill: (OrderRecord) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (orders.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Text(
                        "No offline orders in queue yet. Switch to Take Order to create orders offline and print KOTs or Customer Bills.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        } else {
            items(orders, key = { it.id }) { ord ->
                val status = OrderStatus.fromRaw(ord.status)
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${ord.orderNumber} · ${ord.tableLabel.ifBlank { OrderType.fromRaw(ord.orderType).displayLabel }}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(status.displayLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        Text(ord.itemsSummary, style = MaterialTheme.typography.bodySmall)
                        val chargeParts = buildList {
                            if (ord.serviceChargePkr > 0L) add("Svc: ${formatPkr(ord.serviceChargePkr)}")
                            if (ord.deliveryFeePkr > 0L) add("Deliv: ${formatPkr(ord.deliveryFeePkr)}")
                            if (ord.taxPkr > 0L) add("${ord.taxLabel.ifBlank { "Tax" }}: ${formatPkr(ord.taxPkr)}")
                        }.joinToString(" · ")
                        Text(
                            text = if (chargeParts.isNotBlank()) {
                                "Total: ${formatPkr(ord.totalPkr)} ($chargeParts) · Staff: ${ord.handledByStaffId}"
                            } else {
                                "Total: ${formatPkr(ord.totalPkr)}  ·  Staff: ${ord.handledByStaffId}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        // Status progression buttons
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (status == OrderStatus.GRILLING) {
                                Button(
                                    onClick = { onAdvanceStatus(ord, OrderStatus.READY) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Mark READY") }
                            }
                            if (status != OrderStatus.DELIVERED && status != OrderStatus.CANCELLED) {
                                Button(
                                    onClick = { onAdvanceStatus(ord, OrderStatus.DELIVERED) },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Mark Delivered") }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        // Dual Offline Print Row: Bluetooth Thermal + Wi-Fi/USB/PDF
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onThermalPrintKot(ord) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("BT KOT", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onThermalPrintBill(ord) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("BT Bill", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onSystemPrintKot(ord) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF KOT", style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = { onSystemPrintBill(ord) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF Bill", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (savedPrinter != null) {
                            Text(
                                "Thermal ready: ${savedPrinter.name} (${savedPrinter.paperWidthMm}mm)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineReportsTab(
    orders: List<OrderRecord>,
    expenses: List<ExpenseEntry>,
    savedPrinter: com.example.data.SavedThermalPrinter?,
    onOpenAddExpense: () -> Unit,
    onSetupPrinter: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf(ReportPeriod.DAILY) }
    var showEndDayDialog by remember { mutableStateOf(false) }
    val snapshot = remember(period, orders, expenses) {
        FinancialReportService.buildSnapshot(period, orders, expenses, emptyList())
    }
    val dailySnapshot = remember(orders, expenses) {
        FinancialReportService.buildSnapshot(ReportPeriod.DAILY, orders, expenses, emptyList())
    }
    val cachedOwnerWhatsApp = remember(showEndDayDialog) {
        OfflinePosVault.loadOwnerWhatsAppNumber(context)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            EndDayClosingCard(
                dailyReport = dailySnapshot,
                savedOwnerWhatsApp = cachedOwnerWhatsApp,
                onOpenEndDayDialog = { showEndDayDialog = true }
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.displayLabel) }
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Offline ${period.displayLabel} (${snapshot.periodKey})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Delivered Sales: ${formatPkr(snapshot.grossSalesPkr)} (${snapshot.deliveredOrderCount} orders)", style = MaterialTheme.typography.bodyMedium)
                    Text("Total Expenses: ${formatPkr(snapshot.totalExpensesPkr)} (${snapshot.filteredExpenses.size} entries)", style = MaterialTheme.typography.bodyMedium)
                    if (snapshot.totalVendorCreditPendingPkr > 0L) {
                        Text("Vendor Credit Pending: ${formatPkr(snapshot.totalVendorCreditPendingPkr)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text("Net Profit: ${formatPkr(snapshot.netProfitPkr)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (savedPrinter == null) {
                                    onSetupPrinter()
                                    onMessage("Select a Bluetooth thermal printer first.")
                                } else {
                                    scope.launch {
                                        BluetoothThermalPrinterService.printFinancialSummary(context, snapshot, savedPrinter)
                                            .onSuccess { onMessage("Printed thermal summary on ${savedPrinter.name}!") }
                                            .onFailure { onMessage(it.message ?: "Bluetooth report print failed.") }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Thermal Print")
                        }
                        OutlinedButton(
                            onClick = { FinancialReportService.printFinancialReport(context, snapshot) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Wi-Fi / PDF")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { FinancialReportService.shareReportFile(context, snapshot, isPdf = true) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share PDF")
                        }
                        OutlinedButton(
                            onClick = { FinancialReportService.shareReportFile(context, snapshot, isPdf = false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share Excel")
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onOpenAddExpense,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_add_expense_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Log Offline Daily Expense (with Vendor Details)")
            }
        }

        if (snapshot.filteredExpenses.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${period.displayLabel} Expenses (${snapshot.filteredExpenses.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        snapshot.filteredExpenses.forEach { exp ->
                            val methodLbl = com.example.data.VendorPaymentMethod.fromRaw(exp.paymentMethod).displayLabel
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${exp.title} — ${formatPkr(exp.amountPkr)} [$methodLbl · ${exp.paymentStatus}]",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (exp.vendorName.isNotBlank() || exp.vendorPhone.isNotBlank()) {
                                    Text(
                                        "Vendor: ${exp.vendorName}${if (exp.vendorPhone.isNotBlank()) " (${exp.vendorPhone})" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (exp.paymentDescription.isNotBlank()) {
                                    Text(
                                        "Payment: ${exp.paymentDescription}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        if (snapshot.vendorSummary.isNotEmpty()) {
            item {
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Vendor Summary (${snapshot.vendorSummary.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        snapshot.vendorSummary.forEach { v ->
                            Text(
                                "${v.vendorName}${if (v.vendorPhone.isNotBlank()) " (${v.vendorPhone})" else ""} — ${formatPkr(v.totalAmountPkr)}${if (v.paymentMethodsSummary.isNotBlank()) " · ${v.paymentMethodsSummary}" else ""}${if (v.creditPendingPkr > 0L) " [Credit: ${formatPkr(v.creditPendingPkr)}]" else ""}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEndDayDialog) {
        EndDayClosingDialog(
            dailyReport = dailySnapshot,
            initialOwnerWhatsApp = cachedOwnerWhatsApp,
            canEditOwnerConfigNumber = true,
            showCloseStoreToggle = false,
            defaultAutoPrint = false,
            onConfirmEndDay = { ownerPhone, _, alsoPrint, closingNote ->
                OfflinePosVault.saveOwnerWhatsAppNumber(context, ownerPhone)
                val reportMsg = EndDayWhatsAppService.buildEndOfDayWhatsAppReport(
                    snapshot = dailySnapshot,
                    todayOrders = orders,
                    closedByLabel = "Offline POS Desk",
                    closingNotes = closingNote
                )
                EndDayWhatsAppService.sendReportToOwnerWhatsApp(context, ownerPhone, reportMsg)
                    .onSuccess { onMessage("End Day report opened in Owner's WhatsApp!") }
                    .onFailure { onMessage(it.message ?: "Could not open WhatsApp.") }
                if (alsoPrint) {
                    FinancialReportService.printFinancialReport(context, dailySnapshot)
                }
                showEndDayDialog = false
            },
            onSharePdfReport = {
                showEndDayDialog = false
                FinancialReportService.shareReportFile(context, dailySnapshot, isPdf = true)
            },
            onDismiss = { showEndDayDialog = false }
        )
    }
}

@Composable
private fun OfflineAddExpenseDialog(
    onSave: (String, ExpenseCategory, Long, String, String, String, com.example.data.VendorPaymentMethod, String, ExpensePaymentStatus, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ExpenseCategory.INGREDIENTS) }
    var amount by remember { mutableStateOf("") }
    var vendorName by remember { mutableStateOf("") }
    var vendorPhone by remember { mutableStateOf("") }
    var invoiceNo by remember { mutableStateOf("") }
    var payMethod by remember { mutableStateOf(com.example.data.VendorPaymentMethod.CASH) }
    var payDescription by remember { mutableStateOf("") }
    var payStatus by remember { mutableStateOf(ExpensePaymentStatus.PAID) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Offline Daily Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter(Char::isDigit) },
                    label = { Text("Amount (PKR)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(com.example.data.VendorPaymentMethod.entries) { pm ->
                        FilterChip(selected = payMethod == pm, onClick = { payMethod = pm }, label = { Text(pm.displayLabel) })
                    }
                }
                OutlinedTextField(
                    value = payDescription,
                    onValueChange = { payDescription = it.take(240) },
                    label = { Text("Description of Payment to Vendor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ExpenseCategory.entries) { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.displayLabel) })
                    }
                }
                OutlinedTextField(value = vendorName, onValueChange = { vendorName = it }, label = { Text("Vendor / Supplier Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = vendorPhone, onValueChange = { vendorPhone = it }, label = { Text("Vendor Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = invoiceNo, onValueChange = { invoiceNo = it }, label = { Text("Invoice #") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExpensePaymentStatus.entries.forEach { st ->
                        FilterChip(selected = payStatus == st, onClick = { payStatus = st }, label = { Text(st.displayLabel) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amount.toLongOrNull() ?: 0L
                    if (title.trim().length >= 2 && amt > 0L) {
                        onSave(title.trim(), category, amt, vendorName.trim(), vendorPhone.trim(), invoiceNo.trim(), payMethod, payDescription.trim(), payStatus, notes.trim())
                    }
                }
            ) { Text("Save Offline") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
