package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.firebase.AppCheckConfigSnapshot
import com.example.firebase.AppCheckHealthState
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyBright
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardAlt
import com.example.ui.theme.StudioMuted
import com.example.ui.theme.StudioOnSurface
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldContainer
import kotlinx.coroutines.delay

@Composable
fun rememberRemainingCooldownSeconds(cooldownUntilMs: Long): Long {
    var remaining by remember(cooldownUntilMs) {
        val diff = cooldownUntilMs - System.currentTimeMillis()
        mutableLongStateOf(if (diff > 0L) (diff + 999L) / 1000L else 0L)
    }
    LaunchedEffect(cooldownUntilMs) {
        while (true) {
            val diff = cooldownUntilMs - System.currentTimeMillis()
            val secs = if (diff > 0L) (diff + 999L) / 1000L else 0L
            remaining = secs
            if (secs <= 0L) break
            delay(1000L)
        }
    }
    return remaining
}

private fun formatCooldown(seconds: Long): String {
    val mins = seconds / 60
    val rem = (seconds % 60).toString().padStart(2, '0')
    return if (mins > 0) "${mins}m ${rem}s" else "${rem}s"
}

private fun copyTextToClipboard(context: Context, label: String, value: String, onCopied: (String) -> Unit) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
    onCopied("Copied $label")
}

