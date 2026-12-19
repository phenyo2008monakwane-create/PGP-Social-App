package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioOnSurface
import com.example.util.DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT
import com.example.util.DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
import com.example.util.ImportedAudioHelper
import com.example.util.ImportedAudioTrack
import com.example.util.ImportedMusicPlayerController
import kotlinx.coroutines.launch
import java.io.File

data class SelectedMusicAttachment(
    val localFilePath: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val mimeType: String? = null,
    val fileExt: String? = null,
    val volumePercent: Int = DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT
)

@Composable
fun ImportMusicPickerCard(
    isVideoClipMode: Boolean,
    importedTrack: ImportedAudioTrack?,
    customTitle: String,
    customArtist: String,
    volumePercent: Int,
    onTrackImported: (ImportedAudioTrack?) -> Unit,
    onCustomTitleChange: (String) -> Unit,
    onCustomArtistChange: (String) -> Unit,
    onVolumePercentChange: (Int) -> Unit,
    onError: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isImporting by remember { mutableStateOf(false) }

    val activePlayingKey by ImportedMusicPlayerController.playingKey.collectAsStateWithLifecycle()
    val progressFraction by ImportedMusicPlayerController.progressFraction.collectAsStateWithLifecycle()
    val positionMs by ImportedMusicPlayerController.positionMs.collectAsStateWithLifecycle()
    val durationMs by ImportedMusicPlayerController.durationMs.collectAsStateWithLifecycle()

    val studioPreviewKey = "studio_imported_audio_${importedTrack?.localFile?.name.orEmpty()}"
    val isPreviewPlaying = importedTrack != null && activePlayingKey == studioPreviewKey

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isImporting = true
        onError(null)
        scope.launch {
            val result = ImportedAudioHelper.importFromUri(context, uri)
            isImporting = false
            result.onSuccess { track ->
                ImportedMusicPlayerController.stop()
                onTrackImported(track)
                onCustomTitleChange(track.title)
                onCustomArtistChange(track.artist)
                onVolumePercentChange(
                    if (isVideoClipMode) DEFAULT_VIDEO_MUSIC_VOLUME_PERCENT else DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT
                )
            }.onFailure { err ->
                onError(err.localizedMessage ?: "Could not import selected audio file.")
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            ImportedMusicPlayerController.stopIfKey(studioPreviewKey)
        }
    }

    LaunchedEffect(volumePercent, isPreviewPlaying) {
        if (isPreviewPlaying) {
            ImportedMusicPlayerController.setVolumeIfKey(studioPreviewKey, volumePercent)
        }
    }

    Surface(
        color = StudioCard,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_import_music_card")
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
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = null,
                    tint = PgpBadgeYellow,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Import Music from Device",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioOnSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isVideoClipMode) {
                            "Choose an MP3, M4A, or WAV file (max 12 MB). It plays along with your video while preserving your exact recorded audio."
                        } else {
                            "Upload any song from your phone (max 12 MB) to play along with your Live Photo."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA9BDD0)
                    )
                }
            }

            if (importedTrack == null) {
                Button(
                    onClick = {
                        if (!isImporting) {
                            audioPickerLauncher.launch(arrayOf("audio/*"))
                        }
                    },
                    enabled = !isImporting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PgpBadgeYellow,
                        contentColor = PgpBadgeInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("import_music_from_device_button")
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            color = PgpBadgeInk,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Importing audio...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Import Music from Device", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Surface(
                    color = BotswanaSkyDeep.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, PgpBadgeYellow.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("imported_music_selected_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    ImportedMusicPlayerController.togglePlayFile(
                                        key = studioPreviewKey,
                                        file = importedTrack.localFile,
                                        context = context,
                                        volumePercent = volumePercent,
                                        loop = true,
                                        onError = { msg -> onError(msg) }
                                    )
                                },
                                modifier = Modifier.testTag("studio_imported_music_preview_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isPreviewPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPreviewPlaying) "Pause imported music" else "Play imported music",
                                    tint = PgpBadgeYellow
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = customTitle.ifBlank { importedTrack.title },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(customArtist.ifBlank { importedTrack.artist })
                                        if (importedTrack.durationMs > 0L) {
                                            append(" • ")
                                            append(ImportedAudioHelper.formatDurationMs(importedTrack.durationMs))
                                        }
                                        append(" • ")
                                        append(ImportedAudioHelper.formatFileSize(importedTrack.sizeBytes))
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PgpBadgeYellow,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = {
                                    ImportedMusicPlayerController.stopIfKey(studioPreviewKey)
                                    onTrackImported(null)
                                    onCustomTitleChange("")
                                    onCustomArtistChange("")
                                    onError(null)
                                },
                                modifier = Modifier.testTag("studio_remove_imported_music_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove imported music",
                                    tint = SafetyCrimson
                                )
                            }
                        }

                        if (isPreviewPlaying) {
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                color = PgpBadgeYellow,
                                trackColor = Color.White.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                            )
                            Text(
                                text = "${ImportedAudioHelper.formatDurationMs(positionMs.toLong())} / ${ImportedAudioHelper.formatDurationMs(durationMs.toLong().coerceAtLeast(importedTrack.durationMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD6E3EE)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = PgpBadgeYellow,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Music Vol: $volumePercent%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            Slider(
                                value = volumePercent.toFloat(),
                                onValueChange = { onVolumePercentChange(it.toInt().coerceIn(5, 100)) },
                                valueRange = 5f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = PgpBadgeYellow,
                                    activeTrackColor = PgpBadgeYellow
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("studio_music_volume_slider")
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { onCustomTitleChange(it.take(120)) },
                        label = { Text("Track Title", color = Color(0xFFA9BDD0)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = StudioOnSurface,
                            unfocusedTextColor = StudioOnSurface,
                            focusedBorderColor = PgpBadgeYellow,
                            unfocusedBorderColor = Color(0xFF344A5E),
                            cursorColor = PgpBadgeYellow
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_title_input")
                    )
                    OutlinedTextField(
                        value = customArtist,
                        onValueChange = { onCustomArtistChange(it.take(100)) },
                        label = { Text("Artist", color = Color(0xFFA9BDD0)) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = StudioOnSurface,
                            unfocusedTextColor = StudioOnSurface,
                            focusedBorderColor = PgpBadgeYellow,
                            unfocusedBorderColor = Color(0xFF344A5E),
                            cursorColor = PgpBadgeYellow
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_artist_input")
                    )
                }

                OutlinedButton(
                    onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                    enabled = !isImporting,
                    border = BorderStroke(1.dp, PgpBadgeYellow.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("replace_imported_music_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        tint = PgpBadgeYellow,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Choose Different Audio File", color = Color.White)
                }
            }
        }
    }
}

