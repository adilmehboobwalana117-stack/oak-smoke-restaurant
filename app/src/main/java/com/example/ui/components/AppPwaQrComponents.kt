package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.PlayArrow
import com.example.R
import com.example.services.AppDownloadTarget
import com.example.services.AppPwaQrService
import com.example.services.LaptopSoftwareService
import com.example.ui.theme.CharcoalDeep
import com.example.ui.theme.CorianderGreen
import com.example.ui.theme.EmberBorder
import com.example.ui.theme.SmokedAmber

/**
 * Renders a crisp, ISO/IEC 18004 scannable QR Code directly on Compose Canvas
 * framed inside a high-contrast white quiet-zone container.
 */
@Composable
fun ScannableQrCodeBox(
    content: String,
    size: Dp,
    modifier: Modifier = Modifier,
    padding: Dp = 6.dp
) {
    val matrix = remember(content) { AppPwaQrService.encodeQrMatrix(content) }
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, SmokedAmber.copy(alpha = 0.85f)),
        shadowElevation = 2.dp
    ) {
        Box(
            modifier = Modifier.padding(padding),
            contentAlignment = Alignment.Center
        ) {
            if (matrix != null) {
                Canvas(modifier = Modifier.size(size - (padding * 2))) {
                    val cols = matrix.width.coerceAtLeast(1)
                    val rows = matrix.height.coerceAtLeast(1)
                    val cellW = this.size.width / cols
                    val cellH = this.size.height / rows
                    for (y in 0 until rows) {
                        for (x in 0 until cols) {
                            if (matrix.get(x, y)) {
                                drawRect(
                                    color = Color(0xFF14110F),
                                    topLeft = Offset(x * cellW, y * cellH),
                                    size = Size(cellW + 0.5f, cellH + 0.5f)
                                )
                            }
                        }
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = "Oak & Smoke QR Code",
                    tint = Color.Black,
                    modifier = Modifier.size(size * 0.65f)
                )
            }
        }
    }
}

/**
 * Compact TopAppBar QR share button (48dp touch target) always available to share the app with others.
 */
@Composable
fun TopBarQrPwaActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(48.dp)
            .testTag("topbar_qr_pwa_btn")
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SmokedAmber.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, SmokedAmber.copy(alpha = 0.5f))
        ) {
            Icon(
                imageVector = Icons.Filled.QrCode2,
                contentDescription = "Share App QR Code",
                tint = SmokedAmber,
                modifier = Modifier
                    .padding(6.dp)
                    .size(20.dp)
            )
        }
    }
}

/**
 * Top-of-App Public Download & Scannable QR Strip rendered after app installation.
 * Displays a live scannable mini QR code + direct download trigger right at the top of the app.
 */
