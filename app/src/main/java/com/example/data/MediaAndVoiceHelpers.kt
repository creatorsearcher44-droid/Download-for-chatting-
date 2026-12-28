package com.example.data

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

object FileSizeLimits {
    // Free Firestore fallback limits (strictly under Firestore's 1 MiB doc cap).
    const val MAX_RAW_DOCUMENT_BYTES = 350_000
    const val MAX_RAW_VIDEO_BYTES = 350_000
    const val MAX_RAW_VOICE_BYTES = 350_000
    const val MAX_VOICE_DURATION_MS = 90_000L
    const val MAX_BASE64_MEDIA_CHARS = 480_000
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

fun extractInviteCode(text: String): String? {
    val match = Regex("""huzaifchat://join/([A-Za-z0-9_-]{4,64})""", RegexOption.IGNORE_CASE)
        .find(text)
    return match?.groupValues?.getOrNull(1)
}

fun createTempCameraFile(context: Context, isVideo: Boolean): Pair<File, Uri> {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val ext = if (isVideo) "mp4" else "jpg"
    val file = File(dir, "capture_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$ext")
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    return file to uri
}

data class EncodedDocument(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val base64: String,
)

data class EncodedVideo(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val thumbBase64: String?,
    val base64: String,
)

data class VideoInspection(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val thumbBase64: String?,
    val fitsFreeLimit: Boolean,
)

data class CapturedLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
)

object DocumentHelper {
    private const val TAG = "DocumentHelper"

    suspend fun readDocumentMetaAndBase64(context: Context, uri: Uri): Result<EncodedDocument> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                var fileName = "document"
                var reportedSize = -1L
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { fileName = it }
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                val mimeType = resolver.getType(uri)?.take(100) ?: "application/octet-stream"
                if (reportedSize > FileSizeLimits.MAX_RAW_DOCUMENT_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            "File is ${formatByteSize(reportedSize)}. Free Firestore storage allows up to ${formatByteSize(FileSizeLimits.MAX_RAW_DOCUMENT_BYTES.toLong())}. Larger files require Firebase Storage (paid Blaze plan)."
                        )
                    )
                }
                val bytes = resolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > FileSizeLimits.MAX_RAW_DOCUMENT_BYTES) {
                            throw IllegalArgumentException(
                                "File exceeds the ${formatByteSize(FileSizeLimits.MAX_RAW_DOCUMENT_BYTES.toLong())} free-plan limit. Larger files require Firebase Storage (paid Blaze plan)."
                            )
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected document."))
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Selected file is empty."))
                }
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (b64.length > FileSizeLimits.MAX_BASE64_MEDIA_CHARS) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Encoded file is too large for free Firestore storage.")
                    )
                }
                Result.success(
                    EncodedDocument(
                        fileName = fileName.take(160),
                        mimeType = mimeType,
                        sizeBytes = bytes.size.toLong(),
                        base64 = b64,
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read document uri=$uri", e)
                Result.failure(e)
            }
        }

    fun writeBase64ToSharedCache(
        context: Context,
        base64: String,
        fileName: String,
        messageId: String,
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val safeName = fileName.replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(80).ifBlank { "attachment.bin" }
        val outFile = File(dir, "${messageId.take(12)}_$safeName")
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        outFile.writeBytes(bytes)
        outFile
    }

    fun openFileExternally(context: Context, file: File, mimeType: String): Result<Unit> = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Open with"))
    }

    suspend fun saveToDownloads(
        context: Context,
        base64: String,
        fileName: String,
        mimeType: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val safeName = fileName.replace(Regex("""[^A-Za-z0-9._ -]"""), "_").take(100).ifBlank { "download" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Huzaifchat")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create file in Downloads")
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: error("Could not write file in Downloads")
                "Saved to Downloads/Huzaifchat/$safeName"
            } else {
                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "Huzaifchat").apply {
                    mkdirs()
                }
                val out = File(dir, safeName)
                out.writeBytes(bytes)
                "Saved as ${out.name}"
            }
        }
    }
}

object VideoHelper {
    private const val TAG = "VideoHelper"

