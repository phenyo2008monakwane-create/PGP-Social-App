package com.example.data

import android.content.Context
import android.util.Log
import com.example.firebase.AppCheckDiagnosticsStore
import com.example.firebase.activeAppCheckProviderLabel
import com.example.firebase.currentAppVersionLabel
import com.example.util.BitmapUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class HelpChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val attachedImageBase64: String? = null
)

data class HelpGuideTopic(
    val id: String,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val category: String
)

class GeminiApiException(
    val isKeyMissingOrInvalid: Boolean,
    val friendlyMessage: String,
    cause: Throwable? = null
) : Exception(friendlyMessage, cause)

object HelpGuidesCatalog {
    val quickPrompts: List<String> = listOf(
        "Write a catchy caption for my Gaborone clip",
        "Give me 5 viral TikTok-style video ideas for Botswana",
        "Explain something simply like real Gemini",
        "Help me write a polite business message",
        "How do I earn & withdraw Pula on PGP Social?"
    )

    val offlineGuides: List<HelpGuideTopic> = listOf(
        HelpGuideTopic(
            id = "gemini_help",
            title = "Using Gemini AI (Voice, Photos & Chat)",
            summary = "Ask anything safely with no setup needed for members.",
            category = "Gemini AI",
            steps = listOf(
                "Type any question, tap the microphone to speak, or attach a photo to ask Gemini about it.",
                "Tap the speaker icon on any reply to listen aloud, or tap Copy to reuse captions and messages.",
                "Your chat works cleanly with zero API keys stored inside the app."
            )
        ),
        HelpGuideTopic(
            id = "face_check",
            title = "How Face Check Works (Built-In On-Device)",
            summary = "Your face is matched right on your phone against your verified Omang selfie.",
            category = "Studio",
            steps = listOf(
                "PGP Social verifies your live face directly on your phone using Google ML Kit.",
                "Keep your face well-lit and facing the camera so your live capture matches your registration selfie.",
                "If filming with friends, turn on the Group Video Rule (30%+ face presence)."
            )
        ),
        HelpGuideTopic(
            id = "omang_verify",
            title = "Omang & Yellow Badge Verification",
            summary = "How to unlock posting and paid verified likes (16+).",
            category = "Identity",
            steps = listOf(
                "Open Profile -> Open Verification Landing Page.",
                "Capture a clear live photo of your physical 16+ Omang card (no screenshots or screens).",
                "Follow the live selfie prompt so liveness and face match pass.",
                "Once verified, your Yellow PGP Badge unlocks live posting and P0.50 per verified like."
            )
        ),
        HelpGuideTopic(
            id = "music_audio",
            title = "TikTok-Style Video, Countdown & Synced Music",
            summary = "Multi-take pause/resume recording and music that stops right when the clip ends.",
            category = "Studio",
            steps = listOf(
                "Choose 15s, 30s, 60s, or 3m in Studio before hitting record.",
                "Use Flash, Grid, Zoom (pinch or tap 1x/2x), and the 3s/10s Countdown timer on the right side.",
                "Pause and resume recording to film multiple clips in one video—just like TikTok.",
                "Imported music plays along while recording or previewing and ends cleanly right with the clip."
            )
        ),
        HelpGuideTopic(
            id = "wallet_payouts",
            title = "Pula Creator Wallet & Withdrawals",
            summary = "How verified likes turn into real Pula payouts.",
            category = "Earnings",
            steps = listOf(
                "Every verified like on your published post earns P0.50, up to P100.00 per day.",
                "Minimum withdrawal amount is P20.00.",
                "Open Profile -> Creator Pula Wallet to request a payout to Orange Money, MyZaka, or Smega.",
                "Track pending and completed payout status directly in your Wallet screen."
            )
        ),
        HelpGuideTopic(
            id = "analytics_badges",
            title = "Analytics, 100-View Boost & Badges",
            summary = "How fair discovery and 5-clip talent badges work.",
            category = "Growth",
            steps = listOf(
                "Every new live post enters round-robin discovery for 100 fair baseline views.",
                "Open Analytics from Feed or Profile to track views, likes, 7-day Pula trends, and top posts.",
                "Publish 5 matching live video clips in Comedian, Vlogger, Dancer, Singer, or Storyteller to earn its badge."
            )
        ),
        HelpGuideTopic(
            id = "safety_admin",
            title = "Reports, Botswana Safety & Admin Help",
            summary = "How to escalate urgent issues when the admin is away.",
            category = "Safety",
            steps = listOf(
                "Tap the Reports tab to submit a content report, check your submitted reports, or send a safety alert.",
                "For real emergencies in Botswana, call Police on 999 or Childline on 116 immediately.",
                "Non-urgent account deletion is always available under Profile -> Danger Zone."
            )
        )
    )
}

