package com.example.services

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.BuildConfig
import com.example.data.RestaurantConfig
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StartupUpdatePhase {
    CHECKING,
    UPDATING,
    UPDATE_REQUIRED_RETRY,
    READY
}

data class PlayUpdateUiState(
    val phase: StartupUpdatePhase = StartupUpdatePhase.CHECKING,
    val updateAvailableOnPlay: Boolean = false,
    val updateDownloadedReadyToInstall: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgressPercent: Int = 0,
    val playAvailableVersionCode: Int = 0,
    val updateCanceledByUser: Boolean = false,
    val statusMessage: String = "Checking for updates..."
)

data class RemoteAppUpdateStatus(
    val updateAvailable: Boolean = false,
    val mandatory: Boolean = false,
    val latestVersionCode: Int = BuildConfig.VERSION_CODE,
    val latestVersionName: String = BuildConfig.VERSION_NAME,
    val releaseNotes: String = "",
    val fallbackDownloadUrl: String = ""
)

data class UpdateCheckDecision(
    val nextPhase: StartupUpdatePhase,
    val preferredPlayUpdateType: Int? = null,
    val shouldCompleteDownloaded: Boolean = false
)

/**
 * Play-Policy-compliant automatic startup & resume in-app update manager.
 *
 * On app launch:
 * - If offline, immediately transitions to [StartupUpdatePhase.READY] so offline mode works seamlessly.
 * - If online, checks Google Play FIRST (bounded by a 2.5s safety timeout).
 * - If an update is available, starts Google Play [AppUpdateType.IMMEDIATE] full-screen automatically
 *   without showing any in-app confirmation prompt.
 * - If the user cancels Google Play's update flow while an update is confirmed available, holds on
 *   [StartupUpdatePhase.UPDATE_REQUIRED_RETRY] until completed.
 */
