package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.model.AgeBracket
import com.example.ui.components.LiveCameraCaptureBox
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.VerifiedEmerald
import com.example.util.DeviceEnvironment
import com.example.viewmodel.VerificationActionState

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(8.dp))

            // Brand Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.pgp_launcher_foreground),
                    contentDescription = "PGP Social App Icon",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Column {
                    Text(
                        text = "PGP Social",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "BOTSWANA • CAMERA-ONLY • 16+",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Hero Illustration Card
            Card(
                shape = RoundedCornerShape(24.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box {
                    Image(
                        painter = painterResource(id = R.drawable.hero_botswana_connect_1797486845796),
                        contentDescription = "Young Batswana friends taking a live selfie",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )
                    Surface(
                        color = BotswanaSkyDeep.copy(alpha = 0.84f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "Real Batswana. Zero Catfish. Fair Views.",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Trust Pillars
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrustRow(
                        icon = Icons.Filled.CameraAlt,
                        title = "Live Camera Engine Only",
                        desc = "Gallery uploads disabled. Liveness & anti-screen checks protect every post."
                    )
                    TrustRow(
                        icon = Icons.Filled.Badge,
                        title = "Omang + Selfie Yellow Badge",
                        desc = "Age 16+ Botswana ID verification unlocks posting and P100/day Pula payouts."
                    )
                    TrustRow(
                        icon = Icons.Filled.Lock,
                        title = "Permanent Connections + Safety",
                        desc = "Follows spark instant Dumela icebreakers, backed by one-tap Block & Report."
                    )
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            GoogleSignInButton(
                onAuthSuccess = {
                    errorMessage = null
                    onAuthSuccess()
                },
                onAuthError = { msg -> errorMessage = msg },
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Protected under Botswana Data Protection Act compliance. No raw Omang photos are stored publicly.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrustRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OmangVerificationScreen(
    verificationState: VerificationActionState,
    onSubmitVerification: (
        displayName: String,
        handle: String,
        phoneE164: String,
        city: String,
        omangLast4: String,
        ageBracket: AgeBracket,
        guardianConsent: Boolean,
        guardianPhone: String?,
        dataProtectionConsent: Boolean,
        livenessPrompt: String,
        omangBitmap: Bitmap,
        selfieFrames: List<Bitmap>,
        emulatorPreviewMode: Boolean
    ) -> Unit,
    onSkipVerification: (
        displayName: String,
        handle: String,
        phoneDigits: String,
        city: String
    ) -> Unit,
    skipButtonLabel: String = "Skip for Now",
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isEmulator = remember { DeviceEnvironment.isAndroidEmulator() }
    var emulatorPreviewMode by remember(isEmulator) { mutableStateOf(isEmulator) }
    var step by remember { mutableIntStateOf(0) } // 0: Details & Consent, 1: Live Omang, 2: Live Selfie
    var displayName by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var phoneDigits by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Gaborone") }
    var omangNumber by remember { mutableStateOf("") }
    var ageBracket by remember { mutableStateOf(AgeBracket.AGE_18_PLUS) }
    var guardianConsent by remember { mutableStateOf(false) }
    var guardianDigits by remember { mutableStateOf("") }
    var dataProtectionConsent by remember { mutableStateOf(false) }

    var omangBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selfieFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var formError by remember { mutableStateOf<String?>(null) }

    val livenessPrompts = remember {
        listOf(
            "Blink once and give a natural smile",
            "Turn head slightly right and look back",
            "Nod gently toward the camera"
        )
    }
    var promptIdx by remember { mutableIntStateOf(0) }
    val activePrompt = livenessPrompts[promptIdx]

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Botswana Verification",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Earn your Yellow PGP Badge (16+)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Sign Out")
            }
        }

        // Stepper indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("1. +267 & Omang", "2. Live Omang", "3. Liveness Selfie").forEachIndexed { idx, label ->
                Surface(
                    color = if (step >= idx) BotswanaSkyBlue else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (step >= idx) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                    )
                }
            }
        }

        // Skip Verification option (Browse Feed & Chat now, verify Omang anytime later)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Want to explore first?",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Browse the feed & chat now. Verify Omang later to post or withdraw.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { onSkipVerification(displayName, handle, phoneDigits, city) },
                    enabled = verificationState !is VerificationActionState.Analyzing,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("skip_verification_button")
                ) {
                    Text(skipButtonLabel)
                }
            }
        }

        when (step) {
            0 -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Full Name (per Omang)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_name_input")
                        )
                        OutlinedTextField(
                            value = handle,
                            onValueChange = { handle = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' } },
                            label = { Text("Username Handle") },
                            prefix = { Text("@") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_handle_input")
                        )
                        OutlinedTextField(
                            value = phoneDigits,
                            onValueChange = { phoneDigits = it.filter(Char::isDigit).take(8) },
                            label = { Text("Botswana Mobile Number (+267)") },
                            prefix = { Text("+267 ") },
                            placeholder = { Text("71234567") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_phone_input")
                        )
                        OutlinedTextField(
                            value = city,
                            onValueChange = { city = it },
                            label = { Text("City / Village (e.g. Gaborone, Francistown, Maun)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = omangNumber,
                            onValueChange = { omangNumber = it.filter(Char::isDigit).take(9) },
                            label = { Text("Botswana Omang Number (9 digits, Age 16+)") },
                            supportingText = { Text("Only the last 4 digits are masked & saved after AI check.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_omang_input")
                        )

                        Text(
                            text = "Age Group (Omang issued at 16+)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AgeBracket.entries.forEach { bracket ->
                                FilterChip(
                                    selected = ageBracket == bracket,
                                    onClick = { ageBracket = bracket },
                                    label = { Text(bracket.label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PgpBadgeYellow,
                                        selectedLabelColor = PgpBadgeInk
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }

                        if (ageBracket == AgeBracket.AGE_16_17) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = guardianConsent,
                                            onCheckedChange = { guardianConsent = it }
                                        )
                                        Text(
                                            text = "Parent / guardian consent & linked mobile money verification confirmed for 16–17 account.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    OutlinedTextField(
                                        value = guardianDigits,
                                        onValueChange = { guardianDigits = it.filter(Char::isDigit).take(8) },
                                        label = { Text("Guardian Mobile (+267)") },
                                        prefix = { Text("+267 ") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = dataProtectionConsent,
                                onCheckedChange = { dataProtectionConsent = it },
                                modifier = Modifier.testTag("dpa_consent_checkbox")
                            )
                            Text(
                                text = "I consent under the Botswana Data Protection Act. Raw Omang photos are deleted immediately after AI liveness & face matching.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        if (formError != null) {
                            Text(
                                text = formError!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Button(
                            onClick = {
                                formError = when {
                                    displayName.trim().length < 2 -> "Enter your full name."
                                    handle.trim().length < 2 -> "Enter a handle (at least 2 characters)."
                                    phoneDigits.length !in 7..8 -> "Enter a valid 7–8 digit +267 Botswana number."
                                    omangNumber.length != 9 -> "Enter your 9-digit Botswana Omang number."
                                    ageBracket == AgeBracket.AGE_16_17 && !guardianConsent ->
                                        "Guardian consent is required for ages 16–17."
                                    !dataProtectionConsent ->
                                        "Accept Botswana Data Protection Act consent to continue."
                                    else -> null
                                }
                                if (formError == null) step = 1
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("verify_step1_next_button")
                        ) {
                            Text("Continue to Live Omang Scan")
                        }
                    }
                }
            }

            1 -> {
                Text(
                    text = "Step 2: Capture Physical Omang Card (Live Camera Only)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (omangBitmap == null) {
                    LiveCameraCaptureBox(
                        title = "Omang Front Scan",
                        subtitle = "Hold your physical Omang in good light. Do not scan another screen.",
                        defaultFrontCamera = false,
                        onFramesCaptured = { frames -> omangBitmap = frames.firstOrNull() },
                        modifier = Modifier.height(380.dp)
                    )
                } else {
                    Image(
                        bitmap = omangBitmap!!.asImageBitmap(),
                        contentDescription = "Captured Omang preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { step = 2 },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("verify_step2_next_button")
                        ) {
                            Text("Continue to Live Selfie", textAlign = TextAlign.Center)
                        }
                        OutlinedButton(
                            onClick = { omangBitmap = null },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Retake Omang", textAlign = TextAlign.Center)
                        }
                    }
                }
                OutlinedButton(
                    onClick = { step = 0 },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Back to Details")
                }
            }

            2 -> {
                Text(
                    text = "Step 3: 2-Second Liveness Selfie Scan",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Liveness Prompt",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = activePrompt,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        OutlinedButton(
                            onClick = { promptIdx = (promptIdx + 1) % livenessPrompts.size },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "New prompt", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (isEmulator) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Emulator Virtual Camera Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Android Emulator renders a synthetic room instead of a live webcam. Keep on to pass preview verification.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Switch(
                                checked = emulatorPreviewMode,
                                onCheckedChange = { emulatorPreviewMode = it },
                                modifier = Modifier.testTag("emulator_preview_switch")
                            )
                        }
                    }
                }

                if (selfieFrames.isEmpty()) {
                    LiveCameraCaptureBox(
                        title = "Live Liveness Selfie",
                        subtitle = activePrompt,
                        defaultFrontCamera = true,
                        livenessBurstMode = true,
                        onFramesCaptured = { frames -> selfieFrames = frames },
                        modifier = Modifier.height(380.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        selfieFrames.take(2).forEachIndexed { idx, frame ->
                            Image(
                                bitmap = frame.asImageBitmap(),
                                contentDescription = "Liveness frame ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val omang = omangBitmap ?: return@Button
                                if (selfieFrames.isEmpty()) return@Button
                                onSubmitVerification(
                                    displayName.trim(),
                                    handle.trim(),
                                    "+267$phoneDigits",
                                    city.trim(),
                                    omangNumber.takeLast(4),
                                    ageBracket,
                                    guardianConsent,
                                    guardianDigits.takeIf { it.length >= 7 }?.let { "+267$it" },
                                    dataProtectionConsent,
                                    activePrompt,
                                    omang,
                                    selfieFrames,
                                    emulatorPreviewMode
                                )
                            },
                            enabled = verificationState !is VerificationActionState.Analyzing,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PgpBadgeYellow,
                                contentColor = PgpBadgeInk
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("submit_verification_button")
                        ) {
                            Text(
                                text = "Verify & Claim Yellow Badge",
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                        OutlinedButton(
                            onClick = { selfieFrames = emptyList() },
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Retake Selfie", textAlign = TextAlign.Center)
                        }
                    }
                }

                when (verificationState) {
                    is VerificationActionState.Analyzing -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Text(
                                    text = "Running AI liveness, anti-moiré & Omang face match...",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    is VerificationActionState.Rejected -> {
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
                                        text = "Verification Not Approved",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                                Text(
                                    text = verificationState.outcome.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    is VerificationActionState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = verificationState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                    is VerificationActionState.Verified -> {
                        Surface(
                            color = VerifiedEmerald.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = VerifiedEmerald)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Yellow PGP Badge Verified!",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                    VerificationActionState.Idle -> Unit
                }

                OutlinedButton(
                    onClick = { step = 1 },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Back to Omang")
                }
            }
        }
    }
}
