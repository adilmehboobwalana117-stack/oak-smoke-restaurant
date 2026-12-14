package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminFinanceRepository
import com.example.data.CartLine
import com.example.data.DiningTable
import com.example.data.DishVariety
import com.example.data.DutyAttendanceStatus
import com.example.data.ExpenseCategory
import com.example.data.ExpenseEntry
import com.example.data.ExpensePaymentStatus
import com.example.data.FeedbackCategory
import com.example.data.FeedbackEntry
import com.example.data.InventoryCategory
import com.example.data.InventoryItem
import com.example.data.MenuCategoryRecord
import com.example.data.MenuItem
import com.example.data.NotificationItem
import com.example.data.OfflinePosVault
import com.example.data.OrderChannel
import com.example.data.OrderRecord
import com.example.data.OrderStatus
import com.example.data.OrderType
import com.example.data.PermanentVendor
import com.example.data.ReservationRecord
import com.example.data.ReservationStatus
import com.example.data.RestaurantConfig
import com.example.data.RestaurantRepository
import com.example.data.RoleGrant
import com.example.data.SalaryCycle
import com.example.data.SalaryPaymentMethod
import com.example.data.SalaryPayoutStatus
import com.example.data.PrinterPaperSize
import com.example.data.SavedThermalPrinter
import com.example.data.SeatingZone
import com.example.data.SpiceLevel
import com.example.data.StaffDutyLog
import com.example.data.StaffMember
import com.example.data.StaffSalaryPayout
import com.example.data.StaffShiftType
import com.example.data.UserProfile
import com.example.data.UserRoleTier
import com.example.data.VendorPaymentMethod
import com.example.data.cartItemKey
import com.example.data.computeStaffCredHash
import com.example.data.currentMonthKey
import com.example.data.currentTimeHHmm
import com.example.data.defaultMenuCategories
import com.example.data.encodeDishVarieties
import com.example.data.evaluateDeliveryAvailability
import com.example.data.formatPkr
import com.example.data.parsedVarieties
import com.example.data.resolveCartLines
import com.example.data.shiftMonthKey
import com.example.data.todayDateKey
import com.example.services.FinancialReportService
import com.example.services.FinancialReportSnapshot
import com.example.services.IncomingOrderAlarmController
import com.example.services.MonthlyTrendPoint
import com.example.services.NetworkConnectivityObserver
import com.example.services.ReportPeriod
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PortalMode(val label: String) {
    CUSTOMER("Customer"),
    RIDER("Rider"),
    STAFF("Staff Ops"),
    OWNER("Owner Admin")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class RestaurantViewModel(
    private val appContext: Context,
    private val repo: RestaurantRepository,
    private val adminRepo: AdminFinanceRepository,
    private val connectivityObserver: NetworkConnectivityObserver,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String,
    val userEmailVerified: Boolean
) : ViewModel() {

    private companion object {
        const val TAG = "RestaurantVM"
        const val STOP_TIMEOUT_MS = 5000L
        const val BOOTSTRAP_ADMIN_EMAIL = "adilmehboobwalana117@gmail.com"
        const val ORDER_ALARM_DURATION_SEC = IncomingOrderAlarmController.DEFAULT_ALARM_DURATION_SECONDS
    }

    private fun <T> Flow<T>.toSafeStateFlow(initial: T, label: String): StateFlow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w(TAG, "Stream error ($label): ${root.message}", root)
            _errorMessage.value = root.message ?: "Unable to sync $label"
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initial)

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w(TAG, "UiState stream error ($label): ${root.message}", root)
                emit(UiState.Error(root.message ?: "Failed to load $label"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _portalMode = MutableStateFlow(PortalMode.CUSTOMER)
    val portalMode: StateFlow<PortalMode> = _portalMode.asStateFlow()

    private val _cartQuantities = MutableStateFlow<Map<String, Int>>(emptyMap())
    val cartQuantities: StateFlow<Map<String, Int>> = _cartQuantities.asStateFlow()

    private val _activeDineInTable = MutableStateFlow<String?>(null)
    val activeDineInTable: StateFlow<String?> = _activeDineInTable.asStateFlow()

    val isOnline: StateFlow<Boolean> = connectivityObserver.observeIsOnline()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), true)

    val config: StateFlow<RestaurantConfig?> = repo.observeConfig(currentUserId)
        .toSafeStateFlow(null, "restaurantConfig")

    val roleGrant: StateFlow<RoleGrant?> = repo.observeRoleGrant(currentUserId)
        .toSafeStateFlow(null, "roleGrant")

    val userProfile: StateFlow<UserProfile?> = repo.observeUserProfile(currentUserId)
        .toSafeStateFlow(null, "userProfile")

    val isBootstrapAdmin: Boolean =
        userEmailVerified && userEmail.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)

    val effectiveRole: StateFlow<UserRoleTier> = roleGrant
        .map { grant ->
            when {
                isBootstrapAdmin -> UserRoleTier.OWNER
                grant != null -> UserRoleTier.fromRaw(grant.role)
                else -> UserRoleTier.CUSTOMER
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            if (isBootstrapAdmin) UserRoleTier.OWNER else UserRoleTier.CUSTOMER
        )

    val menuState: StateFlow<UiState<List<MenuItem>>> = repo.observeMenuItems(currentUserId)
        .toUiStateFlow("menu")

    val menuItems: StateFlow<List<MenuItem>> = menuState
        .map { (it as? UiState.Success)?.data ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val rawMenuCategories: StateFlow<List<MenuCategoryRecord>> =
        repo.observeMenuCategories(currentUserId)
            .toSafeStateFlow(emptyList(), "menuCategories")

    val hasCustomCategoriesSynced: StateFlow<Boolean> = rawMenuCategories
        .map { it.isNotEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val menuCategories: StateFlow<List<MenuCategoryRecord>> = rawMenuCategories
        .map { list -> if (list.isNotEmpty()) list else defaultMenuCategories() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), defaultMenuCategories())

    val diningTables: StateFlow<List<DiningTable>> = repo.observeDiningTables(currentUserId)
        .toSafeStateFlow(emptyList(), "diningTables")

    val cartLines: StateFlow<List<CartLine>> = combine(menuItems, _cartQuantities) { items, qtys ->
        resolveCartLines(items, qtys)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val customerOrders: StateFlow<List<OrderRecord>> = repo.observeCustomerOrders(currentUserId)
        .toSafeStateFlow(emptyList(), "customerOrders")

    val customerReservations: StateFlow<List<ReservationRecord>> =
        repo.observeCustomerReservations(currentUserId)
            .toSafeStateFlow(emptyList(), "customerReservations")

    val customerFeedback: StateFlow<List<FeedbackEntry>> =
        repo.observeCustomerFeedback(currentUserId)
            .toSafeStateFlow(emptyList(), "customerFeedback")

    // Offline Vault queued orders & expenses (merged seamlessly into Kitchen Queue & Reports)
    private val _queuedOfflineOrders = MutableStateFlow(OfflinePosVault.loadQueuedOfflineOrders(appContext))
    val queuedOfflineOrders: StateFlow<List<OrderRecord>> = _queuedOfflineOrders.asStateFlow()

    private val _queuedOfflineExpenses = MutableStateFlow(OfflinePosVault.loadQueuedOfflineExpenses(appContext))
    val queuedOfflineExpenses: StateFlow<List<ExpenseEntry>> = _queuedOfflineExpenses.asStateFlow()

    private val _savedThermalPrinter = MutableStateFlow(OfflinePosVault.loadPrinterPreference(appContext))
    val savedThermalPrinter: StateFlow<SavedThermalPrinter?> = _savedThermalPrinter.asStateFlow()

    private val _printerPaperSize = MutableStateFlow(OfflinePosVault.loadPrinterPaperSize(appContext))
    val printerPaperSize: StateFlow<PrinterPaperSize> = _printerPaperSize.asStateFlow()

    private val _selectedDutyMonthKey = MutableStateFlow(currentMonthKey())
    val selectedDutyMonthKey: StateFlow<String> = _selectedDutyMonthKey.asStateFlow()

    // Role-gated Rider, Staff & Owner streams (ONLY attach after role elevation!)
    private val cloudAllOrders: StateFlow<List<OrderRecord>> = effectiveRole
        .flatMapLatest { role ->
            if (role != UserRoleTier.CUSTOMER) repo.observeAllOrders(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "allOrders")

    val allOrders: StateFlow<List<OrderRecord>> = combine(cloudAllOrders, _queuedOfflineOrders) { cloud, local ->
        val cloudIds = cloud.map { it.id }.toSet()
        val onlyLocal = local.filter { it.id !in cloudIds }
        (onlyLocal + cloud).sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // 3-Minute Continuous Incoming Order Sound Alarm state (Owner, Manager & Staff)
    val pendingIncomingOrders: StateFlow<List<OrderRecord>> =
        combine(effectiveRole, allOrders) { role, orders ->
            val isAdminOrStaff = role == UserRoleTier.OWNER ||
                role == UserRoleTier.MANAGER ||
                role == UserRoleTier.STAFF
            if (!isAdminOrStaff) {
                emptyList()
            } else {
                orders
                    .filter { it.status == OrderStatus.PLACED.name }
                    .sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _orderAlarmEnabled = MutableStateFlow(true)
    val orderAlarmEnabled: StateFlow<Boolean> = _orderAlarmEnabled.asStateFlow()

    private val _alarmRemainingSeconds = MutableStateFlow(0)
    val alarmRemainingSeconds: StateFlow<Int> = _alarmRemainingSeconds.asStateFlow()

    private val _isTestAlarmActive = MutableStateFlow(false)
    val isTestAlarmActive: StateFlow<Boolean> = _isTestAlarmActive.asStateFlow()

    private val _silencedOrderIds = MutableStateFlow<Set<String>>(emptySet())

    private val hasUnsilencedPendingOrders: StateFlow<Boolean> =
        combine(pendingIncomingOrders, _silencedOrderIds) { pending, silenced ->
            pending.any { it.id !in silenced }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    private val alarmEligibility: StateFlow<Pair<Boolean, Boolean>> =
        combine(effectiveRole, orderAlarmEnabled, isTestAlarmActive) { role, enabled, testActive ->
            val isAdminOrStaff = role == UserRoleTier.OWNER ||
                role == UserRoleTier.MANAGER ||
                role == UserRoleTier.STAFF
            (isAdminOrStaff && testActive) to (isAdminOrStaff && enabled)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false to false)

    val isOrderAlarmRinging: StateFlow<Boolean> =
        combine(alarmEligibility, alarmRemainingSeconds, hasUnsilencedPendingOrders) { (testEligible, realEligible), remaining, hasUnsilenced ->
            remaining > 0 && (testEligible || (realEligible && hasUnsilenced))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    private var alarmCountdownJob: Job? = null
    private var hasSeenFirstIncomingBatch = false
    private val knownIncomingOrderIds = mutableSetOf<String>()

    val pendingSyncOrderIds: StateFlow<Set<String>> = effectiveRole
        .flatMapLatest { role ->
            if (role != UserRoleTier.CUSTOMER) repo.observePendingSyncOrderIds(currentUserId)
            else flowOf(emptySet())
        }
        .toSafeStateFlow(emptySet(), "pendingSyncOrders")

    val allReservations: StateFlow<List<ReservationRecord>> = effectiveRole
        .flatMapLatest { role ->
            if (role != UserRoleTier.CUSTOMER && role != UserRoleTier.RIDER) repo.observeAllReservations(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "allReservations")

    val allFeedback: StateFlow<List<FeedbackEntry>> = effectiveRole
        .flatMapLatest { role ->
            if (role != UserRoleTier.CUSTOMER && role != UserRoleTier.RIDER) repo.observeAllFeedback(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "allFeedback")

    val inventoryItems: StateFlow<List<InventoryItem>> = effectiveRole
        .flatMapLatest { role ->
            if (role != UserRoleTier.CUSTOMER && role != UserRoleTier.RIDER) adminRepo.observeInventory(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "inventory")

    val ownStaffRecord: StateFlow<StaffMember?> = effectiveRole
        .flatMapLatest { role ->
            if (role != UserRoleTier.CUSTOMER) adminRepo.observeOwnStaffRecord(currentUserId)
            else flowOf(null)
        }
        .toSafeStateFlow(null, "ownStaffRecord")

    val allStaffMembers: StateFlow<List<StaffMember>> = effectiveRole
        .flatMapLatest { role ->
            if (role == UserRoleTier.OWNER || role == UserRoleTier.MANAGER) adminRepo.observeAllStaffMembers(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "allStaffMembers")

    val allRiders: StateFlow<List<StaffMember>> = allStaffMembers
        .map { members -> members.filter { it.roleTier == UserRoleTier.RIDER.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val cloudExpenses: StateFlow<List<ExpenseEntry>> = effectiveRole
        .flatMapLatest { role ->
            if (role == UserRoleTier.OWNER || role == UserRoleTier.MANAGER) adminRepo.observeExpenses(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "expenses")

    val expenses: StateFlow<List<ExpenseEntry>> = combine(cloudExpenses, _queuedOfflineExpenses) { cloud, local ->
        val cloudIds = cloud.map { it.id }.toSet()
        val onlyLocal = local.filter { it.id !in cloudIds }
        (onlyLocal + cloud).sortedByDescending { it.createdAt?.seconds ?: Long.MAX_VALUE }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    // Permanent Vendors directory with bank details (Owner & Manager)
    val permanentVendors: StateFlow<List<PermanentVendor>> = effectiveRole
        .flatMapLatest { role ->
            if (role == UserRoleTier.OWNER || role == UserRoleTier.MANAGER) adminRepo.observeVendors(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "vendors")

    // Both Owner & Manager have full control over Customer Loyalty Directory
    val allUsers: StateFlow<List<UserProfile>> = effectiveRole
        .flatMapLatest { role ->
            if (role == UserRoleTier.OWNER || role == UserRoleTier.MANAGER) adminRepo.observeAllUsers(currentUserId)
            else flowOf(emptyList())
        }
        .toSafeStateFlow(emptyList(), "allUsers")

    // 1-Month Staff Duty & Attendance Logs (Owner/Manager sees all; Staff/Rider sees own)
    val monthlyDutyLogs: StateFlow<List<StaffDutyLog>> = combine(effectiveRole, _selectedDutyMonthKey) { role, month ->
        role to month
    }.flatMapLatest { (role, month) ->
        when (role) {
            UserRoleTier.OWNER, UserRoleTier.MANAGER -> adminRepo.observeAllDutyLogsForMonth(currentUserId, month)
            UserRoleTier.STAFF, UserRoleTier.RIDER -> adminRepo.observeOwnDutyLogsForMonth(currentUserId, month)
            UserRoleTier.CUSTOMER -> flowOf(emptyList())
        }
    }.toSafeStateFlow(emptyList(), "staffDutyLogs")

    // Monthly & Daily Staff Salary Payouts (Owner/Manager sees all; Staff/Rider sees own slips)
    val salaryPayouts: StateFlow<List<StaffSalaryPayout>> = effectiveRole
        .flatMapLatest { role ->
            when (role) {
                UserRoleTier.OWNER, UserRoleTier.MANAGER -> adminRepo.observeAllSalaryPayouts(currentUserId)
                UserRoleTier.STAFF, UserRoleTier.RIDER -> adminRepo.observeOwnSalaryPayouts(currentUserId)
                UserRoleTier.CUSTOMER -> flowOf(emptyList())
            }
        }
        .toSafeStateFlow(emptyList(), "staffSalaryPayouts")

    private val personalNotifs: Flow<List<NotificationItem>> =
        repo.observePersonalNotifications(currentUserId)
    private val broadcastNotifs: Flow<List<NotificationItem>> =
        repo.observeBroadcastNotifications(currentUserId)
    private val staffNotifs: Flow<List<NotificationItem>> = effectiveRole.flatMapLatest { role ->
        if (role == UserRoleTier.STAFF || role == UserRoleTier.MANAGER || role == UserRoleTier.OWNER) {
            repo.observeStaffNotifications(currentUserId)
        } else {
            flowOf(emptyList())
        }
    }
    private val riderNotifs: Flow<List<NotificationItem>> = effectiveRole.flatMapLatest { role ->
        if (role != UserRoleTier.CUSTOMER) repo.observeRiderNotifications(currentUserId)
        else flowOf(emptyList())
    }

    val notifications: StateFlow<List<NotificationItem>> =
        combine(personalNotifs, broadcastNotifs, staffNotifs, riderNotifs) { p, b, s, r ->
            (p + b + s + r)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.toSafeStateFlow(emptyList(), "notifications")

    val unreadNotificationCount: StateFlow<Int> = notifications
        .map { list -> list.count { !it.read } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0)

    val dailyReport: StateFlow<FinancialReportSnapshot> =
        combine(allOrders, expenses, allStaffMembers, permanentVendors) { ord, exp, stf, vendors ->
            FinancialReportService.buildSnapshot(ReportPeriod.DAILY, ord, exp, stf, vendors)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            FinancialReportService.buildSnapshot(ReportPeriod.DAILY, emptyList(), emptyList(), emptyList(), emptyList())
        )

    val monthlyReport: StateFlow<FinancialReportSnapshot> =
        combine(allOrders, expenses, allStaffMembers, permanentVendors) { ord, exp, stf, vendors ->
            FinancialReportService.buildSnapshot(ReportPeriod.MONTHLY, ord, exp, stf, vendors)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            FinancialReportService.buildSnapshot(ReportPeriod.MONTHLY, emptyList(), emptyList(), emptyList(), emptyList())
        )

    val monthlyTrends: StateFlow<List<MonthlyTrendPoint>> =
        combine(allOrders, expenses) { ord, exp ->
            FinancialReportService.buildMonthlyTrends(ord, exp)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private fun activeAlarmDurationSec(): Int =
        (config.value?.incomingOrderAlarmSeconds?.toInt() ?: ORDER_ALARM_DURATION_SEC).coerceIn(15, 600)

    init {
        viewModelScope.launch {
            repo.ensureUserProfileExists(userDisplayName, userEmail)
        }
        // Auto-cache menu, tables, categories, staff credentials, and config into OfflinePosVault for zero-internet POS
        viewModelScope.launch {
            menuItems.collect { items -> if (items.isNotEmpty()) OfflinePosVault.cacheMenuItems(appContext, items) }
        }
        viewModelScope.launch {
            diningTables.collect { tbls -> if (tbls.isNotEmpty()) OfflinePosVault.cacheDiningTables(appContext, tbls) }
        }
        viewModelScope.launch {
            menuCategories.collect { cats -> if (cats.isNotEmpty()) OfflinePosVault.cacheCategories(appContext, cats) }
        }
        viewModelScope.launch {
            allStaffMembers.collect { members -> if (members.isNotEmpty()) OfflinePosVault.cacheStaffCredentials(appContext, members) }
        }
        viewModelScope.launch {
            ownStaffRecord.collect { own ->
                if (own != null) OfflinePosVault.cacheStaffCredentials(appContext, listOf(own))
            }
        }
        viewModelScope.launch {
            config.collect { cfg ->
                if (cfg != null) {
                    OfflinePosVault.cacheRestaurantConfig(appContext, cfg)
                    if (cfg.restaurantPhoneNumber.isNotBlank()) {
                        OfflinePosVault.saveRestaurantPhoneNumber(appContext, cfg.restaurantPhoneNumber)
                    }
                    if (cfg.ownerWhatsAppNumber.isNotBlank()) {
                        OfflinePosVault.saveOwnerWhatsAppNumber(appContext, cfg.ownerWhatsAppNumber)
                    }
                    _orderAlarmEnabled.value = cfg.incomingOrderAlarmEnabled
                }
            }
        }
        // Auto-sync any queued offline orders/expenses from OfflinePosVault whenever device is online & elevated
        viewModelScope.launch {
            combine(isOnline, effectiveRole) { online, role -> online to role }
                .collect { (online, role) ->
                    if (online && role != UserRoleTier.CUSTOMER) {
                        syncQueuedOfflineDataNow(silent = true)
                    }
                }
        }
        viewModelScope.launch {
            pendingIncomingOrders.collect { pending ->
                val currentIds = pending.map { it.id }.toSet()
                _silencedOrderIds.value = _silencedOrderIds.value.intersect(currentIds)

                if (pending.isEmpty()) {
                    if (!_isTestAlarmActive.value) {
                        stopAlarmCountdownInternal()
                    }
                    knownIncomingOrderIds.clear()
                    hasSeenFirstIncomingBatch = true
                    return@collect
                }

                val brandNewOrders = pending.filter { it.id !in knownIncomingOrderIds }
                knownIncomingOrderIds.addAll(currentIds)
                val targetDuration = activeAlarmDurationSec()

                if (!hasSeenFirstIncomingBatch) {
                    hasSeenFirstIncomingBatch = true
                    val nowSec = System.currentTimeMillis() / 1000L
                    val newestSec = pending.firstOrNull()?.createdAt?.seconds ?: nowSec
                    val ageSec = (nowSec - newestSec).coerceAtLeast(0L).toInt()
                    val remaining = (targetDuration - ageSec).coerceIn(0, targetDuration)
                    if (remaining > 0 && _orderAlarmEnabled.value) {
                        startAlarmCountdown(remaining)
                    }
                } else if (brandNewOrders.isNotEmpty() && _orderAlarmEnabled.value) {
                    _isTestAlarmActive.value = false
                    startAlarmCountdown(targetDuration)
                }
            }
        }
    }

    fun updateThermalPrinter(printer: SavedThermalPrinter?) {
        OfflinePosVault.savePrinterPreference(appContext, printer)
        _savedThermalPrinter.value = printer
        _printerPaperSize.value = OfflinePosVault.loadPrinterPaperSize(appContext)
    }

    fun updatePrinterPaperSize(size: PrinterPaperSize) {
        OfflinePosVault.savePrinterPaperSize(appContext, size)
        _printerPaperSize.value = size
        _savedThermalPrinter.value = OfflinePosVault.loadPrinterPreference(appContext)
        _snackbarMessage.value = "Printer paper size set to ${size.displayLabel} (${size.subtitle})."
    }

    fun syncQueuedOfflineDataNow(silent: Boolean = false) {
        viewModelScope.launch {
            val orders = OfflinePosVault.loadQueuedOfflineOrders(appContext)
            val exps = OfflinePosVault.loadQueuedOfflineExpenses(appContext)
            if (orders.isEmpty() && exps.isEmpty()) {
                if (!silent) _snackbarMessage.value = "All offline orders & expenses are already synced."
                return@launch
            }
            var syncedOrders = 0
            orders.forEach { ord ->
                adminRepo.syncOfflineOrderToCloud(ord).onSuccess {
                    OfflinePosVault.removeQueuedOfflineOrder(appContext, ord.id)
                    syncedOrders++
                }
            }
            var syncedExps = 0
            val role = effectiveRole.value
            if (role == UserRoleTier.OWNER || role == UserRoleTier.MANAGER) {
                exps.forEach { exp ->
                    adminRepo.syncOfflineExpenseToCloud(exp).onSuccess {
                        OfflinePosVault.removeQueuedOfflineExpense(appContext, exp.id)
                        syncedExps++
                    }
                }
            }
            _queuedOfflineOrders.value = OfflinePosVault.loadQueuedOfflineOrders(appContext)
            _queuedOfflineExpenses.value = OfflinePosVault.loadQueuedOfflineExpenses(appContext)
            if (syncedOrders > 0 || syncedExps > 0) {
                _snackbarMessage.value = "Synced $syncedOrders offline order(s) & $syncedExps expense(s) to cloud!"
            } else if (!silent) {
                _snackbarMessage.value = "Offline queue still pending internet connection."
            }
        }
    }

    private fun startAlarmCountdown(seconds: Int) {
        alarmCountdownJob?.cancel()
        val maxDur = activeAlarmDurationSec()
        _alarmRemainingSeconds.value = seconds.coerceIn(0, maxDur)
        alarmCountdownJob = viewModelScope.launch {
            while (_alarmRemainingSeconds.value > 0) {
                delay(1000L)
                _alarmRemainingSeconds.value = (_alarmRemainingSeconds.value - 1).coerceAtLeast(0)
            }
            _isTestAlarmActive.value = false
        }
    }

    private fun stopAlarmCountdownInternal() {
        alarmCountdownJob?.cancel()
        alarmCountdownJob = null
        _alarmRemainingSeconds.value = 0
    }

    fun setOrderAlarmEnabled(enabled: Boolean) {
        _orderAlarmEnabled.value = enabled
        if (!enabled) {
            _isTestAlarmActive.value = false
            stopAlarmCountdownInternal()
            _snackbarMessage.value = "3-minute order sound alarm turned OFF."
        } else {
            _snackbarMessage.value = "3-minute continuous order alarm armed."
            val unsilenced = pendingIncomingOrders.value.filter { it.id !in _silencedOrderIds.value }
            if (unsilenced.isNotEmpty() && _alarmRemainingSeconds.value == 0) {
                startAlarmCountdown(ORDER_ALARM_DURATION_SEC)
            }
        }
    }

    fun muteCurrentIncomingAlarm() {
        val currentIds = pendingIncomingOrders.value.map { it.id }.toSet()
        _silencedOrderIds.value = _silencedOrderIds.value + currentIds
        _isTestAlarmActive.value = false
        stopAlarmCountdownInternal()
        _snackbarMessage.value = "Alarm silenced for current order(s). Armed for next order."
    }

    fun startTestOrderAlarm() {
        _isTestAlarmActive.value = true
        startAlarmCountdown(ORDER_ALARM_DURATION_SEC)
        _snackbarMessage.value = "Testing 3-minute continuous order alarm — tap Stop anytime."
    }

    fun stopTestOrderAlarm() {
        _isTestAlarmActive.value = false
        val hasRealUnsilenced = pendingIncomingOrders.value.any { it.id !in _silencedOrderIds.value }
        if (!hasRealUnsilenced || !_orderAlarmEnabled.value) {
            stopAlarmCountdownInternal()
        }
    }

    fun acceptIncomingOrder(order: OrderRecord) {
        _silencedOrderIds.value = _silencedOrderIds.value + order.id
        _isTestAlarmActive.value = false
        val remainingUnsilenced = pendingIncomingOrders.value.any { it.id != order.id && it.id !in _silencedOrderIds.value }
        if (!remainingUnsilenced) {
            stopAlarmCountdownInternal()
        }
        advanceOrderStatus(order, OrderStatus.GRILLING)
    }

    fun rejectIncomingOrder(order: OrderRecord) {
        _silencedOrderIds.value = _silencedOrderIds.value + order.id
        _isTestAlarmActive.value = false
        val remainingUnsilenced = pendingIncomingOrders.value.any { it.id != order.id && it.id !in _silencedOrderIds.value }
        if (!remainingUnsilenced) {
            stopAlarmCountdownInternal()
        }
        advanceOrderStatus(order, OrderStatus.CANCELLED)
    }

    override fun onCleared() {
        stopAlarmCountdownInternal()
        super.onCleared()
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun setPortalMode(mode: PortalMode) {
        val role = effectiveRole.value
        when (mode) {
            PortalMode.CUSTOMER -> _portalMode.value = PortalMode.CUSTOMER
            PortalMode.RIDER -> {
                if (role == UserRoleTier.RIDER || role == UserRoleTier.MANAGER || role == UserRoleTier.OWNER) {
                    _portalMode.value = PortalMode.RIDER
                } else {
                    _snackbarMessage.value = "Unlock Rider access with your Rider ID & Passcode first."
                }
            }
            PortalMode.STAFF -> {
                if (role == UserRoleTier.STAFF || role == UserRoleTier.MANAGER || role == UserRoleTier.OWNER) {
                    _portalMode.value = PortalMode.STAFF
                } else {
                    _snackbarMessage.value = "Unlock Staff access with your Staff ID & Passcode first."
                }
            }
            PortalMode.OWNER -> {
                if (role == UserRoleTier.OWNER || role == UserRoleTier.MANAGER) _portalMode.value = PortalMode.OWNER
                else _snackbarMessage.value = "Owner or Manager tier required."
            }
        }
    }

    fun incrementCart(itemId: String) {
        _cartQuantities.value = _cartQuantities.value.toMutableMap().apply {
            put(itemId, (get(itemId) ?: 0) + 1)
        }
    }

    fun decrementCart(itemId: String) {
        _cartQuantities.value = _cartQuantities.value.toMutableMap().apply {
            val next = (get(itemId) ?: 0) - 1
            if (next <= 0) remove(itemId) else put(itemId, next)
        }
    }

    fun clearCart() {
        _cartQuantities.value = emptyMap()
    }

    fun setActiveDineInTable(tableLabel: String?) {
        val cleaned = tableLabel?.trim()?.take(40).orEmpty()
        _activeDineInTable.value = cleaned.ifBlank { null }
    }

    fun mergeGuestCart(guestQuantities: Map<String, Int>) {
        if (guestQuantities.isEmpty()) return
        _cartQuantities.value = _cartQuantities.value.toMutableMap().apply {
            guestQuantities.forEach { (id, qty) ->
                if (qty > 0) put(id, (get(id) ?: 0) + qty)
            }
        }
    }

    /**
     * Re-adds available items from a previous order into the active customer cart for 1-tap reordering.
     */
    fun reorderFromOrder(order: OrderRecord): Int {
        val availableMenu = ((menuState.value as? UiState.Success)?.data ?: emptyList())
            .filter { it.available }
        if (availableMenu.isEmpty()) {
            _snackbarMessage.value = "Menu is still loading. Try again in a moment."
            return 0
        }
        val nextCart = _cartQuantities.value.toMutableMap()
        var addedCount = 0
        val detailLines = order.itemsDetail
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()

        for (rawLine in detailLines) {
            val parts = rawLine.split("||")
            val qty = parts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(1, 25) ?: continue
            val displayName = parts.getOrNull(1)?.trim().orEmpty()
            if (displayName.isBlank()) continue
            val matchedDish = availableMenu.firstOrNull { dish ->
                displayName.equals(dish.name, ignoreCase = true) ||
                    displayName.startsWith("${dish.name} (", ignoreCase = true)
            } ?: continue
            val varieties = matchedDish.parsedVarieties()
            val varietyMatch = varieties.firstOrNull { v ->
                displayName.contains("(${v.label})", ignoreCase = true)
            } ?: varieties.first()
            val key = cartItemKey(matchedDish.id, varietyMatch.label)
            nextCart[key] = (nextCart[key] ?: 0) + qty
            addedCount += qty
        }

        if (addedCount > 0) {
            _cartQuantities.value = nextCart
            _snackbarMessage.value = "Added $addedCount item(s) from ${order.orderNumber} to your cart."
        } else {
            _snackbarMessage.value = "Those dishes are currently unavailable on the live menu."
        }
        return addedCount
    }

    private fun runMutation(successMsg: String? = null, block: suspend () -> Result<Any>) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = block()
                res.onSuccess {
                    if (!successMsg.isNullOrBlank()) _snackbarMessage.value = successMsg
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Action failed. Please check details."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun saveOwnProfile(name: String, phone: String, address: String, notificationsEnabled: Boolean) {
        runMutation("Profile saved") {
            repo.updateOwnProfile(name, phone, address, notificationsEnabled)
        }
    }

    fun placeCodOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        customerLat: Double,
        customerLng: Double,
        locationLabel: String,
        hasLocation: Boolean,
        redeemPoints: Long,
        extraDiscountPkr: Long = 0L,
        discountLabel: String = "",
        promoCode: String = "",
        deliveryFeePkr: Long = 0L,
        serviceChargePercent: Long = 0L,
        serviceChargePkr: Long = 0L,
        taxLabel: String = "",
        taxPercent: Long = 0L,
        taxPkr: Long = 0L,
        notes: String,
        onPlaced: () -> Unit
    ) {
        if (effectiveRole.value != UserRoleTier.OWNER && userProfile.value?.blocked == true) {
            _snackbarMessage.value = "Your account has been blocked by the restaurant Owner."
            return
        }
        val deliveryCheck = evaluateDeliveryAvailability(config.value)
        if (!deliveryCheck.allowed) {
            _snackbarMessage.value = deliveryCheck.reason
            return
        }
        val lines = cartLines.value
        val currentPts = userProfile.value?.loyaltyPoints ?: 0L
        val pointValue = config.value?.loyaltyPointValuePkr ?: 5L
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repo.placeCodOrder(
                    customerName = customerName,
                    customerPhone = customerPhone,
                    deliveryAddress = deliveryAddress,
                    customerLat = customerLat,
                    customerLng = customerLng,
                    locationLabel = locationLabel,
                    hasLocation = hasLocation,
                    cartLines = lines,
                    redeemPoints = redeemPoints,
                    currentLoyaltyPoints = currentPts,
                    pointValuePkr = pointValue,
                    extraDiscountPkr = extraDiscountPkr,
                    discountLabel = discountLabel,
                    promoCode = promoCode,
                    deliveryFeePkr = deliveryFeePkr,
                    serviceChargePercent = serviceChargePercent,
                    serviceChargePkr = serviceChargePkr,
                    taxLabel = taxLabel,
                    taxPercent = taxPercent,
                    taxPkr = taxPkr,
                    notes = notes
                )
                res.onSuccess { orderNum ->
                    clearCart()
                    _snackbarMessage.value = "COD Order $orderNum placed with live GPS pinned for our Rider!"
                    onPlaced()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Could not place COD order."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun placeCustomerTableOrder(
        tableLabel: String,
        customerName: String,
        customerPhone: String,
        redeemPoints: Long,
        extraDiscountPkr: Long = 0L,
        discountLabel: String = "",
        promoCode: String = "",
        serviceChargePercent: Long = 0L,
        serviceChargePkr: Long = 0L,
        taxLabel: String = "",
        taxPercent: Long = 0L,
        taxPkr: Long = 0L,
        notes: String,
        onPlaced: () -> Unit
    ) {
        val lines = cartLines.value
        val currentPts = userProfile.value?.loyaltyPoints ?: 0L
        val pointValue = config.value?.loyaltyPointValuePkr ?: 5L
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repo.placeCustomerTableOrder(
                    tableLabel = tableLabel,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    cartLines = lines,
                    redeemPoints = redeemPoints,
                    currentLoyaltyPoints = currentPts,
                    pointValuePkr = pointValue,
                    extraDiscountPkr = extraDiscountPkr,
                    discountLabel = discountLabel,
                    promoCode = promoCode,
                    serviceChargePercent = serviceChargePercent,
                    serviceChargePkr = serviceChargePkr,
                    taxLabel = taxLabel,
                    taxPercent = taxPercent,
                    taxPkr = taxPkr,
                    notes = notes
                )
                res.onSuccess { orderNum ->
                    clearCart()
                    _snackbarMessage.value = "Table Order $orderNum sent straight to Oak & Smoke Kitchen for $tableLabel!"
                    onPlaced()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Could not place table order."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun cancelOwnOrder(orderId: String) {
        runMutation("Order cancelled") { repo.cancelOwnOrder(orderId) }
    }

    fun createReservation(
        customerName: String,
        customerPhone: String,
        dateLabel: String,
        timeSlot: String,
        partySize: Long,
        seatingZone: SeatingZone,
        specialNotes: String,
        onBooked: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repo.createReservation(
                    customerName, customerPhone, dateLabel, timeSlot, partySize, seatingZone, specialNotes
                )
                res.onSuccess {
                    _snackbarMessage.value = "Table reservation requested for $dateLabel ($timeSlot)!"
                    onBooked()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to book table."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun cancelOwnReservation(reservationId: String) {
        runMutation("Reservation cancelled") { repo.cancelOwnReservation(reservationId) }
    }

    fun submitFeedback(rating: Long, category: FeedbackCategory, comment: String, onSubmitted: () -> Unit) {
        val name = userProfile.value?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repo.submitFeedback(name, rating, category, comment)
                res.onSuccess {
                    _snackbarMessage.value = "Thank you for reviewing Oak & Smoke Hasilpur!"
                    onSubmitted()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Could not submit feedback."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repo.markNotificationRead(id)
        }
    }

    fun initializeOwner(ownerStaffId: String, ownerPasscode: String, seedCatalog: Boolean, onDone: () -> Unit) {
        val ownerName = userProfile.value?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = adminRepo.initializeOwnerAndSeed(ownerName, ownerStaffId, ownerPasscode, seedCatalog)
                res.onSuccess {
                    _portalMode.value = PortalMode.OWNER
                    _snackbarMessage.value = "Oak & Smoke Owner Portal initialized!"
                    onDone()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Owner setup failed."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun unlockStaffPortal(staffId: String, passcode: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = repo.unlockStaffPortal(staffId, passcode)
                res.onSuccess { role ->
                    // Cache SHA-256 hash locally so this staff member can also unlock Offline POS with zero internet
                    OfflinePosVault.cacheSingleStaffCredential(
                        context = appContext,
                        staffDocId = roleGrant.value?.staffDocId ?: "cached_${staffId.trim()}",
                        staffId = staffId.trim(),
                        fullName = userDisplayName.ifBlank { staffId.trim() },
                        roleTier = role.name,
                        credHash = computeStaffCredHash(staffId, passcode),
                        active = true
                    )
                    _portalMode.value = when (role) {
                        UserRoleTier.OWNER, UserRoleTier.MANAGER -> PortalMode.OWNER
                        UserRoleTier.RIDER -> PortalMode.RIDER
                        else -> PortalMode.STAFF
                    }
                    _snackbarMessage.value = "Unlocked ${role.displayLabel} workspace ($staffId)."
                    onSuccess()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Invalid Staff/Rider ID or Passcode."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun lockStaffPortal() {
        runMutation("Returned to Customer mode") {
            _portalMode.value = PortalMode.CUSTOMER
            repo.lockStaffPortal()
        }
    }

    // --- STAFF & OWNER OPERATIONS ---
    fun createStaffOrderDirectToKitchen(
        orderType: OrderType,
        tableLabel: String,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        cartLines: List<CartLine>,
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
        onCreated: (OrderRecord, Boolean) -> Unit
    ) {
        val staffId = roleGrant.value?.staffId?.ifBlank { if (isBootstrapAdmin) "OWNER" else "STAFF" } ?: "STAFF"
        val onlineNow = isOnline.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = adminRepo.createStaffDirectToKitchenOrder(
                    orderType = orderType,
                    tableLabel = tableLabel,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    deliveryAddress = deliveryAddress,
                    cartLines = cartLines,
                    staffId = staffId,
                    notes = notes,
                    discountPkr = discountPkr,
                    discountLabel = discountLabel,
                    deliveryFeePkr = deliveryFeePkr,
                    serviceChargePercent = serviceChargePercent,
                    serviceChargePkr = serviceChargePkr,
                    taxLabel = taxLabel,
                    taxPercent = taxPercent,
                    taxPkr = taxPkr,
                    orderChannel = orderChannel,
                    locationLink = locationLink,
                    customerLat = customerLat,
                    customerLng = customerLng,
                    locationLabel = locationLabel,
                    hasLocation = hasLocation,
                    notifyAllRidersNow = notifyAllRidersNow,
                    isOnline = onlineNow
                )
                res.onSuccess { submission ->
                    if (!submission.syncedOnline) {
                        OfflinePosVault.enqueueOfflineOrder(appContext, submission.order)
                        _queuedOfflineOrders.value = OfflinePosVault.loadQueuedOfflineOrders(appContext)
                    }
                    _snackbarMessage.value = when {
                        !submission.syncedOnline ->
                            "Order ${submission.order.orderNumber} saved OFFLINE — ready to print & auto-syncs online!"
                        notifyAllRidersNow && orderType == OrderType.COD_DELIVERY ->
                            "${orderChannel.displayLabel} Order ${submission.order.orderNumber} created & pickup alert sent to ALL available riders!"
                        else ->
                            "Order ${submission.order.orderNumber} sent direct to Kitchen (Synced Online)!"
                    }
                    onCreated(submission.order, submission.syncedOnline)
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to send order to kitchen."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun notifyAllAvailableRidersForPickup(order: OrderRecord, customNote: String = "") {
        val staffId = roleGrant.value?.staffId?.ifBlank { if (isBootstrapAdmin) "OWNER" else "STAFF" } ?: "STAFF"
        runMutation("Pickup notification sent to ALL available riders for ${order.orderNumber}!") {
            adminRepo.notifyAllAvailableRidersForPickup(
                order = order,
                staffId = staffId,
                customNote = customNote
            )
        }
    }

    fun updateOrderLocationAndContact(
        order: OrderRecord,
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        rawLocationInput: String,
        orderChannel: OrderChannel,
        onDone: () -> Unit = {}
    ) {
        val staffId = roleGrant.value?.staffId?.ifBlank { if (isBootstrapAdmin) "OWNER" else "STAFF" } ?: "STAFF"
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = adminRepo.updateOrderCustomerLocationAndContact(
                    order = order,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    deliveryAddress = deliveryAddress,
                    rawLocationInput = rawLocationInput,
                    orderChannel = orderChannel,
                    staffId = staffId
                )
                res.onSuccess {
                    _snackbarMessage.value = "Updated location & contact for ${order.orderNumber}!"
                    onDone()
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to update order location."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun advanceOrderStatus(order: OrderRecord, nextStatus: OrderStatus) {
        val staffId = roleGrant.value?.staffId?.ifBlank { if (isBootstrapAdmin) "OWNER" else "STAFF" } ?: "STAFF"
        val staffDocId = roleGrant.value?.staffDocId ?: ownStaffRecord.value?.id.orEmpty()
        val cfg = config.value
        val earnRate = cfg?.loyaltyEarnPer100Pkr ?: 1L
        val loyaltyEnabled = cfg?.loyaltyEnabled ?: true
        val minOrderLoyalty = cfg?.minOrderForLoyaltyPkr ?: 500L
        val staffBonusPts = cfg?.staffLoyaltyPerOrder ?: 2L
        val riderName = ownStaffRecord.value?.fullName?.ifBlank { userDisplayName } ?: userDisplayName
        val riderPhone = ownStaffRecord.value?.phone.orEmpty()
        val onlineNow = isOnline.value

        // If this order is sitting in the OfflinePosVault queue, update its status locally right away
        if (_queuedOfflineOrders.value.any { it.id == order.id }) {
            OfflinePosVault.updateQueuedOfflineOrderStatus(appContext, order.id, nextStatus, staffId)
            _queuedOfflineOrders.value = OfflinePosVault.loadQueuedOfflineOrders(appContext)
            if (!onlineNow) {
                _snackbarMessage.value = "Offline Order ${order.orderNumber} -> ${nextStatus.displayLabel}"
                return
            }
        }

        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = adminRepo.advanceOrderStatus(
                    order = order,
                    nextStatus = nextStatus,
                    staffId = staffId,
                    staffDocId = staffDocId,
                    earnPer100Pkr = earnRate,
                    loyaltyEnabled = loyaltyEnabled,
                    minOrderForLoyaltyPkr = minOrderLoyalty,
                    staffLoyaltyPerOrder = staffBonusPts,
                    riderName = riderName,
                    riderPhone = riderPhone,
                    isOnline = onlineNow
                )
                res.onSuccess { syncedOnline ->
                    _snackbarMessage.value = when {
                        !syncedOnline -> "Order ${order.orderNumber} -> ${nextStatus.displayLabel} (Saved Offline · Auto-Syncs)"
                        nextStatus == OrderStatus.READY && order.orderType == OrderType.COD_DELIVERY.name ->
                            "Order ${order.orderNumber} READY! Sound alert sent to Rider & Customer."
                        else -> "Order ${order.orderNumber} -> ${nextStatus.displayLabel}"
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to update order status."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun assignRiderToOrder(order: OrderRecord, rider: StaffMember) {
        runMutation("Assigned Rider ${rider.fullName} to ${order.orderNumber} & sent alerts!") {
            adminRepo.assignRiderToOrder(order, rider)
        }
    }

    fun riderClaimAndStartDelivery(order: OrderRecord) {
        advanceOrderStatus(order, OrderStatus.OUT_FOR_DELIVERY)
    }

    fun updateReservationStatus(reservation: ReservationRecord, status: ReservationStatus) {
        runMutation("Reservation -> ${status.displayLabel}") {
            adminRepo.updateReservationStatus(reservation, status)
        }
    }

    fun replyToFeedback(feedback: FeedbackEntry, reply: String) {
        runMutation("Reply sent to ${feedback.customerName}") {
            adminRepo.replyToFeedback(feedback, reply)
        }
    }

    fun adjustInventory(item: InventoryItem, delta: Long) {
        runMutation("Updated ${item.name} stock") {
            adminRepo.adjustInventoryQuantity(item, delta)
        }
    }

    fun addInventoryItem(name: String, category: InventoryCategory, quantity: Long, unit: String, minThreshold: Long, unitCostPkr: Long) {
        runMutation("Added $name to inventory") {
            adminRepo.addInventoryItem(name, category, quantity, unit, minThreshold, unitCostPkr)
        }
    }

    fun saveMenuItem(
        existingId: String?,
        name: String,
        categoryCode: String,
        description: String,
        pricePkr: Long,
        varieties: List<DishVariety>,
        imageKey: String,
        photoBase64: String = "",
        dailySpecial: Boolean,
        available: Boolean,
        spiceLevel: SpiceLevel,
        prepMinutes: Long,
        broadcastAlert: Boolean
    ) {
        runMutation(if (existingId == null) "Added $name (${varieties.size} varieties) to menu" else "Updated $name") {
            adminRepo.saveMenuItem(
                existingId = existingId,
                name = name,
                categoryCode = categoryCode,
                description = description,
                pricePkr = pricePkr,
                varieties = varieties,
                imageKey = imageKey,
                photoBase64 = photoBase64,
                dailySpecial = dailySpecial,
                available = available,
                spiceLevel = spiceLevel,
                prepMinutes = prepMinutes,
                broadcastSpecialAlert = broadcastAlert
            )
        }
    }

    fun deleteMenuItem(itemId: String) {
        runMutation("Dish removed from menu") { adminRepo.deleteMenuItem(itemId) }
    }

    fun addMenuCategory(label: String, photoBase64: String = "") {
        val currentRaw = rawMenuCategories.value
        val nextOrder = (menuCategories.value.maxOfOrNull { it.displayOrder } ?: 0L) + 1L
        runMutation("Added category: ${label.trim()}") {
            // If Firestore has no categories yet, seed defaults first so existing categories remain visible
            if (currentRaw.isEmpty()) {
                adminRepo.seedStarterCategoriesIfNeeded(emptyList())
            }
            adminRepo.addMenuCategory(label, nextOrder, photoBase64)
        }
    }

    fun updateMenuCategory(category: MenuCategoryRecord, newLabel: String, photoBase64: String) {
        val currentRaw = rawMenuCategories.value
        runMutation("Updated category: ${newLabel.trim()}") {
            if (currentRaw.isEmpty()) {
                adminRepo.seedStarterCategoriesIfNeeded(emptyList())
            }
            adminRepo.updateMenuCategory(category, newLabel, photoBase64)
        }
    }

    fun deleteMenuCategory(category: MenuCategoryRecord) {
        val currentRaw = rawMenuCategories.value
        runMutation("Removed category: ${category.displayLabel}") {
            if (currentRaw.isEmpty()) {
                // Seed defaults except the deleted one so removing a default category works seamlessly on first use
                val remaining = defaultMenuCategories().filterNot { it.code.equals(category.code, ignoreCase = true) }
                remaining.forEach { cat ->
                    adminRepo.addMenuCategory(cat.displayLabel, cat.displayOrder)
                }
                Result.success(Unit)
            } else {
                adminRepo.deleteMenuCategory(category.id)
            }
        }
    }

    fun updatePublicDownloadUrl(url: String) {
        val msg = if (url.isBlank()) {
            "Reset QR link to default Oak & Smoke Public App URL"
        } else {
            "Updated live QR download link for all users!"
        }
        runMutation(msg) {
            adminRepo.updatePublicDownloadUrl(url)
        }
    }

    fun updateMenuItemPrice(dish: MenuItem, newPricePkr: Long) {
        val updatedVarieties = if (dish.varietiesDetail.isNotBlank()) {
            val current = dish.parsedVarieties().toMutableList()
            if (current.isNotEmpty()) {
                current[0] = current[0].copy(pricePkr = newPricePkr)
                encodeDishVarieties(current)
            } else null
        } else null
        runMutation("Updated ${dish.name} rate to Rs. $newPricePkr") {
            adminRepo.updateMenuItemPrice(dish.id, newPricePkr, updatedVarieties)
        }
    }

    fun toggleMenuItemFlags(dish: MenuItem, available: Boolean, dailySpecial: Boolean) {
        runMutation("Updated ${dish.name} status") {
            adminRepo.toggleMenuItemFlags(dish.id, available, dailySpecial)
        }
    }

    fun seedStarterMenu() {
        runMutation("Loaded starter Karahi & BBQ menu with 4 varieties per dish") {
            adminRepo.seedStarterMenu()
        }
    }

    fun updateLoyaltyProgramSettings(earnPer100Pkr: Long, pointValuePkr: Long) {
        val statusMsg = if (earnPer100Pkr == 0L) {
            "Loyalty point earning paused (1 pt = Rs. $pointValuePkr)"
        } else {
            "Loyalty Program updated: $earnPer100Pkr pts/Rs.100 · 1 pt = Rs. $pointValuePkr"
        }
        runMutation(statusMsg) {
            adminRepo.updateLoyaltyProgramSettings(earnPer100Pkr, pointValuePkr)
        }
    }

    fun saveStaffMember(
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
    ) {
        val label = if (roleTier == UserRoleTier.RIDER) "Rider" else "Staff"
        runMutation(if (existing == null) "Created $label $staffId" else "Updated $fullName") {
            adminRepo.createOrUpdateStaffMember(
                existing = existing,
                staffId = staffId,
                fullName = fullName,
                newPasscode = newPasscode,
                roleTier = roleTier,
                monthlySalaryPkr = monthlySalaryPkr,
                shiftSummary = shiftSummary,
                scheduleDays = scheduleDays,
                loyaltyPoints = loyaltyPoints,
                active = active,
                phone = phone,
                vehicleInfo = vehicleInfo,
                dailyWagePkr = dailyWagePkr,
                salaryCycle = salaryCycle,
                cnicNumber = cnicNumber,
                profilePhotoBase64 = profilePhotoBase64,
                cnicFrontPhotoBase64 = cnicFrontPhotoBase64,
                cnicBackPhotoBase64 = cnicBackPhotoBase64
            )
        }
    }

    fun payStaffSalary(staff: StaffMember, logExpense: Boolean) {
        runMutation("Marked ${staff.fullName}'s salary as Paid") {
            adminRepo.recordStaffSalaryPayout(staff, logExpense)
        }
    }

    fun disburseStaffSalary(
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
        alsoLogExpense: Boolean,
        onSaved: (StaffSalaryPayout) -> Unit = {}
    ) {
        val role = effectiveRole.value
        val onlineNow = isOnline.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                adminRepo.disburseStaffSalary(
                    staff = staff,
                    payCycle = payCycle,
                    periodKey = periodKey,
                    baseAmountPkr = baseAmountPkr,
                    presentDays = presentDays,
                    halfDays = halfDays,
                    absentDays = absentDays,
                    dayOffDays = dayOffDays,
                    bonusPkr = bonusPkr,
                    advanceOrDeductionPkr = advanceOrDeductionPkr,
                    netPaidPkr = netPaidPkr,
                    paymentMethod = paymentMethod,
                    paymentStatus = paymentStatus,
                    notes = notes,
                    paidByRole = role,
                    alsoLogExpense = alsoLogExpense,
                    isOnline = onlineNow
                ).onSuccess { saved ->
                    val label = if (payCycle == SalaryCycle.DAILY) "Daily Wage" else "Monthly Salary"
                    _snackbarMessage.value = "$label ${formatPkr(saved.netPaidPkr)} paid to ${staff.fullName}!"
                    onSaved(saved)
                }.onFailure { err ->
                    _errorMessage.value = err.message ?: "Unable to record salary payout."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteSalaryPayout(payoutId: String) {
        runMutation("Deleted salary payout record") {
            adminRepo.deleteSalaryPayout(payoutId)
        }
    }

    fun editCustomerLoyalty(customer: UserProfile, newPoints: Long, reason: String) {
        runMutation("Updated ${customer.displayName}'s loyalty points to $newPoints") {
            adminRepo.adminEditCustomerLoyalty(customer, newPoints, reason)
        }
    }

    fun editStaffLoyalty(staff: StaffMember, newPoints: Long, reason: String) {
        runMutation("Updated ${staff.fullName}'s staff loyalty points to $newPoints") {
            adminRepo.adminEditStaffLoyalty(staff, newPoints, reason)
        }
    }

    fun addExpense(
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
        saveAsPermanentVendor: Boolean = false,
        newVendorBankName: String = "",
        newVendorAccountTitle: String = "",
        newVendorAccountNumber: String = "",
        newVendorIban: String = "",
        newVendorMobileWallet: String = "",
        newVendorContactPerson: String = ""
    ) {
        val monthKey = dateKey.take(7).ifBlank { currentMonthKey() }
        val onlineNow = isOnline.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                var resolvedVendorId = vendorId.trim()
                var resolvedBankSummary = vendorBankDetails.trim()
                if (saveAsPermanentVendor && resolvedVendorId.isBlank() && vendorName.trim().length >= 2) {
                    val tempVendor = PermanentVendor(
                        vendorName = vendorName.trim(),
                        bankName = newVendorBankName.trim(),
                        accountTitle = newVendorAccountTitle.trim(),
                        accountNumber = newVendorAccountNumber.trim(),
                        iban = newVendorIban.trim(),
                        mobileWalletNumber = newVendorMobileWallet.trim()
                    )
                    if (resolvedBankSummary.isBlank()) {
                        resolvedBankSummary = tempVendor.formattedBankSummary()
                    }
                    adminRepo.saveVendor(
                        existing = null,
                        vendorName = vendorName.trim(),
                        businessCategory = category,
                        contactPerson = newVendorContactPerson.trim(),
                        phone = vendorPhone.trim(),
                        address = vendorAddress.trim(),
                        bankName = newVendorBankName.trim(),
                        accountTitle = newVendorAccountTitle.trim(),
                        accountNumber = newVendorAccountNumber.trim(),
                        iban = newVendorIban.trim(),
                        mobileWalletNumber = newVendorMobileWallet.trim(),
                        defaultPaymentMethod = paymentMethod,
                        notes = notes.trim(),
                        active = true,
                        isOnline = onlineNow
                    ).onSuccess { newId ->
                        resolvedVendorId = newId
                    }
                }
                val res = adminRepo.addExpense(
                    title = title,
                    category = category,
                    amountPkr = amountPkr,
                    notes = notes,
                    vendorName = vendorName,
                    vendorPhone = vendorPhone,
                    vendorId = resolvedVendorId,
                    vendorAddress = vendorAddress,
                    vendorBankDetails = resolvedBankSummary,
                    invoiceNumber = invoiceNumber,
                    paymentMethod = paymentMethod,
                    paymentDescription = paymentDescription,
                    paymentReference = paymentReference,
                    paymentStatus = paymentStatus,
                    dateKey = dateKey,
                    monthKey = monthKey,
                    isOnline = onlineNow
                )
                res.onSuccess { synced ->
                    _snackbarMessage.value = if (synced) {
                        val savedVendorNote = if (saveAsPermanentVendor && resolvedVendorId.isNotBlank()) " + Permanent Vendor saved" else ""
                        "Logged daily expense: $title (${paymentMethod.displayLabel})$savedVendorNote"
                    } else {
                        "Expense saved OFFLINE — included in reports & auto-syncs online!"
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to log expense."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateExpensePaymentStatus(
        expenseId: String,
        status: ExpensePaymentStatus,
        paymentMethod: VendorPaymentMethod? = null,
        paymentDescription: String? = null,
        paymentReference: String? = null
    ) {
        val methodSuffix = paymentMethod?.let { " via ${it.displayLabel}" }.orEmpty()
        runMutation("Marked vendor invoice as ${status.displayLabel}$methodSuffix") {
            adminRepo.updateExpensePaymentStatus(
                expenseId = expenseId,
                status = status,
                paymentMethod = paymentMethod,
                paymentDescription = paymentDescription,
                paymentReference = paymentReference
            )
        }
    }

    fun savePermanentVendor(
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
        active: Boolean = true
    ) {
        val onlineNow = isOnline.value
        val label = if (existing == null) "Added permanent vendor: ${vendorName.trim()}" else "Updated vendor: ${vendorName.trim()}"
        runMutation(label) {
            adminRepo.saveVendor(
                existing = existing,
                vendorName = vendorName,
                businessCategory = businessCategory,
                contactPerson = contactPerson,
                phone = phone,
                address = address,
                bankName = bankName,
                accountTitle = accountTitle,
                accountNumber = accountNumber,
                iban = iban,
                mobileWalletNumber = mobileWalletNumber,
                defaultPaymentMethod = defaultPaymentMethod,
                notes = notes,
                active = active,
                isOnline = onlineNow
            ).map { }
        }
    }

    fun deletePermanentVendor(vendorId: String) {
        runMutation("Removed permanent vendor") {
            adminRepo.deleteVendor(vendorId)
        }
    }

    fun deleteExpense(expenseId: String) {
        if (_queuedOfflineExpenses.value.any { it.id == expenseId }) {
            OfflinePosVault.removeQueuedOfflineExpense(appContext, expenseId)
            _queuedOfflineExpenses.value = OfflinePosVault.loadQueuedOfflineExpenses(appContext)
            _snackbarMessage.value = "Offline expense removed"
            return
        }
        runMutation("Expense deleted") { adminRepo.deleteExpense(expenseId) }
    }

    fun toggleAutoPrint(enabled: Boolean) {
        runMutation(if (enabled) "Auto-print daily summary enabled" else "Auto-print daily summary disabled") {
            adminRepo.toggleAutoPrintSetting(enabled)
        }
    }

    fun updateAppControlConfig(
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
        restaurantPhoneNumber: String = "",
        ownerWhatsAppNumber: String = ""
    ) {
        val isOwner = effectiveRole.value == UserRoleTier.OWNER
        if (isOwner && restaurantPhoneNumber.isNotBlank()) {
            OfflinePosVault.saveRestaurantPhoneNumber(appContext, restaurantPhoneNumber)
        }
        if (isOwner && ownerWhatsAppNumber.isNotBlank()) {
            OfflinePosVault.saveOwnerWhatsAppNumber(appContext, ownerWhatsAppNumber)
        }
        runMutation("App Control settings saved & synced to all devices!") {
            adminRepo.updateAppControlConfig(
                storeOpen = storeOpen,
                storeNoticeBanner = storeNoticeBanner,
                codDeliveryEnabled = codDeliveryEnabled,
                tableQrOrderingEnabled = tableQrOrderingEnabled,
                takeawayEnabled = takeawayEnabled,
                reservationsEnabled = reservationsEnabled,
                deliveryFeePkr = deliveryFeePkr,
                freeDeliveryThresholdPkr = freeDeliveryThresholdPkr,
                minOrderPkr = minOrderPkr,
                serviceChargePercent = serviceChargePercent,
                incomingOrderAlarmEnabled = incomingOrderAlarmEnabled,
                incomingOrderAlarmSeconds = incomingOrderAlarmSeconds,
                autoPrintDailyReport = autoPrintDailyReport,
                publicDownloadUrl = publicDownloadUrl,
                latestAppVersionCode = latestAppVersionCode,
                minSupportedVersionCode = minSupportedVersionCode,
                latestAppVersionName = latestAppVersionName,
                updateReleaseNotes = updateReleaseNotes,
                forceUpdateRequired = forceUpdateRequired,
                includeOwnerWhatsAppNumber = isOwner,
                restaurantPhoneNumber = restaurantPhoneNumber,
                ownerWhatsAppNumber = ownerWhatsAppNumber
            )
        }
    }

    fun updateContactPhoneNumbers(
        restaurantPhoneNumber: String,
        ownerWhatsAppNumber: String
    ) {
        if (effectiveRole.value != UserRoleTier.OWNER) {
            showMessage("Only the Owner can update Restaurant or Owner mobile numbers.")
            return
        }
        val cleanRestaurant = restaurantPhoneNumber.trim().take(24)
        val cleanOwner = ownerWhatsAppNumber.trim().take(24)
        if (cleanRestaurant.isBlank() || cleanOwner.isBlank()) {
            showMessage("Please enter both the Restaurant mobile number and Owner WhatsApp number.")
            return
        }
        OfflinePosVault.saveRestaurantPhoneNumber(appContext, cleanRestaurant)
        OfflinePosVault.saveOwnerWhatsAppNumber(appContext, cleanOwner)
        runMutation("Restaurant & Owner mobile numbers updated live!") {
            adminRepo.updateContactPhoneNumbers(
                restaurantPhoneNumber = cleanRestaurant,
                ownerWhatsAppNumber = cleanOwner
            )
        }
    }

    fun saveOwnerWhatsAppForEndDay(phone: String) {
        val cleaned = phone.trim().take(24)
        if (cleaned.isNotBlank()) {
            OfflinePosVault.saveOwnerWhatsAppNumber(appContext, cleaned)
        }
        if (effectiveRole.value == UserRoleTier.OWNER && cleaned.isNotBlank()) {
            viewModelScope.launch {
                adminRepo.updateOwnerWhatsAppNumber(cleaned)
            }
        }
    }

    fun closeStoreForEndDay() {
        runMutation("Day closed — restaurant marked CLOSED for customers.") {
            adminRepo.setStoreOpenStatus(false)
        }
    }

    fun updateOperatingAndDeliveryHours(
        restaurantOpenMinutes: Long,
        restaurantCloseMinutes: Long,
        deliveryStartMinutes: Long,
        deliveryEndMinutes: Long,
        deliveryTimeEnforced: Boolean,
        staffAutoLockEnabled: Boolean,
        staffAutoLockGraceMinutes: Long,
        staffRequireOwnerTimePermission: Boolean
    ) {
        val isOwnerRole = effectiveRole.value == UserRoleTier.OWNER
        runMutation(
            if (isOwnerRole) "Restaurant hours, delivery window & staff lock rules saved live!"
            else "Restaurant & delivery hours saved live!"
        ) {
            adminRepo.updateOperatingAndDeliveryHours(
                restaurantOpenMinutes = restaurantOpenMinutes,
                restaurantCloseMinutes = restaurantCloseMinutes,
                deliveryStartMinutes = deliveryStartMinutes,
                deliveryEndMinutes = deliveryEndMinutes,
                deliveryTimeEnforced = deliveryTimeEnforced,
                includeOwnerStaffLockFields = isOwnerRole,
                staffAutoLockEnabled = staffAutoLockEnabled,
                staffAutoLockGraceMinutes = staffAutoLockGraceMinutes,
                staffRequireOwnerTimePermission = staffRequireOwnerTimePermission
            )
        }
    }

    fun setCustomerBlocked(customer: UserProfile, blocked: Boolean, reason: String) {
        if (effectiveRole.value != UserRoleTier.OWNER) {
            _snackbarMessage.value = "Only the Restaurant Owner can block or unblock customers."
            return
        }
        val uid = customer.userId.ifBlank { customer.id }
        runMutation(
            if (blocked) "Blocked customer ${customer.displayName.ifBlank { customer.email }}"
            else "Unblocked customer ${customer.displayName.ifBlank { customer.email }}"
        ) {
            adminRepo.setCustomerBlocked(uid, blocked, reason)
        }
    }

    fun setStaffBlocked(staff: StaffMember, blocked: Boolean, reason: String) {
        if (effectiveRole.value != UserRoleTier.OWNER) {
            _snackbarMessage.value = "Only the Restaurant Owner can block or unblock staff."
            return
        }
        runMutation(
            if (blocked) "Blocked ${staff.fullName} (${staff.staffId}) from Staff App"
            else "Unblocked ${staff.fullName} (${staff.staffId})"
        ) {
            adminRepo.setStaffBlocked(staff, blocked, reason)
        }
    }

    fun grantStaffTimedAccess(
        staff: StaffMember,
        startMillis: Long,
        untilMillis: Long,
        allowedStartMinutes: Long,
        allowedEndMinutes: Long,
        note: String
    ) {
        if (effectiveRole.value != UserRoleTier.OWNER) {
            _snackbarMessage.value = "Only the Restaurant Owner can grant timed staff app permission."
            return
        }
        runMutation("Granted timed app access to ${staff.fullName}!") {
            adminRepo.grantStaffTimedAccess(
                staff = staff,
                startMillis = startMillis,
                untilMillis = untilMillis,
                allowedStartMinutes = allowedStartMinutes,
                allowedEndMinutes = allowedEndMinutes,
                note = note
            )
        }
    }

    fun revokeStaffTimedAccess(staff: StaffMember) {
        if (effectiveRole.value != UserRoleTier.OWNER) {
            _snackbarMessage.value = "Only the Restaurant Owner can revoke staff timed permission."
            return
        }
        runMutation("Revoked timed app permission for ${staff.fullName}") {
            adminRepo.revokeStaffTimedAccess(staff)
        }
    }

    fun updateTaxAndChargesConfig(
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
    ) {
        if (effectiveRole.value != UserRoleTier.OWNER) {
            _snackbarMessage.value = "Only the Restaurant Owner can change Tax, Service & Delivery Charges."
            return
        }
        runMutation("Tax, Service & Delivery Charges saved & synced live to all devices!") {
            adminRepo.updateTaxAndChargesConfig(
                taxLabel = taxLabel,
                dineInTaxEnabled = dineInTaxEnabled,
                dineInTaxPercent = dineInTaxPercent,
                dineInServiceChargeEnabled = dineInServiceChargeEnabled,
                serviceChargePercent = serviceChargePercent,
                deliveryFeeEnabled = deliveryFeeEnabled,
                deliveryFeePkr = deliveryFeePkr,
                freeDeliveryThresholdPkr = freeDeliveryThresholdPkr,
                deliveryTaxEnabled = deliveryTaxEnabled,
                deliveryTaxPercent = deliveryTaxPercent,
                takeawayTaxEnabled = takeawayTaxEnabled,
                takeawayTaxPercent = takeawayTaxPercent
            )
        }
    }

    fun updateLoyaltyAndDiscountSettings(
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
    ) {
        runMutation("Loyalty & Discount settings updated across all devices!") {
            adminRepo.updateLoyaltyAndDiscountSettings(
                loyaltyEnabled = loyaltyEnabled,
                earnPer100Pkr = earnPer100Pkr,
                pointValuePkr = pointValuePkr,
                minOrderForLoyaltyPkr = minOrderForLoyaltyPkr,
                maxLoyaltyRedeemPercent = maxLoyaltyRedeemPercent,
                staffLoyaltyPerOrder = staffLoyaltyPerOrder,
                globalDiscountEnabled = globalDiscountEnabled,
                globalDiscountPercent = globalDiscountPercent,
                globalDiscountLabel = globalDiscountLabel,
                promoCode = promoCode,
                promoDiscountPercent = promoDiscountPercent,
                promoMinOrderPkr = promoMinOrderPkr
            )
        }
    }

    fun standardizeFourVarietiesForAllDishes() {
        val currentDishes = menuItems.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                adminRepo.standardizeFourVarietiesForAllDishes(currentDishes)
                    .onSuccess { count ->
                        _snackbarMessage.value = if (count == 0) {
                            "All ${currentDishes.size} dishes already have 4 varieties!"
                        } else {
                            "Filled 4 varieties on $count dish(es) across all categories!"
                        }
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = err.message ?: "Failed to update varieties."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun batchRenumberHallTables(zone: SeatingZone, prefix: String, startNumber: Int) {
        val inHall = diningTables.value.filter { it.zone == zone.name }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                adminRepo.batchRenumberHallTables(inHall, zone, prefix, startNumber)
                    .onSuccess { count ->
                        _snackbarMessage.value = "Renumbered $count table(s) in ${zone.displayLabel} — live on all devices!"
                    }
                    .onFailure { err ->
                        _snackbarMessage.value = err.message ?: "Unable to renumber tables."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    // --- 1-MONTH STAFF DUTY & ATTENDANCE ACTIONS ---

    fun setDutyMonth(monthKey: String) {
        if (monthKey.length == 7) _selectedDutyMonthKey.value = monthKey
    }

    fun shiftDutyMonth(deltaMonths: Int) {
        _selectedDutyMonthKey.value = shiftMonthKey(_selectedDutyMonthKey.value, deltaMonths)
    }

    fun saveStaffDutyLog(
        staff: StaffMember,
        dateKey: String,
        shiftType: StaffShiftType,
        status: DutyAttendanceStatus,
        clockInTime: String,
        clockOutTime: String,
        notes: String
    ) {
        val role = effectiveRole.value
        val onlineNow = isOnline.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                adminRepo.saveStaffDutyLog(
                    staffDocId = staff.id,
                    staffId = staff.staffId,
                    staffName = staff.fullName,
                    linkedUid = staff.linkedUid,
                    roleTier = staff.roleTier,
                    dateKey = dateKey,
                    shiftType = shiftType,
                    status = status,
                    clockInTime = clockInTime,
                    clockOutTime = clockOutTime,
                    notes = notes,
                    markedByRole = role,
                    isOnline = onlineNow
                ).onSuccess { synced ->
                    _snackbarMessage.value = if (synced) {
                        "${staff.fullName} marked ${status.displayLabel} ($dateKey)"
                    } else {
                        "${staff.fullName} marked ${status.displayLabel} (Saved Offline)"
                    }
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to save duty log."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun quickMarkStaffDuty(
        staff: StaffMember,
        dateKey: String,
        action: String,
        shiftType: StaffShiftType,
        existingLog: StaffDutyLog?
    ) {
        val nowTime = currentTimeHHmm()
        val (status, inTime, outTime) = when (action) {
            "IN" -> Triple(DutyAttendanceStatus.PRESENT, existingLog?.clockInTime?.ifBlank { nowTime } ?: nowTime, existingLog?.clockOutTime.orEmpty())
            "OUT" -> Triple(
                DutyAttendanceStatus.fromRaw(existingLog?.status.orEmpty()).let {
                    if (it == DutyAttendanceStatus.ABSENT || it == DutyAttendanceStatus.DAY_OFF) DutyAttendanceStatus.PRESENT else it
                },
                existingLog?.clockInTime?.ifBlank { nowTime } ?: nowTime,
                nowTime
            )
            "ABSENT" -> Triple(DutyAttendanceStatus.ABSENT, "", "")
            "DAY_OFF" -> Triple(DutyAttendanceStatus.DAY_OFF, "", "")
            else -> Triple(DutyAttendanceStatus.PRESENT, nowTime, "")
        }
        saveStaffDutyLog(
            staff = staff,
            dateKey = dateKey,
            shiftType = shiftType,
            status = status,
            clockInTime = inTime,
            clockOutTime = outTime,
            notes = existingLog?.notes.orEmpty()
        )
    }

    fun clockInOwnDuty(shiftType: StaffShiftType) {
        val own = ownStaffRecord.value
        val grant = roleGrant.value
        val staffDocId = own?.id?.ifBlank { grant?.staffDocId.orEmpty() }.orEmpty().ifBlank { "uid_$currentUserId" }
        val staffId = own?.staffId?.ifBlank { grant?.staffId.orEmpty() }.orEmpty().ifBlank { "STAFF" }
        val staffName = own?.fullName?.ifBlank { userDisplayName } ?: userDisplayName
        val today = todayDateKey()
        val existing = monthlyDutyLogs.value.firstOrNull { it.staffDocId == staffDocId && it.dateKey == today }
        if (existing?.status == DutyAttendanceStatus.ABSENT.name || existing?.status == DutyAttendanceStatus.DAY_OFF.name) {
            _snackbarMessage.value = "Manager marked today as ${DutyAttendanceStatus.fromRaw(existing.status).displayLabel}. Ask Management to update."
            return
        }
        val nowTime = currentTimeHHmm()
        val role = effectiveRole.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                adminRepo.saveStaffDutyLog(
                    staffDocId = staffDocId,
                    staffId = staffId,
                    staffName = staffName,
                    linkedUid = currentUserId,
                    roleTier = role.name,
                    dateKey = today,
                    shiftType = shiftType,
                    status = DutyAttendanceStatus.PRESENT,
                    clockInTime = existing?.clockInTime?.ifBlank { nowTime } ?: nowTime,
                    clockOutTime = existing?.clockOutTime.orEmpty(),
                    notes = existing?.notes.orEmpty(),
                    markedByRole = role,
                    isOnline = isOnline.value
                ).onSuccess {
                    _snackbarMessage.value = "Clocked IN for ${shiftType.displayLabel} shift at $nowTime!"
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to clock in."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun clockOutOwnDuty() {
        val own = ownStaffRecord.value
        val grant = roleGrant.value
        val staffDocId = own?.id?.ifBlank { grant?.staffDocId.orEmpty() }.orEmpty().ifBlank { "uid_$currentUserId" }
        val staffId = own?.staffId?.ifBlank { grant?.staffId.orEmpty() }.orEmpty().ifBlank { "STAFF" }
        val staffName = own?.fullName?.ifBlank { userDisplayName } ?: userDisplayName
        val today = todayDateKey()
        val existing = monthlyDutyLogs.value.firstOrNull { it.staffDocId == staffDocId && it.dateKey == today }
        if (existing == null || existing.clockInTime.isBlank()) {
            _snackbarMessage.value = "Clock IN first before clocking OUT."
            return
        }
        val nowTime = currentTimeHHmm()
        val role = effectiveRole.value
        viewModelScope.launch {
            _isBusy.value = true
            try {
                adminRepo.saveStaffDutyLog(
                    staffDocId = staffDocId,
                    staffId = staffId,
                    staffName = staffName,
                    linkedUid = currentUserId,
                    roleTier = role.name,
                    dateKey = today,
                    shiftType = StaffShiftType.fromRaw(existing.shiftType),
                    status = DutyAttendanceStatus.fromRaw(existing.status),
                    clockInTime = existing.clockInTime,
                    clockOutTime = nowTime,
                    notes = existing.notes,
                    markedByRole = role,
                    isOnline = isOnline.value
                ).onSuccess {
                    _snackbarMessage.value = "Clocked OUT at $nowTime. Shift logged!"
                }.onFailure { err ->
                    _snackbarMessage.value = err.message ?: "Unable to clock out."
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteStaffDutyLog(logId: String) {
        runMutation("Duty entry cleared") { adminRepo.deleteStaffDutyLog(logId) }
    }

    fun saveDiningTable(
        existingId: String?,
        label: String,
        zone: SeatingZone,
        capacity: Long,
        available: Boolean
    ) {
        val nextOrder = if (existingId == null) (diningTables.value.maxOfOrNull { it.displayOrder } ?: 0L) + 1L
        else diningTables.value.firstOrNull { it.id == existingId }?.displayOrder ?: 1L
        runMutation(if (existingId == null) "Added table: ${label.trim()} (Synced to all devices)" else "Updated table: ${label.trim()} (Synced to all devices)") {
            adminRepo.saveDiningTable(existingId, label, zone, capacity, available, nextOrder)
        }
    }

    fun toggleDiningTableAvailability(table: DiningTable, available: Boolean) {
        runMutation("${table.label} marked ${if (available) "Available" else "Unavailable"}") {
            adminRepo.toggleDiningTableAvailability(table, available)
        }
    }

    fun deleteDiningTable(table: DiningTable) {
        runMutation("Removed ${table.label}") {
            adminRepo.deleteDiningTable(table.id)
        }
    }

    fun seedStarterTables() {
        runMutation("Loaded all 25 Oak & Smoke dining tables & cabins") {
            adminRepo.seedStarterTables()
        }
    }

    fun deleteOwnAccountAndData(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repo.deleteOwnAccountData()
                    .onSuccess {
                        _snackbarMessage.value = "Account & personal profile data deleted."
                        onDeleted()
                    }
                    .onFailure { err ->
                        _errorMessage.value = err.message ?: "Unable to delete account data."
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }
}