@Composable
fun PostMusicBar(
    postId: String,
    musicTrackTitle: String?,
    musicArtist: String?,
    audioChunkCount: Int = 0,
    audioFileExt: String? = null,
    musicVolumePercent: Int = DEFAULT_PHOTO_MUSIC_VOLUME_PERCENT,
    localAudioFile: File? = null,
    isSyncedWithVideo: Boolean = false,
    isVideoPlaying: Boolean = false,
    onToggleVideoPlayback: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val hasUploadedAudio = localAudioFile != null || audioChunkCount > 0
    if (!hasUploadedAudio && musicTrackTitle.isNullOrBlank()) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val playbackKey = "post_audio_$postId"

    var resolvedAudioFile by remember(postId, localAudioFile?.absolutePath, audioChunkCount) {
        mutableStateOf(localAudioFile?.takeIf { it.exists() && it.length() > 256L })
    }
    var isLoadingAudio by remember(postId, audioChunkCount) { mutableStateOf(false) }
    var audioError by remember(postId) { mutableStateOf<String?>(null) }

    val activePlayingKey by ImportedMusicPlayerController.playingKey.collectAsStateWithLifecycle()
    val progressFraction by ImportedMusicPlayerController.progressFraction.collectAsStateWithLifecycle()
    val isStandalonePlaying = activePlayingKey == playbackKey
    val isPlaying = if (isSyncedWithVideo) isVideoPlaying else isStandalonePlaying

    DisposableEffect(postId) {
        onDispose {
            ImportedMusicPlayerController.stopIfKey(playbackKey)
        }
    }

    val displayTitle = musicTrackTitle?.takeIf { it.isNotBlank() } ?: "Imported Music"
    val displayArtist = musicArtist?.takeIf { it.isNotBlank() } ?: "Device Audio"

    Surface(
        color = if (isPlaying) BotswanaSkyDeep else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) PgpBadgeYellow else BotswanaSkyBlue.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("post_music_bar_$postId")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasUploadedAudio || isSyncedWithVideo) {
                    IconButton(
                        onClick = {
                            if (isSyncedWithVideo && onToggleVideoPlayback != null) {
                                onToggleVideoPlayback()
                                return@IconButton
                            }
                            audioError = null
                            val readyFile = resolvedAudioFile
                            if (readyFile != null && readyFile.exists()) {
                                ImportedMusicPlayerController.togglePlayFile(
                                    key = playbackKey,
                                    file = readyFile,
                                    context = context,
                                    volumePercent = musicVolumePercent,
                                    loop = true,
                                    onError = { msg -> audioError = msg }
                                )
                            } else if (!isLoadingAudio) {
                                isLoadingAudio = true
                                scope.launch {
                                    val fetched = ImportedAudioHelper.loadRemotePostAudio(
                                        context = context,
                                        postId = postId,
                                        audioChunkCount = audioChunkCount,
                                        fileExt = audioFileExt
                                    )
                                    isLoadingAudio = false
                                    if (fetched != null) {
                                        resolvedAudioFile = fetched
                                        ImportedMusicPlayerController.playFile(
                                            key = playbackKey,
                                            file = fetched,
                                            context = context,
                                            volumePercent = musicVolumePercent,
                                            loop = true,
                                            onError = { msg -> audioError = msg }
                                        )
                                    } else {
                                        audioError = "Audio track still uploading or unavailable."
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("post_music_toggle_$postId")
                    ) {
                        when {
                            isLoadingAudio -> CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = BotswanaSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            isPlaying -> Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = "Pause music",
                                tint = PgpBadgeYellow
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play music",
                                tint = BotswanaSkyBlue
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = BotswanaSkyBlue,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isPlaying) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = audioError ?: buildString {
                            append(displayArtist)
                            when {
                                isSyncedWithVideo && isPlaying -> append(" • Playing along with video")
                                isSyncedWithVideo -> append(" • Plays along when video starts")
                                isPlaying -> append(" • Playing imported audio")
                                hasUploadedAudio -> append(" • Tap play to listen")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            audioError != null -> SafetyCrimson
                            isPlaying -> PgpBadgeYellow
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isStandalonePlaying && !isSyncedWithVideo) {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = PgpBadgeYellow,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}
