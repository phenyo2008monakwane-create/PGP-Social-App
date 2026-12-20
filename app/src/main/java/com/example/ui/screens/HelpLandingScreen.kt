package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.GeminiKeyStore
import com.example.data.HelpChatMessage
import com.example.data.HelpGuideTopic
import com.example.data.HelpGuidesCatalog
import com.example.firebase.AppCheckConfigSnapshot
import com.example.firebase.AppCheckHealthState
import com.example.firebase.readAppCheckConfigSnapshot
import com.example.model.UserPrivateProfile
import com.example.ui.components.AppCheckSetupBottomSheet
import com.example.ui.components.DirectGeminiSetupSheet
import com.example.ui.theme.BotswanaSkyBlue
import com.example.ui.theme.BotswanaSkyDeep
import com.example.ui.theme.PgpBadgeInk
import com.example.ui.theme.PgpBadgeYellow
import com.example.ui.theme.SafetyCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldContainer
import com.example.util.BitmapUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

data class HelpErrorBanner(
    val message: String,
    val isAppCheckError: Boolean = false,
    val isGeminiKeyError: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpLandingScreen(
    profile: UserPrivateProfile,
    messages: List<HelpChatMessage>,
    isGenerating: Boolean,
    errorBanner: HelpErrorBanner?,
    isCeo: Boolean = false,
    appCheckHealthState: AppCheckHealthState = AppCheckHealthState.Ready,
    appCheckConfig: AppCheckConfigSnapshot? = null,
    onAskQuestion: (String) -> Unit,
    onAskWithImage: ((String, String) -> Unit)? = null,
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onOpenReportsHub: () -> Unit,
    onTestAppCheckConnection: () -> Unit = {},
    onCopyFeedback: (String) -> Unit = {},
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolvedAppCheckConfig = remember(context, appCheckConfig) {
        appCheckConfig ?: readAppCheckConfigSnapshot(context)
    }

    var hasAdminKey by remember(isCeo) {
        mutableStateOf(isCeo && GeminiKeyStore.hasAdminPersonalKey(context))
    }
    var showAdminControlsSheet by remember { mutableStateOf(false) }
    var showAppCheckSheet by remember { mutableStateOf(false) }

    var questionInput by remember { mutableStateOf("") }
    var attachedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var attachedBase64 by remember { mutableStateOf<String?>(null) }
    var guideSearch by remember { mutableStateOf("") }
    var expandedGuideId by remember { mutableStateOf<String?>(HelpGuidesCatalog.offlineGuides.first().id) }

    // Real Android Text-to-Speech so Gemini can read replies aloud
    var speakingMessageId by remember { mutableStateOf<String?>(null) }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var instance: TextToSpeech? = null
        try {
            instance = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    try {
                        instance?.language = Locale.getDefault()
                        ttsReady = true
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Exception) {
        }
        instance
    }

    DisposableEffect(tts) {
        onDispose {
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {
            }
        }
    }

    // Zero-permission Android Photo Picker so users can ask Gemini about any photo
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val pair = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val raw = BitmapFactory.decodeStream(stream) ?: return@use null
                            val resized = BitmapUtils.resizeBitmap(raw, 768)
                            val b64 = BitmapUtils.toBase64DataUri(resized, maxDimension = 768, quality = 78)
                            resized to b64
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (pair != null) {
                    attachedBitmap = pair.first
                    attachedBase64 = pair.second
                }
            }
        }
    }

    // Built-in Android Voice Input (zero extra permission needed!)
    val voiceInputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                questionInput = if (questionInput.isBlank()) spoken else "${questionInput.trim()} $spoken"
            }
        }
    }

    val filteredGuides = remember(guideSearch) {
        val q = guideSearch.trim().lowercase()
        if (q.isEmpty()) {
            HelpGuidesCatalog.offlineGuides
        } else {
            HelpGuidesCatalog.offlineGuides.filter { topic ->
                q in topic.title.lowercase() ||
                    q in topic.summary.lowercase() ||
                    q in topic.category.lowercase() ||
                    topic.steps.any { q in it.lowercase() }
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, isGenerating) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(
                minOf(messages.size + 1, listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
            )
        }
    }

    val submitCurrentQuestion = {
        val cleaned = questionInput.trim()
        val img = attachedBase64
        if ((cleaned.isNotEmpty() || !img.isNullOrBlank()) && !isGenerating) {
            questionInput = ""
            attachedBitmap = null
            attachedBase64 = null
            if (!img.isNullOrBlank() && onAskWithImage != null) {
                onAskWithImage(cleaned.ifBlank { "Describe this photo and help me with it." }, img)
            } else {
                onAskQuestion(cleaned)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("help_landing_screen"),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("help_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                        Column {
                            Text(
                                text = "Gemini AI",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Voice, Photos & Chat • Protected",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isCeo) {
                            IconButton(
                                onClick = { showAdminControlsSheet = true },
                                modifier = Modifier.testTag("help_settings_key_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Key,
                                    contentDescription = "Admin Gemini Controls",
                                    tint = if (hasAdminKey || appCheckHealthState is AppCheckHealthState.Verified) {
                                        VerifiedEmerald
                                    } else {
                                        PgpBadgeYellow
                                    }
                                )
                            }
                        }
                        if (messages.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    try {
                                        tts?.stop()
                                    } catch (_: Exception) {
                                    }
                                    speakingMessageId = null
                                    onClearChat()
                                },
                                enabled = !isGenerating,
                                modifier = Modifier.testTag("help_clear_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = "Clear Chat",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (attachedBitmap != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Box {
                                Image(
                                    bitmap = attachedBitmap!!.asImageBitmap(),
                                    contentDescription = "Attached photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, BotswanaSkyBlue, RoundedCornerShape(12.dp))
                                )
                            }
                            Text(
                                text = "Photo attached — ask Gemini anything about it",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    attachedBitmap = null
                                    attachedBase64 = null
                                },
                                modifier = Modifier.testTag("help_remove_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove attached photo",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isGenerating,
                            modifier = Modifier.testTag("help_attach_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddPhotoAlternate,
                                contentDescription = "Attach photo to ask Gemini",
                                tint = BotswanaSkyBlue
                            )
                        }
                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { if (it.length <= 1200) questionInput = it },
                            placeholder = { Text("Ask Gemini...") },
                            singleLine = false,
                            maxLines = 3,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitCurrentQuestion() }),
                            shape = RoundedCornerShape(22.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BotswanaSkyBlue,
                                cursorColor = BotswanaSkyBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("help_question_input")
                        )
                        IconButton(
                            onClick = {
                                try {
                                    val voiceIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(
                                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                        )
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Gemini...")
                                    }
                                    voiceInputLauncher.launch(voiceIntent)
                                } catch (_: Exception) {
                                    onCopyFeedback("Voice typing is not available on this phone.")
                                }
                            },
                            enabled = !isGenerating,
                            modifier = Modifier.testTag("help_voice_input_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Speak to Gemini",
                                tint = BotswanaSkyBlue
                            )
                        }
                        Surface(
                            color = if ((questionInput.isNotBlank() || attachedBase64 != null) && !isGenerating) {
                                PgpBadgeYellow
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape
                        ) {
                            IconButton(
                                onClick = submitCurrentQuestion,
                                enabled = (questionInput.isNotBlank() || attachedBase64 != null) && !isGenerating,
                                modifier = Modifier.testTag("help_send_button")
                            ) {
                                if (isGenerating) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = BotswanaSkyDeep,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send to Gemini",
                                        tint = if (questionInput.isNotBlank() || attachedBase64 != null) {
                                            PgpBadgeInk
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("help_list")
        ) {
            item {
                HelpHeroBanner(
                    firstName = profile.displayName.substringBefore(" ").ifBlank { "Creator" },
                    isCeo = isCeo,
                    isAdminReady = hasAdminKey || appCheckHealthState is AppCheckHealthState.Verified,
                    onOpenAdminControls = { showAdminControlsSheet = true }
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Try Asking Gemini",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HelpGuidesCatalog.quickPrompts.forEachIndexed { idx, promptText ->
                            AssistChip(
                                onClick = {
                                    if (!isGenerating) onAskQuestion(promptText)
                                },
                                label = { Text(promptText) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = BotswanaSkyBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("help_quick_prompt_$idx")
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                HelpChatBubble(
                    message = msg,
                    isSpeaking = speakingMessageId == msg.id,
                    onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Gemini Reply", msg.text))
                        onCopyFeedback("Reply copied!")
                    },
                    onToggleSpeak = {
                        if (!ttsReady || tts == null) {
                            onCopyFeedback("Voice playback is still warming up on this phone.")
                            return@HelpChatBubble
                        }
                        if (speakingMessageId == msg.id) {
                            tts.stop()
                            speakingMessageId = null
                        } else {
                            tts.stop()
                            speakingMessageId = msg.id
                            tts.speak(msg.text.take(3500), TextToSpeech.QUEUE_FLUSH, null, msg.id)
                        }
                    }
                )
            }

            if (errorBanner != null) {
                item {
                    val isAdminSetupPrompt = isCeo && (errorBanner.isGeminiKeyError || errorBanner.isAppCheckError)
                    Surface(
                        color = if (isAdminSetupPrompt) {
                            PgpBadgeYellow.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isAdminSetupPrompt) PgpBadgeYellow else MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("help_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (isAdminSetupPrompt) PgpBadgeInk else MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = errorBanner.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isAdminSetupPrompt) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isAdminSetupPrompt) {
                                    Button(
                                        onClick = { showAdminControlsSheet = true },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = PgpBadgeYellow,
                                            contentColor = PgpBadgeInk
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("help_admin_controls_button")
                                    ) {
                                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Admin Controls", fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Dismiss")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    HorizontalDivider()
                    Text(
                        text = "Instant Self-Help Guides",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Works offline anytime—even with no internet or key",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = guideSearch,
                        onValueChange = { guideSearch = it },
                        placeholder = { Text("Search guides (TikTok video, music, Pula...)") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("help_guide_search_input")
                    )
                }
            }

            items(filteredGuides, key = { it.id }) { topic ->
                HelpGuideAccordionCard(
                    topic = topic,
                    expanded = expandedGuideId == topic.id,
                    onToggle = {
                        expandedGuideId = if (expandedGuideId == topic.id) null else topic.id
                    }
                )
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                tint = SafetyCrimson
                            )
                            Text(
                                text = "Still need the admin or safety team?",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Submit a report directly to the CEO Desk in the Reports & Safety Hub. For emergencies in Botswana, call Police on 999 or Childline on 116.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onOpenReportsHub,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("help_open_reports_button")
                        ) {
                            Text("Open Reports & Safety Hub")
                        }
                    }
                }
            }
        }
    }

    if (isCeo && showAdminControlsSheet) {
        DirectGeminiSetupSheet(
            onOpenAppCheckSheet = { showAppCheckSheet = true },
            onKeyUpdated = {
                hasAdminKey = GeminiKeyStore.hasAdminPersonalKey(context)
                if (hasAdminKey && (errorBanner?.isGeminiKeyError == true || errorBanner?.isAppCheckError == true)) {
                    onDismissError()
                }
            },
            onDismiss = { showAdminControlsSheet = false }
        )
    }

    if (isCeo && showAppCheckSheet) {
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
private fun HelpHeroBanner(
    firstName: String,
    isCeo: Boolean,
    isAdminReady: Boolean,
    onOpenAdminControls: () -> Unit
) {
    val pillText = when {
        isCeo && isAdminReady -> "Admin • Ready"
        isCeo -> "Admin Controls"
        else -> "Gemini AI"
    }
    val pillBg = if (isCeo && isAdminReady) VerifiedEmeraldContainer else PgpBadgeYellow
    val pillFg = if (isCeo && isAdminReady) VerifiedEmerald else PgpBadgeInk

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(BotswanaSkyDeep, BotswanaSkyBlue)
                ),
                shape = RoundedCornerShape(24.dp)
            )
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = PgpBadgeYellow,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Surface(
                    color = pillBg,
                    shape = RoundedCornerShape(999.dp),
                    modifier = if (isCeo) {
                        Modifier
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onOpenAdminControls)
                            .testTag("help_hero_status_pill")
                    } else {
                        Modifier.testTag("help_hero_status_pill")
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isCeo && isAdminReady -> Icons.Filled.CheckCircle
                                isCeo -> Icons.Filled.Key
                                else -> Icons.Filled.AutoAwesome
                            },
                            contentDescription = null,
                            tint = pillFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pillText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = pillFg
                        )
                    }
                }
            }
            Text(
                text = "Dumela $firstName! Ask Gemini",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "Speak with the mic, attach a photo, listen aloud, or chat about anything—capturing ideas, homework, writing, and PGP Social support anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun HelpChatBubble(
    message: HelpChatMessage,
    isSpeaking: Boolean,
    onCopy: () -> Unit,
    onToggleSpeak: () -> Unit
) {
    val thumbBitmap = remember(message.attachedImageBase64) {
        message.attachedImageBase64?.let { BitmapUtils.fromBase64DataUri(it) }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (message.isUser) BotswanaSkyBlue else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (message.isUser) 18.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 18.dp
            ),
            border = if (message.isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .widthIn(max = 315.dp)
                .testTag(if (message.isUser) "help_user_bubble" else "help_ai_bubble")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!message.isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = PgpBadgeYellow,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (message.isStreaming) "Gemini • typing..." else "Gemini",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = BotswanaSkyBlue
                        )
                    }
                }
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = "Sent photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Text(
                    text = message.text.ifBlank { "Thinking..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isUser) Color.White else MaterialTheme.colorScheme.onSurface
                )
                if (!message.isUser && !message.isStreaming && message.text.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = onToggleSpeak) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Stop reading" else "Read aloud",
                                tint = if (isSpeaking) SafetyCrimson else BotswanaSkyBlue,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy reply",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpGuideAccordionCard(
    topic: HelpGuideTopic,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Card(
        onClick = onToggle,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .testTag("help_guide_card_${topic.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = topic.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = BotswanaSkyBlue
                    )
                    Text(
                        text = topic.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = topic.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse guide" else "Expand guide",
                    tint = BotswanaSkyBlue
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider()
                    topic.steps.forEachIndexed { idx, step ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                color = PgpBadgeYellow.copy(alpha = 0.28f),
                                shape = CircleShape,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PgpBadgeInk
                                    )
                                }
                            }
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}