@Composable
fun AppCheckStatusBanner(
    healthState: AppCheckHealthState,
    fallbackMessage: String? = null,
    onOpenSetupSheet: () -> Unit,
    onTestConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cooldownUntil = (healthState as? AppCheckHealthState.Failed)?.cooldownUntilMs ?: 0L
    val remainingSeconds = rememberRemainingCooldownSeconds(cooldownUntil)
    val isChecking = healthState is AppCheckHealthState.Checking
    val isVerified = healthState is AppCheckHealthState.Verified

    val borderColor = when {
        isVerified -> VerifiedEmerald.copy(alpha = 0.65f)
        remainingSeconds > 0L -> PgpBadgeYellow.copy(alpha = 0.6f)
        else -> PgpBadgeYellow.copy(alpha = 0.45f)
    }

    Surface(
        color = StudioCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("appcheck_status_banner")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (isVerified) {
                            VerifiedEmerald.copy(alpha = 0.18f)
                        } else {
                            PgpBadgeYellow.copy(alpha = 0.16f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isVerified) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (isVerified) Color(0xFF4ADE80) else PgpBadgeYellow,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = when {
                                isVerified -> "Firebase AI Connection Ready"
                                isChecking -> "Checking Firebase App Check..."
                                remainingSeconds > 0L -> "App Check Cooldown Active"
                                else -> "App Check Verification Paused"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = StudioOnSurface
                        )
                        Text(
                            text = when {
                                isVerified -> "Device verification passed. Tap Run AI Face-Match & Publish again."
                                isChecking -> "Requesting a fresh verification token from Firebase."
                                remainingSeconds > 0L -> "Paused briefly so Firebase doesn't lock your phone with rate limits."
                                else -> fallbackMessage?.takeIf { it.isNotBlank() && it.length < 130 }
                                    ?: "Firebase rejected this phone's reCAPTCHA attestation. Complete the 3-step Console check once to enable face checks on all phones."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioMuted
                        )
                    }
                }
                if (remainingSeconds > 0L && !isVerified) {
                    Surface(
                        color = PgpBadgeYellow.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = null,
                                tint = PgpBadgeYellow,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = formatCooldown(remainingSeconds),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = PgpBadgeYellow,
                                modifier = Modifier.testTag("appcheck_cooldown_badge")
                            )
                        }
                    }
                }
            }

            if (!isVerified) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onOpenSetupSheet,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("appcheck_fix_setup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Fix Setup (3 Steps)", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onTestConnection,
                        enabled = !isChecking && remainingSeconds <= 0L,
                        border = BorderStroke(
                            1.dp,
                            if (!isChecking && remainingSeconds <= 0L) BotswanaSkyBright else StudioOutline
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = StudioOnSurface,
                            disabledContentColor = StudioMuted
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("appcheck_test_connection_button")
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = PgpBadgeYellow,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (remainingSeconds > 0L) formatCooldown(remainingSeconds) else "Test",
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileAppCheckRowCard(
    healthState: AppCheckHealthState,
    versionLabel: String,
    onOpenSetupSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cooldownUntil = (healthState as? AppCheckHealthState.Failed)?.cooldownUntilMs ?: 0L
    val remainingSeconds = rememberRemainingCooldownSeconds(cooldownUntil)

    val (statusLabel, statusTint, iconBg) = when (healthState) {
        is AppCheckHealthState.Verified ->
            Triple("Verified & Ready", VerifiedEmerald, VerifiedEmeraldContainer)
        is AppCheckHealthState.Checking ->
            Triple("Checking connection...", BotswanaSkyBlue, BotswanaSkyBlue.copy(alpha = 0.14f))
        is AppCheckHealthState.Failed ->
            if (remainingSeconds > 0L) {
                Triple("Paused • retry in ${formatCooldown(remainingSeconds)}", SafetyCrimson, SafetyCrimson.copy(alpha = 0.12f))
            } else {
                Triple("Needs Console setup • Tap to fix", SafetyCrimson, SafetyCrimson.copy(alpha = 0.12f))
            }
        is AppCheckHealthState.Ready ->
            Triple("Tap to check & view App Check IDs", BotswanaSkyBlue, BotswanaSkyBlue.copy(alpha = 0.14f))
    }

    Card(
        onClick = onOpenSetupSheet,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
            .testTag("profile_appcheck_card")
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
                    color = iconBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (healthState is AppCheckHealthState.Verified) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Filled.Security
                            },
                            contentDescription = null,
                            tint = statusTint
                        )
                    }
                }
                Column {
                    Text(
                        text = "Firebase AI Connection",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = statusTint,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "App Check diagnostics & setup • $versionLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open App Check Setup",
                tint = BotswanaSkyBlue
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppCheckSetupBottomSheet(
    snapshot: AppCheckConfigSnapshot,
    healthState: AppCheckHealthState,
    onTestConnection: () -> Unit,
    onCopyFeedback: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showTechnicalDetail by remember { mutableStateOf(false) }

    val failedState = healthState as? AppCheckHealthState.Failed
    val cooldownUntil = failedState?.cooldownUntilMs ?: 0L
    val remainingSeconds = rememberRemainingCooldownSeconds(cooldownUntil)
    val isChecking = healthState is AppCheckHealthState.Checking
    val isVerified = healthState is AppCheckHealthState.Verified

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioCard,
        contentColor = StudioOnSurface,
        modifier = Modifier.testTag("appcheck_setup_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = if (isVerified) VerifiedEmerald.copy(alpha = 0.2f) else PgpBadgeYellow.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isVerified) Icons.Filled.CheckCircle else Icons.Filled.Security,
                            contentDescription = null,
                            tint = if (isVerified) Color(0xFF4ADE80) else PgpBadgeYellow
                        )
                    }
                }
                Column {
                    Text(
                        text = "Firebase App Check Setup",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = StudioOnSurface
                    )
                    Text(
                        text = "${snapshot.versionLabel} • ${snapshot.providerLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioMuted
                    )
                }
            }

            if (isVerified) {
                Surface(
                    color = VerifiedEmerald.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, VerifiedEmerald.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80))
                        Text(
                            text = "Connection verified! Face-match and safety checks are ready to run.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioOnSurface
                        )
                    }
                }
            }

            // 3-step plain-English guide
            Surface(
                color = StudioCardAlt,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StepRow(
                        number = "1",
                        title = "Google Cloud → Security → reCAPTCHA Enterprise",
                        body = "Open the key below, enable reCAPTCHA Enterprise API, confirm key type is Android, and allow ${snapshot.packageName}."
                    )
                    HorizontalDivider(color = StudioOutline)
                    StepRow(
                        number = "2",
                        title = "Firebase Console → App Check → Apps",
                        body = "Select ${snapshot.packageName} and confirm reCAPTCHA Enterprise uses that matching Android key."
                    )
                    HorizontalDivider(color = StudioOutline)
                    StepRow(
                        number = "3",
                        title = "Firebase Console → App Check → APIs",
                        body = "Check Firebase AI Logic. While testing sideloaded debug APKs, switch enforcement to Unenforced if reCAPTCHA rejects debug builds."
                    )
                }
            }

            // One-tap copyable Firebase IDs
            Text(
                text = "Exact Project IDs (Tap to Copy)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = PgpBadgeYellow
            )

            Surface(
                color = StudioCardAlt,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    CopyableIdRow("Project ID", snapshot.projectId, context, onCopyFeedback)
                    HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(horizontal = 14.dp))
                    CopyableIdRow("Package Name", snapshot.packageName, context, onCopyFeedback)
                    if (snapshot.androidAppId.isNotBlank()) {
                        HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(horizontal = 14.dp))
                        CopyableIdRow("Android App ID", snapshot.androidAppId, context, onCopyFeedback)
                    }
                    if (snapshot.recaptchaSiteKey.isNotBlank()) {
                        HorizontalDivider(color = StudioOutline, modifier = Modifier.padding(horizontal = 14.dp))
                        CopyableIdRow("reCAPTCHA Key", snapshot.recaptchaSiteKey, context, onCopyFeedback)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        copyTextToClipboard(
                            context = context,
                            label = "Setup Checklist",
                            value = snapshot.buildCopyChecklist(failedState?.rawDetail),
                            onCopied = onCopyFeedback
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PgpBadgeYellow,
                        contentColor = PgpBadgeInk
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("appcheck_copy_checklist_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Checklist", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onTestConnection,
                    enabled = !isChecking && remainingSeconds <= 0L,
                    border = BorderStroke(
                        1.dp,
                        if (!isChecking && remainingSeconds <= 0L) BotswanaSkyBright else StudioOutline
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = StudioOnSurface,
                        disabledContentColor = StudioMuted
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("appcheck_sheet_test_button")
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = PgpBadgeYellow,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (remainingSeconds > 0L) "Wait ${formatCooldown(remainingSeconds)}" else "Test Connection",
                        maxLines = 1
                    )
                }
            }

            if (failedState != null) {
                TextButton(
                    onClick = { showTechnicalDetail = !showTechnicalDetail },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("appcheck_toggle_detail_button")
                ) {
                    Text(
                        text = if (showTechnicalDetail) "Hide Technical Detail" else "View Exact Technical Detail",
                        color = BotswanaSkyBright
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (showTechnicalDetail) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = BotswanaSkyBright
                    )
                }
                AnimatedVisibility(visible = showTechnicalDetail) {
                    Surface(
                        color = com.example.ui.theme.StudioObsidian,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${failedState.versionLabel} • ${failedState.provider}\n${failedState.rawDetail}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = StudioMuted,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun StepRow(number: String, title: String, body: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = PgpBadgeYellow,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = PgpBadgeInk
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = StudioOnSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = StudioMuted
            )
        }
    }
}

@Composable
private fun CopyableIdRow(
    label: String,
    value: String,
    context: Context,
    onCopyFeedback: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = StudioMuted
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = StudioOnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = { copyTextToClipboard(context, label, value, onCopyFeedback) },
            modifier = Modifier.testTag("appcheck_copy_${label.lowercase().replace(' ', '_')}")
        ) {
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "Copy $label",
                tint = BotswanaSkyBright,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
