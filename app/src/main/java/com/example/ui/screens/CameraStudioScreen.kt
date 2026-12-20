package com.example.ui.screens

import android.Manifest
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.firebase.AppCheckConfigSnapshot
import com.example.firebase.AppCheckHealthState
import com.example.firebase.readAppCheckConfigSnapshot
import com.example.model.CreatorSpecialty
import com.example.model.MediaType
import com.example.model.UserPrivateProfile
import com.example.ui.components.AppCheckSetupBottomSheet
import com.example.ui.components.AppCheckStatusBanner
import com.example.ui.components.ImportMusicPickerCard
import com.example.ui.components.LiveCameraCaptureBox
import com.example.ui.components.LiveClipPlayer
import com.example.ui.components.SelectedMusicAttachment
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOnSurface
import com.example.ui.theme.VerifiedEmerald
import com.example.util.CapturedSafetyLocation
import com.example.util.DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT
import com.example.util.DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
import com.example.util.DeviceEnvironment
import com.example.util.ImportedAudioTrack
import com.example.util.ImportedMusicPlayerController
import com.example.util.SafetyLocationHelper
import com.example.viewmodel.PostPublishState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CameraStudioScreen(
    profile: UserPrivateProfile,
    publishState: PostPublishState,
    onModerateAndPublish: (
        caption: String,
        mediaType: MediaType,
        groupVideoRuleEnabled: Boolean,
        frames: List<Bitmap>,
        emulatorPreviewMode: Boolean,
        capturedLocation: CapturedSafetyLocation?,
        requestedSpecialty: CreatorSpecialty?,
        durationSeconds: Int,
        videoFilePath: String?,
        music: SelectedMusicAttachment
    ) -> Unit,
    onResetState: () -> Unit,
    onPostPublished: () -> Unit,
    onOpenVerification: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    appCheckHealthState: AppCheckHealthState = AppCheckHealthState.Ready,
    appCheckConfig: AppCheckConfigSnapshot? = null,
    onTestAppCheckConnection: () -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolvedAppCheckConfig = remember(context, appCheckConfig) {
        appCheckConfig ?: readAppCheckConfigSnapshot(context)
    }
    var showAppCheckSheet by remember { mutableStateOf(false) }
    val isEmulator = remember { DeviceEnvironment.isAndroidEmulator() }
    var emulatorPreviewMode by remember(isEmulator) { mutableStateOf(isEmulator) }
    var isVideoClipMode by remember { mutableStateOf(false) }
    var groupVideoRuleEnabled by remember { mutableStateOf(false) }
    var selectedSpecialty by remember { mutableStateOf<CreatorSpecialty?>(null) }
    var capturedFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var capturedVideoPath by remember { mutableStateOf<String?>(null) }
    var capturedVideoSeconds by remember { mutableIntStateOf(0) }
    var capturedVideoHasAudio by remember(capturedVideoPath) { mutableStateOf(true) }
    var importedTrack by remember { mutableStateOf<ImportedAudioTrack?>(null) }
    var musicTitle by remember { mutableStateOf("") }
    var musicArtist by remember { mutableStateOf("") }
    var musicVolumePercent by remember { mutableIntStateOf(DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT) }
    var musicNote by remember { mutableStateOf<String?>(null) }
    var caption by remember { mutableStateOf("") }
    var hasLocationPermission by remember {
        mutableStateOf(SafetyLocationHelper.hasLocationPermission(context))
    }
    var includeLocationTag by remember(hasLocationPermission) {
        mutableStateOf(hasLocationPermission)
    }
    var isFetchingLocation by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        includeLocationTag = granted
    }

    LaunchedEffect(publishState) {
        if (publishState is PostPublishState.Rejected) {
            // Automatically delete rejected captured content (including face mismatches) from Studio memory.
            capturedFrames = emptyList()
            capturedVideoPath = null
            capturedVideoSeconds = 0
        }
    }

    LaunchedEffect(capturedVideoPath) {
        val path = capturedVideoPath ?: return@LaunchedEffect
        capturedVideoHasAudio = withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(path)
                (0 until extractor.trackCount).any { idx ->
                    extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                }
            } catch (_: Exception) {
                false
            } finally {
                try {
                    extractor.release()
                } catch (_: Exception) {
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // OS-level Camera-Only Enforcement Pill
        Surface(
            color = StudioCard,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "No gallery uploads",
                    tint = PgpBadgeYellow,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Camera-Only Capture Studio",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioOnSurface
                    )
                    Text(
                        text = "Matches your live face against your verified selfie using built-in on-device ML Kit (plus Gemini AI when connected).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA9BDD0)
                    )
                }
                Surface(
                    onClick = onOpenHelp,
                    color = PgpBadgeYellow,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("studio_header_help_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SupportAgent,
                            contentDescription = "Open Help & Gemini AI",
                            tint = PgpBadgeInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Help",
                            style = MaterialTheme.typography.labelMedium,
                            color = PgpBadgeInk,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (!profile.yellowBadge) {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCard),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Yellow PGP Badge Required to Publish",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioOnSurface
                    )
                    Text(
                        text = "You skipped Omang & liveness verification for browse mode. Complete your live verification once to unlock camera-only posting and face-match checks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFA9BDD0)
                    )
                    Button(
                        onClick = onOpenVerification,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("studio_verify_now_button")
                    ) {
                        Text("Verify Omang & Claim Yellow Badge", fontWeight = FontWeight.Bold)
                    }
                }
            }
            return@Column
        }

        if (capturedFrames.isEmpty() && capturedVideoPath == null) {
            LiveCameraCaptureBox(
                title = if (isVideoClipMode) "TikTok-Style Clip" else "Live Moment",
                subtitle = "Keep your verified face visible (${if (groupVideoRuleEnabled && isVideoClipMode) "30%+ group rule" else "primary face match"})",
                defaultFrontCamera = true,
                allowVideoClipMode = true,
                isVideoClipMode = isVideoClipMode,
                backingMusicFile = importedTrack?.localFile,
                backingMusicTitle = musicTitle.trim().ifBlank { importedTrack?.title.orEmpty() }.takeIf { it.isNotBlank() },
                backingMusicVolumePercent = musicVolumePercent,
                onToggleVideoClipMode = {
                    isVideoClipMode = it
                    capturedVideoSeconds = 0
                    capturedVideoPath = null
                    musicVolumePercent = if (it) {
                        DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
                    } else {
                        DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT
                    }
                },
                onVideoDurationCaptured = { durationSec ->
                    capturedVideoSeconds = durationSec
                },
                onVideoRecorded = { frames, path, durationSec ->
                    capturedFrames = frames
                    capturedVideoPath = path
                    capturedVideoSeconds = durationSec
                    onResetState()
                },
                onFramesCaptured = { frames ->
                    if (!isVideoClipMode) {
                        capturedFrames = frames
                        capturedVideoPath = null
                        onResetState()
                    }
                },
                modifier = Modifier.height(if (isVideoClipMode) 520.dp else 400.dp)
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCard),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isVideoClipMode) {
                        LiveClipPlayer(
                            localVideoFile = capturedVideoPath?.let { File(it) },
                            clipBitmaps = capturedFrames,
                            fallbackBitmap = capturedFrames.firstOrNull(),
                            durationSeconds = capturedVideoSeconds,
                            autoPlay = true,
                            localAudioFile = importedTrack?.localFile,
                            musicVolumePercent = musicVolumePercent,
                            testTagPrefix = "studio_clip_preview_player",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(280.dp)
                        )
                    } else if (capturedFrames.isNotEmpty()) {
                        Image(
                            bitmap = capturedFrames.first().asImageBitmap(),
                            contentDescription = "Live captured preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }

                    if (isVideoClipMode) {
                        val mins = capturedVideoSeconds / 60
                        val secs = capturedVideoSeconds % 60
                        val durationText = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
                        val audioNote = when {
                            capturedVideoPath != null && capturedVideoHasAudio -> "MP4 + Mic audio ready"
                            capturedVideoPath != null -> "MP4 WITHOUT audio — check Microphone permission"
                            else -> "motion keyframes ready"
                        }
                        Text(
                            text = "Recorded $durationText live clip ($audioNote • ${capturedFrames.size} keyframes for AI check).",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (capturedVideoPath != null && !capturedVideoHasAudio) {
                                MaterialTheme.colorScheme.error
                            } else {
                                PgpBadgeYellow
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            capturedFrames = emptyList()
                            capturedVideoPath = null
                            capturedVideoSeconds = 0
                            onResetState()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Retake Live Media", color = StudioOnSurface)
                    }
                }
            }
        }

        ImportMusicPickerCard(
            isVideoClipMode = isVideoClipMode,
            importedTrack = importedTrack,
            customTitle = musicTitle,
            customArtist = musicArtist,
            volumePercent = musicVolumePercent,
            onTrackImported = { track ->
                importedTrack = track
                if (track == null) {
                    musicTitle = ""
                    musicArtist = ""
                }
            },
            onCustomTitleChange = { musicTitle = it },
            onCustomArtistChange = { musicArtist = it },
            onVolumePercentChange = { musicVolumePercent = it },
            onError = { musicNote = it }
        )

        if (musicNote != null) {
            Text(
                text = musicNote!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (isVideoClipMode) {
            Surface(
                color = StudioCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = PgpBadgeYellow,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Creator Specialty Badge (5 Matching Clips)",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioOnSurface
                            )
                            Text(
                                text = "Publish 5 AI-verified matching clips to unlock Comedian, Vlogger, Dancer, Singer, or Storyteller badge. Equal-opportunity feed stays identical for all.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA9BDD0)
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedSpecialty == null,
                            onClick = { selectedSpecialty = null },
                            label = { Text("Auto-Detect") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PgpBadgeYellow,
                                selectedLabelColor = PgpBadgeInk,
                                labelColor = StudioOnSurface
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("specialty_chip_auto")
                        )
                        CreatorSpecialty.entries.forEach { specialty ->
                            val count = profile.specialtyCounts[specialty.firestoreValue] ?: 0
                            FilterChip(
                                selected = selectedSpecialty == specialty,
                                onClick = { selectedSpecialty = specialty },
                                label = { Text("${specialty.label} ($count/5)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PgpBadgeYellow,
                                    selectedLabelColor = PgpBadgeInk,
                                    labelColor = StudioOnSurface
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("specialty_chip_${specialty.firestoreValue.lowercase()}")
                            )
                        }
                    }
                }
            }

            Surface(
                color = StudioCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = null,
                            tint = PgpBadgeYellow
                        )
                        Column {
                            Text(
                                text = "Group Video Rule (≥ 30%)",
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioOnSurface
                            )
                            Text(
                                text = "Pass clip as long as your verified face appears for 30%+ of frames.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA9BDD0)
                            )
                        }
                    }
                    Switch(
                        checked = groupVideoRuleEnabled,
                        onCheckedChange = { groupVideoRuleEnabled = it },
                        modifier = Modifier.testTag("group_video_rule_switch")
                    )
                }
            }
        }

        if (isEmulator) {
            Surface(
                color = StudioCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Emulator Virtual Camera Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioOnSurface
                        )
                        Text(
                            text = "Allows posting from the Android Emulator synthetic scene while keeping AI safety checks active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFA9BDD0)
                        )
                    }
                    Switch(
                        checked = emulatorPreviewMode,
                        onCheckedChange = { emulatorPreviewMode = it },
                        modifier = Modifier.testTag("studio_emulator_preview_switch")
                    )
                }
            }
        }

        Surface(
            color = StudioCard,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = if (includeLocationTag && hasLocationPermission) Color(0xFF4ADE80) else PgpBadgeYellow
                    )
                    Column {
                        Text(
                            text = "Botswana Safety Location Tag",
                            style = MaterialTheme.typography.titleSmall,
                            color = StudioOnSurface
                        )
                        Text(
                            text = if (hasLocationPermission) {
                                "Shares your area on posts & logs private safety check-in (anti-trafficking & missing persons)."
                            } else {
                                "Tap to allow foreground location for Botswana safety check-ins & area tags."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFA9BDD0)
                        )
                    }
                }
                Switch(
                    checked = includeLocationTag && hasLocationPermission,
                    onCheckedChange = { enabled ->
                        if (enabled && !hasLocationPermission) {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else {
                            includeLocationTag = enabled
                        }
                    },
                    modifier = Modifier.testTag("studio_safety_location_switch")
                )
            }
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { if (it.length <= 400) caption = it },
            label = { Text("Write a caption for ${profile.city}...", color = Color(0xFFA9BDD0)) },
            maxLines = 3,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = StudioOnSurface,
                unfocusedTextColor = StudioOnSurface,
                focusedBorderColor = PgpBadgeYellow,
                unfocusedBorderColor = Color(0xFF344A5E),
                cursorColor = PgpBadgeYellow
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("post_caption_input")
        )

        Button(
            onClick = {
                if (capturedFrames.isNotEmpty() && caption.isNotBlank() && !isFetchingLocation) {
                    ImportedMusicPlayerController.stop()
                    scope.launch {
                        val location = if (includeLocationTag && hasLocationPermission) {
                            isFetchingLocation = true
                            try {
                                SafetyLocationHelper.getCurrentForegroundLocation(context, profile.city)
                            } finally {
                                isFetchingLocation = false
                            }
                        } else {
                            null
                        }
                        val activeTrack = importedTrack
                        val resolvedTitle = musicTitle.trim()
                            .ifBlank { activeTrack?.title.orEmpty() }
                            .takeIf { it.isNotBlank() }
                        val resolvedArtist = musicArtist.trim()
                            .ifBlank { activeTrack?.artist.orEmpty() }
                            .takeIf { it.isNotBlank() }

                        onModerateAndPublish(
                            caption.trim(),
                            if (isVideoClipMode) MediaType.VIDEO_CLIP else MediaType.PHOTO,
                            groupVideoRuleEnabled && isVideoClipMode,
                            capturedFrames,
                            emulatorPreviewMode,
                            location,
                            if (isVideoClipMode) selectedSpecialty else null,
                            if (isVideoClipMode) capturedVideoSeconds else 0,
                            if (isVideoClipMode) capturedVideoPath else null,
                            SelectedMusicAttachment(
                                localFilePath = activeTrack?.localFile?.absolutePath,
                                title = resolvedTitle,
                                artist = resolvedArtist,
                                mimeType = activeTrack?.mimeType,
                                fileExt = activeTrack?.fileExt,
                                volumePercent = musicVolumePercent
                            )
                        )
                    }
                }
            },
            enabled = capturedFrames.isNotEmpty() &&
                caption.isNotBlank() &&
                !isFetchingLocation &&
                publishState !is PostPublishState.Moderating,
            colors = ButtonDefaults.buttonColors(
                containerColor = PgpBadgeYellow,
                contentColor = PgpBadgeInk
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("moderate_and_publish_button")
        ) {
            if (isFetchingLocation || publishState is PostPublishState.Moderating) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = PgpBadgeInk)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (isFetchingLocation) "Reading Safety Location..." else "Checking Safety & Face Match...",
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run AI Face-Match & Publish", fontWeight = FontWeight.Bold)
            }
        }

        when (publishState) {
            is PostPublishState.Rejected -> {
                val isFaceMismatch = !publishState.outcome.faceMatchPassed
                val safetyStatus = if (publishState.outcome.safetyPassed) "Passed" else "Violation"
                val spoofStatus = if (publishState.outcome.antiSpoofPassed) "Passed" else "Screen/Spoof"
                val faceStatus = if (publishState.outcome.faceMatchPassed) {
                    "Match ${publishState.outcome.facePresencePercent}%"
                } else {
                    "Mismatch (${publishState.outcome.facePresencePercent}%)"
                }
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_rejected_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isFaceMismatch) {
                                    "Face Does Not Match — Content Deleted"
                                } else {
                                    "Policy Violation — Content Deleted"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Checks • Safety: $safetyStatus • Anti-Spoof: $spoofStatus • Face: $faceStatus",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = publishState.outcome.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (caption.isNotBlank()) {
                            Text(
                                text = "Caption checked: \"${caption.trim().take(160)}\"",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
            is PostPublishState.Error -> {
                if (publishState.isAppCheckError) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppCheckStatusBanner(
                            healthState = appCheckHealthState,
                            fallbackMessage = null,
                            onOpenSetupSheet = { showAppCheckSheet = true },
                            onTestConnection = onTestAppCheckConnection
                        )
                        OutlinedButton(
                            onClick = onOpenHelp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("studio_open_help_button")
                        ) {
                            Text("Open Help & Offline Guides", color = StudioOnSurface)
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = publishState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            is PostPublishState.Published -> {
                Surface(
                    color = VerifiedEmerald.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80))
                            Spacer(Modifier.width(8.dp))
                            val usedOnDevice = publishState.outcome.reason.contains("On-Device", ignoreCase = true)
                            val catSpec = CreatorSpecialty.fromFirestoreValue(publishState.outcome.detectedCategory)
                            val catNote = if (publishState.outcome.categoryMatchesClip && catSpec != null) {
                                " • ${catSpec.label}"
                            } else ""
                            Text(
                                text = if (usedOnDevice) {
                                    "Published (On-Device Face Match)! ${publishState.outcome.facePresencePercent}%$catNote"
                                } else {
                                    "Published! Face Match ${publishState.outcome.facePresencePercent}%$catNote"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                capturedFrames = emptyList()
                                capturedVideoPath = null
                                capturedVideoSeconds = 0
                                importedTrack = null
                                musicTitle = ""
                                musicArtist = ""
                                musicVolumePercent = if (isVideoClipMode) {
                                    DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
                                } else {
                                    DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT
                                }
                                musicNote = null
                                caption = ""
                                onResetState()
                                onPostPublished()
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("View Feed", color = PgpBadgeYellow)
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    if (showAppCheckSheet) {
        AppCheckSetupBottomSheet(
            snapshot = resolvedAppCheckConfig,
            healthState = appCheckHealthState,
            onTestConnection = onTestAppCheckConnection,
            onCopyFeedback = onCopyFeedback,
            onDismiss = { showAppCheckSheet = false }
        )
    }
}
