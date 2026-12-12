package com.example.services

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Play-Policy-compliant helper for compressing Staff KYC photos (compact) and Dish/Category item
 * photos (HD 1280px, high JPEG quality with EXIF orientation preservation) selected via Android
 * Photo Picker (PickVisualMedia) or Camera (TakePicture / TakePicturePreview) into Base64 JPEG
 * payloads safe for Firestore persistence and offline display.
 */
object StaffPhotoUtil {
    private const val MAX_DIM_PX = 480
    private const val MAX_BASE64_CHARS = 190_000

    // Crisp HD profile for Dish & Category / Item pictures (safely below Firestore's 1 MiB doc cap)
    private const val HD_MAX_DIM_PX = 1280
    private const val HD_MAX_BASE64_CHARS = 720_000

    fun createTempCameraImageUri(context: Context): Uri? {
        return try {
            val dir = File(context.cacheDir, "camera_hd").apply { mkdirs() }
            val file = File(dir, "dish_hd_${System.currentTimeMillis()}.jpg")
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Exception) {
            null
        }
    }

    fun compressUriToBase64(context: Context, uri: Uri): String? =
        compressUriInternal(context, uri, MAX_DIM_PX, MAX_BASE64_CHARS, startQuality = 78, minQuality = 28)

    fun compressUriToHdBase64(context: Context, uri: Uri): String? =
        compressUriInternal(context, uri, HD_MAX_DIM_PX, HD_MAX_BASE64_CHARS, startQuality = 92, minQuality = 60)

    fun compressBitmapToBase64(bitmap: Bitmap): String? =
        compressBitmapInternal(bitmap, MAX_DIM_PX, MAX_BASE64_CHARS, startQuality = 78, minQuality = 28)

    fun compressBitmapToHdBase64(bitmap: Bitmap): String? =
        compressBitmapInternal(bitmap, HD_MAX_DIM_PX, HD_MAX_BASE64_CHARS, startQuality = 92, minQuality = 60)

    private fun compressUriInternal(
        context: Context,
        uri: Uri,
        maxDimPx: Int,
        maxBase64Chars: Int,
        startQuality: Int,
        minQuality: Int
    ): String? {
        return try {
            val rotationDegrees = readExifRotationDegrees(context, uri)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            val maxSrc = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxSrc / (sampleSize * 2) >= maxDimPx) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated !== decoded && !decoded.isRecycled) decoded.recycle()
                rotated
            } else {
                decoded
            }

            val result = compressBitmapInternal(oriented, maxDimPx, maxBase64Chars, startQuality, minQuality)
            if (!oriented.isRecycled) oriented.recycle()
            result
        } catch (_: Exception) {
            null
        }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
    }

    private fun compressBitmapInternal(
        bitmap: Bitmap,
        maxDimPx: Int,
        maxBase64Chars: Int,
        startQuality: Int,
        minQuality: Int
    ): String? {
        return try {
            var currentMaxDim = maxDimPx
            var encoded: String? = null

            // Try at full target resolution first (e.g. 1280px HD), only downscaling gently if an
            // extraordinarily detailed photo exceeds the Firestore-safe Base64 budget.
            repeat(3) { attempt ->
                val width = bitmap.width.coerceAtLeast(1)
                val height = bitmap.height.coerceAtLeast(1)
                val scale = if (maxOf(width, height) > currentMaxDim) {
                    currentMaxDim.toFloat() / maxOf(width, height).toFloat()
                } else 1f
                val targetW = (width * scale).toInt().coerceAtLeast(1)
                val targetH = (height * scale).toInt().coerceAtLeast(1)
                val scaled = if (scale < 1f) {
                    Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
                } else bitmap

                var quality = startQuality
                var candidate = ""
                val step = if (maxDimPx >= HD_MAX_DIM_PX) 6 else 10
                while (quality >= minQuality) {
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    candidate = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                    if (candidate.length <= maxBase64Chars) {
                        encoded = candidate
                        break
                    }
                    quality -= step
                }

                if (scaled !== bitmap && !scaled.isRecycled) {
                    scaled.recycle()
                }
                if (encoded != null) return encoded
                if (attempt < 2) {
                    currentMaxDim = (currentMaxDim * 0.8f).toInt().coerceAtLeast(480)
                }
            }
            encoded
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
