package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Resizes and compresses photos selected via the zero-permission Android Photo Picker
 * into compact JPEG Base64 thumbnails safe to store in Firestore (under 100 KB).
 *
 * Uses ImageDecoder on API 28+ (handles JPEG, PNG, WebP, HEIC/HEIF, and EXIF rotation)
 * with a ContentResolver + BitmapFactory fallback for older devices or providers.
 */
object ImageEncoder {
    private const val TAG = "ImageEncoder"

    // Profile, group, and channel avatar thumbnails: strictly <= 100,000 Base64 chars (< 75 KB raw JPEG).
    const val MAX_AVATAR_BASE64_CHARS = 100_000
    private const val AVATAR_MAX_EDGE_PX = 288
    private const val AVATAR_TARGET_MAX_BYTES = 70_000

    // Status and channel post photos: raw JPEG strictly < 100 KB.
    const val MAX_STATUS_BASE64_CHARS = 136_000
    private const val STATUS_MAX_EDGE_PX = 512
    private const val STATUS_TARGET_MAX_BYTES = 96_000

    // Chat photos (gallery & camera): compressed JPEG strictly under 500 KB.
    const val MAX_CHAT_PHOTO_BASE64_CHARS = 420_000
    private const val CHAT_PHOTO_MAX_EDGE_PX = 960
    private const val CHAT_PHOTO_TARGET_MAX_BYTES = 280_000

    private const val MAX_INPUT_STREAM_BYTES = 20 * 1024 * 1024 // 20 MB safety cap

    private val bitmapCache = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun encodeStatusPhoto(context: Context, uri: Uri): Result<String> =
        encodeWithLimits(
            context = context,
            uri = uri,
            maxEdgePx = STATUS_MAX_EDGE_PX,
            targetMaxBytes = STATUS_TARGET_MAX_BYTES,
            maxBase64Chars = MAX_STATUS_BASE64_CHARS,
            kind = "status",
        )

    suspend fun encodeGroupPhoto(context: Context, uri: Uri): Result<String> =
        encodeWithLimits(
            context = context,
            uri = uri,
            maxEdgePx = AVATAR_MAX_EDGE_PX,
            targetMaxBytes = AVATAR_TARGET_MAX_BYTES,
            maxBase64Chars = MAX_AVATAR_BASE64_CHARS,
            kind = "avatar",
        )

    suspend fun encodeChatPhoto(context: Context, uri: Uri): Result<Pair<String, Int>> =
        encodeWithLimits(
            context = context,
            uri = uri,
            maxEdgePx = CHAT_PHOTO_MAX_EDGE_PX,
            targetMaxBytes = CHAT_PHOTO_TARGET_MAX_BYTES,
            maxBase64Chars = MAX_CHAT_PHOTO_BASE64_CHARS,
            kind = "chat_photo",
        ).map { b64 ->
            val rawApprox = (b64.length * 3) / 4
            b64 to rawApprox
        }

    fun encodeBitmapToThumbBase64(bitmap: Bitmap, maxEdgePx: Int = 360, targetBytes: Int = 45_000): String? {
        return try {
            val scaled = scaleDownIfNeeded(bitmap, maxEdgePx)
            val bytes = compressToTarget(scaled, targetBytes, startQuality = 72)
            if (scaled !== bitmap) scaled.recycle()
            Base64.encodeToString(bytes, Base64.NO_WRAP).takeIf { it.length <= 95_000 }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encode thumbnail bitmap", e)
            null
        }
    }

