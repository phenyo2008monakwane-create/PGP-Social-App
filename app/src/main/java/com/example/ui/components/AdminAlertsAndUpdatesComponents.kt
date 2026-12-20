package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.AdminAlert
import com.example.model.AdminAlertType
import com.example.model.AppReleaseConfig
import com.example.model.UiState
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import java.text.SimpleDateFormat
import java.util.Locale

fun openHttpsUpdateLink(context: Context, rawUrl: String): Boolean {
    val cleanUrl = rawUrl.trim()
    if (!cleanUrl.startsWith("https://", ignoreCase = true)) return false
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cleanUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
fun CeoAdminAlertsSection(
    adminAlertsState: UiState<List<AdminAlert>>,
    onResolveAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }
    val alerts = (adminAlertsState as? UiState.Success)?.data.orEmpty()
    val openPayoutCount = alerts.count {
        it.status == "OPEN" && it.alertType == AdminAlertType.PAYOUT_REQUEST.firestoreValue
    }
    val openCount = alerts.count { it.status == "OPEN" }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ceo_admin_alerts_section")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Payment Requests & Admin Alerts ($openCount Open)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (openPayoutCount > 0) {
                Surface(
                    color = PgpBadgeYellow,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "$openPayoutCount Payout${if (openPayoutCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PgpBadgeInk,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        when (adminAlertsState) {
            is UiState.Loading -> {
                Text(
                    text = "Listening for payment requests and important events...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            is UiState.Error -> {
                Text(
                    text = adminAlertsState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is UiState.Success -> {
                if (alerts.isEmpty()) {
                    Text(
                        text = "No payment requests or important alerts yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    alerts.take(15).forEach { alert ->
                        val alertType = AdminAlertType.fromFirestoreValue(alert.alertType)
                        val isOpen = alert.status == "OPEN"
                        val isPayout = alertType == AdminAlertType.PAYOUT_REQUEST
                        val accentColor = when {
                            !isOpen -> VerifiedEmerald
                            isPayout -> PgpBadgeYellow
                            alertType == AdminAlertType.ACCOUNT_DELETED -> SafetyCrimson
                            alertType == AdminAlertType.IDENTITY_VERIFIED -> VerifiedEmerald
                            else -> BotswanaSkyBlue
                        }
                        val icon = when (alertType) {
                            AdminAlertType.PAYOUT_REQUEST -> Icons.Filled.AccountBalanceWallet
                            AdminAlertType.IDENTITY_VERIFIED -> Icons.Filled.Verified
                            AdminAlertType.ACCOUNT_DELETED -> Icons.Filled.DeleteForever
                            AdminAlertType.IMPORTANT_EVENT -> Icons.Filled.NotificationsActive
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            border = if (isOpen && isPayout) BorderStroke(1.dp, PgpBadgeYellow) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ceo_admin_alert_card_${alert.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isOpen && isPayout) PgpBadgeInk else accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = alert.title.ifBlank { alertType.label },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = alert.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Just now",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        color = if (isOpen) accentColor else VerifiedEmerald,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (isOpen) "OPEN" else "DONE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOpen && isPayout) PgpBadgeInk else Color.White,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = alert.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                if (isPayout && !alert.destinationPhone.isNullOrBlank()) {
                                    val pula = "P${alert.amountThebe / 100}.${(alert.amountThebe % 100).toString().padStart(2, '0')}"
                                    val provider = alert.payoutProvider?.replace("_", " ") ?: "Mobile Money"
                                    Text(
                                        text = "$pula • $provider • ${alert.destinationPhone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BotswanaSkyBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (isOpen) {
                                    Button(
                                        onClick = { onResolveAlert(alert.id) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = VerifiedEmerald,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("ceo_resolve_admin_alert_${alert.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isPayout) "Mark Settled" else "Mark Handled")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CeoAppReleasePublisherCard(
    currentRelease: AppReleaseConfig?,
    isPublishing: Boolean,
    onPublishRelease: (
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var versionName by remember(currentRelease?.latestVersionName) {
        mutableStateOf(
            currentRelease?.latestVersionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
        )
    }
    var versionCodeText by remember(currentRelease?.latestVersionCode) {
        val suggested = maxOf(
            (currentRelease?.latestVersionCode ?: 0),
            BuildConfig.VERSION_CODE
        )
        mutableStateOf(suggested.toString())
    }
    var downloadUrl by remember(currentRelease?.downloadUrl) {
        mutableStateOf(currentRelease?.downloadUrl.orEmpty())
    }
    var releaseNotes by remember(currentRelease?.releaseNotes) {
        mutableStateOf(currentRelease?.releaseNotes.orEmpty())
    }
    var forceUpdate by remember(currentRelease?.forceUpdate) {
        mutableStateOf(currentRelease?.forceUpdate ?: false)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.5.dp, BotswanaSkyBlue, RoundedCornerShape(22.dp))
            .testTag("ceo_app_release_publisher_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = BotswanaSkyBlue
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Publish In-App Update",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = currentRelease?.let {
                            "Live notice: v${it.latestVersionName} (Build ${it.latestVersionCode})"
                        } ?: "This phone is on v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Paste your new HTTPS download link (Google Drive, web page, or Play Store). Every user's app will show an Update Now popup automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = versionName,
                    onValueChange = {
                        versionName = it
                        validationError = null
                    },
                    label = { Text("Version") },
                    placeholder = { Text("3.7") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ceo_release_version_name_input")
                )
                OutlinedTextField(
                    value = versionCodeText,
                    onValueChange = {
                        versionCodeText = it.filter { ch -> ch.isDigit() }
                        validationError = null
                    },
                    label = { Text("Build #") },
                    placeholder = { Text("19") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ceo_release_version_code_input")
                )
            }

            OutlinedTextField(
                value = downloadUrl,
                onValueChange = {
                    downloadUrl = it
                    validationError = null
                },
                label = { Text("HTTPS Download Link") },
                placeholder = { Text("https://...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ceo_release_url_input")
            )

            OutlinedTextField(
                value = releaseNotes,
                onValueChange = {
                    if (it.length <= 500) releaseNotes = it
                },
                label = { Text("What's New") },
                placeholder = { Text("Short notes users see before updating") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ceo_release_notes_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Mandatory Update", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "Hides the 'Later' button until user updates",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = forceUpdate,
                    onCheckedChange = { forceUpdate = it },
                    modifier = Modifier.testTag("ceo_release_force_switch")
                )
            }

            validationError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val code = versionCodeText.toIntOrNull()
                    val cleanName = versionName.trim()
                    val cleanUrl = downloadUrl.trim()
                    when {
                        cleanName.isBlank() -> validationError = "Enter a version name (e.g. 3.7)."
                        code == null || code < 1 -> validationError = "Enter a valid build number (e.g. 19)."
                        !cleanUrl.startsWith("https://", ignoreCase = true) -> {
                            validationError = "Download link must start with https://"
                        }
                        else -> {
                            validationError = null
                            onPublishRelease(code, cleanName, cleanUrl, releaseNotes.trim(), forceUpdate)
                        }
                    }
                },
                enabled = !isPublishing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BotswanaSkyBlue,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("ceo_publish_release_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Publishing Update...")
                } else {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Publish Update to All Users", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AppUpdatePromptDialog(
    release: AppReleaseConfig,
    onUpdateNow: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (!release.forceUpdate) onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = BotswanaSkyBlue
            )
        },
        title = {
            Text(
                text = "Update Available: v${release.latestVersionName}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "A newer version of PGP Social (Build ${release.latestVersionCode}) is ready. You currently have v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}).",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (release.releaseNotes.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = release.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                if (release.forceUpdate) {
                    Text(
                        text = "This update is required to continue using PGP Social.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SafetyCrimson,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onUpdateNow(release.downloadUrl) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PgpBadgeYellow,
                    contentColor = PgpBadgeInk
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("app_update_now_button")
            ) {
                Text("Update Now", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = if (!release.forceUpdate) {
            {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("app_update_later_button")
                ) {
                    Text("Later")
                }
            }
        } else null
    )
}

@Composable
fun AppUpdatesProfileCard(
    latestRelease: AppReleaseConfig?,
    isChecking: Boolean,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasUpdate = latestRelease?.isNewerThan(currentVersionCode) == true

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (hasUpdate) 1.5.dp else 1.dp,
                color = if (hasUpdate) PgpBadgeYellow else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(22.dp)
            )
            .testTag("profile_app_updates_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = if (hasUpdate) PgpBadgeYellow.copy(alpha = 0.25f) else BotswanaSkyBlue.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = if (hasUpdate) BotswanaSkyDeep else BotswanaSkyBlue
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App Updates",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (hasUpdate) {
                            "New version v${latestRelease.latestVersionName} (Build ${latestRelease.latestVersionCode}) available"
                        } else {
                            "Installed: v$currentVersionName (Build $currentVersionCode)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hasUpdate) VerifiedEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (hasUpdate) {
                if (latestRelease.releaseNotes.isNotBlank()) {
                    Text(
                        text = latestRelease.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Button(
                    onClick = { onOpenUpdateLink(latestRelease.downloadUrl) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PgpBadgeYellow,
                        contentColor = PgpBadgeInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_update_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Update to v${latestRelease.latestVersionName}", fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = onCheckForUpdates,
                enabled = !isChecking,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("profile_check_updates_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Checking...")
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Check for Updates")
                }
            }
        }
    }
}