class HelpAssistantRepository {

    private fun buildSystemPromptText(): String = """
        You are Gemini, a warm, smart, helpful AI assistant inside PGP Social Botswana.
        Work just like Gemini on Android phones: answer ANY safe, helpful question clearly and naturally—everyday questions, study & homework, coding, writing captions/scripts/emails, brainstorming, math, cooking, business advice, English & Setswana translations, analyzing attached photos, AND PGP Social app help!
        Keep responses easy to read on a phone screen using clean short paragraphs or simple numbered steps.

        When the user asks about PGP Social (version ${currentAppVersionLabel()}), use these exact facts:
        - Camera-only social platform for Botswana (16+), no gallery uploads for photos/videos.
        - TikTok-style Camera Studio supports 15s/30s/60s/3m limits, 3s/10s countdown timer, flash/torch, pinch & tap zoom, rule-of-thirds grid, tap-to-focus, and Pause/Resume multi-take video recording.
        - Imported music ends and stops strictly in sync with the video clip end (no bleeding past the clip).
        - Omang + live selfie verification unlocks the Yellow PGP Badge, live posting, and P0.50 per verified like.
        - Built-in On-Device Face Verification (ML Kit) matches your live selfie against your verified registration photo right on the phone.
        - Solo posts need ~60%+ face match; enabling Group Video Rule on video clips lowers the requirement to 30%+.
        - Fair discovery gives every live post round-robin rotation for 100 baseline views.
        - Creator Specialty Badges: 5 matching live video clips unlock Comedian, Vlogger, Dancer, Singer, or Storyteller badges.
        - Pula Creator Wallet: P0.50 per verified like, P100.00 daily cap, P20.00 minimum withdrawal via Orange Money, MyZaka, or Smega.
        - Safety: report posts/chats in the Reports tab. For real emergencies in Botswana, always share Police 999 and Childline 116.
        - Never ask users for passwords, API keys, or raw Omang ID numbers.
    """.trimIndent()

    private val systemPromptContent by lazy {
        content(role = "system") { text(buildSystemPromptText()) }
    }

    private fun buildFirebaseModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPromptContent,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryFirebaseModel by lazy {
        buildFirebaseModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackFirebaseModel by lazy {
        buildFirebaseModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isAppCheckError(e: Throwable): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "app check" in msg ||
            "appcheck" in msg ||
            "attestation" in msg ||
            ("403" in msg && ("firebase" in msg || "token" in msg))
    }

    private fun isTransientError(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                listOf("unavailable", "overloaded", "high demand", "resource exhausted", "quota", "rate limit", "deadline exceeded")
                    .any { it in msg }
        }
        return false
    }

