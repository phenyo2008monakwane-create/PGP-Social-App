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
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.model.AgeBracket
import com.example.ui.components.LiveCameraCaptureBox
import com.example.ui.components.ProfileIdentityBadges
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.util.DeviceEnvironment
import com.example.util.IdentityLockHelper
import com.example.viewmodel.DeleteAccountState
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
        omangHash: String,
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
    singleAccountConflictMessage: String? = null,
    deleteAccountState: DeleteAccountState = DeleteAccountState.Idle,
    onDeleteAccount: (() -> Unit)? = null,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    val isDeleting = deleteAccountState is DeleteAccountState.Deleting
    if (!singleAccountConflictMessage.isNullOrBlank()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .border(1.5.dp, MaterialTheme.colorScheme.error, RoundedCornerShape(24.dp))
                    .testTag("single_account_conflict_card")
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = CircleShape,
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "Single account lock",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Text(
                        text = "One Account Per Person",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = singleAccountConflictMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "To prevent spam, impersonation, and reward farming, PGP Social enforces one account per Omang ID, +267 number, and device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onSignOut,
                        enabled = !isDeleting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PgpBadgeYellow,
                            contentColor = PgpBadgeInk
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("single_account_sign_out_button")
                    ) {
                        Text("Sign Out & Use Original Account", fontWeight = FontWeight.Bold)
                    }
                    if (onDeleteAccount != null) {
                        TextButton(
                            onClick = { showDeleteDialog = true },
                            enabled = !isDeleting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("conflict_delete_account_button")
                        ) {
                            Text(
                                text = if (isDeleting) "Deleting Account..." else stringResource(R.string.delete_account_title),
                                color = SafetyCrimson,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
        if (showDeleteDialog && onDeleteAccount != null) {
            DeleteAccountConfirmDialog(
                isDeleting = isDeleting,
                onDismiss = { showDeleteDialog = false },
                onConfirm = {
                    showDeleteDialog = false
                    onDeleteAccount()
                }
            )
        }
        return
    }

    val isEmulator = remember { DeviceEnvironment.isAndroidEmulator() }
    var emulatorPreviewMode by remember(isEmulator) { mutableStateOf(isEmulator) }
    var showLandingPage by remember { mutableStateOf(true) }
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

    BackHandler(enabled = !showLandingPage) {
        when {
            step > 0 -> step -= 1
            else -> showLandingPage = true
        }
    }

    if (showLandingPage) {
        VerificationLandingContent(
            isAnalyzing = verificationState is VerificationActionState.Analyzing || isDeleting,
            isDeleting = isDeleting,
            skipButtonLabel = skipButtonLabel,
            onStartVerification = {
                step = 0
                showLandingPage = false
            },
            onSkipVerification = { onSkipVerification(displayName, handle, phoneDigits, city) },
            onDeleteAccountClick = if (onDeleteAccount != null) {
                { showDeleteDialog = true }
            } else null,
            onSignOut = onSignOut,
            modifier = modifier
        )
        if (showDeleteDialog && onDeleteAccount != null) {
            DeleteAccountConfirmDialog(
                isDeleting = isDeleting,
                onDismiss = { showDeleteDialog = false },
                onConfirm = {
                    showDeleteDialog = false
                    onDeleteAccount()
                }
            )
        }
        return
    }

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
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showLandingPage = true },
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Verification overview",
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Botswana Verification",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Earn your Yellow PGP Badge (16+)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                                    IdentityLockHelper.hashOmangId(omangNumber),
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

@Composable
private fun VerificationLandingContent(
    isAnalyzing: Boolean,
    isDeleting: Boolean,
    skipButtonLabel: String,
    onStartVerification: () -> Unit,
    onSkipVerification: () -> Unit,
    onDeleteAccountClick: (() -> Unit)?,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.pgp_launcher_foreground),
                    contentDescription = "PGP Social",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Column {
                    Text(
                        text = "PGP Verified",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "OFFICIAL BADGE PORTAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = BotswanaSkyBlue
                    )
                }
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Sign Out")
            }
        }

        // Hero Verification Showcase Card
        Card(
            colors = CardDefaults.cardColors(containerColor = BotswanaSkyDeep),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = PgpBadgeYellow,
                    shape = CircleShape,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = stringResource(R.string.cd_yellow_pgp_badge),
                            tint = PgpBadgeInk,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.verification_landing_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = stringResource(R.string.verification_landing_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCAE3F5),
                    textAlign = TextAlign.Center
                )

                Surface(
                    color = Color.White.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sample Badge Preview",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFCAE3F5)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Motswana Creator",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                            ProfileIdentityBadges(
                                yellowBadge = true,
                                ceoBadge = false,
                                badgeSize = 18.dp
                            )
                        }
                    }
                }
            }
        }

        // Benefits Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Why Verify Your Omang?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TrustRow(
                    icon = Icons.Filled.Verified,
                    title = "Yellow PGP Verified Badge",
                    desc = "Prove you are a real Motswana (16+) with zero bots, screen-spoofs, or catfish accounts."
                )
                TrustRow(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = "Earn up to P100/Day",
                    desc = "Receive P0.50 per verified like from the 50% local ad pool and withdraw from P20 to Orange Money, MyZaka, or Smega."
                )
                TrustRow(
                    icon = Icons.Filled.PhotoCamera,
                    title = "Camera Studio & 3-Min Clips",
                    desc = "Post live photos and up to 3-minute clips directly to the fair 100-view baseline discovery queue."
                )
                TrustRow(
                    icon = Icons.Filled.Security,
                    title = "Botswana Data Protection & 1-Account Rule",
                    desc = "Raw Omang images are discarded right after AI face matching. Multiple accounts per Omang, +267 number, or device are strictly blocked."
                )
            }
        }

        // 3-Step Roadmap
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Takes Under 60 Seconds • 3 Simple Steps",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LandingStepRow("1", "Botswana +267 mobile & Omang number (last 4 digits saved)")
                LandingStepRow("2", "Live physical Omang card front scan (camera only)")
                LandingStepRow("3", "2-second live selfie prompt matching your Omang photo")
            }
        }

        // Primary CTA + Skip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onStartVerification,
                enabled = !isAnalyzing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PgpBadgeYellow,
                    contentColor = PgpBadgeInk
                ),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("landing_start_verification_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Verified,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.verification_landing_cta),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(
                onClick = onSkipVerification,
                enabled = !isAnalyzing,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("landing_skip_verification_button")
            ) {
                Text(
                    text = if (skipButtonLabel == "Skip for Now") "Skip for Now (Browse Mode)" else skipButtonLabel,
                    textAlign = TextAlign.Center
                )
            }

            if (onDeleteAccountClick != null) {
                TextButton(
                    onClick = onDeleteAccountClick,
                    enabled = !isAnalyzing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("landing_delete_account_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteForever,
                        contentDescription = null,
                        tint = SafetyCrimson,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isDeleting) "Deleting Account..." else stringResource(R.string.delete_account_title),
                        color = SafetyCrimson,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DeleteAccountConfirmDialog(
    isDeleting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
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
                text = "This action cannot be undone. All of your posts, profile data, and single-account locks on PGP Social will be erased forever.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SafetyCrimson,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_onboarding_delete_account_button")
            ) {
                Text("Yes, Delete Forever", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Keep Account")
            }
        }
    )
}

@Composable
private fun LandingStepRow(number: String, description: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = BotswanaSkyBlue,
            shape = CircleShape,
            modifier = Modifier.size(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