    suspend fun inspectVideo(context: Context, uri: Uri): Result<VideoInspection> =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            var retriever: MediaMetadataRetriever? = null
            try {
                var fileName = "video.mp4"
                var sizeBytes = 0L
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nIdx >= 0) cursor.getString(nIdx)?.takeIf { it.isNotBlank() }?.let { fileName = it }
                            if (sIdx >= 0 && !cursor.isNull(sIdx)) sizeBytes = cursor.getLong(sIdx)
                        }
                    }
                if (sizeBytes <= 0L) {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0L) sizeBytes = afd.length
                    }
                }
                val mimeType = resolver.getType(uri)?.take(100) ?: "video/mp4"
                var durationMs = 0L
                var thumbBase64: String? = null
                try {
                    retriever = MediaMetadataRetriever().apply {
                        setDataSource(context, uri)
                    }
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    val frame: Bitmap? = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        thumbBase64 = ImageEncoder.encodeBitmapToThumbBase64(frame)
                        frame.recycle()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Unable to extract video metadata/thumbnail", e)
                }
                Result.success(
                    VideoInspection(
                        fileName = fileName.take(160),
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        durationMs = durationMs.coerceIn(0L, 180_000L),
                        thumbBase64 = thumbBase64,
                        fitsFreeLimit = sizeBytes in 1..FileSizeLimits.MAX_RAW_VIDEO_BYTES.toLong(),
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to inspect video uri=$uri", e)
                Result.failure(e)
            } finally {
                try {
                    retriever?.release()
                } catch (_: Exception) {
                }
            }
        }

    suspend fun encodeVideoIfSmall(context: Context, uri: Uri, inspection: VideoInspection): Result<EncodedVideo> =
        withContext(Dispatchers.IO) {
            try {
                if (inspection.sizeBytes > FileSizeLimits.MAX_RAW_VIDEO_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            "Video is ${formatByteSize(inspection.sizeBytes)}. Free Firestore storage allows videos up to ${formatByteSize(FileSizeLimits.MAX_RAW_VIDEO_BYTES.toLong())}. Larger videos require Firebase Storage (paid Blaze plan)."
                        )
                    )
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > FileSizeLimits.MAX_RAW_VIDEO_BYTES) {
                            throw IllegalArgumentException(
                                "Video exceeds ${formatByteSize(FileSizeLimits.MAX_RAW_VIDEO_BYTES.toLong())}. Larger videos require Firebase Storage (paid Blaze plan)."
                            )
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Could not open selected video."))
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (b64.length > FileSizeLimits.MAX_BASE64_MEDIA_CHARS) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Video exceeds free Firestore size limit.")
                    )
                }
                Result.success(
                    EncodedVideo(
                        fileName = inspection.fileName,
                        mimeType = inspection.mimeType,
                        sizeBytes = bytes.size.toLong(),
                        durationMs = inspection.durationMs,
                        thumbBase64 = inspection.thumbBase64,
                        base64 = b64,
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to encode video uri=$uri", e)
                Result.failure(e)
            }
        }
}

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAtMs: Long = 0L

    fun start(): Result<Unit> = runCatching {
        stopAndDiscard()
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioChannels(1)
            setAudioSamplingRate(16_000)
            setAudioEncodingBitRate(20_000)
            setMaxDuration(FileSizeLimits.MAX_VOICE_DURATION_MS.toInt())
            setMaxFileSize(FileSizeLimits.MAX_RAW_VOICE_BYTES.toLong())
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }
        recorder = mr
        currentFile = file
        startedAtMs = System.currentTimeMillis()
    }.onFailure {
        Log.e("VoiceRecorder", "Failed to start recording", it)
        stopAndDiscard()
    }

    fun elapsedMs(): Long = if (startedAtMs > 0L) (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L) else 0L

    fun stopAndEncode(): Result<Triple<String, Long, Long>> = runCatching {
        val file = currentFile ?: error("No active recording")
        val durationMs = elapsedMs()
        try {
            recorder?.stop()
        } catch (e: Exception) {
            Log.w("VoiceRecorder", "stop() failed (likely too short): ${e.message}")
            throw IllegalArgumentException("Hold the mic a bit longer to record a voice message.")
        } finally {
            try { recorder?.release() } catch (_: Exception) {}
            recorder = null
            startedAtMs = 0L
        }
        if (durationMs < 500L || !file.exists() || file.length() < 200L) {
            file.delete()
            throw IllegalArgumentException("Voice message too short.")
        }
        val bytes = file.readBytes()
        file.delete()
        if (bytes.size > FileSizeLimits.MAX_RAW_VOICE_BYTES) {
            throw IllegalArgumentException("Voice note exceeds the ${formatByteSize(FileSizeLimits.MAX_RAW_VOICE_BYTES.toLong())} limit.")
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        Triple(b64, durationMs.coerceAtMost(FileSizeLimits.MAX_VOICE_DURATION_MS), bytes.size.toLong())
    }

    fun stopAndDiscard() {
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        recorder = null
        currentFile?.delete()
        currentFile = null
        startedAtMs = 0L
    }
}

