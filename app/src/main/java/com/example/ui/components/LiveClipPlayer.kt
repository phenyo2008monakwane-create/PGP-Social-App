package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.os.Build
import android.util.Base64
import android.util.Log
import android.view.Surface as AndroidSurface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioObsidian
import com.example.util.BitmapUtils
import com.example.util.DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
import com.example.util.ImportedAudioHelper
import com.example.util.ImportedMusicPlayerController
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

private fun formatClipTime(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
}

@Composable
fun LiveClipPlayer(
    postId: String = "",
    localVideoFile: File? = null,
    videoClipBase64: String? = null,
    videoChunkCount: Int = 0,
    clipFramesBase64: List<String> = emptyList(),
    clipBitmaps: List<Bitmap> = emptyList(),
    fallbackBitmap: Bitmap? = null,
    durationSeconds: Int = 0,
    autoPlay: Boolean = false,
    localAudioFile: File? = null,
    audioChunkCount: Int = 0,
    audioFileExt: String? = null,
    musicVolumePercent: Int = DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT,
    externalPlayRequest: Int = 0,
    onPlayingStateChanged: ((Boolean) -> Unit)? = null,
    testTagPrefix: String = "live_clip_player",
    topStartOverlay: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var decodedVideoFile by remember(localVideoFile?.absolutePath, videoClipBase64, postId, videoChunkCount) {
        mutableStateOf(
            localVideoFile?.takeIf { it.exists() && it.length() > 1024L }
        )
    }
    var isFetchingChunks by remember(postId, videoChunkCount) { mutableStateOf(false) }
    var chunkDownloadFailed by remember(postId, videoChunkCount) { mutableStateOf(false) }
    var fetchRetryNonce by remember(postId, videoChunkCount) { mutableIntStateOf(0) }
    var mp4RetryCount by remember(decodedVideoFile?.absolutePath) { mutableIntStateOf(0) }

    LaunchedEffect(localVideoFile?.absolutePath, videoClipBase64, postId, videoChunkCount, fetchRetryNonce) {
        val existingLocal = localVideoFile?.takeIf { it.exists() && it.length() > 1024L }
        if (existingLocal != null) {
            decodedVideoFile = existingLocal
            isFetchingChunks = false
            chunkDownloadFailed = false
            return@LaunchedEffect
        }
        if (!videoClipBase64.isNullOrBlank()) {
            val cached = withContext(Dispatchers.IO) {
                try {
                    val file = File(context.cacheDir, "pgp_clip_${videoClipBase64.hashCode()}.mp4")
                    if (!file.exists() || file.length() <= 1024L) {
                        val rawBase64 = videoClipBase64.substringAfter("base64,", videoClipBase64)
                        val bytes = Base64.decode(rawBase64, Base64.DEFAULT)
                        if (bytes.size > 1024) {
                            file.writeBytes(bytes)
                        }
                    }
                    file.takeIf { it.exists() && it.length() > 1024L }
                } catch (e: Exception) {
                    Log.w("LiveClipPlayer", "Failed to decode MP4 base64", e)
                    null
                }
            }
            if (cached != null) {
                decodedVideoFile = cached
                isFetchingChunks = false
                return@LaunchedEffect
            }
        }
        if (postId.isNotBlank() && videoChunkCount > 0) {
            val cacheFile = File(context.cacheDir, "pgp_remote_${postId}_${videoChunkCount}.mp4")
            val cacheIsPlayable = withContext(Dispatchers.IO) {
                if (!cacheFile.exists() || cacheFile.length() <= 1024L) {
                    false
                } else {
                    val ok = hasPlayableMediaTrack(cacheFile)
                    if (!ok) {
                        cacheFile.delete()
                    }
                    ok
                }
            }
            if (cacheIsPlayable) {
                decodedVideoFile = cacheFile
                isFetchingChunks = false
                chunkDownloadFailed = false
                return@LaunchedEffect
            }
            isFetchingChunks = true
            chunkDownloadFailed = false
            val assembled = withContext(Dispatchers.IO) {
                try {
                    val db = FirebaseFirestore.getInstance(
                        context.applicationContext.getString(R.string.firestore_database_id)
                    )
                    var docs = emptyList<com.google.firebase.firestore.DocumentSnapshot>()
                    for (attempt in 0 until 8) {
                        val snap = db.collection("posts")
                            .document(postId)
                            .collection("videoChunks")
                            .orderBy("chunkIndex")
                            .get()
                            .await()
                        docs = snap.documents
                        if (docs.size >= videoChunkCount) break
                        delay(750L)
                    }
                    // Never cache a truncated/incomplete chunk sequence as a finished MP4.
                    if (docs.size < videoChunkCount) {
                        Log.w("LiveClipPlayer", "Incomplete video chunks for $postId: got ${docs.size}/$videoChunkCount")
                        return@withContext null
                    }
                    val tmpFile = File(context.cacheDir, "pgp_remote_${postId}_${videoChunkCount}.tmp")
                    FileOutputStream(tmpFile).use { out ->
                        docs.sortedBy { it.getLong("chunkIndex") ?: 0L }.forEach { doc ->
                            val raw = doc.getString("dataBase64") ?: return@forEach
                            val bytes = Base64.decode(raw, Base64.DEFAULT)
                            out.write(bytes)
                        }
                        out.flush()
                    }
                    if (tmpFile.exists() && tmpFile.length() > 1024L && hasPlayableMediaTrack(tmpFile)) {
                        if (cacheFile.exists()) cacheFile.delete()
                        if (tmpFile.renameTo(cacheFile)) {
                            cacheFile
                        } else {
                            tmpFile
                        }
                    } else {
                        tmpFile.delete()
                        null
                    }
                } catch (e: Exception) {
                    Log.w("LiveClipPlayer", "Failed downloading chunked video for $postId", e)
                    null
                }
            }
            isFetchingChunks = false
            if (assembled != null) {
                decodedVideoFile = assembled
                chunkDownloadFailed = false
            } else {
                chunkDownloadFailed = true
            }
        }
    }

    var decodedFrames by remember(clipBitmaps, clipFramesBase64, fallbackBitmap) {
        mutableStateOf(
            when {
                clipBitmaps.isNotEmpty() -> clipBitmaps
                else -> listOfNotNull(fallbackBitmap)
            }
        )
    }

    LaunchedEffect(clipFramesBase64, clipBitmaps, fallbackBitmap) {
        if (clipBitmaps.isNotEmpty()) {
            decodedFrames = clipBitmaps
        } else if (clipFramesBase64.isNotEmpty()) {
            val bitmaps = withContext(Dispatchers.Default) {
                clipFramesBase64.mapNotNull { BitmapUtils.fromBase64DataUri(it) }
            }
            decodedFrames = if (bitmaps.isNotEmpty()) bitmaps else listOfNotNull(fallbackBitmap)
        } else {
            decodedFrames = listOfNotNull(fallbackBitmap)
        }
    }

    var isPlaying by remember(decodedVideoFile?.absolutePath, autoPlay) { mutableStateOf(autoPlay) }
    var isMuted by remember(decodedVideoFile?.absolutePath) { mutableStateOf(false) }
    var mp4Failed by remember(decodedVideoFile?.absolutePath, mp4RetryCount) { mutableStateOf(false) }
    var mediaPlayer by remember(decodedVideoFile?.absolutePath, mp4RetryCount) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(decodedVideoFile?.absolutePath, mp4RetryCount) { mutableStateOf(false) }
    var hasRenderedVideoFrame by remember(decodedVideoFile?.absolutePath, mp4RetryCount) { mutableStateOf(false) }
    var hasAudioTrack by remember(decodedVideoFile?.absolutePath, mp4RetryCount) { mutableStateOf(true) }
    var isDeviceMediaMuted by remember { mutableStateOf(false) }
    var resolvedMusicFile by remember(postId, localAudioFile?.absolutePath, audioChunkCount) {
        mutableStateOf(localAudioFile?.takeIf { it.exists() && it.length() > 256L })
    }
    val syncedMusicKey = "video_synced_audio_${postId.ifBlank { decodedVideoFile?.name.orEmpty() }}"

    LaunchedEffect(externalPlayRequest) {
        if (externalPlayRequest > 0 && !isFetchingChunks) {
            val active = decodedVideoFile?.takeIf { !mp4Failed && it.exists() && it.length() > 1024L }
            val playable = active != null || decodedFrames.size > 1
            when {
                mp4Failed && !playable -> {
                    mp4RetryCount++
                    isPlaying = true
                }
                chunkDownloadFailed && decodedVideoFile == null && !playable -> {
                    fetchRetryNonce++
                }
                playable -> {
                    isPlaying = !isPlaying
                }
            }
        }
    }

    LaunchedEffect(isPlaying, mp4Failed, decodedVideoFile?.absolutePath, decodedFrames.size) {
        val active = decodedVideoFile?.takeIf { !mp4Failed && it.exists() && it.length() > 1024L }
        val playable = active != null || decodedFrames.size > 1
        onPlayingStateChanged?.invoke(isPlaying && playable)
    }

    LaunchedEffect(localAudioFile?.absolutePath, postId, audioChunkCount, audioFileExt) {
        val existing = localAudioFile?.takeIf { it.exists() && it.length() > 256L }
        if (existing != null) {
            resolvedMusicFile = existing
        } else if (postId.isNotBlank() && audioChunkCount > 0) {
            val loaded = ImportedAudioHelper.loadRemotePostAudio(
                context = context,
                postId = postId,
                audioChunkCount = audioChunkCount,
                fileExt = audioFileExt
            )
            if (loaded != null) {
                resolvedMusicFile = loaded
            }
        }
    }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var totalDurationMs by remember(durationSeconds) {
        mutableIntStateOf((durationSeconds.coerceAtLeast(1)) * 1000)
    }
    var progressFraction by remember { mutableFloatStateOf(0f) }
    var frameIndex by remember(decodedFrames) { mutableIntStateOf(0) }

    val activeMp4File = decodedVideoFile?.takeIf { !mp4Failed && it.exists() && it.length() > 1024L }
    val audioManager = remember(context) {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, syncedMusicKey) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isPlaying = false
                ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(activeMp4File?.absolutePath) {
        val path = activeMp4File?.absolutePath ?: return@LaunchedEffect
        hasAudioTrack = withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(path)
                val foundAudio = (0 until extractor.trackCount).any { idx ->
                    extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                }
                Log.d("LiveClipPlayer", "MP4 $path tracks=${extractor.trackCount} hasAudio=$foundAudio")
                foundAudio
            } catch (_: Exception) {
                true
            } finally {
                try {
                    extractor.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    DisposableEffect(
        activeMp4File?.absolutePath,
        isPrepared,
        resolvedMusicFile?.absolutePath,
        isPlaying,
        isMuted,
        hasAudioTrack,
        decodedFrames.size
    ) {
        val canStartSyncedMusic = (activeMp4File != null && isPrepared) ||
            (activeMp4File == null && decodedFrames.size > 1)
        var focusRequest: AudioFocusRequest? = null
        var legacyFocusGranted = false
        if (isPlaying && !isMuted && hasAudioTrack && activeMp4File != null && isPrepared && audioManager != null) {
            try {
                if (audioManager.mode != AudioManager.MODE_NORMAL) {
                    audioManager.mode = AudioManager.MODE_NORMAL
                }
            } catch (_: Exception) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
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
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
                legacyFocusGranted = true
            }
        }
        if (isPlaying && !isMuted && canStartSyncedMusic && resolvedMusicFile != null) {
            val audioFile = resolvedMusicFile!!
            if (audioFile.exists() && audioFile.length() > 256L) {
                val resumeOffsetMs = if (totalDurationMs > 500 && currentPosMs >= totalDurationMs - 200) {
                    0
                } else {
                    currentPosMs.coerceAtLeast(0)
                }
                ImportedMusicPlayerController.playFile(
                    key = syncedMusicKey,
                    file = audioFile,
                    context = context,
                    volumePercent = musicVolumePercent,
                    loop = false,
                    seekToMs = resumeOffsetMs,
                    maxDurationMs = totalDurationMs.coerceAtLeast(0),
                    requestAudioFocus = !hasAudioTrack
                )
            }
        } else {
            ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
        }
        onDispose {
            ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
            if (audioManager != null) {
                try {
                    if (focusRequest != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        audioManager.abandonAudioFocusRequest(focusRequest)
                    } else if (legacyFocusGranted) {
                        @Suppress("DEPRECATION")
                        audioManager.abandonAudioFocus(null)
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    LaunchedEffect(musicVolumePercent, isPlaying, isMuted) {
        if (isPlaying && !isMuted) {
            ImportedMusicPlayerController.setVolumeIfKey(syncedMusicKey, musicVolumePercent)
        }
    }

    // Drive MP4 play/pause/volume/progress
    LaunchedEffect(isPlaying, isMuted, isPrepared, mediaPlayer) {
        val mp = mediaPlayer
        isDeviceMediaMuted = (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) == 0
        if (mp != null && isPrepared) {
            try {
                val vol = if (isMuted) 0f else 1f
                mp.setVolume(vol, vol)
                if (isPlaying && !mp.isPlaying) {
                    try {
                        if (audioManager != null && audioManager.mode != AudioManager.MODE_NORMAL) {
                            audioManager.mode = AudioManager.MODE_NORMAL
                        }
                    } catch (_: Exception) {
                    }
                    mp.setVolume(vol, vol)
                    mp.start()
                } else if (!isPlaying && mp.isPlaying) {
                    mp.pause()
                }
            } catch (e: Exception) {
                Log.w("LiveClipPlayer", "MediaPlayer state error", e)
            }
        }
        var lastPosMs = currentPosMs
        while (mp != null && isPrepared && isPlaying) {
            isDeviceMediaMuted = (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 1) == 0
            try {
                val pos = mp.currentPosition
                val dur = mp.duration.coerceAtLeast(totalDurationMs).coerceAtLeast(1000)
                if (!isMuted && resolvedMusicFile != null) {
                    ImportedMusicPlayerController.setMaxDurationIfKey(syncedMusicKey, dur)
                    if (ImportedMusicPlayerController.hasReachedClipEnd(pos, dur)) {
                        ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
                    } else {
                        ImportedMusicPlayerController.syncToClipLoopIfKey(
                            key = syncedMusicKey,
                            clipPosMs = pos,
                            lastClipPosMs = lastPosMs,
                            clipDurationMs = dur
                        )
                    }
                }
                lastPosMs = pos
                currentPosMs = pos
                totalDurationMs = dur
                progressFraction = (pos.toFloat() / dur).coerceIn(0f, 1f)
            } catch (_: Exception) {
                break
            }
            delay(80L)
        }
    }

    // Drive multi-frame motion playback when no MP4 is available
    LaunchedEffect(activeMp4File, isPlaying, decodedFrames) {
        if (activeMp4File != null) return@LaunchedEffect
        if (!isPlaying || decodedFrames.size <= 1) return@LaunchedEffect
        val estTotalSec = durationSeconds.coerceAtLeast(decodedFrames.size)
        totalDurationMs = estTotalSec * 1000
        ImportedMusicPlayerController.setMaxDurationIfKey(syncedMusicKey, totalDurationMs)
        while (isPlaying) {
            delay(420L)
            val nextIdx = frameIndex + 1
            if (nextIdx >= decodedFrames.size) {
                // End motion clip and stop imported music strictly together
                ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
                frameIndex = 0
                currentPosMs = 0
                progressFraction = 0f
                isPlaying = false
                break
            }
            frameIndex = nextIdx
            progressFraction = ((frameIndex + 1).toFloat() / decodedFrames.size).coerceIn(0f, 1f)
            currentPosMs = ((progressFraction * estTotalSec) * 1000).toInt()
        }
    }

    val canPlayMedia = activeMp4File != null || decodedFrames.size > 1
    val canRetryMedia = mp4Failed || (chunkDownloadFailed && decodedVideoFile == null)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioObsidian)
            .clickable {
                when {
                    isFetchingChunks -> Unit
                    canRetryMedia && !canPlayMedia -> {
                        if (mp4Failed) {
                            mp4RetryCount++
                            isPlaying = true
                        } else {
                            fetchRetryNonce++
                        }
                    }
                    canPlayMedia -> isPlaying = !isPlaying
                }
            }
            .testTag(testTagPrefix)
    ) {
        if (activeMp4File != null) {
            val previewBmp = decodedFrames.firstOrNull() ?: fallbackBitmap

            key("${activeMp4File.absolutePath}_$mp4RetryCount") {
                var activeSurface by remember { mutableStateOf<AndroidSurface?>(null) }

                DisposableEffect(activeMp4File.absolutePath, mp4RetryCount) {
                    onDispose {
                        try {
                            mediaPlayer?.stop()
                        } catch (_: Exception) {
                        }
                        try {
                            mediaPlayer?.release()
                        } catch (_: Exception) {
                        }
                        try {
                            activeSurface?.release()
                        } catch (_: Exception) {
                        }
                        activeSurface = null
                        mediaPlayer = null
                        isPrepared = false
                        hasRenderedVideoFrame = false
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            var videoW = 0
                            var videoH = 0
                            fun updateTextureTransform(viewW: Int, viewH: Int) {
                                if (videoW > 0 && videoH > 0 && viewW > 0 && viewH > 0) {
                                    val viewRatio = viewW.toFloat() / viewH.toFloat()
                                    val videoRatio = videoW.toFloat() / videoH.toFloat()
                                    val scaleX: Float
                                    val scaleY: Float
                                    if (videoRatio > viewRatio) {
                                        scaleX = videoRatio / viewRatio
                                        scaleY = 1f
                                    } else {
                                        scaleX = 1f
                                        scaleY = viewRatio / videoRatio
                                    }
                                    val matrix = Matrix().apply {
                                        setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
                                    }
                                    setTransform(matrix)
                                }
                            }

                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(
                                    surfaceTexture: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    try {
                                        activeSurface?.release()
                                    } catch (_: Exception) {
                                    }
                                    val androidSurface = AndroidSurface(surfaceTexture)
                                    activeSurface = androidSurface
                                    try {
                                        mediaPlayer?.release()
                                        val mp = MediaPlayer().apply {
                                            setAudioAttributes(
                                                AudioAttributes.Builder()
                                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                                    .build()
                                            )
                                            if (mp4RetryCount == 0) {
                                                setDataSource(activeMp4File.absolutePath)
                                            } else {
                                                FileInputStream(activeMp4File).use { fis ->
                                                    setDataSource(fis.fd, 0L, activeMp4File.length())
                                                }
                                            }
                                            setSurface(androidSurface)
                                            isLooping = false
                                            setOnCompletionListener { completedMp ->
                                                // End video & stop imported music cleanly together at clip end
                                                ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
                                                try {
                                                    completedMp.seekTo(0)
                                                } catch (_: Exception) {
                                                }
                                                currentPosMs = 0
                                                progressFraction = 0f
                                                isPlaying = false
                                            }
                                            setOnVideoSizeChangedListener { player, vWidth, vHeight ->
                                                videoW = vWidth
                                                videoH = vHeight
                                                updateTextureTransform(width, height)
                                                if (player.duration > 0) {
                                                    totalDurationMs = player.duration
                                                    ImportedMusicPlayerController.setMaxDurationIfKey(
                                                        syncedMusicKey,
                                                        player.duration
                                                    )
                                                }
                                            }
                                            setOnPreparedListener { preparedMp ->
                                                isPrepared = true
                                                if (preparedMp.duration > 0) {
                                                    totalDurationMs = preparedMp.duration
                                                    ImportedMusicPlayerController.setMaxDurationIfKey(
                                                        syncedMusicKey,
                                                        preparedMp.duration
                                                    )
                                                }
                                                try {
                                                    val tracks = preparedMp.trackInfo
                                                    val mpHasAudio = tracks.any {
                                                        it.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO
                                                    }
                                                    if (mpHasAudio) {
                                                        hasAudioTrack = true
                                                    }
                                                } catch (_: Exception) {
                                                }
                                                val vol = if (isMuted) 0f else 1f
                                                preparedMp.setVolume(vol, vol)
                                                if (isPlaying) {
                                                    preparedMp.start()
                                                }
                                            }
                                            setOnErrorListener { _, what, extra ->
                                                Log.w("LiveClipPlayer", "MediaPlayer error what=$what extra=$extra retry=$mp4RetryCount")
                                                isPrepared = false
                                                if (mp4RetryCount == 0) {
                                                    mp4RetryCount = 1
                                                } else {
                                                    mp4Failed = true
                                                    if (decodedFrames.size <= 1) {
                                                        isPlaying = false
                                                        ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
                                                    }
                                                }
                                                true
                                            }
                                            prepareAsync()
                                        }
                                        mediaPlayer = mp
                                    } catch (e: Exception) {
                                        Log.w("LiveClipPlayer", "Failed initializing MediaPlayer retry=$mp4RetryCount", e)
                                        if (mp4RetryCount == 0) {
                                            mp4RetryCount = 1
                                        } else {
                                            mp4Failed = true
                                            if (decodedFrames.size <= 1) {
                                                isPlaying = false
                                                ImportedMusicPlayerController.stopIfKey(syncedMusicKey)
                                            }
                                        }
                                    }
                                }

                                override fun onSurfaceTextureSizeChanged(
                                    surface: SurfaceTexture,
                                    width: Int,
                                    height: Int
                                ) {
                                    updateTextureTransform(width, height)
                                }

                                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                    try {
                                        mediaPlayer?.release()
                                    } catch (_: Exception) {
                                    }
                                    try {
                                        activeSurface?.release()
                                    } catch (_: Exception) {
                                    }
                                    activeSurface = null
                                    mediaPlayer = null
                                    isPrepared = false
                                    hasRenderedVideoFrame = false
                                    return true
                                }

                                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {
                                    if (!hasRenderedVideoFrame) {
                                        hasRenderedVideoFrame = true
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if ((!hasRenderedVideoFrame || !isPrepared) && previewBmp != null) {
                Image(
                    bitmap = previewBmp.asImageBitmap(),
                    contentDescription = "Live video preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            val activeFrame = decodedFrames.getOrNull(frameIndex % decodedFrames.size.coerceAtLeast(1))
                ?: fallbackBitmap
            if (activeFrame != null) {
                Image(
                    bitmap = activeFrame.asImageBitmap(),
                    contentDescription = "Live video clip frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Top badges overlay slot
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            topStartOverlay()
        }

        // Center loading or Play button overlay
        if (isFetchingChunks) {
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    CircularProgressIndicator(
                        color = PgpBadgeYellow,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Loading video & audio...",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }
        } else if (!isPlaying || !canPlayMedia) {
            Surface(
                onClick = {
                    when {
                        canRetryMedia && !canPlayMedia -> {
                            if (mp4Failed) {
                                mp4RetryCount++
                                isPlaying = true
                            } else {
                                fetchRetryNonce++
                            }
                        }
                        canPlayMedia -> isPlaying = true
                    }
                },
                color = Color.Black.copy(alpha = 0.74f),
                border = BorderStroke(2.dp, PgpBadgeYellow),
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(60.dp)
                    .testTag("${testTagPrefix}_center_play_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = if (canRetryMedia && !canPlayMedia) "Retry live video" else "Play live video",
                        tint = PgpBadgeYellow,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        // Bottom controls & progress bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            LinearProgressIndicator(
                progress = { progressFraction },
                color = PgpBadgeYellow,
                trackColor = Color.White.copy(alpha = 0.25f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            when {
                                isFetchingChunks -> Unit
                                canRetryMedia && !canPlayMedia -> {
                                    if (mp4Failed) {
                                        mp4RetryCount++
                                        isPlaying = true
                                    } else {
                                        fetchRetryNonce++
                                    }
                                }
                                canPlayMedia -> isPlaying = !isPlaying
                            }
                        },
                        modifier = Modifier.testTag("${testTagPrefix}_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying && canPlayMedia) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying && canPlayMedia) "Pause live clip" else "Play live clip",
                            tint = PgpBadgeYellow
                        )
                    }
                    Text(
                        text = "${formatClipTime(currentPosMs / 1000)} / ${formatClipTime(totalDurationMs / 1000)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                    if (activeMp4File == null && !isFetchingChunks) {
                        val badgeLabel = resolveClipFallbackBadgeLabel(
                            mp4Failed = mp4Failed,
                            chunkDownloadFailed = chunkDownloadFailed,
                            frameCount = decodedFrames.size,
                            hasImportedAudio = resolvedMusicFile != null || audioChunkCount > 0
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = PgpBadgeYellow.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.testTag("${testTagPrefix}_status_badge")
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = PgpBadgeInk,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (activeMp4File != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!hasAudioTrack) {
                            Text(
                                text = "No audio track",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFB4AB),
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        } else if (isDeviceMediaMuted && isPlaying && !isMuted) {
                            Text(
                                text = "Turn up volume",
                                style = MaterialTheme.typography.labelSmall,
                                color = PgpBadgeYellow,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("${testTagPrefix}_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted || !hasAudioTrack) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (isMuted) "Unmute clip" else "Mute clip",
                                tint = if (isMuted || !hasAudioTrack) Color(0xFFD6E3EE) else PgpBadgeYellow
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun resolveClipFallbackBadgeLabel(
    mp4Failed: Boolean,
    chunkDownloadFailed: Boolean,
    frameCount: Int,
    hasImportedAudio: Boolean
): String = when {
    mp4Failed && frameCount <= 1 -> "TAP TO RETRY"
    chunkDownloadFailed && frameCount <= 1 -> "RETRY VIDEO"
    frameCount > 1 -> "MOTION CLIP"
    hasImportedAudio -> "PREVIEW READY"
    else -> "NO VIDEO STREAM"
}

private fun hasPlayableMediaTrack(file: File): Boolean {
    if (!file.exists() || file.length() <= 1024L) return false
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(file.absolutePath)
        extractor.trackCount > 0
    } catch (_: Exception) {
        false
    } finally {
        try {
            extractor.release()
        } catch (_: Exception) {
        }
    }
}

