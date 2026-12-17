package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MediaType
import com.example.model.UserPrivateProfile
import com.example.ui.components.LiveCameraCaptureBox
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioOnSurface
import com.example.ui.theme.VerifiedEmerald
import com.example.util.DeviceEnvironment
import com.example.viewmodel.PostPublishState

@Composable
fun CameraStudioScreen(
    profile: UserPrivateProfile,
    publishState: PostPublishState,
    onModerateAndPublish: (
        caption: String,
        mediaType: MediaType,
        groupVideoRuleEnabled: Boolean,
        frames: List<Bitmap>,
        emulatorPreviewMode: Boolean
    ) -> Unit,
    onResetState: () -> Unit,
    onPostPublished: () -> Unit,
    onOpenVerification: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isEmulator = remember { DeviceEnvironment.isAndroidEmulator() }
    var emulatorPreviewMode by remember(isEmulator) { mutableStateOf(isEmulator) }
    var isVideoClipMode by remember { mutableStateOf(false) }
    var groupVideoRuleEnabled by remember { mutableStateOf(false) }
    var capturedFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var caption by remember { mutableStateOf("") }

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
                        text = "Gallery & storage pickers disabled at OS permission level. Anti-moiré & face-match active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA9BDD0)
                    )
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

        if (capturedFrames.isEmpty()) {
            LiveCameraCaptureBox(
                title = if (isVideoClipMode) "3s Video Clip" else "Live Moment",
                subtitle = "Keep your verified face visible (${if (groupVideoRuleEnabled && isVideoClipMode) "30%+ group rule" else "primary face match"})",
                defaultFrontCamera = true,
                allowVideoClipMode = true,
                isVideoClipMode = isVideoClipMode,
                onToggleVideoClipMode = { isVideoClipMode = it },
                onFramesCaptured = { frames ->
                    capturedFrames = frames
                    onResetState()
                },
                modifier = Modifier.height(400.dp)
            )
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = StudioCard),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Image(
                        bitmap = capturedFrames.first().asImageBitmap(),
                        contentDescription = "Live captured preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    if (capturedFrames.size > 1) {
                        Text(
                            text = "${capturedFrames.size} sequential live video frames captured for AI face-match.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PgpBadgeYellow
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            capturedFrames = emptyList()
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

        if (isVideoClipMode) {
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
                if (capturedFrames.isNotEmpty() && caption.isNotBlank()) {
                    onModerateAndPublish(
                        caption.trim(),
                        if (isVideoClipMode) MediaType.VIDEO_CLIP else MediaType.PHOTO,
                        groupVideoRuleEnabled && isVideoClipMode,
                        capturedFrames,
                        emulatorPreviewMode
                    )
                }
            },
            enabled = capturedFrames.isNotEmpty() && caption.isNotBlank() && publishState !is PostPublishState.Moderating,
            colors = ButtonDefaults.buttonColors(
                containerColor = PgpBadgeYellow,
                contentColor = PgpBadgeInk
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("moderate_and_publish_button")
        ) {
            if (publishState is PostPublishState.Moderating) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = PgpBadgeInk)
                Spacer(Modifier.width(10.dp))
                Text("Checking Safety & Face Match...", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run AI Face-Match & Publish", fontWeight = FontWeight.Bold)
            }
        }

        when (publishState) {
            is PostPublishState.Rejected -> {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Blocked by Automated Moderation (${publishState.outcome.facePresencePercent}% face match)",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(publishState.outcome.reason, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            is PostPublishState.Error -> {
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
                            Text(
                                text = "Published! Face Match ${publishState.outcome.facePresencePercent}%",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                capturedFrames = emptyList()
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
}