class VoicePlayerManager(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var currentTempFile: File? = null

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _speed = MutableStateFlow(1.0f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    fun togglePlay(messageId: String, audioBase64: String, fallbackDurationMs: Long): Result<Unit> = runCatching {
        if (_playingMessageId.value == messageId && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                _isPlaying.value = false
            } else {
                applySpeed(mp, _speed.value)
                mp.start()
                _isPlaying.value = true
            }
            return@runCatching
        }
        release()
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "voice_play_${messageId.take(12)}.m4a")
        file.writeBytes(Base64.decode(audioBase64, Base64.DEFAULT))
        currentTempFile = file
        val mp = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            prepare()
            setOnCompletionListener {
                _isPlaying.value = false
                _positionMs.value = 0L
            }
        }
        mediaPlayer = mp
        _playingMessageId.value = messageId
        _durationMs.value = mp.duration.toLong().takeIf { it > 0L } ?: fallbackDurationMs
        _positionMs.value = 0L
        applySpeed(mp, _speed.value)
        mp.start()
        _isPlaying.value = true
    }.onFailure {
        Log.e("VoicePlayer", "Playback failed for $messageId", it)
        release()
    }

    fun cycleSpeed() {
        val next = when {
            _speed.value < 1.25f -> 1.5f
            _speed.value < 1.75f -> 2.0f
            else -> 1.0f
        }
        _speed.value = next
        mediaPlayer?.let { if (_isPlaying.value) applySpeed(it, next) }
    }

    fun refreshPosition() {
        val mp = mediaPlayer ?: return
        if (_isPlaying.value) {
            try {
                _positionMs.value = mp.currentPosition.toLong()
            } catch (_: Exception) {
            }
        }
    }

    private fun applySpeed(mp: MediaPlayer, rate: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                mp.playbackParams = PlaybackParams().setSpeed(rate)
            } catch (e: Exception) {
                Log.w("VoicePlayer", "Speed change unsupported: ${e.message}")
            }
        }
    }

    fun release() {
        try { mediaPlayer?.stop() } catch (_: Exception) {}
        try { mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null
        currentTempFile?.delete()
        currentTempFile = null
        _playingMessageId.value = null
        _isPlaying.value = false
        _positionMs.value = 0L
    }
}

