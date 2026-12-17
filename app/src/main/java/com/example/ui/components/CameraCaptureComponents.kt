package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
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
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Shield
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioObsidian
import com.example.util.BitmapUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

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

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCameraPermission = results[Manifest.permission.CAMERA] == true
    }

    var useFrontCamera by remember(defaultFrontCamera) { mutableStateOf(defaultFrontCamera) }
    var isCapturing by remember { mutableStateOf(false) }
    var clipSecondsLeft by remember { mutableIntStateOf(0) }
    var captureError by remember { mutableStateOf<String?>(null) }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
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
        onDispose { cameraExecutor.shutdown() }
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

    DisposableEffect(useFrontCamera, lifecycleOwner) {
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
                cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
            } catch (e: Exception) {
                Log.e("LiveCamera", "CameraX bind failed", e)
                captureError = "Camera preview unavailable on this device."
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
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
                            text = "LIVE ONLY",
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
                onClick = { useFrontCamera = !useFrontCamera },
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

            if (clipSecondsLeft > 0) {
                val totalSteps = if (isVideoClipMode) 3f else 2f
                val progress by animateFloatAsState(
                    targetValue = ((totalSteps - clipSecondsLeft + 1f) / totalSteps).coerceIn(0f, 1f),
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
                    text = if (isVideoClipMode) {
                        "Sampling live video frames (${clipSecondsLeft}s)..."
                    } else {
                        "Capturing liveness selfie frames (${clipSecondsLeft}s)..."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = PgpBadgeYellow
                )
            }

            if (allowVideoClipMode && onToggleVideoClipMode != null) {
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
                        label = "Video Clip (3s)",
                        selected = isVideoClipMode,
                        onClick = { if (!isCapturing) onToggleVideoClipMode(true) }
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .border(3.dp, PgpBadgeYellow, CircleShape)
                    .background(
                        if (isCapturing) Color.Red.copy(alpha = 0.85f)
                        else Color.White.copy(alpha = 0.92f)
                    )
                    .clickable(enabled = !isCapturing) {
                        captureError = null
                        if (isVideoClipMode || livenessBurstMode) {
                            isCapturing = true
                            scope.launch {
                                val frames = mutableListOf<Bitmap>()
                                val steps = if (isVideoClipMode) 3 else 2
                                for (sec in steps downTo 1) {
                                    clipSecondsLeft = sec
                                    val snap = previewView.bitmap
                                    if (snap != null) {
                                        frames.add(BitmapUtils.resizeBitmap(snap, 640))
                                    }
                                    delay(if (isVideoClipMode) 900L else 1100L)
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
                            imageCapture.takePicture(
                                cameraExecutor,
                                object : ImageCapture.OnImageCapturedCallback() {
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bmp = BitmapUtils.imageProxyToBitmap(
                                            image,
                                            mirrorHorizontally = useFrontCamera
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
                    imageVector = if (isVideoClipMode) Icons.Filled.Videocam else Icons.Filled.PhotoCamera,
                    contentDescription = "Capture live media",
                    tint = if (isCapturing) Color.White else StudioObsidian,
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
