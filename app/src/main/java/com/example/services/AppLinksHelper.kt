package com.example.services

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.example.BuildConfig
import com.example.data.DiningTable
import com.example.data.OakAndSmokeSeeds
import java.security.MessageDigest

enum class AppLinkDomainState(val label: String) {
    VERIFIED("Verified App Link"),
    USER_APPROVED("Approved on Device"),
    UNVERIFIED("Pending Verification"),
    LEGACY_SUPPORTED("Supported (Android 11 or earlier)")
}

data class AppLinkRoute(
    val tableLabel: String? = null,
    val openStaffPortal: Boolean = false,
    val isMatchedAppLink: Boolean = false
)

/**
 * Handles Android App Links (autoVerify HTTPS links + custom scheme fallbacks),
 * Android 12+ DomainVerificationManager inspection, Open-by-Default settings launch,
 * and Digital Asset Links (`/.well-known/assetlinks.json`) generation from the live signing cert.
 */
object AppLinksHelper {

    const val APP_LINK_HOST: String =
        "ais-pre-rhal5qnhshjimdwqb2v4io-756142993760.asia-southeast1.run.app"

    const val APP_LINK_ORIGIN: String = "https://$APP_LINK_HOST"
    const val ASSET_LINKS_URL: String = "$APP_LINK_ORIGIN/.well-known/assetlinks.json"

    /**
     * Parses incoming Android App Links (`https://...`) and custom deep links (`oaksmoke://...`)
     * into a structured route for Table Ordering or Staff Portal.
     */
    fun parseIncomingAppLink(
        uri: Uri?,
        knownTables: List<DiningTable> = OakAndSmokeSeeds.starterTables
    ): AppLinkRoute {
        if (uri == null) return AppLinkRoute()
        val scheme = uri.scheme.orEmpty().lowercase()
        val host = uri.host.orEmpty().lowercase()
        val path = uri.path.orEmpty().trim()
        val segments = uri.pathSegments.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }

        val isMatchedHost = scheme == "oaksmoke" ||
            (scheme == "https" && host.equals(APP_LINK_HOST, ignoreCase = true))

        val isStaffPortal = (scheme == "oaksmoke" && host == "staff") ||
            uri.getQueryParameter("portal").equals("staff", ignoreCase = true) ||
            segments.firstOrNull().equals("staff", ignoreCase = true) ||
            path.equals("/staff", ignoreCase = true)

        val queryTable = TableQrService.parseTableFromUri(uri, knownTables)
        val pathTable = if (queryTable == null && segments.size >= 2 && segments[0].equals("table", ignoreCase = true)) {
            TableQrService.parseTableFromRawInput(segments[1], knownTables)
        } else {
            null
        }

        val resolvedTable = queryTable ?: pathTable
        return AppLinkRoute(
            tableLabel = resolvedTable?.tableLabel,
            openStaffPortal = isStaffPortal,
            isMatchedAppLink = isMatchedHost || isStaffPortal || resolvedTable != null
        )
    }

    /**
     * Checks Android 12+ DomainVerificationManager status for our verified App Link domain.
     */
    fun getDomainVerificationState(
        context: Context,
        host: String = APP_LINK_HOST
    ): AppLinkDomainState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return AppLinkDomainState.LEGACY_SUPPORTED
        }
        return try {
            val manager = context.getSystemService(DomainVerificationManager::class.java)
                ?: return AppLinkDomainState.UNVERIFIED
            val userState = manager.getDomainVerificationUserState(context.packageName)
                ?: return AppLinkDomainState.UNVERIFIED
            when (userState.hostToStateMap[host]) {
                DomainVerificationUserState.DOMAIN_STATE_VERIFIED -> AppLinkDomainState.VERIFIED
                DomainVerificationUserState.DOMAIN_STATE_SELECTED -> AppLinkDomainState.USER_APPROVED
                else -> AppLinkDomainState.UNVERIFIED
            }
        } catch (_: Exception) {
            AppLinkDomainState.UNVERIFIED
        }
    }

    /**
     * Opens the Android system "Open by default" settings page for Oak & Smoke so users or owners
     * can inspect or enable supported App Links directly on Android 12+.
     */
    fun openAppLinkSystemSettings(context: Context): Result<Unit> {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intents = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(
                    Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, packageUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            add(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return Result.success(Unit)
            } catch (_: Exception) {
            }
        }
        return Result.failure(IllegalStateException("Unable to open App Link settings on this device."))
    }

    /**
     * Reads the SHA-256 signing certificate fingerprints of the currently installed APK/AAB
     * (automatically reflects the Google Play App Signing key on Play Store installs).
     */
    fun getInstalledSigningSha256Fingerprints(context: Context): List<String> {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val flags = PackageManager.GET_SIGNING_CERTIFICATES.toLong()
                val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                val signingInfo = info.signingInfo ?: return emptyList()
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners.toList()
                } else {
                    signingInfo.signingCertificateHistory.toList()
                }
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.toList().orEmpty()
            }
            signatures.mapNotNull { sig ->
                val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                digest.joinToString(":") { byte -> "%02X".format(byte) }
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Formats a valid Digital Asset Links `assetlinks.json` payload for `/.well-known/assetlinks.json`.
     */
    fun buildAssetLinksJson(
        packageName: String = BuildConfig.APPLICATION_ID,
        sha256Fingerprints: List<String>
    ): String {
        val cleanFingerprints = sha256Fingerprints
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
        val fingerprintsBlock = if (cleanFingerprints.isEmpty()) {
            "        \"REPLACE_WITH_PLAY_APP_SIGNING_SHA256\""
        } else {
            cleanFingerprints.joinToString(",\n") { "        \"$it\"" }
        }
        return """
            [
              {
                "relation": [
                  "delegate_permission/common.handle_all_urls"
                ],
                "target": {
                  "namespace": "android_app",
                  "package_name": "$packageName",
                  "sha256_cert_fingerprints": [
            $fingerprintsBlock
                  ]
                }
              }
            ]
        """.trimIndent()
    }

    fun copyAssetLinksJsonToClipboard(context: Context): Result<String> {
        return try {
            val fingerprints = getInstalledSigningSha256Fingerprints(context)
            val json = buildAssetLinksJson(
                packageName = context.packageName,
                sha256Fingerprints = fingerprints
            )
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Oak & Smoke assetlinks.json", json))
            Result.success(json)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
