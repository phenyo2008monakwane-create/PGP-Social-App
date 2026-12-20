package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AdminAlert
import com.example.model.AppReleaseConfig
import com.example.model.CreatorPublicProfile
import com.example.model.MediaType
import com.example.model.SafetyAlert
import com.example.model.SafetyAlertType
import com.example.model.SafetyCheckIn
import com.example.model.SocialPost
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.model.UserReport
import com.example.ui.components.BotswanaSafetyShieldCard
import com.example.ui.components.CeoAdminAlertsSection
import com.example.ui.components.CeoAppReleasePublisherCard
import com.example.ui.components.CeoSafetyDeskSection
import com.example.ui.components.LiveClipPlayer
import com.example.ui.components.ProfileIdentityBadges
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.util.BitmapUtils
import com.example.util.CapturedSafetyLocation
import com.example.util.ReportNotificationHelper
import java.text.SimpleDateFormat
import java.util.Locale

private data class InspectedViolationContent(
    val title: String,
    val creatorLine: String,
    val captionOrExcerpt: String,
    val reportReason: String? = null,
    val reportId: String? = null,
    val post: SocialPost? = null,
    val fallbackImageBase64: String? = null
)

@Composable
fun ReportsAndSafetyLandingScreen(
    profile: UserPrivateProfile,
    isCeo: Boolean,
    ceoReportsState: UiState<List<UserReport>>,
    mySubmittedReportsState: UiState<List<UserReport>>,
    ceoCreatorsState: UiState<List<CreatorPublicProfile>>,
    ceoPostsMap: Map<String, SocialPost>,
    mySafetyCheckIn: SafetyCheckIn?,
    safetyAlerts: List<SafetyAlert>,
    safetyAlertsState: UiState<List<SafetyAlert>>,
    ceoSafetyCheckInsState: UiState<List<SafetyCheckIn>>,
    onRemoveReportedPost: (postId: String, reportId: String) -> Unit,
    onHideReportedPost: (postId: String, reportId: String) -> Unit,
    onDismissReport: (reportId: String) -> Unit,
    onRecordSafetyCheckIn: (CapturedSafetyLocation?, Boolean, String, String?) -> Unit,
    onSubmitSafetyAlert: (SafetyAlertType, String, String, String, Double, Double, String, String?) -> Unit,
    onResolveSafetyAlert: (String) -> Unit,
    adminAlertsState: UiState<List<AdminAlert>> = UiState.Success(emptyList()),
    onResolveAdminAlert: (String) -> Unit = {},
    currentRelease: AppReleaseConfig? = null,
    isPublishingRelease: Boolean = false,
    onPublishRelease: (Int, String, String, String, Boolean) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("reports_safety_landing_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.reports_landing_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        if (isCeo) {
            CeoModerationCommandCard(
                reportsState = ceoReportsState,
                creatorsState = ceoCreatorsState,
                postsMap = ceoPostsMap,
                safetyAlertsState = safetyAlertsState,
                ceoSafetyCheckInsState = ceoSafetyCheckInsState,
                adminAlertsState = adminAlertsState,
                onResolveAdminAlert = onResolveAdminAlert,
                onRemoveReportedPost = onRemoveReportedPost,
                onHideReportedPost = onHideReportedPost,
                onDismissReport = onDismissReport,
                onResolveSafetyAlert = onResolveSafetyAlert
            )

            CeoAppReleasePublisherCard(
                currentRelease = currentRelease,
                isPublishing = isPublishingRelease,
                onPublishRelease = onPublishRelease
            )
        }

        BotswanaSafetyShieldCard(
            profile = profile,
            myCheckIn = mySafetyCheckIn,
            safetyAlerts = safetyAlerts,
            onRecordSafetyCheckIn = onRecordSafetyCheckIn,
            onSubmitSafetyAlert = onSubmitSafetyAlert,
            onResolveSafetyAlert = onResolveSafetyAlert
        )

        MySubmittedReportsCard(
            reportsState = mySubmittedReportsState,
            postsMap = ceoPostsMap
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CeoModerationCommandCard(
    reportsState: UiState<List<UserReport>>,
    creatorsState: UiState<List<CreatorPublicProfile>>,
    postsMap: Map<String, SocialPost>,
    safetyAlertsState: UiState<List<SafetyAlert>>,
    ceoSafetyCheckInsState: UiState<List<SafetyCheckIn>>,
    adminAlertsState: UiState<List<AdminAlert>>,
    onResolveAdminAlert: (String) -> Unit,
    onRemoveReportedPost: (String, String) -> Unit,
    onHideReportedPost: (String, String) -> Unit,
    onDismissReport: (String) -> Unit,
    onResolveSafetyAlert: (String) -> Unit
) {
    val context = LocalContext.current
    var hasNotifPermission by remember {
        mutableStateOf(ReportNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }
    var inspectedViolation by remember { mutableStateOf<InspectedViolationContent?>(null) }

    val allReports = (reportsState as? UiState.Success)?.data.orEmpty()
    val pendingReportsCount = allReports.count { it.status == "PENDING" || it.status.isBlank() }
    val flaggedOrHiddenPosts = remember(postsMap) {
        postsMap.values
            .filter { it.status == "HIDDEN" || !it.moderationPassed }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }
    val users = (creatorsState as? UiState.Success)?.data.orEmpty()
    val activeAlertsCount = (safetyAlertsState as? UiState.Success)?.data?.count { it.status == "ACTIVE" } ?: 0

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, PgpBadgeYellow, RoundedCornerShape(22.dp))
            .testTag("ceo_reports_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = BotswanaSkyBlue)
                    Text(
                        text = stringResource(R.string.ceo_reports_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    color = if (pendingReportsCount > 0) SafetyCrimson else VerifiedEmerald,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$pendingReportsCount Pending",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Executive Command Stats Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatPillCard(
                    label = "Pending Reports",
                    value = pendingReportsCount.toString(),
                    accent = if (pendingReportsCount > 0) SafetyCrimson else VerifiedEmerald,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    label = "Members",
                    value = users.size.toString(),
                    accent = BotswanaSkyBlue,
                    modifier = Modifier.weight(1f)
                )
                StatPillCard(
                    label = "Safety Alerts",
                    value = activeAlertsCount.toString(),
                    accent = if (activeAlertsCount > 0) SafetyCrimson else VerifiedEmerald,
                    modifier = Modifier.weight(1f)
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPermission) {
                OutlinedButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("ceo_enable_report_alerts_button")
                ) {
                    Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Enable Admin Alerts (New Users & Reports)")
                }
            } else {
                Surface(
                    color = VerifiedEmerald.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = VerifiedEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Live Android alerts active for payment requests, new users, reports, and safety SOS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            CeoAdminAlertsSection(
                adminAlertsState = adminAlertsState,
                onResolveAlert = onResolveAdminAlert
            )

            // Moderation Reports Queue with Content Inspection & Delete/Hide/Dismiss Actions
            Text(
                text = "Moderation Reports Inbox",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            when (reportsState) {
                is UiState.Loading -> {
                    Text(
                        text = "Listening for moderation reports...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is UiState.Error -> {
                    Text(
                        text = reportsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is UiState.Success -> {
                    if (allReports.isEmpty()) {
                        Text(
                            text = "No safety or abuse reports submitted yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        allReports.take(15).forEach { report ->
                            val reportedPost = report.postId?.let { postsMap[it] }
                            val reportStatus = report.status.ifBlank { "PENDING" }
                            val statusColor = when (reportStatus) {
                                "CONTENT_REMOVED" -> SafetyCrimson
                                "CONTENT_HIDDEN" -> PgpBadgeYellow
                                "DISMISSED" -> VerifiedEmerald
                                else -> BotswanaSkyBlue
                            }
                            val hasSnapshot = !report.reportedTextPreview.isNullOrBlank() ||
                                !report.reportedMediaFrameBase64.isNullOrBlank() ||
                                !report.reportedCreatorName.isNullOrBlank() ||
                                !report.reportedCreatorHandle.isNullOrBlank()

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ceo_report_item_${report.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = report.category,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = SafetyCrimson,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            color = statusColor.copy(alpha = 0.2f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = reportStatus.replace("_", " "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (reportStatus == "CONTENT_HIDDEN") PgpBadgeInk else statusColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = report.details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Target UID: ${report.targetUserId.take(12)} • ${report.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Just now"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (reportedPost != null) {
                                        val thumbBmp = remember(reportedPost.mediaFrameBase64) {
                                            BitmapUtils.fromBase64DataUri(reportedPost.mediaFrameBase64)
                                        }
                                        Surface(
                                            color = BotswanaSkyDeep.copy(alpha = 0.9f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                if (thumbBmp != null) {
                                                    Image(
                                                        bitmap = thumbBmp.asImageBitmap(),
                                                        contentDescription = "Reported post media",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(58.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "@${reportedPost.creatorHandle} (${reportedPost.mediaType}) • ${reportedPost.status}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PgpBadgeYellow
                                                    )
                                                    Text(
                                                        text = reportedPost.caption.ifBlank { "(No caption)" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        inspectedViolation = InspectedViolationContent(
                                                            title = "Inspect Reported ${if (reportedPost.mediaType == MediaType.VIDEO_CLIP.name) "Video" else "Photo"}",
                                                            creatorLine = "Creator: ${reportedPost.creatorName} (@${reportedPost.creatorHandle}) • ${reportedPost.city}",
                                                            captionOrExcerpt = reportedPost.caption,
                                                            reportReason = "${report.category} — ${report.details}",
                                                            reportId = report.id,
                                                            post = reportedPost,
                                                            fallbackImageBase64 = reportedPost.mediaFrameBase64
                                                        )
                                                    },
                                                    border = BorderStroke(1.dp, PgpBadgeYellow),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("ceo_view_reported_post_${report.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.PlayArrow,
                                                        contentDescription = null,
                                                        tint = PgpBadgeYellow,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("View", color = Color.White)
                                                }
                                            }
                                        }

                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { onRemoveReportedPost(reportedPost.id, report.id) },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = SafetyCrimson,
                                                    contentColor = Color.White
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("ceo_remove_reported_post_${report.id}")
                                            ) {
                                                Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Remove Content")
                                            }
                                            if (reportedPost.status != "HIDDEN") {
                                                OutlinedButton(
                                                    onClick = { onHideReportedPost(reportedPost.id, report.id) },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("ceo_hide_reported_post_${report.id}")
                                                ) {
                                                    Icon(Icons.Filled.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Hide Post")
                                                }
                                            }
                                            if (reportStatus == "PENDING") {
                                                TextButton(
                                                    onClick = { onDismissReport(report.id) },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("ceo_dismiss_report_${report.id}")
                                                ) {
                                                    Text("Dismiss")
                                                }
                                            }
                                        }
                                    } else if (hasSnapshot) {
                                        val snapBmp = remember(report.reportedMediaFrameBase64) {
                                            BitmapUtils.fromBase64DataUri(report.reportedMediaFrameBase64)
                                        }
                                        val isChatViolation = report.reportedContentType == "CHAT_MESSAGE" || report.postId.isNullOrBlank()
                                        val archiveBadge = when {
                                            isChatViolation -> "CHAT VIOLATION"
                                            reportStatus == "CONTENT_REMOVED" -> "REMOVED ARCHIVE"
                                            else -> "ARCHIVED SNAPSHOT"
                                        }
                                        val handleLabel = report.reportedCreatorHandle
                                            ?.takeIf { it.isNotBlank() }
                                            ?.let { "@$it" }
                                            ?: report.reportedCreatorName.orEmpty().ifBlank { "Member ${report.targetUserId.take(8)}" }

                                        Surface(
                                            color = BotswanaSkyDeep.copy(alpha = 0.9f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("ceo_archived_violation_${report.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                if (snapBmp != null) {
                                                    Image(
                                                        bitmap = snapBmp.asImageBitmap(),
                                                        contentDescription = "Archived violating content preview",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(58.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "$archiveBadge • $handleLabel (${report.reportedContentType ?: "CONTENT"})",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PgpBadgeYellow
                                                    )
                                                    Text(
                                                        text = report.reportedTextPreview?.ifBlank { null }
                                                            ?: "Snapshot preserved for moderation inspection.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        inspectedViolation = InspectedViolationContent(
                                                            title = if (isChatViolation) "Inspect Reported Chat Content" else "Inspect Archived Violation",
                                                            creatorLine = "$handleLabel • ${report.reportedContentType ?: archiveBadge}",
                                                            captionOrExcerpt = report.reportedTextPreview.orEmpty().ifBlank {
                                                                "Archived visual snapshot captured at report time."
                                                            },
                                                            reportReason = "${report.category} — ${report.details}",
                                                            reportId = report.id,
                                                            post = null,
                                                            fallbackImageBase64 = report.reportedMediaFrameBase64
                                                        )
                                                    },
                                                    border = BorderStroke(1.dp, PgpBadgeYellow),
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("ceo_view_reported_post_${report.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Visibility,
                                                        contentDescription = null,
                                                        tint = PgpBadgeYellow,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("View", color = Color.White)
                                                }
                                            }
                                        }

                                        if (reportStatus == "PENDING") {
                                            TextButton(
                                                onClick = { onDismissReport(report.id) },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("ceo_dismiss_report_${report.id}")
                                            ) {
                                                Text(if (isChatViolation) "Mark Reviewed" else "Resolve")
                                            }
                                        }
                                    } else if (!report.postId.isNullOrBlank()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Post deleted before snapshot archiving.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = VerifiedEmerald
                                            )
                                            if (reportStatus == "PENDING") {
                                                TextButton(
                                                    onClick = { onDismissReport(report.id) },
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Text("Resolve")
                                                }
                                            }
                                        }
                                    } else if (reportStatus == "PENDING") {
                                        TextButton(
                                            onClick = { onDismissReport(report.id) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Mark Reviewed")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Flagged & Hidden Posts Section (visible to CEO even when hidden from main feed)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("ceo_flagged_posts_section")
            ) {
                Text(
                    text = "Flagged & Hidden Posts (${flaggedOrHiddenPosts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (flaggedOrHiddenPosts.isEmpty()) {
                    Text(
                        text = "No hidden or AI-flagged posts waiting for moderation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    flaggedOrHiddenPosts.take(10).forEach { hiddenPost ->
                        val hiddenBmp = remember(hiddenPost.mediaFrameBase64) {
                            BitmapUtils.fromBase64DataUri(hiddenPost.mediaFrameBase64)
                        }
                        Surface(
                            color = BotswanaSkyDeep.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ceo_flagged_post_${hiddenPost.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (hiddenBmp != null) {
                                        Image(
                                            bitmap = hiddenBmp.asImageBitmap(),
                                            contentDescription = "Hidden or flagged post media",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "@${hiddenPost.creatorHandle} • ${hiddenPost.status} • Face ${hiddenPost.faceMatchScore}%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PgpBadgeYellow
                                        )
                                        Text(
                                            text = hiddenPost.caption.ifBlank { "(No caption)" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hiddenPost.faceMatchNote.isNotBlank()) {
                                            Text(
                                                text = hiddenPost.faceMatchNote,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFFD6E3EE),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            inspectedViolation = InspectedViolationContent(
                                                title = "Inspect Flagged/Hidden Post",
                                                creatorLine = "Creator: ${hiddenPost.creatorName} (@${hiddenPost.creatorHandle}) • ${hiddenPost.status}",
                                                captionOrExcerpt = hiddenPost.caption,
                                                reportReason = hiddenPost.faceMatchNote.ifBlank { "Status: ${hiddenPost.status}" },
                                                reportId = null,
                                                post = hiddenPost,
                                                fallbackImageBase64 = hiddenPost.mediaFrameBase64
                                            )
                                        },
                                        border = BorderStroke(1.dp, PgpBadgeYellow),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ceo_view_flagged_post_${hiddenPost.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Visibility,
                                            contentDescription = null,
                                            tint = PgpBadgeYellow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("View", color = Color.White)
                                    }
                                    Button(
                                        onClick = { onRemoveReportedPost(hiddenPost.id, "") },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SafetyCrimson,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ceo_remove_flagged_post_${hiddenPost.id}")
                                    ) {
                                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Remove")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // New Users Directory
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "New Users & Members Directory",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (users.isEmpty()) {
                    Text(
                        text = "No members registered yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    users.take(10).forEach { member ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(member.displayName, style = MaterialTheme.typography.labelLarge)
                                        ProfileIdentityBadges(
                                            yellowBadge = member.yellowBadge,
                                            ceoBadge = member.ceoBadge,
                                            specialtyBadge = member.specialtyBadge,
                                            badgeSize = 15.dp
                                        )
                                    }
                                    Text(
                                        text = "@${member.handle} • ${member.city} • ${if (member.yellowBadge) "Verified" else "Browse"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = member.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "New",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BotswanaSkyBlue
                                )
                            }
                        }
                    }
                }
            }

            CeoSafetyDeskSection(
                safetyAlertsState = safetyAlertsState,
                safetyCheckInsState = ceoSafetyCheckInsState,
                onResolveSafetyAlert = onResolveSafetyAlert
            )
        }
    }

    inspectedViolation?.let { inspected ->
        val inspectedPost = inspected.post
        val fullBmp = remember(inspectedPost?.mediaFrameBase64, inspected.fallbackImageBase64) {
            BitmapUtils.fromBase64DataUri(inspectedPost?.mediaFrameBase64 ?: inspected.fallbackImageBase64)
        }
        AlertDialog(
            onDismissRequest = { inspectedViolation = null },
            title = { Text(inspected.title) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = inspected.creatorLine,
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (inspectedPost != null && inspectedPost.mediaType == MediaType.VIDEO_CLIP.name) {
                        LiveClipPlayer(
                            postId = inspectedPost.id,
                            videoClipBase64 = inspectedPost.videoClipBase64,
                            videoChunkCount = inspectedPost.videoChunkCount,
                            clipFramesBase64 = inspectedPost.clipFramesBase64,
                            fallbackBitmap = fullBmp,
                            durationSeconds = inspectedPost.durationSeconds,
                            autoPlay = true,
                            testTagPrefix = "ceo_inspect_player_${inspectedPost.id}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        )
                    } else if (fullBmp != null) {
                        Image(
                            bitmap = fullBmp.asImageBitmap(),
                            contentDescription = "Inspected violating content media",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    if (inspected.captionOrExcerpt.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = inspected.captionOrExcerpt,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (!inspected.reportReason.isNullOrBlank()) {
                        Text(
                            text = "Violation / Reason: ${inspected.reportReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SafetyCrimson
                        )
                    }
                }
            },
            confirmButton = {
                if (inspectedPost != null) {
                    Button(
                        onClick = {
                            onRemoveReportedPost(inspectedPost.id, inspected.reportId.orEmpty())
                            inspectedViolation = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SafetyCrimson,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Remove Permanently")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { inspectedViolation = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun MySubmittedReportsCard(
    reportsState: UiState<List<UserReport>>,
    postsMap: Map<String, SocialPost>
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }
    var inspectedReportContent by remember { mutableStateOf<InspectedViolationContent?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            .testTag("my_submitted_reports_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.ReportProblem, contentDescription = null, tint = BotswanaSkyBlue)
                Text("My Submitted Reports", style = MaterialTheme.typography.titleMedium)
            }
            when (reportsState) {
                is UiState.Loading -> {
                    Text("Loading your report history...", style = MaterialTheme.typography.bodySmall)
                }
                is UiState.Error -> {
                    Text(
                        text = reportsState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is UiState.Success -> {
                    val myReports = reportsState.data
                    if (myReports.isEmpty()) {
                        Text(
                            text = "Use the shield button on any post or chat to report unsafe content directly to the CEO moderation desk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        myReports.take(8).forEach { rep ->
                            val status = rep.status.ifBlank { "PENDING" }
                            val livePost = rep.postId?.let { postsMap[it] }
                            val previewImgBase64 = livePost?.mediaFrameBase64 ?: rep.reportedMediaFrameBase64
                            val previewBmp = remember(previewImgBase64) {
                                BitmapUtils.fromBase64DataUri(previewImgBase64)
                            }
                            val previewText = livePost?.caption ?: rep.reportedTextPreview
                            val creatorLabel = when {
                                livePost != null -> "@${livePost.creatorHandle}"
                                !rep.reportedCreatorHandle.isNullOrBlank() -> "@${rep.reportedCreatorHandle}"
                                !rep.reportedCreatorName.isNullOrBlank() -> rep.reportedCreatorName
                                else -> null
                            }
                            val hasInspectableContent = livePost != null || previewBmp != null || !previewText.isNullOrBlank()

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("my_report_item_${rep.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(rep.category, style = MaterialTheme.typography.labelLarge)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (status != "PENDING") {
                                                Icon(
                                                    imageVector = Icons.Filled.CheckCircle,
                                                    contentDescription = null,
                                                    tint = VerifiedEmerald,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = status.replace("_", " "),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (status == "PENDING") BotswanaSkyBlue else VerifiedEmerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Text(
                                        text = rep.details,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (hasInspectableContent) {
                                        Surface(
                                            color = BotswanaSkyDeep.copy(alpha = 0.86f),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (previewBmp != null) {
                                                    Image(
                                                        bitmap = previewBmp.asImageBitmap(),
                                                        contentDescription = "Reported content snapshot",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    if (!creatorLabel.isNullOrBlank()) {
                                                        Text(
                                                            text = "$creatorLabel • ${rep.reportedContentType ?: livePost?.mediaType ?: "REPORTED"}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = PgpBadgeYellow
                                                        )
                                                    }
                                                    Text(
                                                        text = previewText?.ifBlank { null } ?: "Reported media snapshot attached",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = Color.White,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        inspectedReportContent = InspectedViolationContent(
                                                            title = "Reported Content Preview",
                                                            creatorLine = creatorLabel ?: "Reported Member",
                                                            captionOrExcerpt = previewText.orEmpty(),
                                                            reportReason = "${rep.category} — ${rep.details}",
                                                            post = livePost,
                                                            fallbackImageBase64 = previewImgBase64
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("my_report_view_content_${rep.id}")
                                                ) {
                                                    Text("View", color = PgpBadgeYellow)
                                                }
                                            }
                                        }
                                    }
                                    if (!rep.adminActionNote.isNullOrBlank()) {
                                        Text(
                                            text = "CEO Action: ${rep.adminActionNote}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VerifiedEmerald
                                        )
                                    }
                                    Text(
                                        text = rep.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Submitted",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    inspectedReportContent?.let { inspected ->
        val fullBmp = remember(inspected.post?.mediaFrameBase64, inspected.fallbackImageBase64) {
            BitmapUtils.fromBase64DataUri(inspected.post?.mediaFrameBase64 ?: inspected.fallbackImageBase64)
        }
        AlertDialog(
            onDismissRequest = { inspectedReportContent = null },
            title = { Text(inspected.title) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Text(inspected.creatorLine, style = MaterialTheme.typography.labelMedium)
                    if (inspected.post != null && inspected.post.mediaType == MediaType.VIDEO_CLIP.name) {
                        LiveClipPlayer(
                            postId = inspected.post.id,
                            videoClipBase64 = inspected.post.videoClipBase64,
                            videoChunkCount = inspected.post.videoChunkCount,
                            clipFramesBase64 = inspected.post.clipFramesBase64,
                            fallbackBitmap = fullBmp,
                            durationSeconds = inspected.post.durationSeconds,
                            autoPlay = true,
                            testTagPrefix = "my_report_inspect_player_${inspected.post.id}",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        )
                    } else if (fullBmp != null) {
                        Image(
                            bitmap = fullBmp.asImageBitmap(),
                            contentDescription = "Reported content snapshot",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    if (inspected.captionOrExcerpt.isNotBlank()) {
                        Text(inspected.captionOrExcerpt, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!inspected.reportReason.isNullOrBlank()) {
                        Text(
                            text = "Report: ${inspected.reportReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SafetyCrimson
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { inspectedReportContent = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun StatPillCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
