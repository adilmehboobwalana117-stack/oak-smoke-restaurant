package com.example.services

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.FileOutputStream

enum class AppDownloadTarget(val label: String, val url: String, val description: String) {
    PUBLIC_DOWNLOAD(
        label = "Android & iOS",
        url = AppPwaQrService.UNIVERSAL_DOWNLOAD_URL,
        description = "One universal 1-click QR code for both Android & iPhone (iOS). Auto-detects the device for instant download & install."
    ),
    ANDROID_PLAY(
        label = "Android",
        url = AppPwaQrService.ANDROID_PLAY_URL,
        description = "Direct 1-click Google Play Store link for Android smartphones & tablets."
    ),
    IOS_APP(
        label = "iOS",
        url = AppPwaQrService.IOS_DOWNLOAD_URL,
        description = "1-click iPhone & iPad install link (uses custom App Store URL if set by Owner, otherwise instant iOS Web App install)."
    ),
    WEB_PWA(
        label = "Laptop / PC",
        url = AppPwaQrService.PWA_DIRECT_APP_URL,
        description = "Use Oak & Smoke as full offline & online Restaurant Menu, Counter POS, Kitchen KOT & Billing software on your Windows, Mac, or Chromebook laptop."
    ),
    STAFF_PORTAL(
        label = "Staff App",
        url = AppPwaQrService.STAFF_PORTAL_URL,
        description = "Public link & QR code for Staff & Riders. Scans straight into Oak & Smoke Staff Workspace (Android, iOS & PC) with Staff ID login."
    )
}

object AppPwaQrService {

    const val PWA_APP_URL: String =
        "https://ais-pre-rhal5qnhshjimdwqb2v4io-756142993760.asia-southeast1.run.app"

    const val UNIVERSAL_DOWNLOAD_URL: String =
        "$PWA_APP_URL/download.html"

    const val STAFF_PORTAL_URL: String =
        "$PWA_APP_URL/download.html?portal=staff"

    const val STAFF_DEEP_LINK: String =
        "oaksmoke://staff"

    const val IOS_DOWNLOAD_URL: String =
        "$PWA_APP_URL/download.html?platform=ios"

    const val PWA_DIRECT_APP_URL: String =
        "$PWA_APP_URL/app.html"

    val PLAY_TESTER_URL: String =
        "https://play.google.com/apps/testing/${BuildConfig.APPLICATION_ID}"

    val ANDROID_PLAY_URL: String =
        "https://play.google.com/store/apps/details?id=${BuildConfig.APPLICATION_ID}"

