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
import androidx.camera.core.CameraSelector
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioObsidian
import com.example.util.BitmapUtils
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.Executors

private const val MAX_VIDEO_SECONDS = 180
private const val MAX_STORED_KEYFRAMES = 14

private fun formatDurationSeconds(seconds: Int): String {
    val mins = seconds / 60
    val secs = seconds % 60
    return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
}

@Composable
fun LiveCameraCaptureBox(
    title: String,
    subtitle: String,
    defaultFrontCamera: Boolean = true,
    allowVideoClipMode: Boolean = false,
    isVideoClipMode: Boolean = false,
    livenessBurstMode: Boolean = false,
    onToggleVideoClipMode: ((Boolean) -> Unit)? = null,
    onFramesCaptured: (List<Bitmap>) -> Unit,
    onVideoDurationCaptured: ((Int) -> Unit)? = null,
    onVideoRecorded: ((frames: List<Bitmap>, videoFilePath: String?, durationSeconds: Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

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
                captureError = "Microphone permission is off. Tap Allow Mic above to record your voice clearly, or tap Record again for silent video."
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
    var recordedSeconds by remember { mutableIntStateOf(0) }
    var clipSecondsLeft by remember { mutableIntStateOf(0) }
    var isVideoPipelineBound by remember { mutableStateOf(false) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val recorder = remember {
        Recorder.Builder()
            .setQualitySelector(
                QualitySelector.fromOrderedList(
                    listOf(Quality.SD, Quality.HD, Quality.LOWEST),
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                )
            )
            .setTargetVideoEncodingBitRate(500_000)
            .build()
    }
    val videoCapture = remember {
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

    DisposableEffect(Unit) {
        onDispose {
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
                        contentColor = Color(0xFF1A1400)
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

    DisposableEffect(useFrontCamera, lifecycleOwner, isVideoClipMode) {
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
                if (isVideoClipMode) {
                    isVideoPipelineBound = try {
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
                        true
                    } catch (videoBindEx: Exception) {
                        Log.w("LiveCamera", "VideoCapture bind unsupported on device camera; using preview keyframe fallback", videoBindEx)
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                        false
                    }
                } else {
                    isVideoPipelineBound = false
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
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

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(StudioObsidian)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle top & bottom gradient scrims for crisp overlay legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))
                    )
                )
        )

        // Top HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = PgpBadgeYellow,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (isVideoClipMode) "LIVE CLIP" else "LIVE ONLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1A1400),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFD6E3EE)
                )
            }

            IconButton(
                onClick = { if (!isRecordingVideo) useFrontCamera = !useFrontCamera },
                modifier = Modifier.testTag("switch_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = "Flip camera",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Bottom Capture Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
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

            if (isFinalizingVideo) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Finalizing video & audio...",
                        style = MaterialTheme.typography.labelSmall,
                        color = PgpBadgeYellow,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            } else if (isRecordingVideo) {
                val progress by animateFloatAsState(
                    targetValue = (recordedSeconds.toFloat() / MAX_VIDEO_SECONDS).coerceIn(0f, 1f),
                    label = "video_record_progress"
                )
                LinearProgressIndicator(
                    progress = { progress },
                    color = PgpBadgeYellow,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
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
                            tint = Color.Red,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (hasAudioPermission) {
                                "REC ${formatDurationSeconds(recordedSeconds)} / 03:00 • MIC ON"
                            } else {
                                "REC ${formatDurationSeconds(recordedSeconds)} / 03:00 • Silent"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeYellow,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else if (clipSecondsLeft > 0) {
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
            } else if (isVideoClipMode && !hasAudioPermission) {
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
            } else if (isVideoClipMode && hasAudioPermission) {
                Surface(
                    color = Color.Black.copy(alpha = 0.60f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "MIC READY • Speak clearly while recording",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF86EFAC),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            if (allowVideoClipMode && onToggleVideoClipMode != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ModePill(
                        label = "Live Photo",
                        selected = !isVideoClipMode,
                        onClick = { if (!isCapturing && !isRecordingVideo) onToggleVideoClipMode(false) }
                    )
                    ModePill(
                        label = "Video (Up to 3m)",
                        selected = isVideoClipMode,
                        onClick = {
                            if (!isCapturing && !isRecordingVideo) {
                                if (!hasAudioPermission) {
                                    permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                                onToggleVideoClipMode(true)
                            }
                        }
                    )
                }
            }

            LaunchedEffect(startVideoRecordingTrigger) {
                if (startVideoRecordingTrigger <= 0 || isCapturing || isRecordingVideo) return@LaunchedEffect
                val audioGrantedNow = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                hasAudioPermission = audioGrantedNow
                com.example.util.ImportedMusicPlayerController.stop()

                isCapturing = true
                isRecordingVideo = true
                stopRequested = false
                recordedSeconds = 0

                val frames = mutableListOf<Bitmap>()
                val clipFile = File(
                    context.cacheDir,
                    "pgp_live_clip_${System.currentTimeMillis()}.mp4"
                ).also { it.parentFile?.mkdirs() }
                val finalizeSignal = CompletableDeferred<String?>()
                val startSignal = CompletableDeferred<Boolean>()
                var recordingStarted = false
                var finalizedAudioState = -1

                val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                try {
                    if (audioManager != null && audioManager.mode != AudioManager.MODE_NORMAL) {
                        audioManager.mode = AudioManager.MODE_NORMAL
                    }
                } catch (_: Exception) {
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
                                    Log.d("LiveCamera", "VideoRecordEvent.Start audioGranted=$audioGrantedNow")
                                }
                                is VideoRecordEvent.Finalize -> {
                                    finalizedAudioState = event.recordingStats.audioStats.audioState
                                    Log.d(
                                        "LiveCamera",
                                        "Finalize err=${event.error} audioState=$finalizedAudioState size=${clipFile.length()}"
                                    )
                                    if (!startSignal.isCompleted) {
                                        startSignal.complete(false)
                                    }
                                    val validPath = if (!event.hasError() && clipFile.exists() && clipFile.length() > 1024L) {
                                        clipFile.absolutePath
                                    } else {
                                        Log.w(
                                            "LiveCamera",
                                            "VideoRecordEvent finalize error=${event.error}: ${event.cause?.message}"
                                        )
                                        null
                                    }
                                    finalizeSignal.complete(validPath)
                                }
                                else -> Unit
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("LiveCamera", "VideoCapture start failed; falling back to motion frames", e)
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

                var lastSampleMs = -10_000L
                val startMs = System.currentTimeMillis()
                while (true) {
                    val elapsedMs = System.currentTimeMillis() - startMs
                    val elapsedSec = (elapsedMs / 1000L).toInt().coerceAtLeast(1)
                    recordedSeconds = elapsedSec
                    if (elapsedSec > MAX_VIDEO_SECONDS) break
                    val minElapsed = if (recordingStarted) 1000L else 1200L
                    if (stopRequested && elapsedMs >= minElapsed) break

                    val sampleIntervalMs = if (frames.size < 4) 600L else 2500L
                    if (elapsedMs - lastSampleMs >= sampleIntervalMs || frames.isEmpty()) {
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
                            lastSampleMs = elapsedMs
                        }
                    }
                    delay(200L)
                    if (stopRequested && (System.currentTimeMillis() - startMs) >= minElapsed) break
                }

                val finalSnap = previewView.bitmap
                if (finalSnap != null) {
                    val resizedFinal = BitmapUtils.resizeBitmap(finalSnap, 480)
                    if (frames.size >= MAX_STORED_KEYFRAMES) {
                        frames[frames.lastIndex] = resizedFinal
                    } else {
                        frames.add(resizedFinal)
                    }
                }

                val finalDuration = recordedSeconds.coerceIn(1, MAX_VIDEO_SECONDS)
                isFinalizingVideo = true
                try {
                    rec?.stop()
                } catch (_: Exception) {
                }
                activeRecording = null
                val finalizedPath = withTimeoutOrNull(12_000L) { finalizeSignal.await() }
                if (finalizedPath == null && clipFile.exists()) {
                    try {
                        clipFile.delete()
                    } catch (_: Exception) {
                    }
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
                            try {
                                extractor.release()
                            } catch (_: Exception) {
                            }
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
                            val sampleTimesUs = listOf(0L, (durMs * 500L), (durMs * 900L))
                            sampleTimesUs.forEach { tUs ->
                                retriever.getFrameAtTime(tUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                                    list.add(BitmapUtils.resizeBitmap(bmp, 480))
                                }
                            }
                        } catch (e: Exception) {
                            Log.w("LiveCamera", "Metadata retriever fallback note: ${e.message}")
                        } finally {
                            try {
                                retriever.release()
                            } catch (_: Exception) {
                            }
                        }
                        list
                    }
                    if (extracted.isNotEmpty()) {
                        frames.clear()
                        frames.addAll(extracted)
                    }
                }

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
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .border(3.dp, PgpBadgeYellow, CircleShape)
                    .background(
                        when {
                            isRecordingVideo || isCapturing -> Color.Red.copy(alpha = 0.88f)
                            else -> Color.White.copy(alpha = 0.92f)
                        }
                    )
                    .clickable(enabled = (!isCapturing || isRecordingVideo) && !isFinalizingVideo) {
                        captureError = null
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
                                        // Fallback to previewView frame if hardware shutter fails on virtual camera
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
                Icon(
                    imageVector = when {
                        isRecordingVideo -> Icons.Filled.Stop
                        isVideoClipMode -> Icons.Filled.Videocam
                        else -> Icons.Filled.PhotoCamera
                    },
                    contentDescription = if (isRecordingVideo) "Stop recording" else "Capture live media",
                    tint = if (isCapturing || isRecordingVideo) Color.White else StudioObsidian,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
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
                color = if (selected) Color(0xFF1A1400) else Color.White,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