    /**
     * Streams a Gemini answer securely for ALL users via keyless Firebase AI Logic (zero API key in APK).
     * Only when the verified CEO/Admin (isCeo == true) has saved a private personal key on their own phone
     * does it route directly using that device-local key.
     */
    fun streamHelpAnswer(
        context: Context,
        question: String,
        recentHistory: List<HelpChatMessage>,
        userCity: String,
        isVerified: Boolean,
        isCeo: Boolean = false,
        attachedImageBase64: String? = null
    ): Flow<String> {
        val adminPersonalKey = if (isCeo) GeminiKeyStore.getAdminSavedKey(context) else null
        return if (adminPersonalKey != null) {
            streamWithAdminPersonalKey(
                apiKey = adminPersonalKey,
                question = question,
                recentHistory = recentHistory,
                userCity = userCity,
                isVerified = isVerified,
                attachedImageBase64 = attachedImageBase64
            )
        } else {
            streamWithKeylessFirebaseAi(
                question = question,
                recentHistory = recentHistory,
                userCity = userCity,
                isVerified = isVerified,
                isCeo = isCeo,
                attachedImageBase64 = attachedImageBase64
            )
        }
    }

    private fun streamWithKeylessFirebaseAi(
        question: String,
        recentHistory: List<HelpChatMessage>,
        userCity: String,
        isVerified: Boolean,
        isCeo: Boolean,
        attachedImageBase64: String?
    ): Flow<String> = flow {
        val remainingCooldown = AppCheckDiagnosticsStore.remainingCooldownSeconds()
        if (remainingCooldown > 0L) {
            throw AppCheckVerificationException(
                rawDetail = "App Check cooldown active (${remainingCooldown}s remaining)",
                providerLabel = activeAppCheckProviderLabel,
                isThrottleOrAttestationFailure = true,
                friendlyMessage = if (isCeo) {
                    "Keyless Firebase AI is paused (${remainingCooldown}s cooldown). Open Admin Gemini Controls to finish App Check or use your private device key."
                } else {
                    "Gemini is temporarily unavailable right now. Please try again in a moment or browse the Instant Self-Help Guides below."
                }
            )
        }

        val historyText = recentHistory
            .takeLast(12)
            .filter { it.text.isNotBlank() }
            .joinToString("\n") { msg ->
                if (msg.isUser) "User: ${msg.text.take(800)}" else "Assistant: ${msg.text.take(1500)}"
            }

        val attachedBmp = attachedImageBase64?.let { BitmapUtils.fromBase64DataUri(it) }
        val promptContent = content {
            if (attachedBmp != null) {
                image(attachedBmp)
            }
            text(
                buildString {
                    appendLine("User context: city=$userCity, yellowBadgeVerified=$isVerified")
                    if (historyText.isNotBlank()) {
                        appendLine("Recent conversation:")
                        appendLine(historyText)
                        appendLine()
                    }
                    append("User question: ")
                    append(question.trim().ifBlank { "Describe this photo and help me with it." }.take(1200))
                }
            )
        }

        val streamedBuffer = StringBuilder()
        var succeeded = false
        var shouldFallback = false

        try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                primaryFirebaseModel.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        streamedBuffer.append(delta)
                        emit(streamedBuffer.toString())
                    }
                }
            }
            succeeded = streamedBuffer.isNotBlank()
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase AI model timed out; failing over to $FALLBACK_MODEL", e)
            shouldFallback = streamedBuffer.isEmpty()
            if (!shouldFallback) throw Exception("Response timed out. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckError(e)) {
                val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "App Check token is invalid."
                throw AppCheckVerificationException(
                    rawDetail = raw,
                    providerLabel = activeAppCheckProviderLabel,
                    isThrottleOrAttestationFailure = AppCheckDiagnosticsStore.isHardAttestationOrThrottleMessage(raw),
                    friendlyMessage = if (isCeo) {
                        "Admin notice: Keyless Firebase AI needs App Check finished ($raw). Tap Admin Controls to check setup or save your private admin key on this phone."
                    } else {
                        "Gemini is warming up right now. Please try again later or browse the Instant Self-Help Guides below."
                    },
                    cause = e
                )
            }
            if (isTransientError(e) && streamedBuffer.isEmpty()) {
                Log.w(TAG, "Primary Firebase AI transient error; failing over to $FALLBACK_MODEL", e)
                shouldFallback = true
            } else {
                Log.e(TAG, "Primary Firebase AI error", e)
                throw e.takeIf { !it.message.isNullOrBlank() }
                    ?: Exception("Could not reach Gemini right now. Try again shortly.", e)
            }
        }

        if (!succeeded && shouldFallback) {
            try {
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    fallbackFirebaseModel.generateContentStream(promptContent).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            streamedBuffer.append(delta)
                            emit(streamedBuffer.toString())
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                throw Exception("Gemini timed out. Check your internet connection and retry.", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Fallback Firebase AI error", e)
                throw e.takeIf { !it.message.isNullOrBlank() }
                    ?: Exception("Could not reach Gemini right now. Try again shortly.", e)
            }
        }

        if (streamedBuffer.isBlank()) {
            throw IllegalStateException("Gemini returned an empty reply. Please try again.")
        }
    }

    internal fun buildDirectPayload(
        question: String,
        recentHistory: List<HelpChatMessage>,
        userCity: String,
        isVerified: Boolean,
        attachedImageBase64: String? = null
    ): JSONObject {
        val contents = JSONArray()
        recentHistory
            .takeLast(12)
            .filter { it.text.isNotBlank() }
            .forEach { msg ->
                contents.put(
                    JSONObject()
                        .put("role", if (msg.isUser) "user" else "model")
                        .put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", msg.text.take(if (msg.isUser) 800 else 1500))
                            )
                        )
                )
            }

        val currentParts = JSONArray()
        val cleanImage = attachedImageBase64?.substringAfter("base64,", attachedImageBase64)?.trim()
        if (!cleanImage.isNullOrBlank()) {
            currentParts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject()
                        .put("mime_type", "image/jpeg")
                        .put("data", cleanImage)
                )
            )
        }
        currentParts.put(
            JSONObject().put(
                "text",
                "User context: city=$userCity, yellowBadgeVerified=$isVerified\n" +
                    question.trim().ifBlank { "Describe this photo and help me with it." }.take(1200)
            )
        )
        contents.put(JSONObject().put("role", "user").put("parts", currentParts))

        return JSONObject()
            .put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", buildSystemPromptText()))
                )
            )
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("maxOutputTokens", 4096)
                    .put("temperature", 0.7)
            )
    }

    private fun streamWithAdminPersonalKey(
        apiKey: String,
        question: String,
        recentHistory: List<HelpChatMessage>,
        userCity: String,
        isVerified: Boolean,
        attachedImageBase64: String?
    ): Flow<String> = flow {
        val payloadJson = buildDirectPayload(
            question = question,
            recentHistory = recentHistory,
            userCity = userCity,
            isVerified = isVerified,
            attachedImageBase64 = attachedImageBase64
        ).toString()

        val streamedBuffer = StringBuilder()
        var lastError: Exception? = null

        for (modelName in DIRECT_MODEL_CHAIN) {
            currentCoroutineContext().ensureActive()
            var connection: HttpURLConnection? = null
            try {
                val endpoint = URL(
                    "https://generativelanguage.googleapis.com/v1beta/models/$modelName:streamGenerateContent?alt=sse"
                )
                connection = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", apiKey)
                }

                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(payloadJson)
                    writer.flush()
                }

                val code = connection.responseCode
                if (code !in 200..299) {
                    val errorBody = try {
                        connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    } catch (_: Exception) {
                        ""
                    }
                    val parsedMsg = extractApiErrorMessage(errorBody)
                    val lower = parsedMsg.lowercase()
                    if (code == 400 && ("api key" in lower || "api_key" in lower || "invalid" in lower) ||
                        code == 401 ||
                        code == 403 && ("api key" in lower || "permission" in lower)
                    ) {
                        throw GeminiApiException(
                            isKeyMissingOrInvalid = true,
                            friendlyMessage = "Admin personal key rejected ($parsedMsg). Update or remove it in Admin Controls."
                        )
                    }
                    lastError = GeminiApiException(
                        isKeyMissingOrInvalid = false,
                        friendlyMessage = parsedMsg.ifBlank { "Gemini returned HTTP $code." }
                    )
                    if (code == 404 || code == 429 || code == 503 || code == 504) continue
                    throw lastError
                }

                BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        val delta = parseGeminiSseLine(line)
                        if (!delta.isNullOrEmpty()) {
                            streamedBuffer.append(delta)
                            emit(streamedBuffer.toString())
                        }
                    }
                }
                if (streamedBuffer.isNotBlank()) return@flow
            } catch (e: CancellationException) {
                throw e
            } catch (e: GeminiApiException) {
                if (e.isKeyMissingOrInvalid) throw e
                lastError = e
                if (streamedBuffer.isNotBlank()) return@flow
            } catch (e: Exception) {
                lastError = e
                if (streamedBuffer.isNotBlank()) return@flow
            } finally {
                try { connection?.disconnect() } catch (_: Exception) {}
            }
        }

        if (streamedBuffer.isBlank()) {
            throw lastError ?: GeminiApiException(
                isKeyMissingOrInvalid = false,
                friendlyMessage = "Could not reach Gemini. Check your connection and retry."
            )
        }
    }.flowOn(Dispatchers.IO)

    suspend fun verifyAdminApiKey(rawKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleaned = rawKey.trim()
        if (!GeminiKeyStore.isPlausibleApiKey(cleaned)) {
            return@withContext Result.failure(
                IllegalArgumentException("Please paste a valid Gemini API key from Google AI Studio.")
            )
        }
        val body = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", "Reply with just: OK")))
                )
            )
            .put("generationConfig", JSONObject().put("maxOutputTokens", 12))
            .toString()

        var lastErrorMsg = "Could not verify key."
        for (modelName in DIRECT_MODEL_CHAIN) {
            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("x-goog-api-key", cleaned)
                }
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                    it.write(body)
                    it.flush()
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    return@withContext Result.success(modelName)
                }
                val errBody = try {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val msg = extractApiErrorMessage(errBody)
                lastErrorMsg = msg.ifBlank { "HTTP $code" }
                if (code == 400 || code == 401 || code == 403) {
                    return@withContext Result.failure(IllegalArgumentException("Key rejected: $lastErrorMsg"))
                }
            } catch (e: Exception) {
                lastErrorMsg = e.localizedMessage ?: "Network error"
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }
        Result.failure(IllegalStateException(lastErrorMsg))
    }

    companion object {
        private const val TAG = "HelpAssistantRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 35_000
        private val DIRECT_MODEL_CHAIN = listOf(PRIMARY_MODEL, FALLBACK_MODEL)
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")

        fun parseGeminiSseLine(line: String): String? {
            val trimmed = line.trim()
            if (!trimmed.startsWith("data:")) return null
            val jsonPart = trimmed.removePrefix("data:").trim()
            if (jsonPart.isEmpty() || jsonPart == "[DONE]") return null
            return try {
                val root = JSONObject(jsonPart)
                val candidates = root.optJSONArray("candidates") ?: return null
                if (candidates.length() == 0) return null
                val parts = candidates.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: return null
                val sb = StringBuilder()
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    val text = part.optString("text", "")
                    if (text.isNotEmpty()) sb.append(text)
                }
                sb.toString().takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            }
        }

        fun extractApiErrorMessage(rawErrorBody: String): String {
            if (rawErrorBody.isBlank()) return ""
            return try {
                val root = JSONObject(rawErrorBody)
                root.optJSONObject("error")?.optString("message").orEmpty().trim()
            } catch (_: Exception) {
                rawErrorBody.trim().take(180)
            }
        }
    }
}
