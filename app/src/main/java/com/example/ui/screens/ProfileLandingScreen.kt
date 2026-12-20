package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.firebase.AppCheckConfigSnapshot
import com.example.firebase.AppCheckHealthState
import com.example.firebase.readAppCheckConfigSnapshot
import com.example.model.AppReleaseConfig
import com.example.model.CreatorSpecialty
import com.example.model.UserPrivateProfile
import com.example.ui.components.AppCheckSetupBottomSheet
import com.example.ui.components.AppUpdatesProfileCard
import com.example.ui.components.CreatorSpecialtyBadgePill
import com.example.ui.components.ProfileAppCheckRowCard
import com.example.ui.components.ProfileIdentityBadges
import com.example.ui.components.openHttpsUpdateLink
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.util.BitmapUtils
import com.example.viewmodel.AnalyticsSummary
import com.example.viewmodel.DeleteAccountState
import com.example.viewmodel.WalletSummary

private fun formatWalletPula(thebe: Int): String {
    val pula = thebe / 100
    val rem = (thebe % 100).toString().padStart(2, '0')
    return "P$pula.$rem"
}

@Composable
fun ProfileLandingScreen(
    profile: UserPrivateProfile,
    walletSummary: WalletSummary,
    analyticsSummary: AnalyticsSummary = AnalyticsSummary(),
    isCeo: Boolean,
    deleteAccountState: DeleteAccountState,
    onOpenVerification: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenReportsHub: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onOpenHelp: () -> Unit = {},
    appCheckHealthState: AppCheckHealthState = AppCheckHealthState.Ready,
    appCheckConfig: AppCheckConfigSnapshot? = null,
    onTestAppCheckConnection: () -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
    latestRelease: AppReleaseConfig? = null,
    isCheckingForUpdate: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateLink: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolvedAppCheckConfig = remember(context, appCheckConfig) {
        appCheckConfig ?: readAppCheckConfigSnapshot(context)
    }
    val avatarBitmap = remember(profile.avatarBase64) {
        BitmapUtils.fromBase64DataUri(profile.avatarBase64)
    }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAppCheckSheet by remember { mutableStateOf(false) }
    val isDeleting = deleteAccountState is DeleteAccountState.Deleting

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("profile_landing_screen"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.profile_landing_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // Verified Creator Passport Card
        Card(
            colors = CardDefaults.cardColors(containerColor = BotswanaSkyDeep),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.BottomEnd,
                        modifier = Modifier
                            .size(70.dp)
                            .clickable(onClick = onEditProfile)
                            .testTag("profile_avatar_edit_target")
                    ) {
                        if (avatarBitmap != null) {
                            Image(
                                bitmap = avatarBitmap.asImageBitmap(),
                                contentDescription = "Verified selfie",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(2.dp, PgpBadgeYellow, CircleShape)
                            )
                        } else {
                            Surface(
                                color = PgpBadgeYellow,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = profile.displayName.take(1).uppercase(),
                                        color = PgpBadgeInk,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Surface(
                            color = PgpBadgeYellow,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(24.dp)
                                .border(1.5.dp, BotswanaSkyDeep, CircleShape)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = stringResource(R.string.edit_profile_action),
                                    tint = PgpBadgeInk,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            ProfileIdentityBadges(
                                yellowBadge = profile.yellowBadge,
                                ceoBadge = profile.ceoBadge || isCeo,
                                specialtyBadge = profile.specialtyBadge,
                                badgeSize = 20.dp
                            )
                        }
                        Text(
                            text = "@${profile.handle} • ${profile.city}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCAE3F5)
                        )
                        Text(
                            text = if (profile.yellowBadge) {
                                "Omang ****${profile.omangLast4} • ${profile.phoneE164}"
                            } else {
                                "Browse Mode • Omang verification pending"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = PgpBadgeYellow
                        )
                    }
                }

                OutlinedButton(
                    onClick = onEditProfile,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    border = BorderStroke(1.dp, Color(0xFF6BB2E2)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("edit_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        tint = PgpBadgeYellow,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.edit_profile_action),
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        if (!profile.yellowBadge) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Verified, contentDescription = null, tint = PgpBadgeYellow)
                        Text(
                            text = "Unlock Your Yellow PGP Badge",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = "Complete your 16+ Omang and liveness selfie verification to post live videos/photos and earn P0.50 per verified like.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Button(
                        onClick = onOpenVerification,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_verify_now_button")
                    ) {
                        Text("Open Verification Landing Page", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Dedicated Entry Card to Creator Analytics & Progress Landing Page
        Card(
            onClick = onOpenAnalytics,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .testTag("profile_open_analytics_card")
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = BotswanaSkyBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Analytics,
                                contentDescription = null,
                                tint = BotswanaSkyBlue
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Creator Analytics & Progress",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${analyticsSummary.totalViews} views • ${analyticsSummary.totalVerifiedLikes} likes • ${analyticsSummary.totalPosts} posts",
                            style = MaterialTheme.typography.bodySmall,
                            color = BotswanaSkyBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "7-day Pula trends, 100-view boost & talent progress",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Analytics",
                    tint = BotswanaSkyBlue
                )
            }
        }

        // Dedicated Entry Card to Wallet & Withdrawals Landing Page
        Card(
            onClick = onOpenWallet,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .testTag("profile_open_wallet_card")
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = PgpBadgeYellow.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AccountBalanceWallet,
                                contentDescription = null,
                                tint = BotswanaSkyBlue
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Creator Pula Wallet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Available: ${formatWalletPula(walletSummary.availableThebe)} • Today: ${formatWalletPula(walletSummary.todayThebe)} / P100.00",
                            style = MaterialTheme.typography.bodySmall,
                            color = VerifiedEmerald
                        )
                        Text(
                            text = "Withdraw via Orange Money, MyZaka or Smega",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Wallet",
                    tint = BotswanaSkyBlue
                )
            }
        }

        // Quick Entry to Reports & Botswana Safety Landing Page
        Card(
            onClick = onOpenReportsHub,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .testTag("profile_open_reports_card")
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = BotswanaSkyBlue.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.ReportProblem,
                                contentDescription = null,
                                tint = BotswanaSkyBlue
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isCeo) "CEO Reports, Users & Safety Desk" else "Reports & Botswana Safety Hub",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (isCeo) {
                                "Inspect reported posts, remove violations & monitor new signups"
                            } else {
                                "Track your submitted reports, missing persons & check-ins"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Reports",
                    tint = BotswanaSkyBlue
                )
            }
        }

        // Dedicated Entry Card to Help & Gemini AI Assistant Landing Page
        Card(
            onClick = onOpenHelp,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .testTag("profile_open_help_card")
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = PgpBadgeYellow.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.SupportAgent,
                                contentDescription = null,
                                tint = BotswanaSkyDeep
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Help & Gemini AI Support",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "24/7 AI assistant & offline guides while admin is away",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Open Help & AI Assistant",
                    tint = BotswanaSkyBlue
                )
            }
        }

        // 5-Clip Creator Specialty Progress
        SpecialtyBadgesCard(profile = profile)

        // Firebase AI / App Check Connection Health & Setup
        ProfileAppCheckRowCard(
            healthState = appCheckHealthState,
            versionLabel = resolvedAppCheckConfig.versionLabel,
            onOpenSetupSheet = { showAppCheckSheet = true }
        )

        // Straight-from-the-app Updates Card
        AppUpdatesProfileCard(
            latestRelease = latestRelease,
            isChecking = isCheckingForUpdate,
            onCheckForUpdates = onCheckForUpdates,
            onOpenUpdateLink = { url ->
                if (onOpenUpdateLink != null) {
                    onOpenUpdateLink(url)
                } else if (!openHttpsUpdateLink(context, url)) {
                    onCopyFeedback("Invalid update link. Contact admin.")
                }
            }
        )

        // Account Actions: Sign Out + Delete Account Permanently
        OutlinedButton(
            onClick = onSignOut,
            enabled = !isDeleting,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("sign_out_button")
        ) {
            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out")
        }

        Surface(
            color = SafetyCrimson.copy(alpha = 0.08f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, SafetyCrimson.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Danger Zone",
                    style = MaterialTheme.typography.titleSmall,
                    color = SafetyCrimson,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Deleting your account permanently removes your profile, verified Omang/phone/device locks, posts, video clips, and safety check-ins.",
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
                Button(
                    onClick = { showDeleteDialog = true },
                    enabled = !isDeleting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("delete_account_button")
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(
                            color = Color.White,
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

        Text(
            text = "PGP Social v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .testTag("profile_app_version_label")
        )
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
                        .testTag("confirm_delete_account_button")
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

@Composable
private fun SpecialtyBadgesCard(profile: UserPrivateProfile) {
    val activeBadge = CreatorSpecialty.fromFirestoreValue(profile.specialtyBadge)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            .testTag("creator_specialty_progress_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Creator Specialty Badges", style = MaterialTheme.typography.titleMedium)
                if (activeBadge != null) {
                    CreatorSpecialtyBadgePill(specialty = activeBadge)
                }
            }
            Text(
                text = "Create 5 matching live video clips in a talent to earn its badge beside your Yellow PGP Badge. Equal-opportunity feed remains unchanged.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            CreatorSpecialty.entries.forEach { specialty ->
                val count = (profile.specialtyCounts[specialty.firestoreValue] ?: 0).coerceAtLeast(0)
                val progress = (count.toFloat() / CreatorSpecialty.REQUIRED_MATCHING_CLIPS).coerceIn(0f, 1f)
                val unlocked = count >= CreatorSpecialty.REQUIRED_MATCHING_CLIPS
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = specialty.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (unlocked) FontWeight.Bold else FontWeight.Medium
                        )
                        Text(
                            text = if (unlocked) {
                                "$count/${CreatorSpecialty.REQUIRED_MATCHING_CLIPS} • UNLOCKED"
                            } else {
                                "$count/${CreatorSpecialty.REQUIRED_MATCHING_CLIPS} matching clips"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (unlocked) VerifiedEmerald else BotswanaSkyBlue
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        color = if (unlocked) VerifiedEmerald else PgpBadgeYellow,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }
}