class AppAutoUpdateManager(private val appContext: Context) {
    private val appUpdateManager: AppUpdateManager? = try {
        AppUpdateManagerFactory.create(appContext)
    } catch (e: Throwable) {
        Log.w(TAG, "Play AppUpdateManager unavailable: ${e.message}")
        null
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var startupTimeoutRunnable: Runnable? = null
    private var cachedUpdateInfo: AppUpdateInfo? = null
    private var listenerRegistered = false
    private var hasAutoTriggeredRemoteVersion: Int = 0
    private var lastFallbackDownloadUrl: String = ""

    private val _playState = MutableStateFlow(
        PlayUpdateUiState(
            phase = resolveInitialPhase(isNetworkConnected(appContext)),
            statusMessage = if (isNetworkConnected(appContext)) "Checking for updates..." else ""
        )
    )
    val playState: StateFlow<PlayUpdateUiState> = _playState.asStateFlow()

    private val installStateListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                val total = state.totalBytesToDownload()
                val progress = if (total > 0L) {
                    ((state.bytesDownloaded() * 100L) / total).toInt().coerceIn(0, 100)
                } else {
                    0
                }
                _playState.value = _playState.value.copy(
                    phase = StartupUpdatePhase.UPDATING,
                    isDownloading = true,
                    downloadProgressPercent = progress,
                    statusMessage = "Downloading automatic update ($progress%)..."
                )
            }
            InstallStatus.DOWNLOADED -> {
                _playState.value = _playState.value.copy(
                    phase = StartupUpdatePhase.UPDATING,
                    isDownloading = false,
                    downloadProgressPercent = 100,
                    updateDownloadedReadyToInstall = true,
                    statusMessage = "Installing update & restarting..."
                )
                completeUpdateNow()
            }
            InstallStatus.INSTALLED -> {
                _playState.value = _playState.value.copy(
                    phase = StartupUpdatePhase.READY,
                    updateAvailableOnPlay = false,
                    isDownloading = false,
                    updateDownloadedReadyToInstall = false,
                    updateCanceledByUser = false
                )
            }
            InstallStatus.CANCELED, InstallStatus.FAILED -> {
                val stillNeedsUpdate = _playState.value.updateAvailableOnPlay
                _playState.value = _playState.value.copy(
                    phase = if (stillNeedsUpdate) StartupUpdatePhase.UPDATE_REQUIRED_RETRY else StartupUpdatePhase.READY,
                    isDownloading = false,
                    updateDownloadedReadyToInstall = false,
                    updateCanceledByUser = stillNeedsUpdate,
                    statusMessage = if (stillNeedsUpdate) {
                        "Update is required to continue. Tap Continue Update to resume."
                    } else ""
                )
            }
            else -> Unit
        }
    }

    fun startMonitoring() {
        val manager = appUpdateManager ?: return
        if (!listenerRegistered) {
            try {
                manager.registerListener(installStateListener)
                listenerRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "Play update listener unavailable: ${e.message}")
            }
        }
    }

    fun stopMonitoring() {
        cancelStartupTimeout()
        val manager = appUpdateManager ?: return
        if (listenerRegistered) {
            try {
                manager.unregisterListener(installStateListener)
            } catch (_: Exception) {
            }
            listenerRegistered = false
        }
    }

    private fun scheduleStartupTimeout() {
        cancelStartupTimeout()
        val runnable = Runnable {
            if (_playState.value.phase == StartupUpdatePhase.CHECKING) {
                Log.d(TAG, "Startup update check timed out after ${STARTUP_CHECK_TIMEOUT_MS}ms; allowing normal app use.")
                _playState.value = _playState.value.copy(
                    phase = StartupUpdatePhase.READY,
                    statusMessage = ""
                )
            }
        }
        startupTimeoutRunnable = runnable
        mainHandler.postDelayed(runnable, STARTUP_CHECK_TIMEOUT_MS)
    }

    private fun cancelStartupTimeout() {
        startupTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        startupTimeoutRunnable = null
    }

    /**
     * Launch-first & resume update check:
     * - Offline -> immediately enters READY (normal offline use).
     * - Online -> queries Google Play and immediately starts AppUpdateType.IMMEDIATE when an update exists.
     */
    fun checkAndTriggerPlayUpdate(
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        preferImmediate: Boolean = true,
        autoStartFlow: Boolean = true,
        isColdStart: Boolean = false
    ) {
        if (!isNetworkConnected(appContext)) {
            cancelStartupTimeout()
            if (_playState.value.phase == StartupUpdatePhase.CHECKING) {
                _playState.value = _playState.value.copy(phase = StartupUpdatePhase.READY, statusMessage = "")
            }
            return
        }

        val manager = appUpdateManager
        if (manager == null) {
            cancelStartupTimeout()
            _playState.value = _playState.value.copy(phase = StartupUpdatePhase.READY, statusMessage = "")
            return
        }

        if (isColdStart && _playState.value.phase == StartupUpdatePhase.CHECKING) {
            scheduleStartupTimeout()
        }

        try {
            manager.appUpdateInfo
                .addOnSuccessListener { info ->
                    cancelStartupTimeout()
                    cachedUpdateInfo = info

                    val availability = info.updateAvailability()
                    val isDownloaded = info.installStatus() == InstallStatus.DOWNLOADED
                    val isInProgress = availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
                    val isAvailable = availability == UpdateAvailability.UPDATE_AVAILABLE
                    val immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
                    val flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)

                    val decision = resolveUpdateCheckOutcome(
                        isOnline = true,
                        updateAvailable = isAvailable,
                        inProgress = isInProgress,
                        downloaded = isDownloaded,
                        immediateAllowed = immediateAllowed,
                        flexibleAllowed = flexibleAllowed,
                        preferImmediate = preferImmediate
                    )

                    if (decision.shouldCompleteDownloaded) {
                        _playState.value = _playState.value.copy(
                            phase = StartupUpdatePhase.UPDATING,
                            updateAvailableOnPlay = true,
                            updateDownloadedReadyToInstall = true,
                            isDownloading = false,
                            playAvailableVersionCode = info.availableVersionCode(),
                            statusMessage = "Installing update & restarting..."
                        )
                        completeUpdateNow()
                        return@addOnSuccessListener
                    }

                    if (decision.preferredPlayUpdateType != null && autoStartFlow) {
                        _playState.value = _playState.value.copy(
                            phase = StartupUpdatePhase.UPDATING,
                            updateAvailableOnPlay = true,
                            playAvailableVersionCode = info.availableVersionCode(),
                            updateCanceledByUser = false,
                            statusMessage = "Update found — starting automatic update..."
                        )
                        val started = startUpdateFlowInternal(info, decision.preferredPlayUpdateType, launcher)
                        if (!started) {
                            _playState.value = _playState.value.copy(
                                phase = StartupUpdatePhase.UPDATE_REQUIRED_RETRY,
                                updateCanceledByUser = true,
                                statusMessage = "Update available on Google Play. Tap Continue Update to install."
                            )
                        }
                        return@addOnSuccessListener
                    }

                    _playState.value = _playState.value.copy(
                        phase = decision.nextPhase,
                        updateAvailableOnPlay = isAvailable,
                        playAvailableVersionCode = info.availableVersionCode(),
                        updateCanceledByUser = false,
                        statusMessage = ""
                    )
                }
                .addOnFailureListener { err ->
                    cancelStartupTimeout()
                    Log.d(TAG, "Play In-App Update check skipped: ${err.message}")
                    if (_playState.value.phase == StartupUpdatePhase.CHECKING) {
                        _playState.value = _playState.value.copy(
                            phase = StartupUpdatePhase.READY,
                            statusMessage = ""
                        )
                    }
                }
        } catch (e: Exception) {
            cancelStartupTimeout()
            Log.d(TAG, "Play In-App Update unavailable: ${e.message}")
            if (_playState.value.phase == StartupUpdatePhase.CHECKING) {
                _playState.value = _playState.value.copy(
                    phase = StartupUpdatePhase.READY,
                    statusMessage = ""
                )
            }
        }
    }

    /**
     * Handles the ActivityResult returned when Google Play's Immediate Update screen closes.
     * If the user canceled or Play failed while an update is still required, holds on UPDATE_REQUIRED_RETRY.
     */
    fun handlePlayUpdateActivityResult(resultCode: Int) {
        val hasPendingUpdate = _playState.value.updateAvailableOnPlay ||
            cachedUpdateInfo?.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
            cachedUpdateInfo?.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS

        val nextPhase = resolveActivityResultPhase(
            resultCode = resultCode,
            updateStillAvailable = hasPendingUpdate
        )
        _playState.value = _playState.value.copy(
            phase = nextPhase,
            updateCanceledByUser = nextPhase == StartupUpdatePhase.UPDATE_REQUIRED_RETRY,
            statusMessage = when (nextPhase) {
                StartupUpdatePhase.UPDATE_REQUIRED_RETRY ->
                    "An update is available for Oak & Smoke. Please complete the update to continue."
                StartupUpdatePhase.UPDATING ->
                    "Installing update..."
                else -> ""
            }
        )
    }

    /**
     * Automatically triggered when Firestore RestaurantConfig broadcasts a newer versionCode while online.
     * Starts Play Immediate Update right away without asking, or redirects to Google Play Store.
     */
    fun autoTriggerFromRemoteConfig(
        context: Context,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        remoteUpdate: RemoteAppUpdateStatus
    ) {
        if (!remoteUpdate.updateAvailable || !isNetworkConnected(appContext)) return
        if (hasAutoTriggeredRemoteVersion >= remoteUpdate.latestVersionCode &&
            _playState.value.phase == StartupUpdatePhase.UPDATING
        ) {
            return
        }
        hasAutoTriggeredRemoteVersion = remoteUpdate.latestVersionCode
        if (remoteUpdate.fallbackDownloadUrl.isNotBlank()) {
            lastFallbackDownloadUrl = remoteUpdate.fallbackDownloadUrl
        }

        val info = cachedUpdateInfo
        if (info != null &&
            (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)
        ) {
            val type = if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                AppUpdateType.IMMEDIATE
            } else {
                AppUpdateType.FLEXIBLE
            }
            _playState.value = _playState.value.copy(
                phase = StartupUpdatePhase.UPDATING,
                updateAvailableOnPlay = true,
                statusMessage = "New version v${remoteUpdate.latestVersionName} detected — updating..."
            )
            if (startUpdateFlowInternal(info, type, launcher)) {
                return
            }
        }

        // Hold on update required gate and immediately open Google Play or configured download URL
        _playState.value = _playState.value.copy(
            phase = StartupUpdatePhase.UPDATE_REQUIRED_RETRY,
            updateAvailableOnPlay = true,
            statusMessage = "Updating to Oak & Smoke v${remoteUpdate.latestVersionName}..."
        )
        openUpdateDestination(context, remoteUpdate.fallbackDownloadUrl)
    }

    /**
     * Triggered when user taps "Continue Update" on the Update Required screen or banner.
     * Uses Play In-App Immediate Update if available; otherwise opens Google Play Store or configured download link.
     */
    fun triggerManualUpdateOrOpenStore(
        context: Context,
        launcher: ActivityResultLauncher<IntentSenderRequest>,
        preferImmediate: Boolean = true
    ) {
        val info = cachedUpdateInfo
        if (_playState.value.updateDownloadedReadyToInstall) {
            completeUpdateNow()
            return
        }
        if (info != null &&
            (info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)
        ) {
            val type = if (preferImmediate && info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                AppUpdateType.IMMEDIATE
            } else if (info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                AppUpdateType.IMMEDIATE
            } else {
                AppUpdateType.FLEXIBLE
            }
            _playState.value = _playState.value.copy(
                phase = StartupUpdatePhase.UPDATING,
                updateCanceledByUser = false,
                statusMessage = "Starting automatic update..."
            )
            if (startUpdateFlowInternal(info, type, launcher)) {
                return
            }
        }
        openUpdateDestination(context, lastFallbackDownloadUrl)
    }

    fun completeUpdateNow() {
        val manager = appUpdateManager ?: return
        try {
            manager.completeUpdate()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to complete Play update: ${e.message}")
        }
    }

    private fun startUpdateFlowInternal(
        info: AppUpdateInfo,
        @AppUpdateType updateType: Int,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ): Boolean {
        val manager = appUpdateManager ?: return false
        return try {
            manager.startUpdateFlowForResult(
                info,
                launcher,
                AppUpdateOptions.newBuilder(updateType).build()
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not start Play update flow: ${e.message}")
            false
        }
    }

    companion object {
        private const val TAG = "AppAutoUpdateManager"
        const val STARTUP_CHECK_TIMEOUT_MS = 2_500L

        fun isNetworkConnected(context: Context): Boolean {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
                val activeNetwork = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: Exception) {
                true
            }
        }

        fun resolveInitialPhase(isOnline: Boolean): StartupUpdatePhase =
            if (isOnline) StartupUpdatePhase.CHECKING else StartupUpdatePhase.READY

        fun resolveUpdateCheckOutcome(
            isOnline: Boolean,
            updateAvailable: Boolean,
            inProgress: Boolean,
            downloaded: Boolean,
            immediateAllowed: Boolean,
            flexibleAllowed: Boolean,
            preferImmediate: Boolean = true
        ): UpdateCheckDecision {
            if (!isOnline) {
                return UpdateCheckDecision(nextPhase = StartupUpdatePhase.READY)
            }
            if (downloaded) {
                return UpdateCheckDecision(
                    nextPhase = StartupUpdatePhase.UPDATING,
                    shouldCompleteDownloaded = true
                )
            }
            if (inProgress) {
                return UpdateCheckDecision(
                    nextPhase = StartupUpdatePhase.UPDATING,
                    preferredPlayUpdateType = AppUpdateType.IMMEDIATE
                )
            }
            if (updateAvailable) {
                val chosenType = when {
                    preferImmediate && immediateAllowed -> AppUpdateType.IMMEDIATE
                    immediateAllowed -> AppUpdateType.IMMEDIATE
                    flexibleAllowed -> AppUpdateType.FLEXIBLE
                    else -> null
                }
                return UpdateCheckDecision(
                    nextPhase = if (chosenType != null) StartupUpdatePhase.UPDATING else StartupUpdatePhase.UPDATE_REQUIRED_RETRY,
                    preferredPlayUpdateType = chosenType
                )
            }
            return UpdateCheckDecision(nextPhase = StartupUpdatePhase.READY)
        }

        fun resolveActivityResultPhase(
            resultCode: Int,
            updateStillAvailable: Boolean
        ): StartupUpdatePhase {
            return when {
                resultCode == Activity.RESULT_OK -> StartupUpdatePhase.UPDATING
                updateStillAvailable -> StartupUpdatePhase.UPDATE_REQUIRED_RETRY
                else -> StartupUpdatePhase.READY
            }
        }

        fun evaluateRemoteUpdate(
            config: RestaurantConfig?,
            currentVersionCode: Int = BuildConfig.VERSION_CODE
        ): RemoteAppUpdateStatus {
            if (config == null) return RemoteAppUpdateStatus()
            val latestCode = config.latestAppVersionCode.toInt().coerceAtLeast(currentVersionCode)
            val minSupported = config.minSupportedVersionCode.toInt().coerceAtLeast(1)
            val hasNewer = latestCode > currentVersionCode
            val isMandatory = hasNewer && (config.forceUpdateRequired || minSupported > currentVersionCode)
            return RemoteAppUpdateStatus(
                updateAvailable = hasNewer,
                mandatory = isMandatory,
                latestVersionCode = latestCode,
                latestVersionName = config.latestAppVersionName.ifBlank { "$latestCode.0" },
                releaseNotes = config.updateReleaseNotes.trim(),
                fallbackDownloadUrl = config.publicDownloadUrl.trim()
            )
        }

        fun openUpdateDestination(context: Context, fallbackDownloadUrl: String = "") {
            val cleanUrl = fallbackDownloadUrl.trim()
            if (cleanUrl.startsWith("https://")) {
                try {
                    val urlIntent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(urlIntent)
                    return
                } catch (_: Exception) {
                }
            }
            openPlayStoreUpdate(context)
        }

        fun openPlayStoreUpdate(context: Context) {
            val packageName = context.packageName
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(marketIntent)
            } catch (_: ActivityNotFoundException) {
                val webIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    context.startActivity(webIntent)
                } catch (_: Exception) {
                }
            }
        }
    }
}
