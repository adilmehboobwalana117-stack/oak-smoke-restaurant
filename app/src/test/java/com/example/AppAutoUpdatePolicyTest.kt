package com.example

import android.app.Activity
import com.example.data.RestaurantConfig
import com.example.services.AppAutoUpdateManager
import com.example.services.StartupUpdatePhase
import com.google.android.play.core.install.model.AppUpdateType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppAutoUpdatePolicyTest {

    @Test
    fun offlineStartupBypassesUpdateCheckImmediately() {
        assertEquals(
            StartupUpdatePhase.READY,
            AppAutoUpdateManager.resolveInitialPhase(isOnline = false)
        )
        assertEquals(
            StartupUpdatePhase.CHECKING,
            AppAutoUpdateManager.resolveInitialPhase(isOnline = true)
        )

        val offlineDecision = AppAutoUpdateManager.resolveUpdateCheckOutcome(
            isOnline = false,
            updateAvailable = true,
            inProgress = false,
            downloaded = false,
            immediateAllowed = true,
            flexibleAllowed = true
        )
        assertEquals(StartupUpdatePhase.READY, offlineDecision.nextPhase)
        assertNull(offlineDecision.preferredPlayUpdateType)
        assertFalse(offlineDecision.shouldCompleteDownloaded)
    }

    @Test
    fun availableUpdateAutoSelectsImmediateFullScreenUpdate() {
        val decision = AppAutoUpdateManager.resolveUpdateCheckOutcome(
            isOnline = true,
            updateAvailable = true,
            inProgress = false,
            downloaded = false,
            immediateAllowed = true,
            flexibleAllowed = true,
            preferImmediate = true
        )
        assertEquals(StartupUpdatePhase.UPDATING, decision.nextPhase)
        assertEquals(AppUpdateType.IMMEDIATE, decision.preferredPlayUpdateType)
        assertFalse(decision.shouldCompleteDownloaded)
    }

    @Test
    fun inProgressOrDownloadedUpdateAutoResumesOrCompletes() {
        val inProgressDecision = AppAutoUpdateManager.resolveUpdateCheckOutcome(
            isOnline = true,
            updateAvailable = false,
            inProgress = true,
            downloaded = false,
            immediateAllowed = true,
            flexibleAllowed = false
        )
        assertEquals(StartupUpdatePhase.UPDATING, inProgressDecision.nextPhase)
        assertEquals(AppUpdateType.IMMEDIATE, inProgressDecision.preferredPlayUpdateType)

        val downloadedDecision = AppAutoUpdateManager.resolveUpdateCheckOutcome(
            isOnline = true,
            updateAvailable = true,
            inProgress = false,
            downloaded = true,
            immediateAllowed = true,
            flexibleAllowed = true
        )
        assertEquals(StartupUpdatePhase.UPDATING, downloadedDecision.nextPhase)
        assertTrue(downloadedDecision.shouldCompleteDownloaded)
    }

    @Test
    fun noAvailableUpdateTransitionsToReady() {
        val decision = AppAutoUpdateManager.resolveUpdateCheckOutcome(
            isOnline = true,
            updateAvailable = false,
            inProgress = false,
            downloaded = false,
            immediateAllowed = true,
            flexibleAllowed = true
        )
        assertEquals(StartupUpdatePhase.READY, decision.nextPhase)
        assertNull(decision.preferredPlayUpdateType)
    }

    @Test
    fun cancelingPlayUpdateWhileAvailableEnforcesUpdateRequiredRetryGate() {
        assertEquals(
            StartupUpdatePhase.UPDATE_REQUIRED_RETRY,
            AppAutoUpdateManager.resolveActivityResultPhase(
                resultCode = Activity.RESULT_CANCELED,
                updateStillAvailable = true
            )
        )
        assertEquals(
            StartupUpdatePhase.UPDATING,
            AppAutoUpdateManager.resolveActivityResultPhase(
                resultCode = Activity.RESULT_OK,
                updateStillAvailable = true
            )
        )
        assertEquals(
            StartupUpdatePhase.READY,
            AppAutoUpdateManager.resolveActivityResultPhase(
                resultCode = Activity.RESULT_CANCELED,
                updateStillAvailable = false
            )
        )
    }

    @Test
    fun remoteConfigNewerVersionTriggersUpdateDetection() {
        val cfg = RestaurantConfig(
            latestAppVersionCode = 99L,
            latestAppVersionName = "99.0",
            minSupportedVersionCode = 10L,
            forceUpdateRequired = true,
            updateReleaseNotes = "Automatic startup update test"
        )
        val status = AppAutoUpdateManager.evaluateRemoteUpdate(cfg, currentVersionCode = 4)
        assertTrue(status.updateAvailable)
        assertTrue(status.mandatory)
        assertEquals(99, status.latestVersionCode)
        assertEquals("99.0", status.latestVersionName)

        val upToDate = AppAutoUpdateManager.evaluateRemoteUpdate(
            RestaurantConfig(latestAppVersionCode = 4L, minSupportedVersionCode = 1L),
            currentVersionCode = 4
        )
        assertFalse(upToDate.updateAvailable)
        assertFalse(upToDate.mandatory)
    }
}
