package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.services.PlayUpdateUiState
import com.example.services.RemoteAppUpdateStatus
import com.example.services.StartupUpdatePhase
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.SmokedAmber

/**
 * Full-screen launch-first startup gate rendered while Oak & Smoke checks Google Play for updates,
 * starts an automatic Immediate update, or holds if the user canceled a confirmed available update.
 */
@Composable
fun StartupUpdateGateScreen(
    playState: PlayUpdateUiState,
    remoteUpdate: RemoteAppUpdateStatus? = null,
    onContinueUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRetryGate = playState.phase == StartupUpdatePhase.UPDATE_REQUIRED_RETRY
    val isUpdating = playState.phase == StartupUpdatePhase.UPDATING
    val accent = if (playState.updateDownloadedReadyToInstall) CorianderGreen else SmokedAmber

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        SmokedAmber.copy(alpha = 0.16f),
                        CharcoalDeep
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("startup_update_gate_screen"),
        contentAlignment = Alignment.Center
    ) {
        SmokedCard(
            borderColor = accent.copy(alpha = 0.7f),
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .pulsingButtonGlow(enabled = !isRetryGate, maxScale = 1.07f)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (playState.isDownloading) Icons.Filled.Download else Icons.Filled.SystemUpdate,
                        contentDescription = "Oak & Smoke Auto Update",
                        tint = accent,
                        modifier = Modifier.size(38.dp)
                    )
                }

                StatusPill(
                    label = when {
                        isRetryGate -> "UPDATE REQUIRED"
                        isUpdating -> "AUTO-UPDATING"
                        else -> "CHECKING FOR UPDATES"
                    },
                    color = accent
                )

                Text(
                    text = "Oak & Smoke",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                val headline = when {
                    isRetryGate -> {
                        val ver = remoteUpdate?.latestVersionName?.takeIf { it.isNotBlank() }
                        if (ver != null) "Update to v$ver Required" else "App Update Required"
                    }
                    isUpdating -> {
                        if (playState.isDownloading) "Downloading Update (${playState.downloadProgressPercent}%)"
                        else "Updating Automatically..."
                    }
                    else -> "Checking for Latest Version..."
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                val detail = when {
                    isRetryGate -> playState.statusMessage.ifBlank {
                        "A newer version of Oak & Smoke is ready on Google Play. Complete the update to continue."
                    }
                    isUpdating -> playState.statusMessage.ifBlank {
                        "Oak & Smoke is downloading and installing the newest version automatically."
                    }
                    else -> "Verifying the latest Oak & Smoke release before opening..."
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!remoteUpdate?.releaseNotes.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, EmberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = remoteUpdate!!.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (isRetryGate) {
                    AnimatedPrimaryButton(
                        onClick = onContinueUpdate,
                        pulse = true,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SmokedAmber,
                            contentColor = CharcoalDeep
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("startup_continue_update_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Continue Automatic Update",
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else if (playState.isDownloading) {
                    LinearProgressIndicator(
                        progress = { (playState.downloadProgressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = accent,
                        trackColor = EmberBorder
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        color = accent,
                        strokeWidth = 3.dp
                    )
                }

                Text(
                    text = "Installed Version v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }
    }
}

@Composable
fun AppUpdateAvailableBanner(
    remoteUpdate: RemoteAppUpdateStatus,
    playState: PlayUpdateUiState,
    onTriggerUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldShow = !remoteUpdate.mandatory && (
        remoteUpdate.updateAvailable ||
            playState.updateAvailableOnPlay ||
            playState.isDownloading ||
            playState.updateDownloadedReadyToInstall
        )

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val accent = if (playState.updateDownloadedReadyToInstall) CorianderGreen else SmokedAmber
        val headline = when {
            playState.updateDownloadedReadyToInstall -> "Update Downloaded · Ready to Install"
            playState.isDownloading -> "Downloading App Update (${playState.downloadProgressPercent}%)"
            remoteUpdate.updateAvailable -> "New Version v${remoteUpdate.latestVersionName} Available"
            else -> "App Update Available on Google Play"
        }
        val subtitle = when {
            playState.updateDownloadedReadyToInstall -> "Restarting Oak & Smoke with the latest improvements..."
            playState.isDownloading -> "Downloading update automatically in the background..."
            remoteUpdate.releaseNotes.isNotBlank() -> remoteUpdate.releaseNotes
            else -> "Starting automatic update for Oak & Smoke."
        }
        val actionLabel = when {
            playState.updateDownloadedReadyToInstall -> "Install"
            playState.isDownloading -> "${playState.downloadProgressPercent}%"
            else -> "Update"
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("app_update_available_banner"),
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (playState.isDownloading) Icons.Filled.Download else Icons.Filled.SystemUpdate,
                        contentDescription = "App update available",
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AnimatedPrimaryButton(
                        onClick = onTriggerUpdate,
                        enabled = !playState.isDownloading,
                        pulse = !playState.isDownloading,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = CharcoalDeep
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("app_update_banner_action_btn")
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (playState.isDownloading) {
                    LinearProgressIndicator(
                        progress = { (playState.downloadProgressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                        color = accent,
                        trackColor = EmberBorder
                    )
                }
            }
        }
    }
}

@Composable
fun MandatoryAppUpdateDialog(
    remoteUpdate: RemoteAppUpdateStatus,
    onUpdateNow: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        modifier = Modifier.testTag("mandatory_app_update_dialog"),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = "Required app update",
                tint = SmokedAmber,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Update Required (v${remoteUpdate.latestVersionName})",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "A newer version of Oak & Smoke is required to continue using live orders, menu pricing, and restaurant sync.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (remoteUpdate.releaseNotes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, EmberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = remoteUpdate.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            AnimatedPrimaryButton(
                onClick = onUpdateNow,
                pulse = true,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SmokedAmber,
                    contentColor = CharcoalDeep
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("mandatory_app_update_now_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Update Now on Google Play",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}