@Composable
fun TopInstalledPwaQrStrip(
    visible: Boolean,
    onOpenQrModal: () -> Unit,
    onDownloadPwa: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    qrUrl: String = ""
) {
    val context = LocalContext.current
    val isInstalled = remember(context) { AppPwaQrService.isAppInstalled(context) }
    val resolvedQrUrl = remember(qrUrl, context) {
        if (AppPwaQrService.isValidHttpsUrl(qrUrl)) {
            qrUrl.trim()
        } else {
            AppPwaQrService.resolveTargetUrl(context, AppDownloadTarget.PUBLIC_DOWNLOAD)
        }
    }

    AnimatedVisibility(
        visible = visible && !isInstalled,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        val stripSurface = MaterialTheme.colorScheme.surface
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .testTag("top_pwa_qr_strip"),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, SmokedAmber.copy(alpha = 0.5f)),
            color = stripSurface,
            shadowElevation = 3.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to CharcoalDeep.copy(alpha = 0.95f),
                            0.65f to stripSurface,
                            1.0f to SmokedAmber.copy(alpha = 0.14f)
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Scannable Mini QR Code right on top of the app (tap to enlarge / print)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenQrModal)
                        .testTag("top_qr_code_preview")
                ) {
                    ScannableQrCodeBox(
                        content = resolvedQrUrl,
                        size = 58.dp,
                        padding = 3.dp
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenQrModal),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Public QR Active",
                            tint = CorianderGreen,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.pwa_banner_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SmokedAmber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = stringResource(R.string.pwa_banner_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedPrimaryButton(
                    onClick = onDownloadPwa,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SmokedAmber,
                        contentColor = CharcoalDeep
                    ),
                    pulse = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("top_pwa_download_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.InstallMobile,
                        contentDescription = "Scan or Download App",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.pwa_download_cta),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("dismiss_top_pwa_qr_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Hide QR and download strip",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full Scannable QR Code & Public App Download Sheet allowing anyone to:
 * - Scan the live public QR code immediately with any smartphone camera to download the app
 * - Switch between Public App (Play Store / Owner Custom Link), PC & Web PWA, and Tester Opt-In
 * - Open, share, copy, pin Home Screen shortcut, or print a Table-Tent QR Poster
 * - (Owner/Manager) Customize the live public download link synced across all devices
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PwaDownloadAndQrModal(
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit,
    configPublicDownloadUrl: String = "",
    canEditDownloadUrl: Boolean = false,
    onSaveCustomDownloadUrl: ((String) -> Unit)? = null,
    initialTarget: AppDownloadTarget = AppDownloadTarget.PUBLIC_DOWNLOAD,
    latestVersionCode: Int = 0,
    latestVersionName: String = ""
) {
    val context = LocalContext.current
    var selectedTarget by remember(initialTarget) { mutableStateOf(initialTarget) }
    var pwaActivated by remember { mutableStateOf(AppPwaQrService.hasPinnedOrDownloadedPwa(context)) }
    var showCustomUrlEditor by remember { mutableStateOf(false) }
    var urlVersionTick by remember { mutableStateOf(0) }
    var customUrlInput by remember(configPublicDownloadUrl) {
        mutableStateOf(
            configPublicDownloadUrl.ifBlank { AppPwaQrService.getCachedPublicDownloadUrl(context) }
        )
    }
    var customIosUrlInput by remember {
        mutableStateOf(AppPwaQrService.getCachedIosDownloadUrl(context))
    }

    val effectiveVersionCode = remember(latestVersionCode, urlVersionTick) {
        AppPwaQrService.getEffectiveVersionCode(context, latestVersionCode)
    }
    val effectiveVersionName = remember(latestVersionCode, latestVersionName, urlVersionTick) {
        AppPwaQrService.getEffectiveVersionName(context, latestVersionCode, latestVersionName)
    }

    val activeUrl = remember(selectedTarget, configPublicDownloadUrl, effectiveVersionCode, urlVersionTick) {
        AppPwaQrService.resolveTargetUrl(context, selectedTarget, configPublicDownloadUrl, effectiveVersionCode)
    }
    val androidDirectUrl = remember(configPublicDownloadUrl, effectiveVersionCode, urlVersionTick) {
        AppPwaQrService.resolveTargetUrl(context, AppDownloadTarget.ANDROID_PLAY, configPublicDownloadUrl, effectiveVersionCode)
    }
    val iosDirectUrl = remember(configPublicDownloadUrl, effectiveVersionCode, urlVersionTick) {
        AppPwaQrService.resolveTargetUrl(context, AppDownloadTarget.IOS_APP, configPublicDownloadUrl, effectiveVersionCode)
    }

    var laptopPreviewHtml by remember { mutableStateOf<String?>(null) }
    var pendingLaptopExportHtml by remember { mutableStateOf<String?>(null) }

    val saveLaptopFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        val htmlToSave = pendingLaptopExportHtml
            ?: LaptopSoftwareService.buildPersonalizedLaptopHtml(context).getOrNull()
        pendingLaptopExportHtml = null
        if (uri == null || htmlToSave == null) return@rememberLauncherForActivityResult
        runCatching {
            val out = context.contentResolver.openOutputStream(uri)
                ?: error("Unable to open destination file.")
            LaptopSoftwareService.writeToOutputStream(htmlToSave, out).getOrThrow()
        }.onSuccess {
            pwaActivated = true
            onFeedback("Saved ${LaptopSoftwareService.EXPORT_FILE_NAME}! Send or copy it to your laptop and double-click to open.")
        }.onFailure {
            onFeedback("Unable to save Laptop Software file: ${it.localizedMessage ?: "error"}")
        }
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
                        onFeedback("Send ${LaptopSoftwareService.EXPORT_FILE_NAME} via WhatsApp, Email or Quick Share to your laptop.")
                    }
                    .onFailure {
                        onFeedback("Unable to share Laptop Software file: ${it.localizedMessage ?: "error"}")
                    }
            },
            onDismiss = { laptopPreviewHtml = null }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pwa_qr_modal_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Oak & Smoke · v$effectiveVersionName (Build $effectiveVersionCode)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SmokedAmber
                    )
                }
                StatusPill(
                    label = "v$effectiveVersionName LIVE",
                    color = CorianderGreen
                )
            }

            // Target selector: Universal Android & iOS (Default), Android Direct, iOS Direct, PC & Web
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppDownloadTarget.entries.forEach { target ->
                    FilterChip(
                        selected = selectedTarget == target,
                        onClick = { selectedTarget = target },
                        label = {
                            Text(
                                text = target.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SmokedAmber,
                            selectedLabelColor = CharcoalDeep
                        ),
                        modifier = Modifier.testTag("qr_target_${target.name.lowercase()}")
                    )
                }
            }

            // Large Scannable QR Code Card with high-contrast quiet zone
            SmokedCard(borderColor = SmokedAmber.copy(alpha = 0.65f)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ScannableQrCodeBox(
                        content = activeUrl,
                        size = 224.dp,
                        padding = 14.dp,
                        modifier = Modifier.testTag("modal_large_qr_code")
                    )
                    Text(
                        text = "Auto-Updated QR · v$effectiveVersionName (Build $effectiveVersionCode)",
                        style = MaterialTheme.typography.labelSmall,
                        color = CorianderGreen,
                        modifier = Modifier.testTag("modal_qr_version_badge")
                    )
                    Text(
                        text = when (selectedTarget) {
                            AppDownloadTarget.PUBLIC_DOWNLOAD -> "Scan with Android or iPhone camera for 1-click download"
                            AppDownloadTarget.ANDROID_PLAY -> "Scan with Android camera for 1-click Google Play download"
                            AppDownloadTarget.IOS_APP -> "Scan with iPhone / iPad camera for 1-click iOS install"
                            AppDownloadTarget.WEB_PWA -> "Download or Send OakAndSmoke_Laptop_POS.html to your laptop and double-click to open — works 100% offline & online"
                            AppDownloadTarget.STAFF_PORTAL -> "Staff & Riders: Scan to open Staff App directly on Android, iOS or PC"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = SmokedAmber,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, EmberBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = activeUrl,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        text = selectedTarget.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Primary 1-Click Open / Download Button with animated spring & gentle glow
            AnimatedPrimaryButton(
                onClick = {
                    if (selectedTarget == AppDownloadTarget.WEB_PWA) {
                        LaptopSoftwareService.buildPersonalizedLaptopHtml(context)
                            .onSuccess { html ->
                                pendingLaptopExportHtml = html
                                saveLaptopFileLauncher.launch(LaptopSoftwareService.EXPORT_FILE_NAME)
                            }
                            .onFailure {
                                onFeedback("Could not prepare Laptop Software file: ${it.localizedMessage ?: "error"}")
                            }
                    } else {
                        AppPwaQrService.openPwaDownload(context, activeUrl)
                            .onSuccess {
                                pwaActivated = true
                                onFeedback("Opening 1-click ${selectedTarget.label} link.")
                            }
                            .onFailure {
                                onFeedback("Unable to open browser for ${selectedTarget.label}.")
                            }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SmokedAmber,
                    contentColor = CharcoalDeep
                ),
                pulse = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("modal_download_pwa_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "1-Click Download Link",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (selectedTarget) {
                        AppDownloadTarget.PUBLIC_DOWNLOAD -> "1-Click Download (Android & iOS)"
                        AppDownloadTarget.ANDROID_PLAY -> "1-Click Download for Android"
                        AppDownloadTarget.IOS_APP -> "1-Click Install for iPhone / iOS"
                        AppDownloadTarget.WEB_PWA -> stringResource(R.string.pwa_qr_open_browser)
                        AppDownloadTarget.STAFF_PORTAL -> "Open Staff & Rider App Link"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            if (selectedTarget == AppDownloadTarget.WEB_PWA) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            LaptopSoftwareService.buildPersonalizedLaptopHtml(context)
                                .onSuccess { html ->
                                    laptopPreviewHtml = html
                                }
                                .onFailure {
                                    onFeedback("Unable to open Laptop Software preview.")
                                }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CorianderGreen,
                            contentColor = CharcoalDeep
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("modal_open_laptop_preview_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Open Laptop Software Here",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Open Here",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            LaptopSoftwareService.buildPersonalizedLaptopHtml(context)
                                .onSuccess { html ->
                                    LaptopSoftwareService.shareLaptopSoftwareFile(context, html)
                                        .onSuccess {
                                            onFeedback("Send ${LaptopSoftwareService.EXPORT_FILE_NAME} to your laptop (WhatsApp / Email / Quick Share) and double-click to open.")
                                        }
                                        .onFailure {
                                            onFeedback("Unable to share Laptop Software file.")
                                        }
                                }
                                .onFailure {
                                    onFeedback("Unable to prepare Laptop Software file.")
                                }
                        },
                        border = BorderStroke(1.2.dp, SmokedAmber),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("modal_send_laptop_file_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Send Laptop File",
                            tint = SmokedAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Send File",
                            color = SmokedAmber,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Direct 1-Click Platform Shortcuts: Android & iOS side-by-side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        AppPwaQrService.openPwaDownload(context, androidDirectUrl)
                            .onSuccess {
                                pwaActivated = true
                                onFeedback("Opening 1-click Android download link.")
                            }
                            .onFailure { onFeedback("Unable to open Android download link.") }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CorianderGreen,
                        contentColor = CharcoalDeep
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("modal_one_click_android_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhoneAndroid,
                        contentDescription = "1-Click Android Download",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Android App",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        AppPwaQrService.openPwaDownload(context, iosDirectUrl)
                            .onSuccess {
                                pwaActivated = true
                                onFeedback("Opening 1-click iPhone / iOS install link.")
                            }
                            .onFailure { onFeedback("Unable to open iOS install link.") }
                    },
                    border = BorderStroke(1.2.dp, SmokedAmber),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("modal_one_click_ios_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhoneIphone,
                        contentDescription = "1-Click iOS Download",
                        tint = SmokedAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "iPhone / iOS",
                        color = SmokedAmber,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Secondary actions: Pin Shortcut + Share Android & iOS Links
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AppPwaQrService.pinAppShortcut(context)
                            .onSuccess { supported ->
                                if (supported) {
                                    pwaActivated = true
                                    onFeedback("Home Screen shortcut prompt sent for Oak & Smoke.")
                                } else {
                                    onFeedback("Launcher does not support pinned shortcuts; use the QR or download link.")
                                }
                            }
                            .onFailure {
                                onFeedback("Could not pin Home Screen shortcut on this device.")
                            }
                    },
                    border = BorderStroke(1.dp, EmberBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("modal_pin_shortcut_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddToHomeScreen,
                        contentDescription = "Add Home Shortcut",
                        tint = SmokedAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.pwa_qr_pin_shortcut),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        AppPwaQrService.shareAppLink(
                            context = context,
                            url = activeUrl,
                            androidUrl = androidDirectUrl,
                            iosUrl = iosDirectUrl
                        ).onFailure { onFeedback("Unable to open Share sheet.") }
                    },
                    border = BorderStroke(1.dp, CorianderGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("modal_share_pwa_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share Android and iOS Links",
                        tint = CorianderGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.pwa_qr_share_link),
                        color = CorianderGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Copy Link + Print Table QR Card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        AppPwaQrService.copyLinkToClipboard(context, activeUrl)
                            .onSuccess { onFeedback("1-click ${selectedTarget.label} link copied to clipboard.") }
                            .onFailure { onFeedback("Could not copy link.") }
                    },
                    border = BorderStroke(1.dp, EmberBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("modal_copy_pwa_link_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy Link",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.pwa_qr_copy_link),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        AppPwaQrService.printTableQrPoster(context, activeUrl, selectedTarget.label)
                            .onSuccess { onFeedback("Print preview opened for Android & iOS QR Poster.") }
                            .onFailure { err -> onFeedback(err.message ?: "Print failed.") }
                    },
                    border = BorderStroke(1.dp, EmberBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("modal_print_qr_card_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Print,
                        contentDescription = "Print Table QR Poster",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.pwa_qr_print_poster),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            // Owner / Manager Live Public & iOS Download URL Override
            if (canEditDownloadUrl && onSaveCustomDownloadUrl != null) {
                SmokedCard(borderColor = EmberBorder) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Android & iOS QR Links (Admin)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SmokedAmber
                                )
                                Text(
                                    text = "Customize the universal 1-click link or set your Apple App Store / iOS install URL.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { showCustomUrlEditor = !showCustomUrlEditor },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("toggle_custom_qr_url_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit custom Android and iOS QR download URLs",
                                    tint = SmokedAmber
                                )
                            }
                        }

                        AnimatedVisibility(visible = showCustomUrlEditor) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customUrlInput,
                                    onValueChange = { customUrlInput = it },
                                    label = { Text("Universal / Android HTTPS Link") },
                                    placeholder = { Text("https://.../download.html or Google Play URL") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_qr_url_input")
                                )
                                OutlinedTextField(
                                    value = customIosUrlInput,
                                    onValueChange = { customIosUrlInput = it },
                                    label = { Text("iPhone / iOS App Store HTTPS Link (Optional)") },
                                    placeholder = { Text("https://apps.apple.com/app/...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_ios_qr_url_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            customUrlInput = ""
                                            customIosUrlInput = ""
                                            AppPwaQrService.cachePublicDownloadUrl(context, "")
                                            AppPwaQrService.cacheIosDownloadUrl(context, "")
                                            onSaveCustomDownloadUrl("")
                                            urlVersionTick++
                                            selectedTarget = AppDownloadTarget.PUBLIC_DOWNLOAD
                                            showCustomUrlEditor = false
                                            onFeedback("Reset to default 1-click Android & iOS QR links.")
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Text("Reset Default")
                                    }
                                    Button(
                                        onClick = {
                                            val cleanedPublic = customUrlInput.trim()
                                            val cleanedIos = customIosUrlInput.trim()
                                            if (cleanedPublic.isNotEmpty() && !AppPwaQrService.isValidHttpsUrl(cleanedPublic)) {
                                                onFeedback("Please enter a valid https:// Android/Universal link.")
                                            } else if (cleanedIos.isNotEmpty() && !AppPwaQrService.isValidHttpsUrl(cleanedIos)) {
                                                onFeedback("Please enter a valid https:// iOS download link.")
                                            } else {
                                                AppPwaQrService.cachePublicDownloadUrl(context, cleanedPublic)
                                                AppPwaQrService.cacheIosDownloadUrl(context, cleanedIos)
                                                onSaveCustomDownloadUrl(cleanedPublic)
                                                urlVersionTick++
                                                selectedTarget = AppDownloadTarget.PUBLIC_DOWNLOAD
                                                showCustomUrlEditor = false
                                                onFeedback("Updated 1-click Android & iOS QR links.")
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SmokedAmber,
                                            contentColor = CharcoalDeep
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("save_custom_qr_url_btn")
                                    ) {
                                        Text("Update QR", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = EmberBorder)

            Text(
                text = "Print or display this QR code on Oak & Smoke tables & counter receipts so guests can scan and install the app in 1 click on Android, iPhone (iOS), or PC.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
