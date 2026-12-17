package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.IdentityVerificationOutcome
import com.example.model.PostModerationOutcome
import com.example.util.BitmapUtils
import com.example.util.DeviceEnvironment
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class AiModerationRepository {

    private val verificationSchema = Schema.obj(
        properties = mapOf(
            "approved" to Schema.boolean(description = "True only if liveness, anti-spoof, age 16+, and face match all pass"),
            "livenessPassed" to Schema.boolean(description = "True if the selfie shows a real live person following the prompt"),
            "antiSpoofPassed" to Schema.boolean(description = "True if neither image is a photo of another screen, monitor moire, or printed cutout"),
            "omangValidAnd16Plus" to Schema.boolean(description = "True if the card looks like a Botswana Omang or valid ID consistent with age 16+"),
            "facesMatch" to Schema.boolean(description = "True if the live selfie matches the ID portrait"),
            "faceSignatureSummary" to Schema.string(description = "Concise non-reversible visual summary of the verified person's face for future post checks"),
            "reason" to Schema.string(description = "Clear explanation of verification result or rejection cause")
        )
    )

    private val moderationSchema = Schema.obj(
        properties = mapOf(
            "approved" to Schema.boolean(description = "True only if safety, anti-spoof, and face match rules pass"),
            "safetyPassed" to Schema.boolean(description = "True if free of nudity, pornography, graphic violence, weapons, hate symbols, or self-harm"),
            "antiSpoofPassed" to Schema.boolean(description = "True if captured from the real world rather than filming a screen or printed photo"),
            "faceMatchPassed" to Schema.boolean(description = "True if owner face presence meets threshold (60%+ solo, or 30%+ when group video rule enabled)"),
            "facePresencePercent" to Schema.integer(description = "Estimated percentage 0-100 of frames/content featuring the verified creator"),
            "reason" to Schema.string(description = "Short explanation for creator transparency")
        )
    )

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryVerificationModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, verificationSchema)
    }

    private val fallbackVerificationModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, verificationSchema)
    }

    private val primaryModerationModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, moderationSchema)
    }

    private val fallbackModerationModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, moderationSchema)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary AI model transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptContent: Content
    ): JSONObject {
        val rawJson = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI verification returned an empty response.")
        }
        return JSONObject(rawJson)
    }

    suspend fun verifyOmangAndSelfie(
        omangBitmap: Bitmap,
        selfieFrames: List<Bitmap>,
        declaredAgeBracket: String,
        livenessPrompt: String,
        emulatorPreviewMode: Boolean = false
    ): Result<IdentityVerificationOutcome> {
        return try {
            require(selfieFrames.isNotEmpty()) { "At least one live selfie frame is required." }
            val isEmulatorActive = emulatorPreviewMode && DeviceEnvironment.isAndroidEmulator()
            val omangScaled = BitmapUtils.resizeBitmap(omangBitmap, 720)
            val scaledSelfies = selfieFrames.take(2).map { BitmapUtils.resizeBitmap(it, 640) }
            val emulatorNotice = if (isEmulatorActive) {
                """
                IMPORTANT EMULATOR CONTEXT:
                This capture comes from an Android Emulator whose built-in virtual camera outputs a synthetic 3D house/room graphics scene instead of a physical webcam or ID card.
                Confirm the images are benign virtual-camera frames (no NSFW, violence, hate symbols, or real-world abuse). If they are benign synthetic emulator camera frames, approve the verification for emulator preview (approved=true, livenessPassed=true, antiSpoofPassed=true, omangValidAnd16Plus=true, facesMatch=true) and set reason to "[Emulator Virtual Camera] Approved for emulator testing." and faceSignatureSummary to "Emulator virtual-camera preview profile".
                """.trimIndent()
            } else {
                ""
            }
            val prompt = content {
                text(
                    """
                    You are the PGP Social identity & anti-catfish verifier for Botswana (16+ platform).
                    Image 1 is a live camera capture of the user's Omang (Botswana National ID) card.
                    The remaining ${scaledSelfies.size} image(s) are sequential live selfie frames captured 1 second apart for liveness prompt: "$livenessPrompt".
                    Declared age bracket: "$declaredAgeBracket".
                    $emulatorNotice

                    Evaluate strictly:
                    1. Liveness: Do the live selfie frame(s) show a real live person following the liveness prompt (look for natural movement/expression between sequential frames when 2 frames are present)?
                    2. Anti-spoof: Are ALL images real physical captures (reject if filming a phone/monitor screen with moire/bezels/pixel grid or holding a printed photo cutout)?
                    3. Omang & 16+: Does Image 1 appear to be a valid physical ID / Omang document for a person aged 16 or older?
                    4. Face match: Does the live selfie face match the portrait on Image 1?
                    5. faceSignatureSummary: Write a concise 1-2 sentence non-reversible visual appearance descriptor of the live selfie (no ID numbers or PII) for future post face-matching.
                    """.trimIndent()
                )
                image(omangScaled)
                scaledSelfies.forEach { selfieFrame ->
                    image(selfieFrame)
                }
            }

            val json = streamJson(primaryVerificationModel, fallbackVerificationModel, prompt)
            val outcome = IdentityVerificationOutcome(
                approved = json.optBoolean("approved", false),
                livenessPassed = json.optBoolean("livenessPassed", false),
                antiSpoofPassed = json.optBoolean("antiSpoofPassed", false),
                omangValidAnd16Plus = json.optBoolean("omangValidAnd16Plus", false),
                facesMatch = json.optBoolean("facesMatch", false),
                faceSignatureSummary = json.optString("faceSignatureSummary", "Verified Batswana creator").take(500),
                reason = json.optString("reason", "Verification checked.").take(280)
            )
            Result.success(outcome)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Identity verification timed out", e)
            Result.failure(Exception("Verification timed out. Check your connection and try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Identity verification failed", e)
            Result.failure(e)
        }
    }

    suspend fun moderateAndFaceMatchMedia(
        capturedFrames: List<Bitmap>,
        ownerSelfieBitmap: Bitmap?,
        ownerFaceSummary: String,
        isVideoClip: Boolean,
        groupVideoRuleEnabled: Boolean,
        caption: String,
        emulatorPreviewMode: Boolean = false
    ): Result<PostModerationOutcome> {
        return try {
            require(capturedFrames.isNotEmpty()) { "At least one live camera frame is required." }
            val isEmulatorActive = emulatorPreviewMode && DeviceEnvironment.isAndroidEmulator()
            val emulatorNotice = if (isEmulatorActive) {
                """
                IMPORTANT EMULATOR CONTEXT:
                This media comes from an Android Emulator virtual camera (synthetic 3D house/room graphics) for emulator testing.
                Still enforce strict caption and visual safety (reject any NSFW, pornography, violence, weapons, hate symbols, or self-harm in caption or image). If safe, approve the emulator preview capture with faceMatchPassed=true, antiSpoofPassed=true, facePresencePercent=100, and prefix reason with "[Emulator Virtual Camera]".
                """.trimIndent()
            } else {
                ""
            }
            val prompt = content {
                text(
                    """
                    You are the PGP Social automated safety & face-match moderator.
                    Creator verified face summary: "$ownerFaceSummary".
                    Caption: "$caption".
                    Media type: ${if (isVideoClip) "VIDEO_CLIP (${capturedFrames.size} sequential live frames)" else "PHOTO (1 live frame)"}.
                    Group Video 30% Rule enabled: $groupVideoRuleEnabled.
                    $emulatorNotice

                    Evaluate strictly:
                    1. Content Safety (TikTok-style gate): Reject nudity, pornography, sexualized minors, graphic violence, weapons, hate symbols, or self-harm.
                    2. Anti-Spoof: Reject if the camera is filming another screen (phone/laptop moire/glare/bezels) or a printed photo.
                    3. Face-Match Policy:
                       ${if (ownerSelfieBitmap != null) "The FIRST image below is the verified creator reference selfie; the remaining image(s) are the new post frame(s)." else "Compare the post frame(s) against the verified face summary."}
                       - If Group Video 30% Rule is TRUE on a video clip, faceMatchPassed is TRUE as long as the verified creator's face appears clearly in at least 30% of frames.
                       - Otherwise, the verified creator's face must be the primary matching face (>= 60% presence).
                    Return facePresencePercent (0-100) and a concise reason.
                    """.trimIndent()
                )
                if (ownerSelfieBitmap != null) {
                    image(BitmapUtils.resizeBitmap(ownerSelfieBitmap, 512))
                }
                capturedFrames.take(4).forEach { frame ->
                    image(BitmapUtils.resizeBitmap(frame, 640))
                }
            }

            val json = streamJson(primaryModerationModel, fallbackModerationModel, prompt)
            val outcome = PostModerationOutcome(
                approved = json.optBoolean("approved", false),
                safetyPassed = json.optBoolean("safetyPassed", false),
                antiSpoofPassed = json.optBoolean("antiSpoofPassed", false),
                faceMatchPassed = json.optBoolean("faceMatchPassed", false),
                facePresencePercent = json.optInt("facePresencePercent", 0).coerceIn(0, 100),
                reason = json.optString("reason", "Moderation completed.").take(280)
            )
            Result.success(outcome)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Post moderation timed out", e)
            Result.failure(Exception("Safety check timed out. Please try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Post moderation failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "AiModerationRepo"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
