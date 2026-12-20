package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CreatorSpecialty
import com.example.model.FollowConnection
import com.example.model.MediaType
import com.example.model.SafetyAlert
import com.example.model.SafetyAlertType
import com.example.model.SocialPost
import com.example.model.SponsoredAdItem
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.ui.components.LiveClipPlayer
import com.example.ui.components.PostMusicBar
import com.example.ui.components.ProfileIdentityBadges
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.util.BitmapUtils
import com.example.util.IdentityLockHelper

@Composable
fun FeedScreen(
    myProfile: UserPrivateProfile,
    postsState: UiState<List<SocialPost>>,
    follows: List<FollowConnection>,
    sponsoredAds: List<SponsoredAdItem>,
    onTrackImpression: (SocialPost) -> Unit,
    onLikePost: (SocialPost) -> Unit,
    onFollowAndChat: (SocialPost) -> Unit,
    onBlockAndReport: (
        targetId: String,
        targetName: String,
        postId: String?,
        category: String,
        details: String,
        creatorHandle: String?,
        contentType: String?,
        textPreview: String?,
        mediaFrameBase64: String?
    ) -> Unit,
    onHideOwnPost: (String) -> Unit,
    onOpenCapture: () -> Unit,
    onOpenVerification: () -> Unit = {},
    isCeo: Boolean = false,
    safetyAlerts: List<SafetyAlert> = emptyList(),
    onOpenSafetyHub: () -> Unit = {},
    onOpenAnalytics: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val followedIds = remember(follows) { follows.map { it.targetId }.toSet() }
    val activeMissingAlerts = remember(safetyAlerts) {
        safetyAlerts.filter {
            it.alertType == SafetyAlertType.MISSING_PERSON.firestoreValue && it.status == "ACTIVE"
        }
    }
    var reportTargetPost by remember { mutableStateOf<SocialPost?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        // Equal-Opportunity Algorithm Header
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Equal-Opportunity Discovery",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Round-robin rotation • Every live post gets 100 baseline views",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onOpenAnalytics,
                            modifier = Modifier.testTag("feed_open_analytics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Analytics,
                                contentDescription = "Open Creator Analytics",
                                tint = BotswanaSkyBlue
                            )
                        }
                        Surface(
                            onClick = onOpenHelp,
                            color = PgpBadgeYellow,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("feed_open_help_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SupportAgent,
                                    contentDescription = "Open Help & Gemini AI",
                                    tint = PgpBadgeInk,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Help AI",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PgpBadgeInk,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = PgpBadgeYellow,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "P0.50 / Verified Like",
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeInk,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = "Tap Help AI for 24/7 Gemini support & guides",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (!myProfile.yellowBadge) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = null,
                        tint = PgpBadgeYellow,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Browse Mode: Verify Omang to post & earn paid likes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onOpenVerification,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("feed_verify_now_button")
                    ) {
                        Text("Verify", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (activeMissingAlerts.isNotEmpty()) {
            val latestAlert = activeMissingAlerts.first()
            Surface(
                color = SafetyCrimson.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("feed_missing_person_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ReportProblem,
                        contentDescription = null,
                        tint = SafetyCrimson,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Botswana Missing Person (${activeMissingAlerts.size}): ${latestAlert.subjectName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = SafetyCrimson
                        )
                        Text(
                            text = "${latestAlert.locality} • ${latestAlert.contactHint ?: "Police 999 / Childline 116"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSafetyHub,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Safety Hub")
                    }
                }
            }
        }

        when (postsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = postsState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            is UiState.Success -> {
                val posts = postsState.data
                if (posts.isEmpty()) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            EmptyFeedCard(onOpenCapture = onOpenCapture)
                        }
                        if (sponsoredAds.isNotEmpty()) {
                            item {
                                SponsoredAdCard(ad = sponsoredAds.first())
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.testTag("feed_lazy_column")
                    ) {
                        itemsIndexed(posts, key = { _, post -> post.id }) { index, post ->
                            LaunchedEffect(post.id) {
                                onTrackImpression(post)
                            }
                            val isSelf = post.creatorId == myProfile.userId
                            val renderedPost = if (isSelf) {
                                post.copy(
                                    creatorName = myProfile.displayName,
                                    creatorHandle = myProfile.handle,
                                    ceoBadge = post.ceoBadge || myProfile.ceoBadge || isCeo,
                                    creatorSpecialtyBadge = myProfile.specialtyBadge ?: post.creatorSpecialtyBadge,
                                    creatorAvatarBase64 = myProfile.avatarBase64,
                                    city = myProfile.city
                                )
                            } else {
                                post
                            }
                            SocialPostCard(
                                post = renderedPost,
                                isSelf = isSelf,
                                isFollowing = post.creatorId in followedIds,
                                onLike = { onLikePost(post) },
                                onFollowAndChat = { onFollowAndChat(post) },
                                onBlockAndReport = { reportTargetPost = post },
                                onHideOwnPost = { onHideOwnPost(post.id) }
                            )
                            if (index == 0 && sponsoredAds.isNotEmpty()) {
                                Spacer(Modifier.height(16.dp))
                                SponsoredAdCard(ad = sponsoredAds[0])
                            } else if (index == 2 && sponsoredAds.size > 1) {
                                Spacer(Modifier.height(16.dp))
                                SponsoredAdCard(ad = sponsoredAds[1])
                            }
                        }
                    }
                }
            }
        }
    }

    reportTargetPost?.let { target ->
        BlockAndReportDialog(
            targetName = target.creatorName,
            onDismiss = { reportTargetPost = null },
            onConfirm = { category, details ->
                onBlockAndReport(
                    target.creatorId,
                    target.creatorName,
                    target.id,
                    category,
                    details,
                    target.creatorHandle,
                    if (target.mediaType == MediaType.VIDEO_CLIP.name) "POST_VIDEO" else "POST_PHOTO",
                    target.caption,
                    target.mediaFrameBase64
                )
                reportTargetPost = null
            }
        )
    }
}