    private suspend fun encodeWithLimits(
        context: Context,
        uri: Uri,
        maxEdgePx: Int,
        targetMaxBytes: Int,
        maxBase64Chars: Int,
        kind: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = try {
            resolver.getType(uri)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read MIME type for uri=$uri", e)
            null
        }
        try {
            val decoded = decodeBitmapFromUri(context, uri, maxEdgePx)
            var current = scaleDownIfNeeded(decoded, maxEdgePx)
            var ownsCurrent = current !== decoded

            // Compress quality first, then gently shrink dimensions if still over budget.
            var edge = maxEdgePx
            var bytes = compressToTarget(current, targetMaxBytes)
            var base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)

            var shrinkAttempt = 0
            while (base64.length > maxBase64Chars && shrinkAttempt < 4) {
                shrinkAttempt++
                edge = (edge * 0.78f).roundToInt().coerceAtLeast(96)
                val smaller = scaleDownIfNeeded(current, edge)
                if (smaller !== current) {
                    if (ownsCurrent) current.recycle()
                    current = smaller
                    ownsCurrent = true
                }
                bytes = compressToTarget(current, targetMaxBytes, startQuality = 60)
                base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            }

            if (ownsCurrent && current !== decoded) {
                current.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }

            if (base64.length > maxBase64Chars) {
                Log.e(
                    TAG,
                    "Encoded $kind photo still exceeds limit: bytes=${bytes.size}, b64Chars=${base64.length}, max=$maxBase64Chars, uri=$uri, mime=$mimeType",
                )
                return@withContext Result.failure(
                    IllegalArgumentException("Photo is too large even after compression. Please pick another image.")
                )
            }
            Log.d(
                TAG,
                "Encoded $kind photo OK: rawBytes=${bytes.size}, b64Chars=${base64.length}, mime=$mimeType",
            )
            Result.success(base64)
        } catch (e: SecurityException) {
            Log.e(TAG, "Permission error reading $kind photo uri=$uri mime=$mimeType", e)
            Result.failure(IllegalArgumentException("Cannot access this photo. Please pick it again from your gallery.", e))
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Invalid $kind photo uri=$uri mime=$mimeType: ${e.message}", e)
            Result.failure(e)
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Out of memory decoding $kind photo uri=$uri mime=$mimeType", e)
            Result.failure(IllegalArgumentException("This photo is too large to process. Please pick a smaller image.", e))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encode $kind photo uri=$uri mime=$mimeType: ${e.javaClass.simpleName}: ${e.message}", e)
            Result.failure(IllegalArgumentException("Could not read selected photo (${e.javaClass.simpleName}).", e))
        }
    }

    private fun decodeBitmapFromUri(context: Context, uri: Uri, maxEdgePx: Int): Bitmap {
        val resolver = context.contentResolver
        var imageDecoderError: Throwable? = null

        // Primary path on API 28+: ImageDecoder handles HEIC/WebP/PNG/JPEG and EXIF rotation automatically.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(resolver, uri)
                return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = false
                    val srcW = info.size.width
                    val srcH = info.size.height
                    val longest = max(srcW, srcH)
                    if (longest > maxEdgePx * 2) {
                        val ratio = (maxEdgePx * 2).toFloat() / longest.toFloat()
                        val targetW = (srcW * ratio).roundToInt().coerceAtLeast(1)
                        val targetH = (srcH * ratio).roundToInt().coerceAtLeast(1)
                        decoder.setTargetSize(targetW, targetH)
                    }
                }
            } catch (e: Exception) {
                imageDecoderError = e
                Log.w(TAG, "ImageDecoder failed for uri=$uri; falling back to ContentResolver stream", e)
            }
        }

        // Fallback path (API 24-27 or providers that reject ImageDecoder):
        // Read bytes once via ContentResolver so single-use/virtual Photo Picker streams always succeed.
        val rawBytes = resolver.openInputStream(uri)?.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_INPUT_STREAM_BYTES) {
                    throw IllegalArgumentException("Selected photo is too large (over 20 MB).")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: run {
            val detail = imageDecoderError?.let { " (${it.javaClass.simpleName}: ${it.message})" }.orEmpty()
            Log.e(TAG, "ContentResolver.openInputStream returned null for uri=$uri$detail")
            throw IOException("Could not open selected photo.$detail", imageDecoderError)
        }

        if (rawBytes.isEmpty()) {
            throw IllegalArgumentException("Selected photo file is empty.")
        }

        // NOTE: BitmapFactory.decodeByteArray with inJustDecodeBounds=true ALWAYS returns null;
        // check bounds.outWidth / bounds.outHeight instead of the return value.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) {
            Log.e(
                TAG,
                "Invalid image bounds (${bounds.outWidth}x${bounds.outHeight}) for uri=$uri bytes=${rawBytes.size} mime=${bounds.outMimeType}",
                imageDecoderError,
            )
            throw IllegalArgumentException("Selected file is not a supported image format.")
        }

        var sampleSize = 1
        while (longest / sampleSize > maxEdgePx * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Could not decode the selected photo.")

        val rotationDeg = readJpegOrientationDegrees(rawBytes)
        if (rotationDeg == 0f) return decoded
        val matrix = Matrix().apply { postRotate(rotationDeg) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }

    private fun compressToTarget(bitmap: Bitmap, targetMaxBytes: Int, startQuality: Int = 76): ByteArray {
        var quality = startQuality
        var bytes = compressJpeg(bitmap, quality)
        while (bytes.size > targetMaxBytes && quality > 30) {
            quality -= 10
            bytes = compressJpeg(bitmap, quality.coerceAtLeast(30))
        }
        return bytes
    }

    fun getCachedBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        val cacheKey = "${base64.length}:${base64.hashCode()}"
        val cached = bitmapCache.get(cacheKey) ?: return null
        if (!cached.isRecycled) return cached
        bitmapCache.remove(cacheKey)
        return null
    }

    suspend fun decodeBase64BitmapAsync(base64: String): Bitmap? {
        getCachedBase64Bitmap(base64)?.let { return it }
        return withContext(Dispatchers.Default) {
            decodeBase64Bitmap(base64)
        }
    }

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val cacheKey = "${base64.length}:${base64.hashCode()}"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
            bitmapCache.remove(cacheKey)
        }
        return try {
            val bytes = Base64.decode(base64, Base64.NO_WRAP)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            if (bmp != null) {
                bitmapCache.put(cacheKey, bmp)
            }
            bmp
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode Base64 thumbnail (len=${base64.length})", e)
            null
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = max(width, height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val newW = (width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    /**
     * Minimal dependency-free JPEG EXIF orientation parser for API 24-27 fallback.
     */
    private fun readJpegOrientationDegrees(data: ByteArray): Float {
        if (data.size < 12 || (data[0].toInt() and 0xFF) != 0xFF || (data[1].toInt() and 0xFF) != 0xD8) {
            return 0f
        }
        var offset = 2
        while (offset + 4 < data.size) {
            if ((data[offset].toInt() and 0xFF) != 0xFF) return 0f
            val marker = data[offset + 1].toInt() and 0xFF
            if (marker == 0xD9 || marker == 0xDA) return 0f
            val segmentLength = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
            if (segmentLength < 2 || offset + 2 + segmentLength > data.size) return 0f
            if (marker == 0xE1 && segmentLength >= 10) {
                val exifStart = offset + 4
                val isExif = data[exifStart] == 'E'.code.toByte() &&
                    data[exifStart + 1] == 'x'.code.toByte() &&
                    data[exifStart + 2] == 'i'.code.toByte() &&
                    data[exifStart + 3] == 'f'.code.toByte()
                if (isExif) {
                    val tiff = exifStart + 6
                    if (tiff + 8 > data.size) return 0f
                    val littleEndian = data[tiff] == 'I'.code.toByte() && data[tiff + 1] == 'I'.code.toByte()
                    fun u16(pos: Int): Int = if (littleEndian) {
                        (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
                    } else {
                        ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
                    }
                    fun u32(pos: Int): Int = if (littleEndian) {
                        (data[pos].toInt() and 0xFF) or
                            ((data[pos + 1].toInt() and 0xFF) shl 8) or
                            ((data[pos + 2].toInt() and 0xFF) shl 16) or
                            ((data[pos + 3].toInt() and 0xFF) shl 24)
                    } else {
                        ((data[pos].toInt() and 0xFF) shl 24) or
                            ((data[pos + 1].toInt() and 0xFF) shl 16) or
                            ((data[pos + 2].toInt() and 0xFF) shl 8) or
                            (data[pos + 3].toInt() and 0xFF)
                    }
                    val ifdOffset = tiff + u32(tiff + 4)
                    if (ifdOffset + 2 > data.size) return 0f
                    val entryCount = u16(ifdOffset)
                    for (i in 0 until entryCount) {
                        val entry = ifdOffset + 2 + i * 12
                        if (entry + 12 > data.size) break
                        if (u16(entry) == 0x0112) {
                            return when (u16(entry + 8)) {
                                3 -> 180f
                                6 -> 90f
                                8 -> 270f
                                else -> 0f
                            }
                        }
                    }
                    return 0f
                }
            }
            offset += 2 + segmentLength
        }
        return 0f
    }
}