    private const val PREFS_NAME = "oak_smoke_pwa_prefs"
    private const val KEY_PWA_ACTION_TAKEN = "pwa_action_taken"
    private const val KEY_CUSTOM_PUBLIC_DOWNLOAD_URL = "custom_public_download_url"
    private const val KEY_CUSTOM_IOS_DOWNLOAD_URL = "custom_ios_download_url"
    private const val KEY_LATEST_QR_VERSION_CODE = "latest_qr_version_code"
    private const val KEY_LATEST_QR_VERSION_NAME = "latest_qr_version_name"

    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length in 12..300 && !trimmed.contains(" ")
    }

    fun cacheLatestAppVersion(context: Context, versionCode: Int, versionName: String) {
        val effectiveCode = maxOf(BuildConfig.VERSION_CODE, versionCode.coerceAtLeast(1))
        val effectiveName = if (versionCode > BuildConfig.VERSION_CODE && versionName.isNotBlank()) {
            versionName.trim().take(32)
        } else {
            BuildConfig.VERSION_NAME
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LATEST_QR_VERSION_CODE, effectiveCode)
            .putString(KEY_LATEST_QR_VERSION_NAME, effectiveName)
            .apply()
    }

    fun getEffectiveVersionCode(context: Context, remoteVersionCode: Int = 0): Int {
        val cached = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_LATEST_QR_VERSION_CODE, BuildConfig.VERSION_CODE)
        return maxOf(BuildConfig.VERSION_CODE, cached, remoteVersionCode)
    }

    fun getEffectiveVersionName(
        context: Context,
        remoteVersionCode: Int = 0,
        remoteVersionName: String = ""
    ): String {
        val effectiveCode = getEffectiveVersionCode(context, remoteVersionCode)
        if (remoteVersionCode >= effectiveCode && remoteVersionName.isNotBlank()) {
            return remoteVersionName.trim()
        }
        val cachedCode = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_LATEST_QR_VERSION_CODE, BuildConfig.VERSION_CODE)
        val cachedName = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LATEST_QR_VERSION_NAME, BuildConfig.VERSION_NAME)
            .orEmpty()
            .trim()
        return if (cachedCode >= effectiveCode && cachedName.isNotBlank()) {
            cachedName
        } else {
            BuildConfig.VERSION_NAME
        }
    }

    /**
     * Stamps the latest app version code (`v=<code`) onto web/universal download links so the
     * scannable QR code automatically updates and cache-busts after every app update.
     */
    fun appendVersionTag(url: String, versionCode: Int): String {
        val trimmed = url.trim()
        if (trimmed.isBlank() || versionCode <= 0) return trimmed
        if (trimmed.contains("play.google.com", ignoreCase = true)) return trimmed
        val hashIndex = trimmed.indexOf('#')
        val withoutFragment = if (hashIndex >= 0) trimmed.substring(0, hashIndex) else trimmed
        val fragment = if (hashIndex >= 0) trimmed.substring(hashIndex) else ""
        val cleaned = withoutFragment
            .replace(Regex("([?&])v=\\d+(&?)")) { match ->
                val prefix = match.groupValues[1]
                val suffix = match.groupValues[2]
                when {
                    prefix == "?" && suffix == "&" -> "?"
                    prefix == "&" && suffix == "&" -> "&"
                    else -> ""
                }
            }
            .trimEnd('?', '&')
        val sep = if (cleaned.contains("?")) "&" else "?"
        return "${cleaned}${sep}v=$versionCode$fragment"
    }

    fun cachePublicDownloadUrl(context: Context, url: String) {
        val cleaned = url.trim()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_PUBLIC_DOWNLOAD_URL, if (isValidHttpsUrl(cleaned)) cleaned else "")
            .apply()
    }

    fun getCachedPublicDownloadUrl(context: Context): String {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_PUBLIC_DOWNLOAD_URL, "")
            .orEmpty()
            .trim()
        return if (isValidHttpsUrl(stored)) stored else ""
    }

    fun cacheIosDownloadUrl(context: Context, url: String) {
        val cleaned = url.trim()
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_IOS_DOWNLOAD_URL, if (isValidHttpsUrl(cleaned)) cleaned else "")
            .apply()
    }

    fun getCachedIosDownloadUrl(context: Context): String {
        val stored = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_IOS_DOWNLOAD_URL, "")
            .orEmpty()
            .trim()
        return if (isValidHttpsUrl(stored)) stored else ""
    }

    fun resolveTargetUrl(
        context: Context,
        target: AppDownloadTarget,
        configPublicUrl: String = "",
        latestVersionCode: Int = 0
    ): String {
        val liveConfigUrl = configPublicUrl.trim()
        val cachedPublic = getCachedPublicDownloadUrl(context)
        val cachedIos = getCachedIosDownloadUrl(context)
        val effectiveCode = getEffectiveVersionCode(context, latestVersionCode)
        val rawUrl = when (target) {
            AppDownloadTarget.PUBLIC_DOWNLOAD -> {
                val overrideUrl = when {
                    isValidHttpsUrl(liveConfigUrl) -> liveConfigUrl
                    cachedPublic.isNotBlank() -> cachedPublic
                    else -> ""
                }
                when {
                    overrideUrl.isNotBlank() -> overrideUrl
                    cachedIos.isNotBlank() -> "$UNIVERSAL_DOWNLOAD_URL?ios=${Uri.encode(cachedIos)}"
                    else -> UNIVERSAL_DOWNLOAD_URL
                }
            }
            AppDownloadTarget.ANDROID_PLAY -> {
                val playOverride = listOf(liveConfigUrl, cachedPublic).firstOrNull {
                    isValidHttpsUrl(it) && it.contains("play.google.com", ignoreCase = true)
                }
                playOverride ?: ANDROID_PLAY_URL
            }
            AppDownloadTarget.IOS_APP -> {
                if (cachedIos.isNotBlank()) cachedIos else IOS_DOWNLOAD_URL
            }
            AppDownloadTarget.WEB_PWA -> PWA_DIRECT_APP_URL
            AppDownloadTarget.STAFF_PORTAL -> {
                if (cachedIos.isNotBlank()) "$STAFF_PORTAL_URL&ios=${Uri.encode(cachedIos)}"
                else STAFF_PORTAL_URL
            }
        }
        return appendVersionTag(rawUrl, effectiveCode)
    }

    /**
     * Verifies that this Android app package is installed on the device.
     * Ensures the top QR code & PWA strip renders in the post-installation runtime.
     */
    fun isAppInstalled(context: Context): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun hasPinnedOrDownloadedPwa(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PWA_ACTION_TAKEN, false)
    }

    fun markPwaActionTaken(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PWA_ACTION_TAKEN, true)
            .apply()
    }

    /**
     * Generates a genuine ISO/IEC 18004 QR Code matrix using ZXing Core with a generous quiet zone
     * so any smartphone camera locks on and scans reliably in restaurant lighting.
     */
    fun encodeQrMatrix(content: String): BitMatrix? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 2
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Renders a crisp, high-contrast QR Code Bitmap suitable for PDF/poster printing.
     */
    fun generateQrBitmap(content: String, pixelSize: Int = 512): Bitmap? {
        val matrix = encodeQrMatrix(content) ?: return null
        val matrixW = matrix.width
        val matrixH = matrix.height
        val scale = (pixelSize / matrixW.coerceAtLeast(1)).coerceAtLeast(4)
        val bmpW = matrixW * scale
        val bmpH = matrixH * scale
        val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val blackPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        for (y in 0 until matrixH) {
            for (x in 0 until matrixW) {
                if (matrix.get(x, y)) {
                    canvas.drawRect(
                        (x * scale).toFloat(),
                        (y * scale).toFloat(),
                        ((x + 1) * scale).toFloat(),
                        ((y + 1) * scale).toFloat(),
                        blackPaint
                    )
                }
            }
        }
        return bitmap
    }

    /**
     * Opens the Oak & Smoke Web PWA or Android App download URL in an external browser
     * without looping back into our own verified Android App Link handler.
     */
    fun openPwaDownload(context: Context, url: String = PWA_APP_URL): Result<Unit> {
        return try {
            markPwaActionTaken(context)
            val parsedUri = Uri.parse(url)
            val browserIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val externalBrowserPackage = findExternalBrowserPackage(context)
            if (!externalBrowserPackage.isNullOrBlank()) {
                browserIntent.setPackage(externalBrowserPackage)
            }
            try {
                context.startActivity(browserIntent)
            } catch (_: Exception) {
                browserIntent.setPackage(null)
                context.startActivity(browserIntent)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun findExternalBrowserPackage(context: Context): String? {
        return try {
            val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                .addCategory(Intent.CATEGORY_BROWSABLE)
            val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryIntentActivities(
                    probeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryIntentActivities(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            candidates
                .mapNotNull { it.activityInfo?.packageName }
                .firstOrNull { pkg -> pkg.isNotBlank() && pkg != context.packageName }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Requests the Android launcher to pin an instant Oak & Smoke Home Screen shortcut.
     */
    fun pinAppShortcut(context: Context): Result<Boolean> {
        return try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                return Result.success(false)
            }
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val shortcut = ShortcutInfoCompat.Builder(context, "oak_smoke_quick_menu")
                .setShortLabel("Oak & Smoke")
                .setLongLabel("Oak & Smoke Restaurant Hasilpur")
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(launchIntent)
                .build()
            val requested = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
            if (requested) markPwaActionTaken(context)
            Result.success(requested)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareAppLink(
        context: Context,
        url: String = UNIVERSAL_DOWNLOAD_URL,
        androidUrl: String = ANDROID_PLAY_URL,
        iosUrl: String = getCachedIosDownloadUrl(context).ifBlank { IOS_DOWNLOAD_URL }
    ): Result<Unit> {
        return try {
            val isStaffLink = url.contains("portal=staff", ignoreCase = true)
            val isLaptopLink = url.contains("/app.html", ignoreCase = true) && !isStaffLink
            val shareText = buildString {
                if (isStaffLink) {
                    appendLine("Oak & Smoke Restaurant Hasilpur — Staff & Rider App Access")
                    appendLine()
                    appendLine("Open Staff App (Android, iOS & PC):")
                    appendLine(url)
                    appendLine()
                    appendLine("Sign in with Google and enter your Staff ID & Passcode assigned by the Owner.")
                } else if (isLaptopLink) {
                    appendLine("Oak & Smoke Restaurant Hasilpur — Laptop / PC Restaurant Software")
                    appendLine()
                    appendLine("Open in Chrome or Edge on your laptop & click 'Install on Laptop / PC':")
                    appendLine(url)
                    appendLine()
                    appendLine("Includes Counter POS, Digital Menu, Kitchen KOT, 58mm/76mm/80mm/A5/A4 Printing & End-of-Day WhatsApp Closing (works online & offline).")
                } else {
                    appendLine("Order fresh Karahi, Smoked BBQ & Platters from Oak & Smoke Restaurant Hasilpur!")
                    appendLine()
                    appendLine("1-Click Download (Android & iOS):")
                    appendLine(url)
                    if (androidUrl != url) {
                        appendLine()
                        appendLine("Android (Google Play): $androidUrl")
                    }
                    if (iosUrl != url) {
                        appendLine("iPhone / iPad (iOS): $iosUrl")
                    }
                }
            }.trim()
            val subject = when {
                isStaffLink -> "Oak & Smoke Staff & Rider App Link"
                isLaptopLink -> "Oak & Smoke Laptop / PC Restaurant Software"
                else -> "Download Oak & Smoke App (Android & iOS)"
            }
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            val chooser = Intent.createChooser(sendIntent, subject).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun copyLinkToClipboard(context: Context, url: String = PWA_APP_URL): Result<Unit> {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Oak & Smoke App URL", url))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Prints a branded Oak & Smoke table-tent QR Code poster via Android PrintManager.
     */
    fun printTableQrPoster(
        context: Context,
        url: String = PWA_APP_URL,
        targetLabel: String = "Web PWA App"
    ): Result<Unit> {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return Result.failure(IllegalStateException("Print service unavailable on this device."))
            val qrBitmap = generateQrBitmap(url, pixelSize = 600)
                ?: return Result.failure(IllegalStateException("Unable to generate QR code."))
            val versionLabel = getEffectiveVersionName(context)
            printManager.print(
                "OakSmoke_QR_Poster",
                TableQrPosterPrintAdapter(qrBitmap, url, targetLabel, versionLabel),
                PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A5)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .build()
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private class TableQrPosterPrintAdapter(
        private val qrBitmap: Bitmap,
        private val url: String,
        private val targetLabel: String,
        private val versionLabel: String
    ) : PrintDocumentAdapter() {

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder("OakSmoke_Table_QR.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(1)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val doc = PdfDocument()
            try {
                val pageWidth = 420
                val pageHeight = 595
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
                val canvas = page.canvas

                // Warm editorial card background
                val bgPaint = Paint().apply { color = Color.rgb(252, 248, 242) }
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(196, 122, 22)
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                }
                canvas.drawRoundRect(18f, 18f, pageWidth - 18f, pageHeight - 18f, 16f, 16f, borderPaint)

                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(24, 19, 15)
                    textSize = 24f
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(184, 114, 18)
                    textSize = 12f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(55, 48, 42)
                    textSize = 12f
                    textAlign = Paint.Align.CENTER
                }
                val urlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(100, 92, 84)
                    textSize = 8.5f
                    typeface = Typeface.MONOSPACE
                    textAlign = Paint.Align.CENTER
                }

                val cx = pageWidth / 2f
                canvas.drawText("OAK & SMOKE", cx, 68f, titlePaint)
                canvas.drawText("RESTAURANT HASILPUR · KARAHI & SMOKED BBQ", cx, 90f, subtitlePaint)
                canvas.drawText("SCAN FOR 1-CLICK APP DOWNLOAD ($targetLabel · v$versionLabel)", cx, 116f, bodyPaint)

                val qrSize = 260
                val left = (pageWidth - qrSize) / 2
                val top = 138
                val qrFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawRoundRect(
                    (left - 12).toFloat(),
                    (top - 12).toFloat(),
                    (left + qrSize + 12).toFloat(),
                    (top + qrSize + 12).toFloat(),
                    14f,
                    14f,
                    qrFramePaint
                )
                canvas.drawBitmap(qrBitmap, null, Rect(left, top, left + qrSize, top + qrSize), null)

                canvas.drawText("Android & iPhone (iOS) 1-Click Install · Menu · COD · Tables", cx, 444f, bodyPaint)
                canvas.drawText("Point Android or iOS Camera — Auto-Detects Your Phone", cx, 466f, bodyPaint)

                val trimmedUrl = if (url.length > 58) url.take(58) + "..." else url
                canvas.drawText(trimmedUrl, cx, 505f, urlPaint)
                canvas.drawText("Oak & Smoke Restaurant · Hasilpur, Pakistan", cx, 550f, subtitlePaint)

                doc.finishPage(page)

                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message)
            } finally {
                doc.close()
            }
        }
    }
}
