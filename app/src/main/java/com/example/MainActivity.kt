package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DeliveryDining
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableLongStateOf
import com.example.data.AdminFinanceRepository
import com.example.data.AuthManager
import com.example.data.FirestoreProvider
import com.example.data.OrderRecord
import com.example.data.RestaurantRepository
import com.example.data.StaffAccessLockReason
import com.example.data.UserRoleTier
import com.example.data.evaluateStaffAppAccess
import com.example.services.AppAutoUpdateManager
import com.example.services.AppDownloadTarget
import com.example.services.AppLinksHelper
import com.example.services.AppPwaQrService
import com.example.services.IncomingOrderAlarmController
import com.example.services.LiveOrderAlertService
import com.example.services.LocalNotificationHelper
import com.example.services.NetworkConnectivityObserver
import com.example.services.PlayUpdateUiState
import com.example.services.RemoteAppUpdateStatus
import com.example.services.StartupUpdatePhase
import com.example.services.TableQrService
import com.example.ui.components.AccountBlockedScreen
import com.example.ui.components.AppUpdateAvailableBanner
import com.example.ui.components.IncomingOrderAlarmBanner
import com.example.ui.components.IncomingOrdersQueueSheet
import com.example.ui.components.MandatoryAppUpdateDialog
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.PwaDownloadAndQrModal
import com.example.ui.components.RejectIncomingOrderDialog
import com.example.ui.components.StaffAppLockedScreen
import com.example.ui.components.StartupUpdateGateScreen
import com.example.ui.components.StatusPill
import com.example.ui.components.TopBarQrPwaActionButton
import com.example.ui.screens.CustomerMenuScreen
import com.example.ui.screens.CustomerOrdersReservationsScreen
import com.example.ui.screens.GuestCustomerShell
import com.example.ui.screens.OfflineStaffPosScreen
import com.example.ui.screens.OwnerDashboardScreen
import com.example.ui.screens.ProfileAndAlertsScreen
import com.example.ui.screens.RiderPortalScreen
import com.example.ui.screens.StaffDutySystemScreen
import com.example.ui.screens.StaffOperationsScreen
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.OakAndSmokeTheme
import com.example.ui.theme.SmokedAmber
import com.example.viewmodel.PortalMode
import com.example.viewmodel.RestaurantViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val _scannedTableLabel = MutableStateFlow<String?>(null)
    val scannedTableLabel: StateFlow<String?> = _scannedTableLabel.asStateFlow()

    private val _staffPortalRequested = MutableStateFlow(false)
    val staffPortalRequested: StateFlow<Boolean> = _staffPortalRequested.asStateFlow()

    private lateinit var appAutoUpdateManager: AppAutoUpdateManager

    private val playUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (::appAutoUpdateManager.isInitialized) {
            appAutoUpdateManager.handlePlayUpdateActivityResult(result.resultCode)
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // OS-level notification channel access granted/handled seamlessly with no extra in-app prompt
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            LocalNotificationHelper.ensureChannel(this)
        } catch (_: Exception) {
        }

        appAutoUpdateManager = AppAutoUpdateManager(applicationContext)
        appAutoUpdateManager.startMonitoring()

        handleIncomingTableIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(CharcoalDeep.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(CharcoalDeep.toArgb())
        )
        setContent {
            OakAndSmokeTheme {
                val deepLinkedTable by scannedTableLabel.collectAsStateWithLifecycle()
                val deepLinkedStaffPortal by staffPortalRequested.collectAsStateWithLifecycle()
                val playUpdateState by appAutoUpdateManager.playState.collectAsStateWithLifecycle()
                if (playUpdateState.phase != StartupUpdatePhase.READY) {
                    StartupUpdateGateScreen(
                        playState = playUpdateState,
                        onContinueUpdate = {
                            appAutoUpdateManager.triggerManualUpdateOrOpenStore(
                                context = this@MainActivity,
                                launcher = playUpdateLauncher,
                                preferImmediate = true
                            )
                        }
                    )
                } else {
                    AppNavigation(
                        scannedTableLabel = deepLinkedTable,
                        staffPortalRequested = deepLinkedStaffPortal,
                        playUpdateState = playUpdateState,
                        onUpdateScannedTable = { _scannedTableLabel.value = it },
                        onStaffPortalConsumed = { _staffPortalRequested.value = false },
                        onTriggerAppUpdate = { mandatory ->
                            appAutoUpdateManager.triggerManualUpdateOrOpenStore(
                                context = this@MainActivity,
                                launcher = playUpdateLauncher,
                                preferImmediate = mandatory
                            )
                        },
                        onAutoTriggerRemoteUpdate = { remoteUpdate ->
                            appAutoUpdateManager.autoTriggerFromRemoteConfig(
                                context = this@MainActivity,
                                launcher = playUpdateLauncher,
                                remoteUpdate = remoteUpdate
                            )
                        }
                    )
                }
            }
        }
        window.decorView.post {
            try {
                requestSystemNotificationAccessIfNeeded()
                appAutoUpdateManager.checkAndTriggerPlayUpdate(
                    launcher = playUpdateLauncher,
                    preferImmediate = true,
                    autoStartFlow = true,
                    isColdStart = true
                )
            } catch (_: Exception) {
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::appAutoUpdateManager.isInitialized) {
            appAutoUpdateManager.checkAndTriggerPlayUpdate(
                launcher = playUpdateLauncher,
                preferImmediate = true,
                autoStartFlow = true,
                isColdStart = false
            )
        }
    }

    override fun onDestroy() {
        if (::appAutoUpdateManager.isInitialized) {
            appAutoUpdateManager.stopMonitoring()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingTableIntent(intent)
    }

    private fun requestSystemNotificationAccessIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !LocalNotificationHelper.hasNotificationPermission(this)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun handleIncomingTableIntent(intent: Intent?) {
        val route = AppLinksHelper.parseIncomingAppLink(intent?.data)
        if (route.openStaffPortal) {
            _staffPortalRequested.value = true
        }
        if (route.tableLabel != null) {
            _scannedTableLabel.value = route.tableLabel
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(
    auth: FirebaseAuth = Firebase.auth,
    scannedTableLabel: String? = null,
    staffPortalRequested: Boolean = false,
    playUpdateState: PlayUpdateUiState = PlayUpdateUiState(),
    onUpdateScannedTable: (String?) -> Unit = {},
    onStaffPortalConsumed: () -> Unit = {},
    onTriggerAppUpdate: (Boolean) -> Unit = {},
    onAutoTriggerRemoteUpdate: (RemoteAppUpdateStatus) -> Unit = {}
) {
    val context = LocalContext.current
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var guestCartQuantities by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var showOfflinePos by remember { mutableStateOf(false) }
    val user = currentUser

    LaunchedEffect(user == null) {
        if (user == null) {
            LiveOrderAlertService.stop(context)
        }
    }

    if (user == null) {
        if (showOfflinePos) {
            OfflineStaffPosScreen(
                onBack = { showOfflinePos = false },
                onSignInOnlineToSync = { showOfflinePos = false }
            )
        } else {
            GuestCustomerShell(
                cartQuantities = guestCartQuantities,
                activeTableLabel = scannedTableLabel,
                staffPortalRequested = staffPortalRequested,
                onSelectTable = onUpdateScannedTable,
                onIncrementCart = { itemId ->
                    guestCartQuantities = guestCartQuantities.toMutableMap().apply {
                        put(itemId, (get(itemId) ?: 0) + 1)
                    }
                },
                onDecrementCart = { itemId ->
                    guestCartQuantities = guestCartQuantities.toMutableMap().apply {
                        val next = (get(itemId) ?: 0) - 1
                        if (next <= 0) remove(itemId) else put(itemId, next)
                    }
                },
                onOpenOfflinePos = { showOfflinePos = true },
                onAuthSuccess = { showOfflinePos = false }
            )
        }
    } else {
        key(user.uid) {
            OakAndSmokeShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "Oak & Smoke Guest",
                userEmail = user.email ?: "",
                userEmailVerified = user.isEmailVerified,
                initialGuestCart = guestCartQuantities,
                scannedTableLabel = scannedTableLabel,
                staffPortalRequested = staffPortalRequested,
                playUpdateState = playUpdateState,
                onTriggerAppUpdate = onTriggerAppUpdate,
                onAutoTriggerRemoteUpdate = onAutoTriggerRemoteUpdate,
                onScannedTableConsumed = { onUpdateScannedTable(null) },
                onStaffPortalConsumed = onStaffPortalConsumed,
                onGuestCartMerged = { guestCartQuantities = emptyMap() }
            )
        }
    }
}

private data class NavDest(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val badgeCount: Int = 0
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OakAndSmokeShell(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String,
    userEmailVerified: Boolean,
    initialGuestCart: Map<String, Int> = emptyMap(),
    scannedTableLabel: String? = null,
    staffPortalRequested: Boolean = false,
    playUpdateState: PlayUpdateUiState = PlayUpdateUiState(),
    onTriggerAppUpdate: (Boolean) -> Unit = {},
    onAutoTriggerRemoteUpdate: (RemoteAppUpdateStatus) -> Unit = {},
    onScannedTableConsumed: () -> Unit = {},
    onStaffPortalConsumed: () -> Unit = {},
    onGuestCartMerged: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: RestaurantViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirestoreProvider.getInstance(app)
                RestaurantViewModel(
                    appContext = app,
                    repo = RestaurantRepository(db),
                    adminRepo = AdminFinanceRepository(db),
                    connectivityObserver = NetworkConnectivityObserver(app),
                    currentUserId = currentUserId,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    userEmailVerified = userEmailVerified
                )
            }
        }
    )

    val effectiveRole by viewModel.effectiveRole.collectAsStateWithLifecycle()
    val roleGrant by viewModel.roleGrant.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val ownStaffRecord by viewModel.ownStaffRecord.collectAsStateWithLifecycle()
    val portalMode by viewModel.portalMode.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val pendingIncomingOrders by viewModel.pendingIncomingOrders.collectAsStateWithLifecycle()
    val isOrderAlarmRinging by viewModel.isOrderAlarmRinging.collectAsStateWithLifecycle()
    val isTestAlarmActive by viewModel.isTestAlarmActive.collectAsStateWithLifecycle()
    val alarmRemainingSeconds by viewModel.alarmRemainingSeconds.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedDestId by remember { mutableStateOf("menu") }
    var customerHubInitialTab by remember { mutableIntStateOf(0) }
    var showPwaQrModal by remember { mutableStateOf(false) }
    var showIncomingQueueSheet by remember { mutableStateOf(false) }
    var rejectCandidateOrder by remember { mutableStateOf<OrderRecord?>(null) }
    val seenNotifIds = remember { mutableSetOf<String>() }
    val notifiedIncomingOrderIds = remember { mutableSetOf<String>() }
    var initializedIncomingNotifSet by remember { mutableStateOf(false) }

    // 30-second live clock ticker so staff app auto-locks promptly 1 hour after restaurant close
    var nowTickMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowTickMillis = System.currentTimeMillis()
        }
    }

    val accessDecision = remember(effectiveRole, config, userProfile, ownStaffRecord, nowTickMillis) {
        evaluateStaffAppAccess(
            role = effectiveRole,
            config = config,
            userProfile = userProfile,
            staffMember = ownStaffRecord,
            nowMillis = nowTickMillis
        )
    }

    val isAlertRingRole = (effectiveRole == UserRoleTier.OWNER ||
        effectiveRole == UserRoleTier.MANAGER ||
        effectiveRole == UserRoleTier.STAFF ||
        effectiveRole == UserRoleTier.RIDER) && accessDecision.allowed

    val remoteUpdate = remember(config) {
        AppAutoUpdateManager.evaluateRemoteUpdate(config, BuildConfig.VERSION_CODE)
    }

    // Automatically start updating immediately without asking whenever Owner broadcasts a newer build while online
    LaunchedEffect(remoteUpdate.updateAvailable, remoteUpdate.latestVersionCode, isOnline) {
        if (isOnline && remoteUpdate.updateAvailable) {
            onAutoTriggerRemoteUpdate(remoteUpdate)
        }
    }

    // Route Staff Public Link / QR code launches directly to Staff/Rider workspace or Staff Unlock screen
    LaunchedEffect(staffPortalRequested, effectiveRole) {
        if (staffPortalRequested) {
            when (effectiveRole) {
                UserRoleTier.OWNER, UserRoleTier.MANAGER -> {
                    selectedDestId = "staff"
                    viewModel.setPortalMode(PortalMode.STAFF)
                    viewModel.showMessage("Staff Workspace opened via Public Link.")
                }
                UserRoleTier.STAFF -> {
                    selectedDestId = "staff"
                    viewModel.setPortalMode(PortalMode.STAFF)
                    viewModel.showMessage("Staff App opened via Public Link.")
                }
                UserRoleTier.RIDER -> {
                    selectedDestId = "rider"
                    viewModel.setPortalMode(PortalMode.RIDER)
                    viewModel.showMessage("Rider App opened via Public Link.")
                }
                UserRoleTier.CUSTOMER -> {
                    selectedDestId = "profile"
                    viewModel.showMessage("Staff Link active: Enter your Staff ID & Passcode below to unlock Staff App.")
                }
            }
            onStaffPortalConsumed()
        }
    }

    // Automatically start & maintain always-on alert monitoring only while account is allowed
    LaunchedEffect(currentUserId, effectiveRole, roleGrant?.staffId, accessDecision.allowed) {
        if (!accessDecision.allowed) {
            LiveOrderAlertService.stop(context)
            IncomingOrderAlarmController.stopAlarm()
        } else {
            LiveOrderAlertService.startOrUpdate(
                context = context,
                userId = currentUserId,
                roleTier = effectiveRole,
                staffId = roleGrant?.staffId.orEmpty()
            )
        }
    }

    // Drive continuous 3-minute ringing alarm audio for Owner, Manager, Staff & Riders while app is open & unlocked
    LaunchedEffect(isOrderAlarmRinging, isAlertRingRole) {
        if (isOrderAlarmRinging && isAlertRingRole) {
            val dur = config?.incomingOrderAlarmSeconds?.toInt()
                ?: IncomingOrderAlarmController.DEFAULT_ALARM_DURATION_SECONDS
            IncomingOrderAlarmController.startContinuousAlarm(context, dur)
        } else if ((!isOrderAlarmRinging || !isAlertRingRole) && !LiveOrderAlertService.isServiceRunning) {
            IncomingOrderAlarmController.stopAlarm()
        }
    }

    // Post high-priority Android notification shade alert when a fresh incoming order arrives in foreground
    LaunchedEffect(pendingIncomingOrders, isAlertRingRole) {
        if (!isAlertRingRole) return@LaunchedEffect
        if (!initializedIncomingNotifSet) {
            pendingIncomingOrders.forEach { notifiedIncomingOrderIds.add(it.id) }
            initializedIncomingNotifSet = true
        } else {
            pendingIncomingOrders.filter { it.id !in notifiedIncomingOrderIds }.forEach { freshOrder ->
                notifiedIncomingOrderIds.add(freshOrder.id)
                val originLabel = if (freshOrder.tableLabel.isNotBlank()) freshOrder.tableLabel else "COD Delivery"
                val title = if (effectiveRole == UserRoleTier.RIDER) {
                    "RIDER ALERT ${freshOrder.orderNumber} ($originLabel)"
                } else {
                    "NEW ORDER ${freshOrder.orderNumber} ($originLabel)"
                }
                val body = if (effectiveRole == UserRoleTier.RIDER) {
                    "Delivery ready/assigned for ${freshOrder.customerName}. Tap to open Rider Portal."
                } else {
                    "Tap Accept or Reject in Oak & Smoke. Alarm rings continuously until handled."
                }
                LocalNotificationHelper.showUrgentOrderNotification(
                    context = context,
                    id = freshOrder.id.hashCode(),
                    title = title,
                    message = body,
                    ringContinuousAlarm = true,
                    alarmDurationSeconds = config?.incomingOrderAlarmSeconds?.toInt()
                        ?: IncomingOrderAlarmController.DEFAULT_ALARM_DURATION_SECONDS
                )
            }
        }
    }

    val configPublicUrl = config?.publicDownloadUrl.orEmpty()
    val configLatestVersionCode = (config?.latestAppVersionCode?.toInt() ?: BuildConfig.VERSION_CODE)
        .coerceAtLeast(BuildConfig.VERSION_CODE)
    val configLatestVersionName = config?.latestAppVersionName?.ifBlank { BuildConfig.VERSION_NAME }
        ?: BuildConfig.VERSION_NAME
    LaunchedEffect(config?.publicDownloadUrl, config?.latestAppVersionCode, config?.latestAppVersionName) {
        config?.let { cfg ->
            AppPwaQrService.cachePublicDownloadUrl(context, cfg.publicDownloadUrl)
            AppPwaQrService.cacheLatestAppVersion(
                context = context,
                versionCode = cfg.latestAppVersionCode.toInt(),
                versionName = cfg.latestAppVersionName
            )
        }
    }
    val activePublicQrUrl = remember(configPublicUrl, configLatestVersionCode, context) {
        AppPwaQrService.resolveTargetUrl(
            context = context,
            target = AppDownloadTarget.PUBLIC_DOWNLOAD,
            configPublicUrl = configPublicUrl,
            latestVersionCode = configLatestVersionCode
        )
    }

    // Apply scanned Table QR deep link straight into Customer Dine-In Menu
    LaunchedEffect(scannedTableLabel) {
        if (!scannedTableLabel.isNullOrBlank()) {
            viewModel.setActiveDineInTable(scannedTableLabel)
            viewModel.setPortalMode(PortalMode.CUSTOMER)
            selectedDestId = "menu"
            viewModel.showMessage("Table QR active: Ordering directly for $scannedTableLabel!")
            onScannedTableConsumed()
        }
    }

    // Carry over any dishes the customer added while browsing in Guest Customer mode
    LaunchedEffect(initialGuestCart) {
        if (initialGuestCart.isNotEmpty()) {
            viewModel.mergeGuestCart(initialGuestCart)
            onGuestCartMerged()
        }
    }

    // Switch destination automatically when user elevates/switches portal mode
    LaunchedEffect(portalMode) {
        selectedDestId = when (portalMode) {
            PortalMode.CUSTOMER -> if (selectedDestId in listOf("menu", "orders", "profile")) selectedDestId else "menu"
            PortalMode.RIDER -> "rider"
            PortalMode.STAFF -> "staff"
            PortalMode.OWNER -> "owner"
        }
    }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(errorMsg) {
        errorMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearError()
        }
    }

    // Mandatory real-time sound & system notifications for Customers, Riders, Staff & Owner (never opt-out gated)
    LaunchedEffect(notifications) {
        if (seenNotifIds.isEmpty()) {
            notifications.forEach { seenNotifIds.add(it.id) }
        } else {
            notifications.filter { !it.read && it.id !in seenNotifIds }.forEach { fresh ->
                seenNotifIds.add(fresh.id)
                val isRiderAlert = effectiveRole == UserRoleTier.RIDER &&
                    (fresh.type.equals("RIDER_READY", ignoreCase = true) ||
                        fresh.title.contains("READY", ignoreCase = true))
                if (isRiderAlert) {
                    LocalNotificationHelper.showUrgentOrderNotification(
                        context = context,
                        id = fresh.id.hashCode(),
                        title = fresh.title,
                        message = fresh.message,
                        ringContinuousAlarm = true,
                        alarmDurationSeconds = config?.incomingOrderAlarmSeconds?.toInt()
                            ?: IncomingOrderAlarmController.DEFAULT_ALARM_DURATION_SECONDS
                    )
                } else {
                    LocalNotificationHelper.showNotification(
                        context = context,
                        id = fresh.id.hashCode(),
                        title = fresh.title,
                        message = fresh.message,
                        withSoundAlert = true
                    )
                }
            }
        }
    }

    val destinations = remember(effectiveRole, unreadCount) {
        buildList {
            add(NavDest("menu", "Menu", Icons.Filled.RestaurantMenu, Icons.Outlined.RestaurantMenu))
            add(NavDest("orders", "Orders", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong))
            if (effectiveRole == UserRoleTier.RIDER || effectiveRole == UserRoleTier.MANAGER || effectiveRole == UserRoleTier.OWNER) {
                add(NavDest("rider", "Rider", Icons.Filled.DeliveryDining, Icons.Outlined.DeliveryDining))
            }
            if (effectiveRole == UserRoleTier.STAFF || effectiveRole == UserRoleTier.MANAGER || effectiveRole == UserRoleTier.OWNER) {
                add(NavDest("staff", "Staff", Icons.Filled.Badge, Icons.Outlined.Badge))
            }
            if (effectiveRole == UserRoleTier.STAFF || effectiveRole == UserRoleTier.RIDER || effectiveRole == UserRoleTier.MANAGER || effectiveRole == UserRoleTier.OWNER) {
                add(NavDest("duty", "Duty", Icons.Filled.EventNote, Icons.Outlined.EventNote))
            }
            if (effectiveRole == UserRoleTier.OWNER || effectiveRole == UserRoleTier.MANAGER) {
                val adminLabel = if (effectiveRole == UserRoleTier.MANAGER) "Manager" else "Owner"
                add(NavDest("owner", adminLabel, Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings))
            }
            add(NavDest("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person, badgeCount = unreadCount))
        }
    }

    BackHandler(enabled = selectedDestId != "menu") {
        selectedDestId = "menu"
        viewModel.setPortalMode(PortalMode.CUSTOMER)
    }

    // Immediately lock out customers blocked by the Owner
    if (!accessDecision.allowed && accessDecision.reason == StaffAccessLockReason.USER_BLOCKED) {
        AccountBlockedScreen(
            headline = accessDecision.headline,
            detail = accessDecision.detail,
            onSignOut = {
                LiveOrderAlertService.stop(context)
                IncomingOrderAlarmController.stopAlarm()
                AuthManager.signOut(credentialManager, scope)
            }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp
        val maxContentWidth = if (maxWidth >= 840.dp) 1280.dp else 860.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Oak & Smoke",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Hasilpur · PKR",
                                style = MaterialTheme.typography.labelSmall,
                                color = SmokedAmber
                            )
                        }
                    },
                    actions = {
                        TopBarQrPwaActionButton(
                            onClick = { showPwaQrModal = true }
                        )
                        StatusPill(
                            label = if (effectiveRole == UserRoleTier.CUSTOMER) "Guest" else effectiveRole.displayLabel,
                            color = if (effectiveRole == UserRoleTier.CUSTOMER) SmokedAmber else CorianderGreen,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedDestId == dest.id
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedDestId = dest.id },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (dest.badgeCount > 0) {
                                                Badge(containerColor = SmokedAmber, contentColor = CharcoalDeep) {
                                                    Text(dest.badgeCount.coerceAtMost(99).toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CharcoalDeep,
                                    selectedTextColor = SmokedAmber,
                                    indicatorColor = SmokedAmber
                                ),
                                modifier = Modifier.testTag("nav_item_${dest.id}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        destinations.forEach { dest ->
                            val selected = selectedDestId == dest.id
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedDestId = dest.id },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (dest.badgeCount > 0) {
                                                Badge(containerColor = SmokedAmber, contentColor = CharcoalDeep) {
                                                    Text(dest.badgeCount.coerceAtMost(99).toString())
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CharcoalDeep,
                                    selectedTextColor = SmokedAmber,
                                    indicatorColor = SmokedAmber
                                ),
                                modifier = Modifier.testTag("nav_rail_${dest.id}")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OfflineStatusBanner(isOnline = isOnline)
                    AppUpdateAvailableBanner(
                        remoteUpdate = remoteUpdate,
                        playState = playUpdateState,
                        onTriggerUpdate = { onTriggerAppUpdate(remoteUpdate.mandatory) },
                        modifier = Modifier.widthIn(max = maxContentWidth)
                    )
                    if (isAlertRingRole) {
                        IncomingOrderAlarmBanner(
                            pendingOrders = pendingIncomingOrders,
                            isRinging = isOrderAlarmRinging,
                            isTestAlarmActive = isTestAlarmActive,
                            remainingSeconds = alarmRemainingSeconds,
                            onAcceptOrder = { order -> viewModel.acceptIncomingOrder(order) },
                            onRequestRejectOrder = { order -> rejectCandidateOrder = order },
                            onMuteAlarm = { viewModel.muteCurrentIncomingAlarm() },
                            onStopTestAlarm = { viewModel.stopTestOrderAlarm() },
                            onOpenQueueSheet = { showIncomingQueueSheet = true },
                            modifier = Modifier.widthIn(max = maxContentWidth)
                        )
                    }
                    if (effectiveRole != UserRoleTier.OWNER &&
                        effectiveRole != UserRoleTier.CUSTOMER &&
                        accessDecision.allowed &&
                        accessDecision.activeGrantLabel.isNotBlank() &&
                        selectedDestId in listOf("rider", "staff", "duty", "owner")
                    ) {
                        Surface(
                            color = CorianderGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = maxContentWidth)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "✓ ${accessDecision.activeGrantLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = CorianderGreen,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = maxContentWidth)
                    ) {
                        val isStaffWorkspaceTab = selectedDestId in listOf("rider", "staff", "duty", "owner")
                        if (isStaffWorkspaceTab && effectiveRole != UserRoleTier.OWNER && !accessDecision.allowed) {
                            StaffAppLockedScreen(
                                decision = accessDecision,
                                config = config,
                                onSwitchToCustomerMenu = {
                                    selectedDestId = "menu"
                                    viewModel.setPortalMode(PortalMode.CUSTOMER)
                                },
                                onSignOut = {
                                    LiveOrderAlertService.stop(context)
                                    IncomingOrderAlarmController.stopAlarm()
                                    AuthManager.signOut(credentialManager, scope)
                                }
                            )
                        } else {
                            when (selectedDestId) {
                                "menu" -> CustomerMenuScreen(
                                    viewModel = viewModel,
                                    onNavigateToOrders = {
                                        customerHubInitialTab = 0
                                        selectedDestId = "orders"
                                    },
                                    onNavigateToProfile = { selectedDestId = "profile" }
                                )
                                "orders" -> CustomerOrdersReservationsScreen(
                                    viewModel = viewModel,
                                    initialTab = customerHubInitialTab,
                                    onNavigateToMenu = { selectedDestId = "menu" }
                                )
                                "rider" -> RiderPortalScreen(viewModel = viewModel)
                                "staff" -> StaffOperationsScreen(viewModel = viewModel)
                                "duty" -> StaffDutySystemScreen(viewModel = viewModel)
                                "owner" -> OwnerDashboardScreen(viewModel = viewModel)
                                else -> ProfileAndAlertsScreen(
                                    viewModel = viewModel,
                                    onSignOut = {
                                        LiveOrderAlertService.stop(context)
                                        AuthManager.signOut(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPwaQrModal) {
        PwaDownloadAndQrModal(
            onDismiss = { showPwaQrModal = false },
            onFeedback = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            },
            configPublicDownloadUrl = configPublicUrl,
            canEditDownloadUrl = effectiveRole == UserRoleTier.OWNER || effectiveRole == UserRoleTier.MANAGER,
            onSaveCustomDownloadUrl = { updatedUrl ->
                viewModel.updatePublicDownloadUrl(updatedUrl)
            },
            latestVersionCode = configLatestVersionCode,
            latestVersionName = configLatestVersionName
        )
    }

    if (showIncomingQueueSheet && isAlertRingRole) {
        IncomingOrdersQueueSheet(
            pendingOrders = pendingIncomingOrders,
            isRinging = isOrderAlarmRinging,
            remainingSeconds = alarmRemainingSeconds,
            onDismiss = { showIncomingQueueSheet = false },
            onAcceptOrder = { order ->
                viewModel.acceptIncomingOrder(order)
                if (pendingIncomingOrders.size <= 1) showIncomingQueueSheet = false
            },
            onRequestRejectOrder = { order -> rejectCandidateOrder = order },
            onMuteAlarm = { viewModel.muteCurrentIncomingAlarm() }
        )
    }

    rejectCandidateOrder?.let { targetOrder ->
        RejectIncomingOrderDialog(
            order = targetOrder,
            onDismiss = { rejectCandidateOrder = null },
            onConfirmReject = {
                viewModel.rejectIncomingOrder(targetOrder)
                rejectCandidateOrder = null
                if (pendingIncomingOrders.size <= 1) showIncomingQueueSheet = false
            }
        )
    }

    if (remoteUpdate.mandatory) {
        MandatoryAppUpdateDialog(
            remoteUpdate = remoteUpdate,
            onUpdateNow = { onTriggerAppUpdate(true) }
        )
    }
}
