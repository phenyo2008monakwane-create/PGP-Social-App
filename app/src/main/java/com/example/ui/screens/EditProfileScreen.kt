package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.UserPrivateProfile
import com.example.ui.components.LiveCameraCaptureBox
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.util.BitmapUtils
import com.example.util.DeviceEnvironment
import com.example.viewmodel.DeleteAccountState
import com.example.viewmodel.EditProfileState
import java.util.Locale

private val EDIT_PROFILE_CITIES = listOf(
    "Gaborone",
    "Francistown",
    "Maun",
    "Palapye",
    "Serowe",
    "Molepolole"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    profile: UserPrivateProfile,
    editProfileState: EditProfileState,
    deleteAccountState: DeleteAccountState = DeleteAccountState.Idle,
    onSaveProfile: (
        displayName: String,
        handle: String,
        city: String,
        newPhotoBitmap: Bitmap?,
        removePhoto: Boolean,
        emulatorPreviewMode: Boolean
    ) -> Unit,
    onDeleteAccount: () -> Unit = {},
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDeleting = deleteAccountState is DeleteAccountState.Deleting
    BackHandler(enabled = editProfileState !is EditProfileState.Saving && !isDeleting) {
        onNavigateBack()
    }

    val isEmulator = remember { DeviceEnvironment.isAndroidEmulator() }
    var emulatorPreviewMode by remember(isEmulator) { mutableStateOf(isEmulator) }

    val existingAvatarBitmap = remember(profile.avatarBase64) {
        BitmapUtils.fromBase64DataUri(profile.avatarBase64)
    }

    var displayName by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var handleInput by remember(profile.handle) { mutableStateOf(profile.handle) }
    var cityInput by remember(profile.city) { mutableStateOf(profile.city) }

    var newPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var removePhoto by remember { mutableStateOf(false) }
    var showLiveCamera by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(editProfileState) {
        if (editProfileState is EditProfileState.Saved) {
            onNavigateBack()
        } else if (editProfileState is EditProfileState.Error) {
            // Automatically delete rejected captured profile photo if AI face-match or safety fails.
            newPhotoBitmap = null
        }
    }

    val previewBitmap = when {
        removePhoto -> null
        newPhotoBitmap != null -> newPhotoBitmap
        else -> existingAvatarBitmap
    }
    val isSaving = editProfileState is EditProfileState.Saving || isDeleting

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { if (!isSaving) onNavigateBack() },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("edit_profile_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_to_profile),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.edit_profile_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Surface(
                    color = BotswanaSkyDeep,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = PgpBadgeYellow,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.camera_only_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeYellow,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Profile Picture Hero Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.BottomEnd,
                        modifier = Modifier
                            .size(108.dp)
                            .clickable(enabled = !isSaving) {
                                showLiveCamera = !showLiveCamera
                                localError = null
                            }
                            .testTag("edit_avatar_preview")
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = stringResource(R.string.cd_profile_picture_preview),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(3.dp, PgpBadgeYellow, CircleShape)
                            )
                        } else {
                            Surface(
                                color = BotswanaSkyDeep,
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(3.dp, PgpBadgeYellow, CircleShape)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = displayName.trim().take(1).uppercase().ifBlank { "P" },
                                        style = MaterialTheme.typography.displaySmall,
                                        color = PgpBadgeYellow,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Surface(
                            color = PgpBadgeYellow,
                            shape = CircleShape,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(34.dp)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = null,
                                    tint = PgpBadgeInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (profile.yellowBadge) {
                            "Take a live camera photo. Verified accounts must match your verification face (mismatched photos are deleted)."
                        } else {
                            stringResource(R.string.edit_profile_photo_hint)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                showLiveCamera = !showLiveCamera
                                localError = null
                            },
                            enabled = !isSaving,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BotswanaSkyBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("change_profile_photo_button")
                        ) {
                            Icon(
                                imageVector = if (showLiveCamera) Icons.Filled.Close else Icons.Filled.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    showLiveCamera -> stringResource(R.string.close_camera)
                                    previewBitmap != null -> stringResource(R.string.retake_profile_photo)
                                    else -> stringResource(R.string.take_profile_photo)
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (previewBitmap != null) {
                            OutlinedButton(
                                onClick = {
                                    newPhotoBitmap = null
                                    removePhoto = true
                                    showLiveCamera = false
                                    localError = null
                                },
                                enabled = !isSaving,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("remove_profile_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.remove_photo))
                            }
                        }
                    }
                }
            }

            // Inline Live Camera Studio for Profile Picture
            AnimatedVisibility(visible = showLiveCamera) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiveCameraCaptureBox(
                        title = stringResource(R.string.profile_camera_title),
                        subtitle = stringResource(R.string.profile_camera_subtitle),
                        defaultFrontCamera = true,
                        allowVideoClipMode = false,
                        livenessBurstMode = false,
                        onFramesCaptured = { frames ->
                            frames.firstOrNull()?.let { captured ->
                                newPhotoBitmap = captured
                                removePhoto = false
                                showLiveCamera = false
                                localError = null
                            }
                        },
                        modifier = Modifier.height(360.dp)
                    )

                    if (isEmulator) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.emulator_virtual_camera_mode),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.emulator_virtual_camera_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Switch(
                                    checked = emulatorPreviewMode,
                                    onCheckedChange = { emulatorPreviewMode = it },
                                    modifier = Modifier.testTag("edit_profile_emulator_switch")
                                )
                            }
                        }
                    }
                }
            }

            // Profile Details Form
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.profile_details_heading),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it.take(50) },
                        label = { Text(stringResource(R.string.label_display_name)) },
                        singleLine = true,
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_name_input")
                    )

                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { next ->
                            handleInput = next
                                .lowercase(Locale.US)
                                .filter { it.isLetterOrDigit() || it == '_' }
                                .take(32)
                        },
                        label = { Text(stringResource(R.string.label_username_handle)) },
                        prefix = { Text("@") },
                        singleLine = true,
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_handle_input")
                    )

                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it.take(40) },
                        label = { Text(stringResource(R.string.label_city_village)) },
                        singleLine = true,
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_profile_city_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EDIT_PROFILE_CITIES.forEach { preset ->
                            FilterChip(
                                selected = cityInput.equals(preset, ignoreCase = true),
                                onClick = { if (!isSaving) cityInput = preset },
                                label = { Text(preset) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PgpBadgeYellow,
                                    selectedLabelColor = PgpBadgeInk
                                ),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }
            }

            val displayError = localError ?: (editProfileState as? EditProfileState.Error)?.message
            if (displayError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val cleanName = displayName.trim()
                    val cleanHandle = handleInput.trim().lowercase(Locale.US)
                    val cleanCity = cityInput.trim()
                    localError = when {
                        cleanName.length !in 2..50 -> "Display name must be 2–50 characters."
                        cleanHandle.length !in 2..32 || !Regex("^[a-z0-9_]+$").matches(cleanHandle) ->
                            "Username must be 2–32 letters, numbers, or underscores."
                        cleanCity.length !in 2..40 -> "City or village must be 2–40 characters."
                        else -> null
                    }
                    if (localError == null) {
                        onSaveProfile(
                            cleanName,
                            cleanHandle,
                            cleanCity,
                            newPhotoBitmap,
                            removePhoto,
                            emulatorPreviewMode
                        )
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PgpBadgeYellow,
                    contentColor = PgpBadgeInk
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = PgpBadgeInk,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.saving_profile), fontWeight = FontWeight.Bold)
                } else {
                    Text(stringResource(R.string.save_profile_changes), fontWeight = FontWeight.Bold)
                }
            }

            TextButton(
                onClick = onNavigateBack,
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.cancel))
            }

            Surface(
                color = SafetyCrimson.copy(alpha = 0.08f),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, SafetyCrimson.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.delete_account_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = SafetyCrimson,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Erase your profile, posts, video clips, safety check-ins, and Omang/device locks permanently.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (deleteAccountState is DeleteAccountState.Error) {
                        Text(
                            text = deleteAccountState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = SafetyCrimson
                        )
                    }
                    OutlinedButton(
                        onClick = { showDeleteDialog = true },
                        enabled = !isSaving,
                        border = androidx.compose.foundation.BorderStroke(1.dp, SafetyCrimson),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = SafetyCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("edit_profile_delete_account_button")
                    ) {
                        if (isDeleting) {
                            CircularProgressIndicator(
                                color = SafetyCrimson,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Deleting Account...")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.delete_account_title), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) showDeleteDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = SafetyCrimson
                )
            },
            title = { Text("Delete Account Permanently?") },
            text = {
                Text(
                    text = "This action cannot be undone. All of your posts, video clips, profile details, and single-account locks on PGP Social will be erased forever.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("edit_profile_confirm_delete_account_button")
                ) {
                    Text("Yes, Delete Forever", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Keep Account")
                }
            }
        )
    }
}