@Composable
private fun EmptyFeedCard(onOpenCapture: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoCamera,
                contentDescription = null,
                tint = BotswanaSkyBlue,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = "Be First in Today's Fair Queue",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Every live camera photo or video clip enters the round-robin queue to earn 100 baseline views and verified Pula likes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onOpenCapture,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_feed_capture_button")
            ) {
                Text("Open Live Camera")
            }
        }
    }
}

@Composable
private fun SocialPostCard(
    post: SocialPost,
    isSelf: Boolean,
    isFollowing: Boolean,
    onLike: () -> Unit,
    onFollowAndChat: () -> Unit,
    onBlockAndReport: () -> Unit,
    onHideOwnPost: () -> Unit
) {
    val context = LocalContext.current
    val postBitmap = remember(post.mediaFrameBase64) {
        BitmapUtils.fromBase64DataUri(post.mediaFrameBase64)
    }
    val avatarBitmap = remember(post.creatorAvatarBase64) {
        BitmapUtils.fromBase64DataUri(post.creatorAvatarBase64)
    }
    var localClipFile by remember(post.id, post.mediaType) {
        mutableStateOf(
            if (post.mediaType == MediaType.VIDEO_CLIP.name) {
                IdentityLockHelper.getLocalClipFile(context, post.id)
            } else {
                null
            }
        )
    }
    var localAudioFile by remember(post.id) {
        mutableStateOf(IdentityLockHelper.getLocalAudioFile(context, post.id))
    }
    LaunchedEffect(post.id, post.mediaType, post.audioChunkCount) {
        val needsClip = post.mediaType == MediaType.VIDEO_CLIP.name && localClipFile == null
        val needsAudio = post.audioChunkCount > 0 && localAudioFile == null
        if (!needsClip && !needsAudio) return@LaunchedEffect
        for (attempt in 0 until 5) {
            if (post.mediaType == MediaType.VIDEO_CLIP.name && localClipFile == null) {
                IdentityLockHelper.getLocalClipFile(context, post.id)?.let { localClipFile = it }
            }
            if (localAudioFile == null) {
                IdentityLockHelper.getLocalAudioFile(context, post.id)?.let { localAudioFile = it }
            }
            val clipReady = post.mediaType != MediaType.VIDEO_CLIP.name || localClipFile != null
            val audioReady = post.audioChunkCount == 0 || localAudioFile != null
            if (clipReady && audioReady) break
            kotlinx.coroutines.delay(300L)
        }
    }
    val hasImportedAudio = localAudioFile != null || post.audioChunkCount > 0
    var isVideoPlaying by remember(post.id) { mutableStateOf(false) }
    var videoToggleRequest by remember(post.id) { mutableIntStateOf(0) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Creator Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap.asImageBitmap(),
                        contentDescription = "${post.creatorName} avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = post.creatorName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = post.creatorName,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        ProfileIdentityBadges(
                            yellowBadge = post.creatorBadge,
                            ceoBadge = post.ceoBadge,
                            specialtyBadge = post.creatorSpecialtyBadge,
                            badgeSize = 18.dp
                        )
                    }
                    Text(
                        text = "@${post.creatorHandle} • ${post.city}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!post.locationArea.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Post area",
                                tint = BotswanaSkyBlue,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = post.locationArea,
                                style = MaterialTheme.typography.labelSmall,
                                color = BotswanaSkyBlue
                            )
                        }
                    }
                }

                if (!isSelf) {
                    IconButton(
                        onClick = onBlockAndReport,
                        modifier = Modifier.testTag("post_block_report_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Block and report ${post.creatorName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    TextButton(
                        onClick = onHideOwnPost,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Hide")
                    }
                }
            }

            // Live Captured Media
            if (post.mediaType == MediaType.VIDEO_CLIP.name) {
                val clipSpecialty = CreatorSpecialty.fromFirestoreValue(post.clipCategory)
                LiveClipPlayer(
                    postId = post.id,
                    localVideoFile = localClipFile,
                    videoClipBase64 = post.videoClipBase64,
                    videoChunkCount = post.videoChunkCount,
                    clipFramesBase64 = post.clipFramesBase64,
                    fallbackBitmap = postBitmap,
                    durationSeconds = post.durationSeconds,
                    localAudioFile = localAudioFile,
                    audioChunkCount = post.audioChunkCount,
                    audioFileExt = post.audioFileExt,
                    musicVolumePercent = post.musicVolumePercent,
                    externalPlayRequest = videoToggleRequest,
                    onPlayingStateChanged = { isVideoPlaying = it },
                    testTagPrefix = "feed_clip_player_${post.id}",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    topStartOverlay = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "LIVE CLIP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PgpBadgeYellow,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (clipSpecialty != null) {
                                Surface(
                                    color = BotswanaSkyDeep.copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = clipSpecialty.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                color = VerifiedEmerald.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    if (post.groupVideoRuleEnabled) {
                                        Icon(
                                            imageVector = Icons.Filled.Group,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = "Face Match ${post.faceMatchScore}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                )
            } else if (postBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    Image(
                        bitmap = postBitmap.asImageBitmap(),
                        contentDescription = post.caption,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "LIVE CAM",
                                style = MaterialTheme.typography.labelSmall,
                                color = PgpBadgeYellow,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            color = VerifiedEmerald.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                if (post.groupVideoRuleEnabled) {
                                    Icon(
                                        imageVector = Icons.Filled.Group,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = "Face Match ${post.faceMatchScore}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = post.caption,
                style = MaterialTheme.typography.bodyLarge
            )

            PostMusicBar(
                postId = post.id,
                musicTrackTitle = post.musicTrackTitle,
                musicArtist = post.musicArtist,
                audioChunkCount = post.audioChunkCount,
                audioFileExt = post.audioFileExt,
                musicVolumePercent = post.musicVolumePercent,
                localAudioFile = localAudioFile,
                isSyncedWithVideo = post.mediaType == MediaType.VIDEO_CLIP.name && hasImportedAudio,
                isVideoPlaying = isVideoPlaying,
                onToggleVideoPlayback = { videoToggleRequest++ }
            )

            // Fair Impression Rotation Progress
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val progress = (post.viewCount.toFloat() / post.baselineTarget.coerceAtLeast(1)).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = null,
                            tint = BotswanaSkyBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${post.viewCount} / ${post.baselineTarget} fair baseline views",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = if (post.viewCount < post.baselineTarget) "Priority Queue" else "Organic",
                        style = MaterialTheme.typography.labelSmall,
                        color = BotswanaSkyBlue
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    color = BotswanaSkyBlue,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            // Action Bar: Verified Like + Permanent Follow
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onLike,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("like_post_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "Verified like",
                        tint = Color(0xFFE11D48),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("${post.verifiedLikeCount} Verified")
                }

                if (!isSelf) {
                    Button(
                        onClick = onFollowAndChat,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFollowing) VerifiedEmerald else BotswanaSkyBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("follow_post_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (isFollowing) Icons.Filled.Check else Icons.Filled.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFollowing) "Connected ✓" else "Follow + Chat")
                    }
                }
            }
        }
    }
}

@Composable
private fun SponsoredAdCard(ad: SponsoredAdItem) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PgpBadgeYellow.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ad.businessName,
                    style = MaterialTheme.typography.titleSmall
                )
                Surface(
                    color = PgpBadgeYellow,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = ad.ctaLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = PgpBadgeInk,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Image(
                painter = painterResource(id = R.drawable.ad_gaborone_roastery_1797486846319),
                contentDescription = ad.headline,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(145.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Text(text = ad.headline, style = MaterialTheme.typography.titleMedium)
            Text(
                text = ad.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "★ ${ad.poolContributionNote}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun BlockAndReportDialog(
    targetName: String,
    onDismiss: () -> Unit,
    onConfirm: (category: String, details: String) -> Unit
) {
    val categories = listOf(
        "Harassment / Stalking",
        "Catfish / Screen Spoof",
        "NSFW / Safety Violation",
        "Like-Farm / Spam"
    )
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.Block,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("Block & Report $targetName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Blocking immediately severs chat, hides their posts, and logs a moderation report.",
                    style = MaterialTheme.typography.bodySmall
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) },
                        modifier = Modifier.height(48.dp)
                    )
                }
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Additional details (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedCategory, details) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("confirm_block_report_button")
            ) {
                Text("Block & Report")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