object LocationHelper {
    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<CapturedLocation> = withContext(Dispatchers.Main) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext Result.failure(IllegalStateException("Location service unavailable."))

        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return@withContext Result.failure(
                IllegalStateException("Location services are turned off. Please enable GPS or Network location.")
            )
        }

        val fresh = withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine<Location?> { cont ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    try {
                        lm.getCurrentLocation(
                            provider,
                            signal,
                            context.mainExecutor,
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            lm.removeUpdates(this)
                            if (cont.isActive) cont.resume(location)
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                    try {
                        @Suppress("DEPRECATION")
                        lm.requestSingleUpdate(provider, listener, context.mainLooper)
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

        val fallback = fresh ?: listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { p ->
                try { lm.getLastKnownLocation(p) } catch (_: Exception) { null }
            }
            .maxByOrNull { it.time }

        if (fallback == null) {
            Result.failure(IllegalStateException("Could not determine your current location. Try again outdoors or wait a moment."))
        } else {
            Result.success(
                CapturedLocation(
                    latitude = fallback.latitude,
                    longitude = fallback.longitude,
                    accuracyMeters = fallback.accuracy,
                )
            )
        }
    }
}

// Original free sticker catalog (rendered natively with Compose shapes + typography — zero licensing issues).
data class StickerItem(
    val packId: String,
    val id: String,
    val emoji: String,
    val label: String,
    val bgHex: Long,
    val accentHex: Long,
)

data class StickerPack(
    val id: String,
    val title: String,
    val badgeEmoji: String,
    val stickers: List<StickerItem>,
)

val FreeStickerPacks: List<StickerPack> = listOf(
    StickerPack(
        id = "huzaif_vibes",
        title = "Daily Vibes",
        badgeEmoji = "✨",
        stickers = listOf(
            StickerItem("huzaif_vibes", "salam", "👋", "SALAM!", 0xFFE8F5E9, 0xFF1B5E20),
            StickerItem("huzaif_vibes", "chai", "☕", "CHAI TIME", 0xFFFFF3E0, 0xFFE65100),
            StickerItem("huzaif_vibes", "on_my_way", "🚀", "ON MY WAY", 0xFFE3F2FD, 0xFF0D47A1),
            StickerItem("huzaif_vibes", "respect", "🤝", "RESPECT", 0xFFF3E5F5, 0xFF4A148C),
            StickerItem("huzaif_vibes", "good_morning", "☀️", "MORNING!", 0xFFFFFDE7, 0xFFF57F17),
            StickerItem("huzaif_vibes", "good_night", "🌙", "GOOD NIGHT", 0xFFEDE7F6, 0xFF311B92),
        ),
    ),
    StickerPack(
        id = "huzaif_moods",
        title = "Moods",
        badgeEmoji = "😄",
        stickers = listOf(
            StickerItem("huzaif_moods", "laugh", "😂", "HAHA!", 0xFFFFF8E1, 0xFFFF8F00),
            StickerItem("huzaif_moods", "love", "💚", "LOVE IT", 0xFFE8F5E9, 0xFF2E7D32),
            StickerItem("huzaif_moods", "wow", "🤩", "AMAZING", 0xFFFCE4EC, 0xFFAD1457),
            StickerItem("huzaif_moods", "cool", "😎", "NO PROBLEM", 0xFFE0F7FA, 0xFF006064),
            StickerItem("huzaif_moods", "thinking", "🤔", "LET ME THINK", 0xFFECEFF1, 0xFF37474F),
            StickerItem("huzaif_moods", "sorry", "🙏", "SO SORRY", 0xFFFFEBEE, 0xFFB71C1C),
        ),
    ),
    StickerPack(
        id = "huzaif_celebrate",
        title = "Celebrate",
        badgeEmoji = "🎉",
        stickers = listOf(
            StickerItem("huzaif_celebrate", "congrats", "🎉", "CONGRATS!", 0xFFFFF3E0, 0xFFEF6C00),
            StickerItem("huzaif_celebrate", "winner", "🏆", "CHAMPION", 0xFFFFFDE7, 0xFFF9A825),
            StickerItem("huzaif_celebrate", "eid", "🌟", "MUBARAK!", 0xFFE8F5E9, 0xFF00695C),
            StickerItem("huzaif_celebrate", "gift", "🎁", "FOR YOU", 0xFFFCE4EC, 0xFFC2185B),
            StickerItem("huzaif_celebrate", "clap", "👏", "BRAVO!", 0xFFE3F2FD, 0xFF1565C0),
            StickerItem("huzaif_celebrate", "fire", "🔥", "SO GOOD!", 0xFFFBE9E7, 0xFFD84315),
        ),
    ),
)

fun findSticker(packId: String?, stickerId: String?): StickerItem? =
    FreeStickerPacks.firstOrNull { it.id == packId }?.stickers?.firstOrNull { it.id == stickerId }

/** Simple ticker helper for voice playback UI updates. */
suspend fun tickVoicePlayer(player: VoicePlayerManager) {
    while (true) {
        if (player.isPlaying.value) {
            player.refreshPosition()
        }
        delay(120L)
    }
}
