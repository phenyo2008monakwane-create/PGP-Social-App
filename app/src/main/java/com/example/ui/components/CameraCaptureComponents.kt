package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioObsidian
import com.example.util.BitmapUtils
import com.example.util.DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
import com.example.util.ImportedMusicPlayerController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val MAX_VIDEO_SECONDS = 180
private const val MAX_STORED_KEYFRAMES = 14
private const val RECORD_BACKING_MUSIC_KEY = "camera_record_backing_music"

private val TIKTOK_DURATION_OPTIONS = listOf(15, 30, 60, 180)
private val COUNTDOWN_OPTIONS = listOf(0, 3, 10)

private fun formatDurationSeconds(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}

private fun formatDurationPill(seconds: Int): String =
    if (seconds >= 60) "${seconds / 60}m" else "${seconds}s"

@Composable
fun LiveCameraCaptureBox(
    title: String,
    subtitle: String,
    defaultFrontCamera: Boolean = true,
    allowVideoClipMode: Boolean = false,
    isVideoClipMode: Boolean = false,
    livenessBurstMode: Boolean = false,
    backingMusicFile: File? = null,
    backingMusicTitle: String? = null,
    backingMusicVolumePercent: Int = DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT,
    onToggleVideoClipMode: ((Boolean) -> Unit)? = null,
    onFramesCaptured: (List<Bitmap>) -> Unit,
    onVideoDurationCaptured: ((Int) -> Unit)? = null,
    onVideoRecorded: ((frames: List<Bitmap>, videoFilePath: String?, durationSeconds: Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var pendingVideoRecordAfterAudio by remember { mutableStateOf(false) }
    var audioPromptedOnce by remember { mutableStateOf(false) }
    var startVideoRecordingTrigger by remember { mutableIntStateOf(0) }
    var captureError by remember { mutableStateOf<String?>(null) }

    // TikTok-style recording controls
    var selectedMaxSeconds by remember { mutableIntStateOf(30) }
    var countdownSecondsSetting by remember { mutableIntStateOf(0) }
    var activeCountdown by remember { mutableIntStateOf(0) }
    var torchEnabled by remember { mutableStateOf(false) }
    var showGridLines by remember { mutableStateOf(false) }
    var currentZoomRatio by remember { mutableFloatStateOf(1f) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(4f) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var playBackingMusicOnRecord by remember(backingMusicFile?.absolutePath) { mutableStateOf(true) }

    val segmentMarkers = remember { mutableStateListOf<Float>() }
    var isRecordingPaused by remember { mutableStateOf(false) }
    var discardRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCameraPermission = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasAudioPermission = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (pendingVideoRecordAfterAudio) {
            pendingVideoRecordAfterAudio = false
            if (hasAudioPermission) {
                startVideoRecordingTrigger++
            } else {
                captureError = "Microphone permission is off. Tap Allow Mic to record your voice clearly, or tap Record again for silent video."
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasAudioPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                ImportedMusicPlayerController.stopIfKey(RECORD_BACKING_MUSIC_KEY)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var useFrontCamera by remember(defaultFrontCamera) { mutableStateOf(defaultFrontCamera) }
    var isCapturing by remember { mutableStateOf(false) }
    var isRecordingVideo by remember { mutableStateOf(false) }
    var isFinalizingVideo by remember { mutableStateOf(false) }
    var stopRequested by remember { mutableStateOf(false) }
    var recordedMillis by remember { mutableStateOf(0L) }
    val recordedSeconds = (recordedMillis / 1000L).toInt()
    var clipSecondsLeft by remember { mutableIntStateOf(0) }
    var isVideoPipelineBound by remember { mutableStateOf(false) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

    val useHigherBitrate = selectedMaxSeconds <= 60
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val recorder = remember(useHigherBitrate) {
        Recorder.Builder()
            .setQualitySelector(
                QualitySelector.fromOrderedList(
                    listOf(Quality.SD, Quality.HD, Quality.LOWEST),
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                )
            )
            .setTargetVideoEncodingBitRate(if (useHigherBitrate) 950_000 else 700_000)
            .build()
    }
    val videoCapture = remember(recorder) {
        VideoCapture.Builder(recorder)
            .setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
            .build()
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900L)
            focusTapOffset = null
        }
    }

    LaunchedEffect(torchEnabled, useFrontCamera, boundCamera) {
        val cam = boundCamera ?: return@LaunchedEffect
        try {
            if (!useFrontCamera && cam.cameraInfo.hasFlashUnit()) {
                cam.cameraControl.enableTorch(torchEnabled)
            } else {
                cam.cameraControl.enableTorch(false)
            }
        } catch (_: Exception) {
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ImportedMusicPlayerController.stopIfKey(RECORD_BACKING_MUSIC_KEY)
            try {
                activeRecording?.stop()
            } catch (_: Exception) {
            }
            cameraExecutor.shutdown()
        }
    }

    if (!hasCameraPermission) {
        Surface(
            color = StudioObsidian,
            shape = RoundedCornerShape(24.dp),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "Live camera enforcement",
                    tint = PgpBadgeYellow,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Camera-Only Anti-Catfish Engine",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "PGP Social disables gallery uploads completely. Grant live Camera permission to verify or post authentic content.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFB7C7D6),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = {
                        val reqs = if (allowVideoClipMode) {
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        } else {
                            arrayOf(Manifest.permission.CAMERA)
                        }
                        permissionLauncher.launch(reqs)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PgpBadgeYellow,
                        contentColor = PgpBadgeInk
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("grant_camera_permission_button")
                ) {
                    Text("Enable Live Camera", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    DisposableEffect(useFrontCamera, lifecycleOwner, isVideoClipMode, videoCapture) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                val cam = if (isVideoClipMode) {
                    try {
                        val c = cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
                        isVideoPipelineBound = true
                        c
                    } catch (videoBindEx: Exception) {
                        Log.w("LiveCamera", "VideoCapture bind unsupported; using preview keyframe fallback", videoBindEx)
                        cameraProvider.unbindAll()
                        isVideoPipelineBound = false
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                    }
                } else {
                    isVideoPipelineBound = false
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                }
                boundCamera = cam
                val zoomState = cam.cameraInfo.zoomState.value
                if (zoomState != null) {
                    minZoomRatio = zoomState.minZoomRatio
                    maxZoomRatio = zoomState.maxZoomRatio.coerceAtMost(6f)
                    currentZoomRatio = zoomState.zoomRatio.coerceIn(minZoomRatio, maxZoomRatio)
                }
            } catch (e: Exception) {
                Log.e("LiveCamera", "CameraX bind failed", e)
                captureError = "Camera preview unavailable on this device."
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
                activeRecording?.stop()
                activeRecording = null
                cameraProviderFuture.get().unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    // Main video recording coroutine (supports TikTok countdown, pause/resume multi-take, and synced music cutoff)
    LaunchedEffect(startVideoRecordingTrigger) {
        if (startVideoRecordingTrigger <= 0 || isCapturing || isRecordingVideo) return@LaunchedEffect

        // Countdown before starting (3s / 10s TikTok timer)
        if (countdownSecondsSetting > 0) {
            isCapturing = true
            for (sec in countdownSecondsSetting downTo 1) {
                activeCountdown = sec
                delay(1000L)
                if (stopRequested) {
                    activeCountdown = 0
                    isCapturing = false
                    stopRequested = false
                    return@LaunchedEffect
                }
            }
            activeCountdown = 0
        }

        val audioGrantedNow = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        hasAudioPermission = audioGrantedNow
        ImportedMusicPlayerController.stop()

        isCapturing = true
        isRecordingVideo = true
        isRecordingPaused = false
        stopRequested = false
        discardRequested = false
        recordedMillis = 0L
        segmentMarkers.clear()

        val maxLimitSec = selectedMaxSeconds.coerceIn(15, MAX_VIDEO_SECONDS)
        val maxLimitMs = maxLimitSec * 1000L

        val frames = mutableListOf<Bitmap>()
        val clipFile = File(
            context.cacheDir,
            "pgp_live_clip_${System.currentTimeMillis()}.mp4"
        ).also { it.parentFile?.mkdirs() }
        val finalizeSignal = CompletableDeferred<String?>()
        val startSignal = CompletableDeferred<Boolean>()
        var recordingStarted = false

        val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        try {
            if (audioManager != null && audioManager.mode != AudioManager.MODE_NORMAL) {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
        } catch (_: Exception) {
        }

        // Start imported backing music right in sync when recording begins!
        val musicFile = backingMusicFile?.takeIf { it.exists() && it.length() > 256L }
        if (playBackingMusicOnRecord && musicFile != null) {
            ImportedMusicPlayerController.playFile(
                key = RECORD_BACKING_MUSIC_KEY,
                file = musicFile,
                context = context,
                volumePercent = backingMusicVolumePercent,
                loop = false,
                seekToMs = 0,
                maxDurationMs = maxLimitMs.toInt(),
                requestAudioFocus = false
            )
        }

        val rec = if (isVideoPipelineBound) {
            try {
                val pending = videoCapture.output.prepareRecording(
                    context,
                    FileOutputOptions.Builder(clipFile).build()
                )
                val prepared = if (audioGrantedNow) {
                    @SuppressLint("MissingPermission")
                    pending.withAudioEnabled()
                } else {
                    pending
                }
                prepared.start(ContextCompat.getMainExecutor(context)) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            recordingStarted = true
                            startSignal.complete(true)
                        }
                        is VideoRecordEvent.Finalize -> {
                            if (!startSignal.isCompleted) {
                                startSignal.complete(false)
                            }
                            val nonFatalFinalize = !event.hasError() ||
                                event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED ||
                                event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED ||
                                event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE
                            val validPath = if (nonFatalFinalize && clipFile.exists() && clipFile.length() > 1024L) {
                                if (event.hasError()) {
                                    Log.w("LiveCamera", "Video finalized with non-fatal flag=${event.error}; keeping MP4 (${clipFile.length()} bytes)")
                                }
                                clipFile.absolutePath
                            } else {
                                Log.w("LiveCamera", "Video finalize error=${event.error}: ${event.cause?.message}")
                                null
                            }
                            finalizeSignal.complete(validPath)
                        }
                        else -> Unit
                    }
                }
            } catch (e: Exception) {
                Log.w("LiveCamera", "VideoCapture start failed; using motion frames", e)
                startSignal.complete(false)
                finalizeSignal.complete(null)
                null
            }
        } else {
            startSignal.complete(false)
            finalizeSignal.complete(null)
            null
        }
        activeRecording = rec

        if (rec != null) {
            withTimeoutOrNull(2500L) { startSignal.await() }
        }

        var activeElapsedMs = 0L
        var lastTickMs = System.currentTimeMillis()
        var lastSampleMs = -10_000L
        while (true) {
            val now = System.currentTimeMillis()
            val delta = (now - lastTickMs).coerceIn(0L, 500L)
            lastTickMs = now

            if (!isRecordingPaused) {
                activeElapsedMs += delta
                recordedMillis = activeElapsedMs
            }
            if (activeElapsedMs >= maxLimitMs) break
            if (discardRequested) break
            val minElapsed = if (recordingStarted) 800L else 1000L
            if (stopRequested && (activeElapsedMs >= minElapsed || isRecordingPaused)) break

            if (!isRecordingPaused) {
                val sampleIntervalMs = if (frames.size < 4) 600L else 2500L
                if (activeElapsedMs - lastSampleMs >= sampleIntervalMs || frames.isEmpty()) {
                    val snap = previewView.bitmap
                    if (snap != null) {
                        val resized = BitmapUtils.resizeBitmap(snap, 480)
                        if (frames.size < MAX_STORED_KEYFRAMES) {
                            frames.add(resized)
                        } else {
                            val replaceIdx = 1 + ((frames.size - 1) / 2)
                            frames.removeAt(replaceIdx)
                            frames.add(resized)
                        }
                        lastSampleMs = activeElapsedMs
                    }
                }
            }
            delay(80L)
        }

        // Stop backing music the EXACT instant recording stops or hits limit!
        ImportedMusicPlayerController.stopIfKey(RECORD_BACKING_MUSIC_KEY)

        val wasDiscarded = discardRequested
        if (!wasDiscarded) {
            val finalSnap = previewView.bitmap
            if (finalSnap != null) {
                val resizedFinal = BitmapUtils.resizeBitmap(finalSnap, 480)
                if (frames.size >= MAX_STORED_KEYFRAMES) {
                    frames[frames.lastIndex] = resizedFinal
                } else {
                    frames.add(resizedFinal)
                }
            }
        }

        val finalDuration = ((activeElapsedMs / 1000L).toInt()).coerceIn(1, maxLimitSec)
        isFinalizingVideo = true
        try {
            rec?.stop()
        } catch (_: Exception) {
        }
        activeRecording = null
        val finalizedPath = withTimeoutOrNull(12_000L) { finalizeSignal.await() }

        if (wasDiscarded) {
            if (finalizedPath != null) {
                try { File(finalizedPath).delete() } catch (_: Exception) {}
            }
            if (clipFile.exists()) {
                try { clipFile.delete() } catch (_: Exception) {}
            }
            segmentMarkers.clear()
            recordedMillis = 0L
            isRecordingPaused = false
            isFinalizingVideo = false
            isRecordingVideo = false
            isCapturing = false
            stopRequested = false
            discardRequested = false
            return@LaunchedEffect
        }

        if (finalizedPath == null && clipFile.exists()) {
            try { clipFile.delete() } catch (_: Exception) {}
        }

        if (finalizedPath != null) {
            withContext(Dispatchers.IO) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(finalizedPath)
                    val tracks = (0 until extractor.trackCount).map { idx ->
                        extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)
                    }
                    Log.d("LiveCamera", "Recorded MP4 tracks=$tracks size=${File(finalizedPath).length()}")
                } catch (_: Exception) {
                } finally {
                    try { extractor.release() } catch (_: Exception) {}
                }
            }
        }

        if (finalizedPath != null && frames.size < 2) {
            val extracted = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                val list = mutableListOf<Bitmap>()
                try {
                    retriever.setDataSource(finalizedPath)
                    val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()?.coerceAtLeast(500L) ?: 1000L
                    listOf(0L, (durMs * 500L), (durMs * 900L)).forEach { tUs ->
                        retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                            list.add(BitmapUtils.resizeBitmap(bmp, 480))
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    try { retriever.release() } catch (_: Exception) {}
                }
                list
            }
            if (extracted.isNotEmpty()) {
                frames.clear()
                frames.addAll(extracted)
            }
        }

        segmentMarkers.clear()
        recordedMillis = 0L
        isRecordingPaused = false
        isFinalizingVideo = false
        isRecordingVideo = false
        isCapturing = false
        stopRequested = false

        if (frames.isNotEmpty() || finalizedPath != null) {
            onVideoDurationCaptured?.invoke(finalDuration)
            onVideoRecorded?.invoke(frames, finalizedPath, finalDuration)
            if (frames.isNotEmpty()) {
                onFramesCaptured(frames)
            }
        } else {
            captureError = "Could not capture live video. Please try again."
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(StudioObsidian)
            .pointerInput(boundCamera) {
                detectTapGestures { offset ->
                    val cam = boundCamera ?: return@detectTapGestures
                    focusTapOffset = offset
                    try {
                        val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        cam.cameraControl.startFocusAndMetering(action)
                    } catch (_: Exception) {
                    }
                }
            }
            .pointerInput(boundCamera, minZoomRatio, maxZoomRatio) {
                detectTransformGestures { _, _, zoomChange, _ ->
                    val cam = boundCamera ?: return@detectTransformGestures
                    if (zoomChange != 1f) {
                        val next = (currentZoomRatio * zoomChange).coerceIn(minZoomRatio, maxZoomRatio)
                        currentZoomRatio = next
                        try {
                            cam.cameraControl.setZoomRatio(next)
                        } catch (_: Exception) {
                        }
                    }
                }
            }
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle soft white screen-flash overlay for front camera when flash is toggled on
        if (useFrontCamera && torchEnabled && (isRecordingVideo || isCapturing)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.22f))
            )
        }

        // Optional 3x3 Rule-of-Thirds Grid Lines
        if (showGridLines) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeColor = Color.White.copy(alpha = 0.35f)
                drawLine(strokeColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeWidth = 1.5f)
                drawLine(strokeColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeWidth = 1.5f)
                drawLine(strokeColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeWidth = 1.5f)
                drawLine(strokeColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeWidth = 1.5f)
            }
        }

        // Tap-to-focus yellow ring indicator
        val tapPos = focusTapOffset
        if (tapPos != null) {
            val ringSizePx = with(density) { 56.dp.toPx() }
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (tapPos.x - ringSizePx / 2f).roundToInt(),
                            (tapPos.y - ringSizePx / 2f).roundToInt()
                        )
                    }
                    .size(56.dp)
                    .border(2.dp, PgpBadgeYellow, CircleShape)
            )
        }

        // Top & bottom scrims
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))))
        )

        // TikTok-style Segmented Top Progress Bar (for video recording!)
        if (isVideoClipMode && (isRecordingVideo || segmentMarkers.isNotEmpty())) {
            val maxMs = (selectedMaxSeconds * 1000f).coerceAtLeast(1f)
            val progress by animateFloatAsState(
                targetValue = (recordedMillis.toFloat() / maxMs).coerceIn(0f, 1f),
                label = "tiktok_top_bar"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .height(6.dp)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(6.dp)
                        .background(
                            Brush.horizontalGradient(listOf(Color(0xFFFF4D6D), PgpBadgeYellow))
                        )
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    segmentMarkers.forEach { markerFrac ->
                        val x = (markerFrac.coerceIn(0f, 1f) * size.width)
                        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), strokeWidth = 4f)
                    }
                }
            }
        }

        // Top HUD Header + TikTok Music Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = if (isRecordingVideo) 22.dp else 14.dp, start = 14.dp, end = 64.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = if (isRecordingVideo) Color(0xFFE11D48) else PgpBadgeYellow,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = when {
                            isRecordingVideo && isRecordingPaused -> "PAUSED"
                            isRecordingVideo -> "REC ${formatDurationSeconds(recordedSeconds)}"
                            isVideoClipMode -> "LIVE CLIP"
                            else -> "LIVE ONLY"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRecordingVideo) Color.White else PgpBadgeInk,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isRecordingVideo) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD6E3EE),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isVideoClipMode && backingMusicFile != null) {
                Surface(
                    onClick = { if (!isRecordingVideo) playBackingMusicOnRecord = !playBackingMusicOnRecord },
                    color = if (playBackingMusicOnRecord) Color.Black.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("camera_music_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = if (playBackingMusicOnRecord) PgpBadgeYellow else Color.Gray,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = (backingMusicTitle?.takeIf { it.isNotBlank() } ?: "Imported Music") +
                                if (playBackingMusicOnRecord) " • Synced" else " • Muted on REC",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (playBackingMusicOnRecord) PgpBadgeYellow else Color.LightGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // TikTok Right-Side Vertical Tool Rail
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (isRecordingVideo) 22.dp else 10.dp, end = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CameraRailButton(
                icon = Icons.Filled.Cameraswitch,
                label = "Flip",
                active = false,
                enabled = !isRecordingVideo,
                testTag = "switch_camera_button",
                onClick = { useFrontCamera = !useFrontCamera }
            )
            CameraRailButton(
                icon = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                label = if (torchEnabled) "On" else "Flash",
                active = torchEnabled,
                enabled = true,
                testTag = "camera_flash_button",
                onClick = { torchEnabled = !torchEnabled }
            )
            if (isVideoClipMode) {
                CameraRailButton(
                    icon = Icons.Filled.Timer,
                    label = if (countdownSecondsSetting == 0) "Timer" else "${countdownSecondsSetting}s",
                    active = countdownSecondsSetting > 0,
                    enabled = !isRecordingVideo,
                    testTag = "camera_timer_button",
                    onClick = {
                        val idx = COUNTDOWN_OPTIONS.indexOf(countdownSecondsSetting)
                        countdownSecondsSetting = COUNTDOWN_OPTIONS[(idx + 1) % COUNTDOWN_OPTIONS.size]
                    }
                )
            }
            CameraRailButton(
                icon = if (showGridLines) Icons.Filled.GridOn else Icons.Filled.GridOff,
                label = "Grid",
                active = showGridLines,
                enabled = true,
                testTag = "camera_grid_button",
                onClick = { showGridLines = !showGridLines }
            )
            if (maxZoomRatio > 1.2f) {
                Surface(
                    onClick = {
                        val next = if (currentZoomRatio < 1.5f) 2f.coerceAtMost(maxZoomRatio) else 1f
                        currentZoomRatio = next
                        try {
                            boundCamera?.cameraControl?.setZoomRatio(next)
                        } catch (_: Exception) {
                        }
                    },
                    color = if (currentZoomRatio >= 1.5f) PgpBadgeYellow else Color.Black.copy(alpha = 0.55f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("camera_zoom_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${String.format(Locale.US, "%.1f", currentZoomRatio).removeSuffix(".0")}x",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (currentZoomRatio >= 1.5f) PgpBadgeInk else Color.White
                        )
                    }
                }
            }
        }

        // Dramatic Center Countdown Overlay (3... 2... 1...)
        AnimatedVisibility(
            visible = activeCountdown > 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = CircleShape,
                modifier = Modifier.size(120.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "$activeCountdown",
                        fontSize = 60.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = PgpBadgeYellow
                    )
                }
            }
        }

        // Bottom Capture Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (captureError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = captureError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            when {
                isFinalizingVideo -> {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Finishing clip & audio...",
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeYellow,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                }
                isRecordingVideo -> {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FiberManualRecord,
                                contentDescription = null,
                                tint = if (isRecordingPaused) PgpBadgeYellow else Color(0xFFFF4D6D),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "${formatDurationSeconds(recordedSeconds)} / ${formatDurationSeconds(selectedMaxSeconds)}" +
                                    when {
                                        isRecordingPaused -> " • PAUSED"
                                        hasAudioPermission -> " • MIC ON"
                                        else -> " • Silent"
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = PgpBadgeYellow,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                clipSecondsLeft > 0 -> {
                    val progress by animateFloatAsState(
                        targetValue = ((2f - clipSecondsLeft + 1f) / 2f).coerceIn(0f, 1f),
                        label = "clip_progress"
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = PgpBadgeYellow,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "Capturing liveness selfie frames (${clipSecondsLeft}s)...",
                        style = MaterialTheme.typography.labelSmall,
                        color = PgpBadgeYellow
                    )
                }
                isVideoClipMode && !hasAudioPermission -> {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.clickable {
                            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        }
                    ) {
                        Text(
                            text = "Tap to allow Mic audio before recording",
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeYellow,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // TikTok Duration Selector Row (15s / 30s / 60s / 3m)
            if (isVideoClipMode && !isRecordingVideo && !isCapturing) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TIKTOK_DURATION_OPTIONS.forEach { durSec ->
                        val selected = selectedMaxSeconds == durSec
                        Surface(
                            onClick = { selectedMaxSeconds = durSec },
                            color = if (selected) Color.White else Color.Black.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .testTag("camera_duration_${durSec}s")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = formatDurationPill(durSec),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) PgpBadgeInk else Color.White
                                )
                            }
                        }
                    }
                }
            }

            if (allowVideoClipMode && onToggleVideoClipMode != null && !isRecordingVideo) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModePill(
                        label = "Live Photo",
                        selected = !isVideoClipMode,
                        onClick = { if (!isCapturing) onToggleVideoClipMode(false) }
                    )
                    ModePill(
                        label = "Video Clip",
                        selected = isVideoClipMode,
                        onClick = {
                            if (!isCapturing) {
                                if (!hasAudioPermission) {
                                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                                onToggleVideoClipMode(true)
                            }
                        }
                    )
                }
            }

            // Iconic TikTok Shutter Row: [Discard]  [Shutter Ring]  [Pause/Resume]
            val innerSize by animateDpAsState(
                targetValue = if (isRecordingVideo) 30.dp else 56.dp,
                animationSpec = spring(),
                label = "shutter_inner_size"
            )
            val innerCorner by animateDpAsState(
                targetValue = if (isRecordingVideo) 8.dp else 28.dp,
                animationSpec = spring(),
                label = "shutter_inner_corner"
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (isRecordingVideo) {
                    Surface(
                        onClick = {
                            discardRequested = true
                            ImportedMusicPlayerController.stopIfKey(RECORD_BACKING_MUSIC_KEY)
                        },
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("camera_discard_take_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Discard take",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.size(50.dp))
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, Color.White, CircleShape)
                        .background(Color.Black.copy(alpha = 0.25f))
                        .clickable(enabled = (!isCapturing || isRecordingVideo || activeCountdown > 0) && !isFinalizingVideo) {
                            captureError = null
                            if (activeCountdown > 0) {
                                stopRequested = true
                                return@clickable
                            }
                            if (isRecordingVideo) {
                                stopRequested = true
                                return@clickable
                            }
                            if (isVideoClipMode) {
                                val audioGrantedNow = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                hasAudioPermission = audioGrantedNow
                                if (!audioGrantedNow && !audioPromptedOnce) {
                                    audioPromptedOnce = true
                                    pendingVideoRecordAfterAudio = true
                                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                } else {
                                    startVideoRecordingTrigger++
                                }
                            } else if (livenessBurstMode) {
                                isCapturing = true
                                scope.launch {
                                    val frames = mutableListOf<Bitmap>()
                                    for (sec in 2 downTo 1) {
                                        clipSecondsLeft = sec
                                        val snap = previewView.bitmap
                                        if (snap != null) {
                                            frames.add(BitmapUtils.resizeBitmap(snap, 640))
                                        }
                                        delay(1100L)
                                    }
                                    clipSecondsLeft = 0
                                    isCapturing = false
                                    if (frames.isNotEmpty()) {
                                        onFramesCaptured(frames)
                                    } else {
                                        captureError = "Could not capture live camera frames. Try again."
                                    }
                                }
                            } else {
                                isCapturing = true
                                val capturedFrontCamera = useFrontCamera
                                imageCapture.takePicture(
                                    cameraExecutor,
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val bmp = BitmapUtils.imageProxyToBitmap(
                                                image,
                                                mirrorHorizontally = capturedFrontCamera
                                            )
                                            image.close()
                                            scope.launch {
                                                isCapturing = false
                                                onFramesCaptured(listOf(bmp))
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            scope.launch {
                                                val fallbackBmp = previewView.bitmap
                                                isCapturing = false
                                                if (fallbackBmp != null) {
                                                    onFramesCaptured(listOf(fallbackBmp))
                                                } else {
                                                    captureError = exception.localizedMessage ?: "Capture failed"
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                        .testTag("camera_shutter_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(innerSize)
                            .clip(RoundedCornerShape(innerCorner))
                            .background(if (isVideoClipMode) Color(0xFFFF2C55) else PgpBadgeYellow)
                    ) {
                        if (!isVideoClipMode && !isRecordingVideo) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = "Capture photo",
                                tint = PgpBadgeInk,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                if (isRecordingVideo && activeRecording != null) {
                    Surface(
                        onClick = {
                            val rec = activeRecording ?: return@Surface
                            try {
                                if (isRecordingPaused) {
                                    rec.resume()
                                    isRecordingPaused = false
                                    ImportedMusicPlayerController.resumeIfKey(RECORD_BACKING_MUSIC_KEY)
                                } else {
                                    rec.pause()
                                    isRecordingPaused = true
                                    val markerFrac = (recordedMillis.toFloat() / (selectedMaxSeconds * 1000f)).coerceIn(0f, 1f)
                                    segmentMarkers.add(markerFrac)
                                    ImportedMusicPlayerController.pauseIfKey(RECORD_BACKING_MUSIC_KEY)
                                }
                            } catch (_: Exception) {
                            }
                        },
                        color = if (isRecordingPaused) PgpBadgeYellow else Color.Black.copy(alpha = 0.65f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("camera_pause_resume_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRecordingPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (isRecordingPaused) "Resume recording" else "Pause recording",
                                tint = if (isRecordingPaused) PgpBadgeInk else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.size(50.dp))
                }
            }
        }
    }
}

@Composable
private fun CameraRailButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 2.dp, horizontal = 4.dp)
            .testTag(testTag)
    ) {
        Surface(
            color = if (active) PgpBadgeYellow else Color.Black.copy(alpha = 0.50f),
            shape = CircleShape,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (active) PgpBadgeInk else Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) PgpBadgeYellow else Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) PgpBadgeYellow else Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.height(48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) PgpBadgeInk else Color.White,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
