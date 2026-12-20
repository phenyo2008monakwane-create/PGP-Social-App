package com.example.util

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import android.webkit.MimeTypeMap
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

const val MAX_IMPORTED_AUDIO_BYTES = 12_000_000L // ~12 MB fits cleanly in Firestore chunks
const val DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT = 35
const val DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT = 90

data class ImportedAudioTrack(
    val localFile: File,
    val title: String,
    val artist: String,
    val mimeType: String,
    val fileExt: String,
    val durationMs: Long,
    val sizeBytes: Long
)

object ImportedAudioHelper {

    fun formatDurationMs(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private val allowedAudioExtensions = setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "3gp", "amr")

    fun resolveSafeExtension(mimeType: String?, displayName: String?): String {
        val fromName = displayName
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.US)
            ?.filter { it.isLetterOrDigit() }
            ?.take(6)
            ?.takeIf { it in allowedAudioExtensions }
        if (fromName != null) return fromName

        val fromMime = mimeType
            ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?.lowercase(Locale.US)
            ?.filter { it.isLetterOrDigit() }
            ?.take(6)
            ?.takeIf { it in allowedAudioExtensions }
        if (fromMime != null) return fromMime

        return when (mimeType?.lowercase(Locale.US)) {
            "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
            "audio/aac" -> "aac"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/ogg" -> "ogg"
            else -> "mp3"
        }
    }

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedAudioTrack> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
                var displayName: String? = null
                var reportedSize = -1L

                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

                if (reportedSize > MAX_IMPORTED_AUDIO_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException(
                            "Audio file is too large (${formatFileSize(reportedSize)}). Please choose a track under 12 MB."
                        )
                    )
                }

                val ext = resolveSafeExtension(mimeType, displayName)
                val destFile = File(context.cacheDir, "pgp_imported_audio_${System.currentTimeMillis()}.$ext")
                var totalCopied = 0L
                val inputStream = resolver.openInputStream(uri)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Could not open the selected audio file.")
                    )
                inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalCopied += read
                            if (totalCopied > MAX_IMPORTED_AUDIO_BYTES) {
                                destFile.delete()
                                return@withContext Result.failure(
                                    IllegalArgumentException("Audio file exceeds the 12 MB limit. Choose a shorter clip or MP3/M4A file.")
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }

                if (totalCopied < 256L) {
                    destFile.delete()
                    return@withContext Result.failure(
                        IllegalArgumentException("Selected audio file is empty or unreadable.")
                    )
                }

                var metaTitle: String? = null
                var metaArtist: String? = null
                var durationMs = 0L
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(destFile.absolutePath)
                    metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.trim()?.takeIf { it.isNotBlank() }
                    metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.trim()?.takeIf { it.isNotBlank() }
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                } catch (e: Exception) {
                    Log.w("ImportedAudio", "Metadata read note: ${e.message}")
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }

                val fallbackTitle = displayName
                    ?.substringBeforeLast('.')
                    ?.replace('_', ' ')
                    ?.replace('-', ' ')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Imported Audio"

                Result.success(
                    ImportedAudioTrack(
                        localFile = destFile,
                        title = (metaTitle ?: fallbackTitle).take(120),
                        artist = (metaArtist ?: "Device Audio").take(100),
                        mimeType = mimeType.take(80),
                        fileExt = ext,
                        durationMs = durationMs.coerceAtLeast(0L),
                        sizeBytes = totalCopied
                    )
                )
            } catch (e: Exception) {
                Log.w("ImportedAudio", "Failed importing device audio", e)
                Result.failure(e)
            }
        }

    suspend fun loadRemotePostAudio(
        context: Context,
        postId: String,
        audioChunkCount: Int,
        fileExt: String?
    ): File? = withContext(Dispatchers.IO) {
        if (postId.isBlank()) return@withContext null
        val safeExt = fileExt?.lowercase(Locale.US)?.filter { it.isLetterOrDigit() }?.take(6)
            ?.takeIf { it.isNotBlank() } ?: "mp3"

        val localSaved = IdentityLockHelper.getLocalAudioFile(context, postId)
        if (localSaved != null) return@withContext localSaved

        if (audioChunkCount <= 0) return@withContext null
        val cacheFile = File(context.cacheDir, "pgp_remote_audio_${postId}_${audioChunkCount}.$safeExt")
        if (cacheFile.exists() && cacheFile.length() > 256L) {
            return@withContext cacheFile
        }

        try {
            val db = FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
            var docs = emptyList<com.google.firebase.firestore.DocumentSnapshot>()
            for (attempt in 0 until 6) {
                val snap = db.collection("posts")
                    .document(postId)
                    .collection("audioChunks")
                    .orderBy("chunkIndex")
                    .get()
                    .await()
                docs = snap.documents
                if (docs.size >= audioChunkCount) break
                delay(600L)
            }
            if (docs.isEmpty()) return@withContext null
            val tmpFile = File(context.cacheDir, "pgp_remote_audio_${postId}.tmp")
            FileOutputStream(tmpFile).use { out ->
                docs.sortedBy { it.getLong("chunkIndex") ?: 0L }.forEach { doc ->
                    val raw = doc.getString("dataBase64") ?: return@forEach
                    val bytes = Base64.decode(raw, Base64.DEFAULT)
                    out.write(bytes)
                }
                out.flush()
            }
            if (tmpFile.exists() && tmpFile.length() > 256L) {
                if (cacheFile.exists()) cacheFile.delete()
                if (tmpFile.renameTo(cacheFile)) cacheFile else tmpFile
            } else {
                tmpFile.delete()
                null
            }
        } catch (e: Exception) {
            Log.w("ImportedAudio", "Failed loading remote audio chunks for $postId: ${e.message}")
            null
        }
    }
}

object ImportedMusicPlayerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playingKey = MutableStateFlow<String?>(null)
    val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

    private val _progressFraction = MutableStateFlow(0f)
    val progressFraction: StateFlow<Float> = _progressFraction.asStateFlow()

    private val _positionMs = MutableStateFlow(0)
    val positionMs: StateFlow<Int> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0)
    val durationMs: StateFlow<Int> = _durationMs.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var currentVolume: Float = 0.9f
    private var activeMaxDurationMs: Int = 0
    private var activeAudioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var legacyFocusGranted: Boolean = false

    fun playFile(
        key: String,
        file: File,
        context: Context,
        volumePercent: Int = DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT,
        loop: Boolean = true,
        seekToMs: Int = 0,
        maxDurationMs: Int = 0,
        requestAudioFocus: Boolean = true,
        onError: ((String) -> Unit)? = null
    ) {
        if (!file.exists() || file.length() <= 256L) {
            onError?.invoke("Audio file is unavailable.")
            return
        }
        stop()
        currentVolume = (volumePercent.coerceIn(0, 100) / 100f)
        activeMaxDurationMs = maxDurationMs.coerceAtLeast(0)

        val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        activeAudioManager = audioManager
        if (requestAudioFocus && audioManager != null) {
            try {
                if (audioManager.mode != AudioManager.MODE_NORMAL) {
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .build()
                    focusRequest = req
                    audioManager.requestAudioFocus(req)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_MUSIC,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    )
                    legacyFocusGranted = true
                }
            } catch (_: Exception) {
            }
        }

        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                FileInputStream(file).use { fis ->
                    setDataSource(fis.fd)
                }
                isLooping = loop
                setVolume(currentVolume, currentVolume)
                setOnPreparedListener { prepared ->
                    _durationMs.value = prepared.duration.coerceAtLeast(0)
                    if (activeMaxDurationMs > 0 && seekToMs >= activeMaxDurationMs - 60) {
                        stop()
                        return@setOnPreparedListener
                    }
                    if (seekToMs > 0 && seekToMs < prepared.duration) {
                        try {
                            prepared.seekTo(seekToMs)
                        } catch (_: Exception) {
                        }
                    }
                    prepared.setVolume(currentVolume, currentVolume)
                    prepared.start()
                    _playingKey.value = key
                    startProgressUpdates(key, prepared)
                }
                if (!loop) {
                    setOnCompletionListener {
                        if (_playingKey.value == key) {
                            stop()
                        }
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.w("ImportedMusicPlayer", "MediaPlayer error what=$what extra=$extra")
                    if (_playingKey.value == key) {
                        stop()
                    }
                    onError?.invoke("Could not play this audio format on your device.")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            _playingKey.value = key
        } catch (e: Exception) {
            Log.w("ImportedMusicPlayer", "Failed starting imported audio", e)
            stop()
            onError?.invoke(e.localizedMessage ?: "Failed to play imported audio.")
        }
    }

    fun togglePlayFile(
        key: String,
        file: File,
        context: Context,
        volumePercent: Int = DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT,
        loop: Boolean = true,
        onError: ((String) -> Unit)? = null
    ) {
        if (_playingKey.value == key) {
            stop()
        } else {
            playFile(
                key = key,
                file = file,
                context = context,
                volumePercent = volumePercent,
                loop = loop,
                onError = onError
            )
        }
    }

    fun setVolumeIfKey(key: String, volumePercent: Int) {
        if (_playingKey.value != key) return
        val vol = (volumePercent.coerceIn(0, 100) / 100f)
        currentVolume = vol
        try {
            mediaPlayer?.setVolume(vol, vol)
        } catch (_: Exception) {
        }
    }

    fun setMaxDurationIfKey(key: String, maxDurationMs: Int) {
        if (_playingKey.value != key) return
        activeMaxDurationMs = maxDurationMs.coerceAtLeast(0)
        val mp = mediaPlayer ?: return
        try {
            if (activeMaxDurationMs > 0 && hasReachedClipEnd(mp.currentPosition, activeMaxDurationMs)) {
                stop()
            }
        } catch (_: Exception) {
        }
    }

    fun pauseIfKey(key: String) {
        if (_playingKey.value != key) return
        try {
            mediaPlayer?.let { if (it.isPlaying) it.pause() }
        } catch (_: Exception) {
        }
    }

    fun resumeIfKey(key: String) {
        if (_playingKey.value != key) return
        try {
            mediaPlayer?.let { if (!it.isPlaying) it.start() }
        } catch (_: Exception) {
        }
    }

    fun hasReachedClipEnd(musicPosMs: Int, maxDurationMs: Int): Boolean {
        return maxDurationMs > 0 && musicPosMs >= maxDurationMs - 60
    }

    fun seekToIfKey(key: String, positionMs: Int, resumeIfPaused: Boolean = false) {
        if (_playingKey.value != key) return
        val mp = mediaPlayer ?: return
        try {
            val dur = mp.duration
            if (dur > 0) {
                val safePos = ((positionMs.coerceAtLeast(0)) % dur).coerceIn(0, (dur - 1).coerceAtLeast(0))
                mp.seekTo(safePos)
                _positionMs.value = safePos
                _progressFraction.value = (safePos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                if (resumeIfPaused && !mp.isPlaying) {
                    mp.start()
                }
            }
        } catch (_: Exception) {
        }
    }

    fun shouldRestartSyncedMusic(
        clipPosMs: Int,
        lastClipPosMs: Int,
        clipDurationMs: Int,
        musicPosMs: Int
    ): Boolean {
        if (lastClipPosMs > 400 && clipPosMs + 350 < lastClipPosMs) {
            return true
        }
        if (clipDurationMs > 500 && musicPosMs >= clipDurationMs - 120) {
            return true
        }
        return false
    }

    fun syncToClipLoopIfKey(key: String, clipPosMs: Int, lastClipPosMs: Int, clipDurationMs: Int) {
        if (_playingKey.value != key) return
        val mp = mediaPlayer ?: return
        try {
            val musicPos = mp.currentPosition
            val clipWrapped = lastClipPosMs > 400 && clipPosMs + 350 < lastClipPosMs
            if (clipWrapped) {
                seekToIfKey(key, clipPosMs.coerceAtLeast(0), resumeIfPaused = true)
            } else if (shouldRestartSyncedMusic(clipPosMs, lastClipPosMs, clipDurationMs, musicPos)) {
                if (clipDurationMs > 500 && clipPosMs >= clipDurationMs - 200) {
                    if (mp.isPlaying) {
                        mp.pause()
                    }
                } else {
                    seekToIfKey(key, clipPosMs.coerceAtLeast(0), resumeIfPaused = true)
                }
            } else if (!mp.isPlaying && clipPosMs < (clipDurationMs - 200).coerceAtLeast(0)) {
                mp.start()
            }
        } catch (_: Exception) {
        }
    }

    fun stopIfKey(key: String) {
        if (_playingKey.value == key) {
            stop()
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        val mp = mediaPlayer
        mediaPlayer = null
        try {
            if (mp != null) {
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.release()
            }
        } catch (_: Exception) {
            try {
                mp?.release()
            } catch (_: Exception) {
            }
        }
        abandonFocus()
        activeMaxDurationMs = 0
        _playingKey.value = null
        _progressFraction.value = 0f
        _positionMs.value = 0
        _durationMs.value = 0
    }

    private fun startProgressUpdates(key: String, mp: MediaPlayer) {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && _playingKey.value == key && mediaPlayer === mp) {
                try {
                    val pos = mp.currentPosition.coerceAtLeast(0)
                    val dur = mp.duration.coerceAtLeast(1)
                    if (activeMaxDurationMs > 0 && hasReachedClipEnd(pos, activeMaxDurationMs)) {
                        stop()
                        break
                    }
                    _positionMs.value = pos
                    _durationMs.value = dur
                    _progressFraction.value = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                } catch (_: Exception) {
                    break
                }
                delay(if (activeMaxDurationMs > 0) 45L else 180L)
            }
        }
    }

    private fun abandonFocus() {
        val am = activeAudioManager
        if (am != null) {
            try {
                if (focusRequest != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    am.abandonAudioFocusRequest(focusRequest!!)
                } else if (legacyFocusGranted) {
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(null)
                }
            } catch (_: Exception) {
            }
        }
        focusRequest = null
        legacyFocusGranted = false
    }
}
