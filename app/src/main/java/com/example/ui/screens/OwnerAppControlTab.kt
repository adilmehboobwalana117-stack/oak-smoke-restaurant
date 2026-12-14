package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.platform.LocalContext
import com.example.BuildConfig
import com.example.data.OrderType
import com.example.data.PrinterPaperSize
import com.example.data.RestaurantConfig
import com.example.data.UserRoleTier
import com.example.data.computeOrderBilling
import com.example.data.formatMinutesTo12Hour
import com.example.data.formatPkr
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import com.example.services.AppDownloadTarget
import com.example.services.AppLinkDomainState
import com.example.services.AppLinksHelper
import com.example.services.AppPwaQrService
import com.example.services.LaptopSoftwareService
import com.example.ui.components.AnimatedPrimaryButton
import com.example.ui.components.BluetoothPrinterDialog
import com.example.ui.components.LaptopSoftwarePreviewDialog
import com.example.ui.components.PwaDownloadAndQrModal
import com.example.ui.components.TimeOfDayPickerDialog
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.MonoPriceStyle
import com.example.ui.theme.SmokedAmber
import com.example.viewmodel.RestaurantViewModel

/**
 * Full Owner & Manager App Control Panel.
 * Every switch and numeric rule updates `restaurantConfig/oak_and_smoke` live across all installed devices.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerAppControlTab(viewModel: RestaurantViewModel) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val savedPrinter by viewModel.savedThermalPrinter.collectAsStateWithLifecycle()
    val printerPaperSize by viewModel.printerPaperSize.collectAsStateWithLifecycle()
    val menuItems by viewModel.menuItems.collectAsStateWithLifecycle()
    val menuCategories by viewModel.menuCategories.collectAsStateWithLifecycle()
    val diningTables by viewModel.diningTables.collectAsStateWithLifecycle()
    val queuedOrders by viewModel.queuedOfflineOrders.collectAsStateWithLifecycle()
    val queuedExpenses by viewModel.queuedOfflineExpenses.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val appLinkState = remember(context) { AppLinksHelper.getDomainVerificationState(context) }
    val isOwnerRole = effectiveRole == UserRoleTier.OWNER
    val cfg = config ?: RestaurantConfig()

    var storeOpen by remember { mutableStateOf(cfg.storeOpen) }
    var storeNoticeBanner by remember { mutableStateOf(cfg.storeNoticeBanner) }
    var codDeliveryEnabled by remember { mutableStateOf(cfg.codDeliveryEnabled) }
    var tableQrOrderingEnabled by remember { mutableStateOf(cfg.tableQrOrderingEnabled) }
    var takeawayEnabled by remember { mutableStateOf(cfg.takeawayEnabled) }
    var reservationsEnabled by remember { mutableStateOf(cfg.reservationsEnabled) }
    var deliveryFeeEnabled by remember { mutableStateOf(cfg.deliveryFeeEnabled) }
    var deliveryFeeInput by remember { mutableStateOf(cfg.deliveryFeePkr.toString()) }
    var freeDeliveryInput by remember { mutableStateOf(cfg.freeDeliveryThresholdPkr.toString()) }
    var minOrderInput by remember { mutableStateOf(cfg.minOrderPkr.toString()) }
    var taxLabelInput by remember { mutableStateOf(cfg.taxLabel.ifBlank { "GST" }) }
    var dineInTaxEnabled by remember { mutableStateOf(cfg.dineInTaxEnabled) }
    var dineInTaxInput by remember { mutableStateOf(cfg.dineInTaxPercent.toString()) }
    var dineInServiceChargeEnabled by remember { mutableStateOf(cfg.dineInServiceChargeEnabled) }
    var serviceChargeInput by remember { mutableStateOf(cfg.serviceChargePercent.toString()) }
    var deliveryTaxEnabled by remember { mutableStateOf(cfg.deliveryTaxEnabled) }
    var deliveryTaxInput by remember { mutableStateOf(cfg.deliveryTaxPercent.toString()) }
    var takeawayTaxEnabled by remember { mutableStateOf(cfg.takeawayTaxEnabled) }
    var takeawayTaxInput by remember { mutableStateOf(cfg.takeawayTaxPercent.toString()) }
    var alarmEnabled by remember { mutableStateOf(cfg.incomingOrderAlarmEnabled) }
    var alarmSecondsInput by remember { mutableStateOf(cfg.incomingOrderAlarmSeconds.toString()) }
    var autoPrintDaily by remember { mutableStateOf(cfg.autoPrintDailyReport) }
    var publicUrlInput by remember { mutableStateOf(cfg.publicDownloadUrl) }
    var restaurantPhoneInput by remember {
        mutableStateOf(cfg.restaurantPhoneNumber.ifBlank { RestaurantConfig.DEFAULT_RESTAURANT_PHONE_NUMBER })
    }
    var ownerWhatsAppInput by remember {
        mutableStateOf(cfg.ownerWhatsAppNumber.ifBlank { RestaurantConfig.DEFAULT_OWNER_WHATSAPP_NUMBER })
    }
    var latestVersionCodeInput by remember { mutableStateOf(cfg.latestAppVersionCode.toString()) }
    var minSupportedVersionCodeInput by remember { mutableStateOf(cfg.minSupportedVersionCode.toString()) }
    var latestVersionNameInput by remember { mutableStateOf(cfg.latestAppVersionName) }
    var updateReleaseNotesInput by remember { mutableStateOf(cfg.updateReleaseNotes) }
    var forceUpdateRequired by remember { mutableStateOf(cfg.forceUpdateRequired) }
    var restaurantOpenMinutes by remember { mutableLongStateOf(cfg.restaurantOpenMinutes) }
    var restaurantCloseMinutes by remember { mutableLongStateOf(cfg.restaurantCloseMinutes) }
    var deliveryStartMinutes by remember { mutableLongStateOf(cfg.deliveryStartMinutes) }
    var deliveryEndMinutes by remember { mutableLongStateOf(cfg.deliveryEndMinutes) }
    var deliveryTimeEnforced by remember { mutableStateOf(cfg.deliveryTimeEnforced) }
    var staffAutoLockEnabled by remember { mutableStateOf(cfg.staffAutoLockEnabled) }
    var staffAutoLockGraceMinutes by remember { mutableLongStateOf(cfg.staffAutoLockGraceMinutes) }
    var staffRequireOwnerTimePermission by remember { mutableStateOf(cfg.staffRequireOwnerTimePermission) }
    var activeTimePickerField by remember { mutableStateOf<String?>(null) }
    var showPrinterDialog by remember { mutableStateOf(false) }
    var showLaptopQrModal by remember { mutableStateOf(false) }
    var laptopPreviewHtml by remember { mutableStateOf<String?>(null) }
    var pendingLaptopExportHtml by remember { mutableStateOf<String?>(null) }

    fun buildLatestLaptopHtml(): String? {
        return LaptopSoftwareService.buildPersonalizedLaptopHtml(
            context = context,
            menuItems = menuItems,
            categories = menuCategories,
            tables = diningTables,
            config = cfg,
            paperSize = printerPaperSize
        ).onFailure {
            viewModel.showMessage("Could not prepare Laptop Software file: ${it.localizedMessage ?: "error"}")
        }.getOrNull()
    }

    val saveLaptopFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val htmlToSave = pendingLaptopExportHtml ?: buildLatestLaptopHtml()
        pendingLaptopExportHtml = null
        if (uri == null || htmlToSave == null) return@rememberLauncherForActivityResult
        runCatching {
            val out = context.contentResolver.openOutputStream(uri)
                ?: error("Unable to open destination file.")
            LaptopSoftwareService.writeToOutputStream(htmlToSave, out).getOrThrow()
        }.onSuccess {
            viewModel.showMessage("Saved ${LaptopSoftwareService.EXPORT_FILE_NAME}! Copy or send it to your laptop and double-click to open.")
        }.onFailure {
            viewModel.showMessage("Could not save Laptop Software file: ${it.localizedMessage ?: "error"}")
        }
    }

    LaunchedEffect(config) {
        val latest = config ?: return@LaunchedEffect
        storeOpen = latest.storeOpen
        storeNoticeBanner = latest.storeNoticeBanner
        codDeliveryEnabled = latest.codDeliveryEnabled
        tableQrOrderingEnabled = latest.tableQrOrderingEnabled
        takeawayEnabled = latest.takeawayEnabled
        reservationsEnabled = latest.reservationsEnabled
        deliveryFeeEnabled = latest.deliveryFeeEnabled
        deliveryFeeInput = latest.deliveryFeePkr.toString()
        freeDeliveryInput = latest.freeDeliveryThresholdPkr.toString()
        minOrderInput = latest.minOrderPkr.toString()
        taxLabelInput = latest.taxLabel.ifBlank { "GST" }
        dineInTaxEnabled = latest.dineInTaxEnabled
        dineInTaxInput = latest.dineInTaxPercent.toString()
        dineInServiceChargeEnabled = latest.dineInServiceChargeEnabled
        serviceChargeInput = latest.serviceChargePercent.toString()
        deliveryTaxEnabled = latest.deliveryTaxEnabled
        deliveryTaxInput = latest.deliveryTaxPercent.toString()
        takeawayTaxEnabled = latest.takeawayTaxEnabled
        takeawayTaxInput = latest.takeawayTaxPercent.toString()
        alarmEnabled = latest.incomingOrderAlarmEnabled
        alarmSecondsInput = latest.incomingOrderAlarmSeconds.toString()
        autoPrintDaily = latest.autoPrintDailyReport
        publicUrlInput = latest.publicDownloadUrl
        restaurantPhoneInput = latest.restaurantPhoneNumber.ifBlank { RestaurantConfig.DEFAULT_RESTAURANT_PHONE_NUMBER }
        ownerWhatsAppInput = latest.ownerWhatsAppNumber.ifBlank { RestaurantConfig.DEFAULT_OWNER_WHATSAPP_NUMBER }
        latestVersionCodeInput = latest.latestAppVersionCode.toString()
        minSupportedVersionCodeInput = latest.minSupportedVersionCode.toString()
        latestVersionNameInput = latest.latestAppVersionName
        updateReleaseNotesInput = latest.updateReleaseNotes
        forceUpdateRequired = latest.forceUpdateRequired
        restaurantOpenMinutes = latest.restaurantOpenMinutes
        restaurantCloseMinutes = latest.restaurantCloseMinutes
        deliveryStartMinutes = latest.deliveryStartMinutes
        deliveryEndMinutes = latest.deliveryEndMinutes
        deliveryTimeEnforced = latest.deliveryTimeEnforced
        staffAutoLockEnabled = latest.staffAutoLockEnabled
        staffAutoLockGraceMinutes = latest.staffAutoLockGraceMinutes
        staffRequireOwnerTimePermission = latest.staffRequireOwnerTimePermission
    }

    val draftTaxConfig = RestaurantConfig(
        taxLabel = taxLabelInput.ifBlank { "GST" },
        dineInTaxEnabled = dineInTaxEnabled,
        dineInTaxPercent = (dineInTaxInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L),
        dineInServiceChargeEnabled = dineInServiceChargeEnabled,
        serviceChargePercent = (serviceChargeInput.toLongOrNull() ?: 0L).coerceIn(0L, 30L),
        deliveryFeeEnabled = deliveryFeeEnabled,
        deliveryFeePkr = (deliveryFeeInput.toLongOrNull() ?: 0L).coerceIn(0L, 50000L),
        freeDeliveryThresholdPkr = (freeDeliveryInput.toLongOrNull() ?: 0L).coerceIn(0L, 500000L),
        deliveryTaxEnabled = deliveryTaxEnabled,
        deliveryTaxPercent = (deliveryTaxInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L),
        takeawayTaxEnabled = takeawayTaxEnabled,
        takeawayTaxPercent = (takeawayTaxInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L)
    )

    if (showPrinterDialog) {
        BluetoothPrinterDialog(
            currentPrinter = savedPrinter,
            onSavePrinter = { viewModel.updateThermalPrinter(it) },
            onMessage = { viewModel.showMessage(it) },
            onDismiss = { showPrinterDialog = false }
        )
    }

    if (showLaptopQrModal) {
        PwaDownloadAndQrModal(
            onDismiss = { showLaptopQrModal = false },
            onFeedback = { viewModel.showMessage(it) },
            configPublicDownloadUrl = cfg.publicDownloadUrl,
            canEditDownloadUrl = false,
            initialTarget = AppDownloadTarget.WEB_PWA,
            latestVersionCode = cfg.latestAppVersionCode.toInt(),
            latestVersionName = cfg.latestAppVersionName
        )
    }

    laptopPreviewHtml?.let { previewHtml ->
        LaptopSoftwarePreviewDialog(
            htmlContent = previewHtml,
            onDownloadFile = {
                pendingLaptopExportHtml = previewHtml
                saveLaptopFileLauncher.launch(LaptopSoftwareService.EXPORT_FILE_NAME)
            },
            onShareFileToLaptop = {
                LaptopSoftwareService.shareLaptopSoftwareFile(context, previewHtml)
                    .onSuccess {
                        viewModel.showMessage("Choose WhatsApp, Email, Quick Share or Bluetooth to send the file to your laptop.")
                    }
                    .onFailure {
                        viewModel.showMessage("Unable to share Laptop Software file: ${it.localizedMessage ?: "error"}")
                    }
            },
            onDismiss = { laptopPreviewHtml = null }
        )
    }

    activeTimePickerField?.let { field ->
        val (title, initialMins) = when (field) {
            "open" -> "Restaurant Opening Time" to restaurantOpenMinutes
            "close" -> "Restaurant Closing Time" to restaurantCloseMinutes
            "del_start" -> "Delivery Start Time" to deliveryStartMinutes
            else -> "Delivery End Time" to deliveryEndMinutes
        }
        TimeOfDayPickerDialog(
            title = title,
            initialMinutes = initialMins,
            onDismiss = { activeTimePickerField = null },
            onConfirm = { chosen ->
                when (field) {
                    "open" -> restaurantOpenMinutes = chosen
                    "close" -> restaurantCloseMinutes = chosen
                    "del_start" -> deliveryStartMinutes = chosen
                    else -> deliveryEndMinutes = chosen
                }
                activeTimePickerField = null
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Owner App Control Center", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Control restaurant availability, ordering channels, delivery fees, service charges, 3-minute incoming order alarm, offline Bluetooth printer, and QR download links live across all installed devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Laptop / PC Restaurant Software Quick Launcher Card (100% self-contained, zero server dependency)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, CorianderGreen.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Laptop, contentDescription = null, tint = CorianderGreen)
                        Text(
                            text = "Use on Laptop / PC (Restaurant Software)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CorianderGreen
                        )
                    }
                    Text(
                        text = "Download or Send OakAndSmoke_Laptop_POS.html to your laptop (WhatsApp, Email, Quick Share or USB) and double-click it in Chrome or Edge. Runs full Counter POS, Digital Menu, Kitchen KOT, ${printerPaperSize.displayLabel} Printing & End-of-Day WhatsApp Closing — 100% offline & online with your live menu and numbers!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, EmberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ready Package: ${LaptopSoftwareService.EXPORT_FILE_NAME} · ${menuItems.size} live dishes · ${diningTables.size} tables · ${printerPaperSize.displayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SmokedAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Button(
                        onClick = {
                            val html = buildLatestLaptopHtml() ?: return@Button
                            pendingLaptopExportHtml = html
                            saveLaptopFileLauncher.launch(LaptopSoftwareService.EXPORT_FILE_NAME)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CorianderGreen,
                            contentColor = CharcoalDeep
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ctrl_download_laptop_file_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download Laptop Software (.html)", fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val html = buildLatestLaptopHtml() ?: return@OutlinedButton
                                LaptopSoftwareService.shareLaptopSoftwareFile(context, html)
                                    .onSuccess {
                                        viewModel.showMessage("Send OakAndSmoke_Laptop_POS.html via WhatsApp, Email or Quick Share and double-click on your laptop!")
                                    }
                                    .onFailure {
                                        viewModel.showMessage("Unable to share Laptop Software file: ${it.localizedMessage ?: "error"}")
                                    }
                            },
                            border = BorderStroke(1.dp, SmokedAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ctrl_share_laptop_file_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Send to Laptop", color = SmokedAmber, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                val html = buildLatestLaptopHtml() ?: return@Button
                                laptopPreviewHtml = html
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SmokedAmber,
                                contentColor = CharcoalDeep
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ctrl_open_laptop_preview_btn")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Here", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Section 1: Store Status & Customer Notice
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Store Status & Channels", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    ControlSwitchRow(
                        title = if (storeOpen) "Restaurant OPEN for Orders" else "Restaurant CLOSED (Orders Paused)",
                        subtitle = "Instantly opens or pauses customer ordering across Android & Web.",
                        checked = storeOpen,
                        onCheckedChange = { storeOpen = it },
                        testTag = "ctrl_store_open_switch"
                    )

                    OutlinedTextField(
                        value = storeNoticeBanner,
                        onValueChange = { storeNoticeBanner = it.take(200) },
                        label = { Text("Live Announcement Banner (Optional)") },
                        placeholder = { Text("e.g., Fresh Mutton Karahi & Sunday BBQ Platter Deal!") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_notice_banner_input"),
                        maxLines = 2
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    ControlSwitchRow(
                        title = "Cash on Delivery (COD) Orders",
                        subtitle = "Allow customers to place GPS-pinned delivery orders.",
                        checked = codDeliveryEnabled,
                        onCheckedChange = { codDeliveryEnabled = it },
                        testTag = "ctrl_cod_switch"
                    )
                    ControlSwitchRow(
                        title = "Table QR Direct Ordering (25 Tables)",
                        subtitle = "Allow dine-in guests to scan table QR codes and order.",
                        checked = tableQrOrderingEnabled,
                        onCheckedChange = { tableQrOrderingEnabled = it },
                        testTag = "ctrl_table_qr_switch"
                    )
                    ControlSwitchRow(
                        title = "Counter Takeaway Channel",
                        subtitle = "Enable takeaway orders in Staff POS and Web portal.",
                        checked = takeawayEnabled,
                        onCheckedChange = { takeawayEnabled = it },
                        testTag = "ctrl_takeaway_switch"
                    )
                    ControlSwitchRow(
                        title = "Table Reservations",
                        subtitle = "Allow customers to request table & family cabin bookings.",
                        checked = reservationsEnabled,
                        onCheckedChange = { reservationsEnabled = it },
                        testTag = "ctrl_reservations_switch"
                    )
                }
            }
        }

        // Section 1B: Restaurant Open/Close Time, Delivery Time Window & Staff Auto-Lock
        item {
            val autoLockMinutes = (restaurantCloseMinutes + staffAutoLockGraceMinutes) % 1440L
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.5.dp, CorianderGreen.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.LockClock, contentDescription = null, tint = CorianderGreen)
                            Text(
                                "Hours, Delivery Time & Staff Auto-Lock",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = CorianderGreen
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isOwnerRole) CorianderGreen.copy(alpha = 0.16f) else SmokedAmber.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (isOwnerRole) "OWNER FULL" else "HOURS ONLY",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isOwnerRole) CorianderGreen else SmokedAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = "Set daily Restaurant Open & Close times and COD Delivery ordering window. Customers can only order online delivery between Delivery Start & End times.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text("1. Restaurant Open & Close Time", style = MaterialTheme.typography.labelLarge, color = SmokedAmber, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { activeTimePickerField = "open" },
                            border = BorderStroke(1.dp, SmokedAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ctrl_restaurant_open_time_btn")
                        ) {
                            Icon(Icons.Default.AccessTime, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open: ${formatMinutesTo12Hour(restaurantOpenMinutes)}", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { activeTimePickerField = "close" },
                            border = BorderStroke(1.dp, SmokedAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ctrl_restaurant_close_time_btn")
                        ) {
                            Icon(Icons.Default.AccessTime, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Close: ${formatMinutesTo12Hour(restaurantCloseMinutes)}", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("2. Customer COD Delivery Time Window", style = MaterialTheme.typography.labelLarge, color = SmokedAmber, fontWeight = FontWeight.Bold)
                    ControlSwitchRow(
                        title = "Enforce Delivery Ordering Hours",
                        subtitle = "Customers can ONLY place online delivery orders between Delivery Start & End time.",
                        checked = deliveryTimeEnforced,
                        onCheckedChange = { deliveryTimeEnforced = it },
                        testTag = "ctrl_delivery_window_switch"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { activeTimePickerField = "del_start" },
                            border = BorderStroke(1.dp, CorianderGreen),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ctrl_delivery_start_time_btn")
                        ) {
                            Text("From: ${formatMinutesTo12Hour(deliveryStartMinutes)}", color = CorianderGreen, style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = { activeTimePickerField = "del_end" },
                            border = BorderStroke(1.dp, CorianderGreen),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ctrl_delivery_end_time_btn")
                        ) {
                            Text("Until: ${formatMinutesTo12Hour(deliveryEndMinutes)}", color = CorianderGreen, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        "3. Staff App Auto-Lock & Owner Time Permission",
                        style = MaterialTheme.typography.labelLarge,
                        color = SmokedAmber,
                        fontWeight = FontWeight.Bold
                    )
                    ControlSwitchRow(
                        title = "Auto-Lock Staff App After Restaurant Close",
                        subtitle = "Staff & Rider app locks automatically at ${formatMinutesTo12Hour(autoLockMinutes)} (${staffAutoLockGraceMinutes} min after close) unless you grant timed permission.",
                        checked = staffAutoLockEnabled,
                        onCheckedChange = { staffAutoLockEnabled = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_staff_autolock_switch"
                    )
                    if (isOwnerRole && staffAutoLockEnabled) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(30L to "30 min", 60L to "1 Hour (Default)", 90L to "90 min", 120L to "2 Hours").forEach { (mins, lbl) ->
                                FilterChip(
                                    selected = staffAutoLockGraceMinutes == mins,
                                    onClick = { staffAutoLockGraceMinutes = mins },
                                    label = { Text(lbl) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SmokedAmber,
                                        selectedLabelColor = CharcoalDeep
                                    ),
                                    modifier = Modifier.testTag("ctrl_lock_grace_$mins")
                                )
                            }
                        }
                    }
                    ControlSwitchRow(
                        title = "Require Owner Time Permission Always",
                        subtitle = "When ON, staff MUST have Owner-granted timed permission (Owner → Team → Grant Time) before using the app at any hour.",
                        checked = staffRequireOwnerTimePermission,
                        onCheckedChange = { staffRequireOwnerTimePermission = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_require_owner_perm_switch"
                    )

                    AnimatedPrimaryButton(
                        onClick = {
                            viewModel.updateOperatingAndDeliveryHours(
                                restaurantOpenMinutes = restaurantOpenMinutes,
                                restaurantCloseMinutes = restaurantCloseMinutes,
                                deliveryStartMinutes = deliveryStartMinutes,
                                deliveryEndMinutes = deliveryEndMinutes,
                                deliveryTimeEnforced = deliveryTimeEnforced,
                                staffAutoLockEnabled = staffAutoLockEnabled,
                                staffAutoLockGraceMinutes = staffAutoLockGraceMinutes,
                                staffRequireOwnerTimePermission = staffRequireOwnerTimePermission
                            )
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CorianderGreen,
                            contentColor = CharcoalDeep
                        ),
                        pulse = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ctrl_save_hours_lock_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Hours, Delivery & Staff Lock Rules", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Section 2: Owner Full Control — Tax, Service Charges & Delivery Charges (Dine-In, Online & Takeaway)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.5.dp, SmokedAmber.copy(alpha = 0.65f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = SmokedAmber)
                            Text(
                                "Tax, Service & Delivery Charges",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SmokedAmber
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isOwnerRole) CorianderGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!isOwnerRole) {
                                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.error)
                                }
                                Text(
                                    text = if (isOwnerRole) "OWNER CONTROL" else "OWNER ONLY",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOwnerRole) CorianderGreen else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    Text(
                        text = if (isOwnerRole) {
                            "Full Owner control over Dine-In Tax & Service Charges, Online Order Delivery Charges & Tax, and Takeaway Invoice Tax. Syncs instantly to all POS, Customer, Offline & Web invoices."
                        } else {
                            "View-only for Managers. Only the Restaurant Owner can change Tax, Service Charge, and Delivery Charge rules."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = taxLabelInput,
                        onValueChange = { taxLabelInput = it.take(32) },
                        enabled = isOwnerRole,
                        label = { Text("Invoice Tax Label (e.g., GST, PRA Sales Tax)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_tax_label_input")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 1. Dine-In Customers (Dinner Customers)
                    Text(
                        "1. Dine-In / Dinner Customers",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SmokedAmber
                    )
                    ControlSwitchRow(
                        title = "Enable Dine-In Tax",
                        subtitle = "Apply ${taxLabelInput.ifBlank { "GST" }} on Dine-In table bills & invoices.",
                        checked = dineInTaxEnabled,
                        onCheckedChange = { dineInTaxEnabled = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_dinein_tax_switch"
                    )
                    ControlSwitchRow(
                        title = "Enable Dine-In Service Charges",
                        subtitle = "Apply service charges on Dine-In table invoices.",
                        checked = dineInServiceChargeEnabled,
                        onCheckedChange = { dineInServiceChargeEnabled = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_dinein_service_switch"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = dineInTaxInput,
                            onValueChange = { dineInTaxInput = it.filter(Char::isDigit).take(2) },
                            enabled = isOwnerRole && dineInTaxEnabled,
                            label = { Text("Dine-In Tax %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_dinein_tax_pct_input")
                        )
                        OutlinedTextField(
                            value = serviceChargeInput,
                            onValueChange = { serviceChargeInput = it.filter(Char::isDigit).take(2) },
                            enabled = isOwnerRole && dineInServiceChargeEnabled,
                            label = { Text("Service Charge %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_service_charge_input")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 2. Online / COD Delivery Orders
                    Text(
                        "2. Online / COD Delivery Orders",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SmokedAmber
                    )
                    ControlSwitchRow(
                        title = "Enable Online Delivery Charges",
                        subtitle = "Charge delivery fee on online COD orders (waived above Free Delivery threshold).",
                        checked = deliveryFeeEnabled,
                        onCheckedChange = { deliveryFeeEnabled = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_delivery_fee_switch"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = deliveryFeeInput,
                            onValueChange = { deliveryFeeInput = it.filter(Char::isDigit).take(5) },
                            enabled = isOwnerRole && deliveryFeeEnabled,
                            label = { Text("Delivery Fee (Rs.)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_delivery_fee_input")
                        )
                        OutlinedTextField(
                            value = freeDeliveryInput,
                            onValueChange = { freeDeliveryInput = it.filter(Char::isDigit).take(6) },
                            enabled = isOwnerRole && deliveryFeeEnabled,
                            label = { Text("Free Over (0=Off)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_free_delivery_input")
                        )
                    }
                    ControlSwitchRow(
                        title = "Enable Online Order Tax",
                        subtitle = "Apply ${taxLabelInput.ifBlank { "GST" }} on Online / COD Delivery invoices.",
                        checked = deliveryTaxEnabled,
                        onCheckedChange = { deliveryTaxEnabled = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_delivery_tax_switch"
                    )
                    OutlinedTextField(
                        value = deliveryTaxInput,
                        onValueChange = { deliveryTaxInput = it.filter(Char::isDigit).take(2) },
                        enabled = isOwnerRole && deliveryTaxEnabled,
                        label = { Text("Online Order Tax %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_delivery_tax_pct_input")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 3. Takeaway Orders
                    Text(
                        "3. Takeaway Orders",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SmokedAmber
                    )
                    ControlSwitchRow(
                        title = "Enable Takeaway Invoice Tax",
                        subtitle = "Apply ${taxLabelInput.ifBlank { "GST" }} on Takeaway counter bills & invoices.",
                        checked = takeawayTaxEnabled,
                        onCheckedChange = { takeawayTaxEnabled = it },
                        enabled = isOwnerRole,
                        testTag = "ctrl_takeaway_tax_switch"
                    )
                    OutlinedTextField(
                        value = takeawayTaxInput,
                        onValueChange = { takeawayTaxInput = it.filter(Char::isDigit).take(2) },
                        enabled = isOwnerRole && takeawayTaxEnabled,
                        label = { Text("Takeaway Tax %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_takeaway_tax_pct_input")
                    )

                    // Live Sample Rs. 2,000 Invoice Preview
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, EmberBorder)
                    ) {
                        val sampleSub = 2000L
                        val dinePreview = computeOrderBilling(sampleSub, 0L, OrderType.DINE_IN, draftTaxConfig)
                        val onlinePreview = computeOrderBilling(sampleSub, 0L, OrderType.COD_DELIVERY, draftTaxConfig)
                        val takePreview = computeOrderBilling(sampleSub, 0L, OrderType.TAKEAWAY, draftTaxConfig)
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Live Invoice Preview (Sample Rs. 2,000 Order)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SmokedAmber
                            )
                            InvoicePreviewRow(
                                channel = "Dine-In",
                                detail = "Tax ${dinePreview.taxPercent}% (${formatPkr(dinePreview.taxPkr)}) + Svc ${dinePreview.serviceChargePercent}% (${formatPkr(dinePreview.serviceChargePkr)})",
                                totalPkr = dinePreview.totalPkr
                            )
                            InvoicePreviewRow(
                                channel = "Online Order",
                                detail = "Delivery (${formatPkr(onlinePreview.deliveryFeePkr)}) + Tax ${onlinePreview.taxPercent}% (${formatPkr(onlinePreview.taxPkr)})",
                                totalPkr = onlinePreview.totalPkr
                            )
                            InvoicePreviewRow(
                                channel = "Takeaway",
                                detail = "Tax ${takePreview.taxPercent}% (${formatPkr(takePreview.taxPkr)})",
                                totalPkr = takePreview.totalPkr
                            )
                        }
                    }

                    Button(
                        onClick = {
                            viewModel.updateTaxAndChargesConfig(
                                taxLabel = taxLabelInput.ifBlank { "GST" },
                                dineInTaxEnabled = dineInTaxEnabled,
                                dineInTaxPercent = (dineInTaxInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L),
                                dineInServiceChargeEnabled = dineInServiceChargeEnabled,
                                serviceChargePercent = (serviceChargeInput.toLongOrNull() ?: 0L).coerceIn(0L, 30L),
                                deliveryFeeEnabled = deliveryFeeEnabled,
                                deliveryFeePkr = (deliveryFeeInput.toLongOrNull() ?: 0L).coerceIn(0L, 50000L),
                                freeDeliveryThresholdPkr = (freeDeliveryInput.toLongOrNull() ?: 0L).coerceIn(0L, 500000L),
                                deliveryTaxEnabled = deliveryTaxEnabled,
                                deliveryTaxPercent = (deliveryTaxInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L),
                                takeawayTaxEnabled = takeawayTaxEnabled,
                                takeawayTaxPercent = (takeawayTaxInput.toLongOrNull() ?: 0L).coerceIn(0L, 50L)
                            )
                        },
                        enabled = !isBusy && isOwnerRole,
                        colors = ButtonDefaults.buttonColors(containerColor = SmokedAmber, contentColor = CharcoalDeep),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ctrl_save_tax_charges_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Tax, Service & Delivery Charges", fontWeight = FontWeight.Bold)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedTextField(
                        value = minOrderInput,
                        onValueChange = { minOrderInput = it.filter(Char::isDigit).take(5) },
                        label = { Text("Minimum Customer Order (Rs., 0 = No Minimum)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_min_order_input")
                    )
                }
            }
        }

        // Section 3: Order Alarm, Auto-Print & Public Download Link
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Incoming Order Alarm & App Link", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    ControlSwitchRow(
                        title = "Incoming Order Continuous Alarm",
                        subtitle = "Rings on Staff & Owner devices until an order is Accepted or Rejected.",
                        checked = alarmEnabled,
                        onCheckedChange = { alarmEnabled = it },
                        testTag = "ctrl_alarm_enabled_switch"
                    )
                    OutlinedTextField(
                        value = alarmSecondsInput,
                        onValueChange = { alarmSecondsInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Alarm Duration (Seconds, default 180 = 3 min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_alarm_sec_input")
                    )
                    ControlSwitchRow(
                        title = "Auto-Print Daily Closing Summary",
                        subtitle = "Prompt daily financial summary print on closing.",
                        checked = autoPrintDaily,
                        onCheckedChange = { autoPrintDaily = it },
                        testTag = "ctrl_autoprint_switch"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Restaurant & Owner Mobile Numbers (Owner Only)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SmokedAmber
                        )
                    }
                    Text(
                        text = if (isOwnerRole) {
                            "Update either number anytime. Customers ONLY see the Restaurant mobile number; Owner's private WhatsApp is strictly hidden from customers and used only for End Day reports."
                        } else {
                            "Owner-locked: Only the Owner can view/change Restaurant or Owner mobile numbers."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = restaurantPhoneInput,
                        onValueChange = { restaurantPhoneInput = it.take(24) },
                        enabled = isOwnerRole,
                        label = { Text("Restaurant Mobile Number (Shown to Customers)") },
                        placeholder = { Text(RestaurantConfig.DEFAULT_RESTAURANT_PHONE_NUMBER) },
                        supportingText = { Text("Visible to customers for 1-tap Call & WhatsApp support.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_restaurant_phone_input")
                    )
                    OutlinedTextField(
                        value = ownerWhatsAppInput,
                        onValueChange = { ownerWhatsAppInput = it.take(24) },
                        enabled = isOwnerRole,
                        label = { Text("Owner Private WhatsApp (End Day Report Only)") },
                        placeholder = { Text(RestaurantConfig.DEFAULT_OWNER_WHATSAPP_NUMBER) },
                        supportingText = { Text("Hidden from customers — used exclusively to send End-of-Day closing reports.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_owner_whatsapp_input")
                    )
                    if (isOwnerRole) {
                        Button(
                            onClick = {
                                viewModel.updateContactPhoneNumbers(
                                    restaurantPhoneNumber = restaurantPhoneInput,
                                    ownerWhatsAppNumber = ownerWhatsAppInput
                                )
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CorianderGreen,
                                contentColor = CharcoalDeep
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ctrl_save_mobile_numbers_btn")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Mobile Numbers Anytime", fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    OutlinedTextField(
                        value = publicUrlInput,
                        onValueChange = { publicUrlInput = it.take(300) },
                        label = { Text("1-Click App Download QR URL (Android & iOS)") },
                        placeholder = { Text("Leave blank for default 1-Click Android & iOS download page") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_public_url_input")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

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
                            Icon(Icons.Default.Link, contentDescription = null, tint = SmokedAmber, modifier = Modifier.size(18.dp))
                            Text(
                                "Verified Android App Links",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SmokedAmber
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (appLinkState == AppLinkDomainState.VERIFIED || appLinkState == AppLinkDomainState.USER_APPROVED) {
                                CorianderGreen.copy(alpha = 0.16f)
                            } else {
                                SmokedAmber.copy(alpha = 0.16f)
                            }
                        ) {
                            Text(
                                text = appLinkState.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (appLinkState == AppLinkDomainState.VERIFIED || appLinkState == AppLinkDomainState.USER_APPROVED) {
                                    CorianderGreen
                                } else {
                                    SmokedAmber
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        "Auto-verified HTTPS domain: ${AppLinksHelper.APP_LINK_HOST}. Table QR & Staff links open directly inside Oak & Smoke without a browser prompt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                AppLinksHelper.openAppLinkSystemSettings(context)
                                    .onFailure { viewModel.showMessage(it.message ?: "Could not open App Link settings.") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_open_app_link_settings_btn")
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Link Settings")
                        }
                        OutlinedButton(
                            onClick = {
                                AppLinksHelper.copyAssetLinksJsonToClipboard(context)
                                    .onSuccess { viewModel.showMessage("Copied assetlinks.json for Play Console Deep Links.") }
                                    .onFailure { viewModel.showMessage("Unable to copy assetlinks.json.") }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_copy_assetlinks_btn")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy AssetLinks")
                        }
                    }
                }
            }
        }

        // Section 4: Printer Paper Size, Offline Thermal Printer & Offline Sync Vault
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Printer Size, Thermal Printer & Sync", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = SmokedAmber.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = printerPaperSize.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SmokedAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        "Paper Size: ${printerPaperSize.displayLabel} (${printerPaperSize.subtitle}). Used for KOTs, Customer Bills, Daily Reports & Thermal Printers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PrinterPaperSize.entries.forEach { size ->
                            val isSelected = printerPaperSize == size
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.updatePrinterPaperSize(size) },
                                label = {
                                    Text(
                                        size.shortLabel,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = SmokedAmber,
                                    selectedLabelColor = CharcoalDeep
                                ),
                                modifier = Modifier.testTag("ctrl_printer_size_${size.shortLabel.lowercase()}_chip")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        if (savedPrinter != null) {
                            "Paired Bluetooth Printer: ${savedPrinter!!.name} (${savedPrinter!!.paperWidthMm}mm${if (savedPrinter!!.autoPrintKot) " · Auto-KOT ON" else ""})"
                        } else {
                            "No Bluetooth thermal printer selected yet. Wi-Fi/USB System Print & PDF use ${printerPaperSize.displayLabel} 100% offline."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showPrinterDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_bt_printer_btn")
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Printer Setup")
                        }
                        OutlinedButton(
                            onClick = { viewModel.syncQueuedOfflineDataNow(silent = false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_sync_offline_btn")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync (${queuedOrders.size + queuedExpenses.size})")
                        }
                    }
                }
            }
        }

        // Section 5: Auto-Update & App Version Broadcast (All Installed Devices)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Auto-Update All Installed Devices", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Installed build on this device: v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE}). Devices automatically check Google Play In-App Updates on launch/resume, open your download link if sideloaded, and PC/iOS Web Portals auto-refresh immediately.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            latestVersionCodeInput = BuildConfig.VERSION_CODE.toString()
                            latestVersionNameInput = BuildConfig.VERSION_NAME
                            forceUpdateRequired = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_fill_current_version_btn")
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Broadcast Current Build v${BuildConfig.VERSION_NAME} (Code ${BuildConfig.VERSION_CODE})")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = latestVersionCodeInput,
                            onValueChange = { latestVersionCodeInput = it.filter(Char::isDigit).take(6) },
                            label = { Text("Latest Version Code") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_latest_version_code_input")
                        )
                        OutlinedTextField(
                            value = latestVersionNameInput,
                            onValueChange = { latestVersionNameInput = it.take(32) },
                            label = { Text("Version Name") },
                            placeholder = { Text("e.g. 3.1") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ctrl_latest_version_name_input")
                        )
                    }
                    OutlinedTextField(
                        value = minSupportedVersionCodeInput,
                        onValueChange = { minSupportedVersionCodeInput = it.filter(Char::isDigit).take(6) },
                        label = { Text("Minimum Required Version Code") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_min_version_code_input")
                    )
                    OutlinedTextField(
                        value = updateReleaseNotesInput,
                        onValueChange = { updateReleaseNotesInput = it.take(300) },
                        label = { Text("Update Release Notes (Shown on Devices)") },
                        placeholder = { Text("e.g. Background order ring alerts & faster POS") },
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ctrl_update_notes_input")
                    )
                    ControlSwitchRow(
                        title = "Force Mandatory Immediate Update",
                        subtitle = "Prompts all older installed devices immediately to update to the latest version.",
                        checked = forceUpdateRequired,
                        onCheckedChange = { forceUpdateRequired = it },
                        testTag = "ctrl_force_update_switch"
                    )
                }
            }
        }

        // Save Master Button
        item {
            AnimatedPrimaryButton(
                onClick = {
                    viewModel.updateAppControlConfig(
                        storeOpen = storeOpen,
                        storeNoticeBanner = storeNoticeBanner,
                        codDeliveryEnabled = codDeliveryEnabled,
                        tableQrOrderingEnabled = tableQrOrderingEnabled,
                        takeawayEnabled = takeawayEnabled,
                        reservationsEnabled = reservationsEnabled,
                        deliveryFeePkr = deliveryFeeInput.toLongOrNull() ?: 0L,
                        freeDeliveryThresholdPkr = freeDeliveryInput.toLongOrNull() ?: 0L,
                        minOrderPkr = minOrderInput.toLongOrNull() ?: 0L,
                        serviceChargePercent = serviceChargeInput.toLongOrNull() ?: 0L,
                        incomingOrderAlarmEnabled = alarmEnabled,
                        incomingOrderAlarmSeconds = alarmSecondsInput.toLongOrNull() ?: 180L,
                        autoPrintDailyReport = autoPrintDaily,
                        publicDownloadUrl = publicUrlInput,
                        latestAppVersionCode = latestVersionCodeInput.toLongOrNull() ?: BuildConfig.VERSION_CODE.toLong(),
                        minSupportedVersionCode = minSupportedVersionCodeInput.toLongOrNull() ?: 1L,
                        latestAppVersionName = latestVersionNameInput.ifBlank { BuildConfig.VERSION_NAME },
                        updateReleaseNotes = updateReleaseNotesInput,
                        forceUpdateRequired = forceUpdateRequired,
                        restaurantPhoneNumber = restaurantPhoneInput,
                        ownerWhatsAppNumber = ownerWhatsAppInput
                    )
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SmokedAmber,
                    contentColor = CharcoalDeep
                ),
                pulse = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("ctrl_save_all_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save App Control Settings (Sync All Devices)", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun InvoicePreviewRow(
    channel: String,
    detail: String,
    totalPkr: Long
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(channel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(formatPkr(totalPkr), style = MonoPriceStyle, color = CorianderGreen)
    }
}

@Composable
private fun ControlSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}
