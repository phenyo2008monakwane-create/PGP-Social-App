package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SafetyAlert
import com.example.model.SafetyAlertType
import com.example.model.SafetyCheckIn
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.util.CapturedSafetyLocation
import com.example.util.SafetyLocationHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun BotswanaSafetyShieldCard(
    profile: UserPrivateProfile,
    myCheckIn: SafetyCheckIn?,
    safetyAlerts: List<SafetyAlert>,
    onRecordSafetyCheckIn: (
        location: CapturedSafetyLocation?,
        trackingEnabled: Boolean,
        status: String,
        emergencyNote: String?
    ) -> Unit,
    onSubmitSafetyAlert: (
        alertType: SafetyAlertType,
        subjectName: String,
        city: String,
        locality: String,
        latitude: Double,
        longitude: Double,
        details: String,
        contactHint: String?
    ) -> Unit,
    onResolveSafetyAlert: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }

    var hasLocationPermission by remember {
        mutableStateOf(SafetyLocationHelper.hasLocationPermission(context))
    }
    var isUpdatingLocation by remember { mutableStateOf(false) }
    var showAlertDialog by remember { mutableStateOf(false) }
    var pendingCaptureAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun refreshCheckInNow(trackingEnabled: Boolean = true) {
        if (isUpdatingLocation) return
        scope.launch {
            isUpdatingLocation = true
            try {
                val captured = SafetyLocationHelper.getCurrentForegroundLocation(context, profile.city)
                onRecordSafetyCheckIn(captured, trackingEnabled, "SAFE_CHECKIN", null)
            } finally {
                isUpdatingLocation = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            pendingCaptureAction?.invoke()
            pendingCaptureAction = null
        } else {
            pendingCaptureAction = null
        }
    }

    val visibleCommunityAlerts = remember(safetyAlerts, profile.userId) {
        safetyAlerts.filter {
            (it.alertType == SafetyAlertType.MISSING_PERSON.firestoreValue && it.status == "ACTIVE") ||
                it.reporterId == profile.userId
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, BotswanaSkyBlue.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .testTag("botswana_safety_shield_card")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = BotswanaSkyBlue
                    )
                    Text(
                        text = stringResource(R.string.botswana_safety_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            Text(
                text = "Foreground safety check-ins log your last known Botswana area privately to support anti-trafficking & missing-person response. Emergency: Botswana Police 999 • Childline 116.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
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
                            text = if (myCheckIn?.trackingEnabled == true) {
                                "Safety Check-In Active: ${myCheckIn.locality}"
                            } else {
                                "Foreground Safety Check-In"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        val updatedText = myCheckIn?.updatedAt?.toDate()?.let { dateFormat.format(it) }
                        Text(
                            text = if (myCheckIn != null && updatedText != null) {
                                "Last check-in: $updatedText (~${myCheckIn.accuracyMeters}m)"
                            } else {
                                "Enable to record your Botswana area when using PGP Social."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = myCheckIn?.trackingEnabled == true && hasLocationPermission,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                if (hasLocationPermission) {
                                    refreshCheckInNow(trackingEnabled = true)
                                } else {
                                    pendingCaptureAction = { refreshCheckInNow(trackingEnabled = true) }
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            } else {
                                onRecordSafetyCheckIn(null, false, "PAUSED", null)
                            }
                        },
                        modifier = Modifier.testTag("safety_checkin_switch")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (hasLocationPermission) {
                            refreshCheckInNow(trackingEnabled = true)
                        } else {
                            pendingCaptureAction = { refreshCheckInNow(trackingEnabled = true) }
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isUpdatingLocation,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("update_safety_location_button")
                ) {
                    if (isUpdatingLocation) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Check In GPS")
                }

                Button(
                    onClick = { showAlertDialog = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SafetyCrimson,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("open_safety_alert_button")
                ) {
                    Icon(Icons.Filled.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Report Case")
                }
            }

            if (visibleCommunityAlerts.isNotEmpty()) {
                Text(
                    text = "Active Botswana Alerts & Your Reports",
                    style = MaterialTheme.typography.labelLarge
                )
                visibleCommunityAlerts.take(6).forEach { alert ->
                    Surface(
                        color = if (alert.status == "ACTIVE") {
                            SafetyCrimson.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${alert.alertType.replace("_", " ")} • ${alert.subjectName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (alert.status == "ACTIVE") SafetyCrimson else VerifiedEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = alert.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = BotswanaSkyBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = alert.locality,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BotswanaSkyBlue
                                )
                            }
                            Text(
                                text = alert.details,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (!alert.contactHint.isNullOrBlank()) {
                                Text(
                                    text = "Contact: ${alert.contactHint}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (alert.reporterId == profile.userId && alert.status == "ACTIVE" && alert.id.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onResolveSafetyAlert(alert.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Mark Found / Resolved")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAlertDialog) {
        ReportSafetyAlertDialog(
            defaultCity = profile.city,
            onDismiss = { showAlertDialog = false },
            onSubmit = { type, subject, city, locality, lat, lng, details, contact ->
                onSubmitSafetyAlert(type, subject, city, locality, lat, lng, details, contact)
                showAlertDialog = false
            }
        )
    }
}

@Composable
fun CeoSafetyDeskSection(
    safetyAlertsState: UiState<List<SafetyAlert>>,
    safetyCheckInsState: UiState<List<SafetyCheckIn>>,
    onResolveSafetyAlert: (String) -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }
    val alerts = (safetyAlertsState as? UiState.Success)?.data.orEmpty()
    val checkIns = (safetyCheckInsState as? UiState.Success)?.data.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Botswana Anti-Trafficking & Missing Persons Desk",
            style = MaterialTheme.typography.titleSmall,
            color = BotswanaSkyBlue,
            fontWeight = FontWeight.Bold
        )

        if (alerts.isEmpty()) {
            Text(
                text = "No missing-person, trafficking, or SOS alerts logged yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            alerts.take(8).forEach { alert ->
                Surface(
                    color = if (alert.status == "ACTIVE") SafetyCrimson.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${alert.alertType} • ${alert.subjectName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (alert.status == "ACTIVE") SafetyCrimson else VerifiedEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = alert.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Just now",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Area: ${alert.locality} (${String.format(Locale.US, "%.4f, %.4f", alert.latitude, alert.longitude)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = BotswanaSkyBlue
                        )
                        Text(text = alert.details, style = MaterialTheme.typography.bodySmall)
                        if (!alert.contactHint.isNullOrBlank()) {
                            Text(
                                text = "Contact: ${alert.contactHint}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (alert.status == "ACTIVE" && alert.id.isNotBlank()) {
                            OutlinedButton(
                                onClick = { onResolveSafetyAlert(alert.id) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Resolved")
                            }
                        }
                    }
                }
            }
        }

        if (checkIns.isNotEmpty()) {
            Text(
                text = "Recent Member Safety Check-Ins (${checkIns.size})",
                style = MaterialTheme.typography.labelLarge
            )
            checkIns.take(6).forEach { checkIn ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${checkIn.displayName} • ${checkIn.locality}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(Locale.US, "%.3f, %.3f", checkIn.latitude, checkIn.longitude),
                        style = MaterialTheme.typography.labelSmall,
                        color = BotswanaSkyBlue
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportSafetyAlertDialog(
    defaultCity: String,
    onDismiss: () -> Unit,
    onSubmit: (
        alertType: SafetyAlertType,
        subjectName: String,
        city: String,
        locality: String,
        latitude: Double,
        longitude: Double,
        details: String,
        contactHint: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedType by remember { mutableStateOf(SafetyAlertType.MISSING_PERSON) }
    var subjectName by remember { mutableStateOf("") }
    var cityInput by remember { mutableStateOf(defaultCity.ifBlank { "Gaborone" }) }
    var localityInput by remember { mutableStateOf(defaultCity.ifBlank { "Gaborone" }) }
    var latitude by remember { mutableStateOf(0.0) }
    var longitude by remember { mutableStateOf(0.0) }
    var details by remember { mutableStateOf("") }
    var contactHint by remember { mutableStateOf("") }
    var isFetchingGps by remember { mutableStateOf(false) }
    var gpsAttached by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    fun captureCurrentGps() {
        scope.launch {
            isFetchingGps = true
            try {
                SafetyLocationHelper.getCurrentForegroundLocation(context, cityInput)?.let { loc ->
                    cityInput = loc.city
                    localityInput = loc.locality
                    latitude = loc.latitude
                    longitude = loc.longitude
                    gpsAttached = true
                }
            } finally {
                isFetchingGps = false
            }
        }
    }

    val gpsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) captureCurrentGps()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.ReportProblem,
                contentDescription = null,
                tint = SafetyCrimson
            )
        },
        title = { Text("Botswana Safety & Trafficking Report") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Missing-person alerts notify verified users in Botswana. Trafficking tips and SOS stay confidential to you & the safety desk.",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SafetyAlertType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PgpBadgeYellow,
                                selectedLabelColor = PgpBadgeInk
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = subjectName,
                    onValueChange = { if (it.length <= 80) subjectName = it },
                    label = {
                        Text(
                            if (selectedType == SafetyAlertType.MISSING_PERSON) {
                                "Missing person's name"
                            } else {
                                "Person / vehicle / route name"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = localityInput,
                    onValueChange = { if (it.length <= 120) localityInput = it },
                    label = { Text("Last seen Botswana area / ward") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        if (SafetyLocationHelper.hasLocationPermission(context)) {
                            captureCurrentGps()
                        } else {
                            gpsPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    enabled = !isFetchingGps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            isFetchingGps -> "Reading GPS..."
                            gpsAttached -> "GPS Attached ($localityInput)"
                            else -> "Attach Current GPS Location"
                        }
                    )
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { if (it.length <= 500) details = it },
                    label = { Text("Clothing, time last seen, or incident details") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = contactHint,
                    onValueChange = { if (it.length <= 80) contactHint = it },
                    label = { Text("Police station / family contact (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (localError != null) {
                    Text(
                        text = localError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanSubject = subjectName.trim()
                    val cleanLocality = localityInput.trim()
                    val cleanDetails = details.trim()
                    localError = when {
                        cleanSubject.length < 2 -> "Please enter a name or subject (at least 2 characters)."
                        cleanLocality.length < 2 -> "Please enter the Botswana area."
                        cleanDetails.length < 4 -> "Please enter incident or description details."
                        else -> null
                    }
                    if (localError == null) {
                        onSubmit(
                            selectedType,
                            cleanSubject,
                            cityInput.trim().ifBlank { cleanLocality.take(40) },
                            cleanLocality,
                            latitude,
                            longitude,
                            cleanDetails,
                            contactHint.trim().takeIf { it.isNotBlank() }
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = SafetyCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("submit_safety_alert_button")
            ) {
                Text("Submit Alert")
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
