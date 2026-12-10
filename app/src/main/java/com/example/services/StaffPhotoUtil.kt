package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

/**
 * Play-Policy-compliant helper for compressing Staff Profile & CNIC photos selected via
 * Android Photo Picker (PickVisualMedia) or Camera preview (TakePicturePreview) into
 * compact Base64 JPEG payloads safe for Firestore persistence and offline display.
 */
object StaffPhotoUtil {
    private const val MAX_DIM_PX = 480
    private const val MAX_BASE64_CHARS = 190_000

    fun compressUriToBase64(context: Context, uri: Uri): String? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val maxSrc = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxSrc / (sampleSize * 2) >= MAX_DIM_PX) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null
            val result = compressBitmapToBase64(decoded)
            if (!decoded.isRecycled) decoded.recycle()
            result
        } catch (_: Exception) {
            null
        }
    }

    fun compressBitmapToBase64(bitmap: Bitmap): String? {
        return try {
            val width = bitmap.width.coerceAtLeast(1)
            val height = bitmap.height.coerceAtLeast(1)
            val scale = if (maxOf(width, height) > MAX_DIM_PX) {
                MAX_DIM_PX.toFloat() / maxOf(width, height).toFloat()
            } else 1f
            val targetW = (width * scale).toInt().coerceAtLeast(1)
            val targetH = (height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            } else bitmap

            var quality = 72
            var encoded: String
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                quality -= 12
            } while (encoded.length > MAX_BASE64_CHARS && quality >= 24)

            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (encoded.length <= MAX_BASE64_CHARS) encoded else null
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToImageBitmap(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return try {
            val clean = if (base64.contains(",")) base64.substringAfter(",") else base64
            val bytes = Base64.decode(clean, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}
