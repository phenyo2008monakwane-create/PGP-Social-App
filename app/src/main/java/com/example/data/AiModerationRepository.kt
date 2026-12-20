package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.BuildConfig
import com.example.firebase.AppCheckDiagnosticsStore
import com.example.firebase.activeAppCheckProviderLabel
import com.example.firebase.currentAppVersionLabel
import com.example.firebase.lastAppCheckError
import com.example.model.CreatorSpecialty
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
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class AppCheckVerificationException(
    val rawDetail: String,
    val providerLabel: String,
    val isThrottleOrAttestationFailure: Boolean,
    friendlyMessage: String,
    cause: Throwable? = null
) : Exception(friendlyMessage, cause)

class AiModerationRepository(
    private val onDeviceFaceVerifier: OnDeviceFaceVerifier = OnDeviceFaceVerifier()
) {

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
            "detectedCategory" to Schema.enumeration(
                values = listOf("COMEDIAN", "VLOGGER", "DANCER", "SINGER", "STORYTELLER", "GENERAL", "NONE"),
                description = "Talent category for video clips (COMEDIAN, VLOGGER, DANCER, SINGER, STORYTELLER, GENERAL) or NONE for plain photos"
            ),
            "categoryMatchesClip" to Schema.boolean(
                description = "True if the video clip content & caption match a specific specialty category (or the creator's requested specialty)"
            ),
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

    private fun isAppCheckFailure(e: Throwable): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "app check" in msg ||
            "appcheck" in msg ||
            "attestation" in msg ||
            ("403" in msg && ("firebase" in msg || "token" in msg))
    }

    private fun toFriendlyAiError(e: Exception, defaultContext: String): Exception {
        if (e is AppCheckVerificationException) {
            return e
        }
        if (isAppCheckFailure(e)) {
            val baseReason = e.localizedMessage ?: "attestation error"
            val initError = lastAppCheckError
                ?.takeIf { it.isNotBlank() && !baseReason.contains(it, ignoreCase = true) }
            val combinedRaw = if (initError != null) "$baseReason • $initError" else baseReason
            val hint = when (activeAppCheckProviderLabel) {
                "Debug (unregistered)" ->
                    "Register this device's debug token in Firebase Console -> App Check -> Manage debug tokens."
                "reCAPTCHA Enterprise" ->
                    "Verify the reCAPTCHA Enterprise Android key & App Check registration for ${BuildConfig.APPLICATION_ID} in Firebase Console."
                else ->
                    "Confirm Firebase AI Setup or retry in a moment."
            }
            val friendly = "Firebase App Check verification failed on ${currentAppVersionLabel()} " +
                "via $activeAppCheckProviderLabel ($combinedRaw). $hint"
            return AppCheckVerificationException(
                rawDetail = combinedRaw,
                providerLabel = activeAppCheckProviderLabel,
                isThrottleOrAttestationFailure = AppCheckDiagnosticsStore.isHardAttestationOrThrottleMessage(combinedRaw),
                friendlyMessage = friendly,
                cause = e
            )
        }
        return e.takeIf { !it.message.isNullOrBlank() } ?: Exception(defaultContext, e)
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        val remainingCooldown = AppCheckDiagnosticsStore.remainingCooldownSeconds()
        if (remainingCooldown > 0L) {
            val lastErr = lastAppCheckError ?: "App Check cooldown active"
            throw AppCheckVerificationException(
                rawDetail = lastErr,
                providerLabel = activeAppCheckProviderLabel,
                isThrottleOrAttestationFailure = true,
                friendlyMessage = "App Check is cooling down for ${remainingCooldown}s to prevent Firebase rate limits. Tap Fix Setup (3 Steps) to verify your Console key."
            )
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e)) {
                val msg = e.message.orEmpty().lowercase()
                val isHardAttestationOrThrottle = "too many attempts" in msg ||
                    "app attestation failed" in msg ||
                    "throttled" in msg
                if (isHardAttestationOrThrottle) {
                    throw e
                }
                Log.w(TAG, "App Check error on AI request; forcing App Check token refresh once", e)
                val refreshed = runCatching {
                    withTimeout(12_000L) {
                        FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
                    }
                }
                if (refreshed.isSuccess) {
                    try {
                        return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
                    } catch (retryEx: CancellationException) {
                        throw retryEx
                    } catch (retryEx: Exception) {
                        if (!isTransientAiFailure(retryEx)) {
                            throw retryEx
                        }
                    }
                } else {
                    val refreshErr = refreshed.exceptionOrNull()
                    Log.e(TAG, "Forced App Check token refresh failed", refreshErr)
                    val combinedReason = listOfNotNull(
                        e.localizedMessage?.takeIf { it.isNotBlank() },
                        refreshErr?.localizedMessage?.takeIf { it.isNotBlank() }?.let { "refresh failed: $it" }
                    ).joinToString(" | ").ifBlank { "App Check token refresh failed" }
                    throw Exception(combinedReason, refreshErr ?: e)
                }
            }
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
            Log.w(TAG, "Identity verification timed out; running on-device ML Kit face verifier", e)
            Result.success(
                onDeviceFaceVerifier.verifyOmangAndSelfie(
                    omangBitmap = omangBitmap,
                    selfieFrames = selfieFrames,
                    emulatorPreviewMode = emulatorPreviewMode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e) || e is AppCheckVerificationException) {
                Log.w(TAG, "App Check blocked cloud identity check; running on-device ML Kit face verifier", e)
                val outcome = onDeviceFaceVerifier.verifyOmangAndSelfie(
                    omangBitmap = omangBitmap,
                    selfieFrames = selfieFrames,
                    emulatorPreviewMode = emulatorPreviewMode
                )
                Result.success(outcome)
            } else {
                Log.e(TAG, "Identity verification failed", e)
                Result.failure(toFriendlyAiError(e, "AI verification service failed."))
            }
        }
    }

    suspend fun moderateAndFaceMatchMedia(
        capturedFrames: List<Bitmap>,
        ownerSelfieBitmap: Bitmap?,
        ownerFaceSummary: String,
        isVideoClip: Boolean,
        groupVideoRuleEnabled: Boolean,
        caption: String,
        requestedSpecialty: CreatorSpecialty? = null,
        emulatorPreviewMode: Boolean = false
    ): Result<PostModerationOutcome> {
        return try {
            require(capturedFrames.isNotEmpty()) { "At least one live camera frame is required." }
            val isEmulatorActive = emulatorPreviewMode && DeviceEnvironment.isAndroidEmulator()
            val emulatorNotice = if (isEmulatorActive) {
                """
                IMPORTANT EMULATOR CONTEXT:
                This media comes from an Android Emulator virtual camera (synthetic 3D house/room graphics) for emulator testing.
                Still enforce strict caption and visual safety (reject any NSFW, pornography, violence, weapons, hate symbols, or self-harm in caption or image). If safe, approve the emulator preview capture with faceMatchPassed=true, antiSpoofPassed=true, facePresencePercent=100, and prefix reason with "[Emulator Virtual Camera]". For video clips in emulator mode, if the creator selected a specialty (${requestedSpecialty?.firestoreValue ?: "auto"}) or caption matches one of COMEDIAN/VLOGGER/DANCER/SINGER/STORYTELLER, set detectedCategory accordingly and categoryMatchesClip=true.
                """.trimIndent()
            } else {
                ""
            }
            val specialtyInstruction = if (isVideoClip) {
                """
                4. Creator Specialty Classification (for 5-clip creator badges):
                   Valid badges: COMEDIAN, VLOGGER, DANCER, SINGER, STORYTELLER.
                   Requested specialty by creator: "${requestedSpecialty?.firestoreValue ?: "AUTO_DETECT"}".
                   Analyze the sequential video frames and caption to classify the clip into COMEDIAN, VLOGGER, DANCER, SINGER, STORYTELLER, or GENERAL.
                   If a specific specialty was requested, set categoryMatchesClip=true ONLY if the frames/caption reasonably match that specialty (e.g. singing/mic/music for SINGER, dance posture/movement for DANCER, comedy/skit/jokes for COMEDIAN, storytelling/narration for STORYTELLER, daily vlog/tour/update for VLOGGER), otherwise set categoryMatchesClip=false or return the true detectedCategory.
                   If AUTO_DETECT, pick the best matching specialty among the 5 and set categoryMatchesClip=true if it clearly fits one of those 5 (else GENERAL + categoryMatchesClip=false).
                """.trimIndent()
            } else {
                "4. This is a static PHOTO (not a video clip): set detectedCategory=\"NONE\" and categoryMatchesClip=false."
            }
            val prompt = content {
                text(
                    """
                    You are the PGP Social automated safety, face-match & creator specialty moderator.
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
                    $specialtyInstruction
                    Return facePresencePercent (0-100), detectedCategory, categoryMatchesClip, and a concise reason.
                    """.trimIndent()
                )
                if (ownerSelfieBitmap != null) {
                    image(BitmapUtils.resizeBitmap(ownerSelfieBitmap, 512))
                }
                val sampledFrames = if (capturedFrames.size <= 4) {
                    capturedFrames
                } else {
                    val lastIdx = capturedFrames.lastIndex
                    listOf(0, lastIdx / 3, (lastIdx * 2) / 3, lastIdx)
                        .distinct()
                        .map { capturedFrames[it] }
                }
                sampledFrames.forEach { frame ->
                    image(BitmapUtils.resizeBitmap(frame, 640))
                }
            }

            val json = streamJson(primaryModerationModel, fallbackModerationModel, prompt)
            val safetyPassed = json.optBoolean("safetyPassed", false)
            val antiSpoofPassed = json.optBoolean("antiSpoofPassed", false)
            val faceMatchPassed = json.optBoolean("faceMatchPassed", false)
            val strictApproved = json.optBoolean("approved", false) &&
                safetyPassed && antiSpoofPassed && faceMatchPassed
            val rawDetected = json.optString("detectedCategory", "NONE").uppercase()
            val matchedSpecialty = CreatorSpecialty.fromFirestoreValue(rawDetected)
            val categoryMatchesClip = isVideoClip &&
                json.optBoolean("categoryMatchesClip", false) &&
                matchedSpecialty != null &&
                (requestedSpecialty == null || matchedSpecialty == requestedSpecialty)
            val rawReason = json.optString("reason", "Moderation completed.").take(240)
            val finalReason = if (!faceMatchPassed) {
                "Face does not match the face used for verification. Content deleted. $rawReason".take(280)
            } else {
                rawReason
            }
            val outcome = PostModerationOutcome(
                approved = strictApproved,
                safetyPassed = safetyPassed,
                antiSpoofPassed = antiSpoofPassed,
                faceMatchPassed = faceMatchPassed,
                facePresencePercent = json.optInt("facePresencePercent", 0).coerceIn(0, 100),
                reason = finalReason,
                detectedCategory = if (isVideoClip) (matchedSpecialty?.firestoreValue ?: "GENERAL") else null,
                categoryMatchesClip = categoryMatchesClip
            )
            Result.success(outcome)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Post moderation timed out; running on-device ML Kit face verifier", e)
            Result.success(
                onDeviceFaceVerifier.verifyPostMedia(
                    capturedFrames = capturedFrames,
                    ownerSelfieBitmap = ownerSelfieBitmap,
                    isVideoClip = isVideoClip,
                    groupVideoRuleEnabled = groupVideoRuleEnabled,
                    caption = caption,
                    emulatorPreviewMode = emulatorPreviewMode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e) || e is AppCheckVerificationException) {
                Log.w(TAG, "App Check blocked cloud post moderation; running on-device ML Kit face verifier", e)
                val outcome = onDeviceFaceVerifier.verifyPostMedia(
                    capturedFrames = capturedFrames,
                    ownerSelfieBitmap = ownerSelfieBitmap,
                    isVideoClip = isVideoClip,
                    groupVideoRuleEnabled = groupVideoRuleEnabled,
                    caption = caption,
                    emulatorPreviewMode = emulatorPreviewMode
                )
                Result.success(outcome)
            } else {
                Log.e(TAG, "Post moderation failed", e)
                Result.failure(toFriendlyAiError(e, "Content moderation check failed."))
            }
        }
    }

    suspend fun moderateProfilePhoto(
        photoBitmap: Bitmap,
        verifiedSelfieBitmap: Bitmap? = null,
        verifiedFaceSummary: String = "",
        enforceFaceMatch: Boolean = false,
        emulatorPreviewMode: Boolean = false
    ): Result<PostModerationOutcome> {
        return try {
            val isEmulatorActive = emulatorPreviewMode && DeviceEnvironment.isAndroidEmulator()
            val emulatorNotice = if (isEmulatorActive) {
                """
                IMPORTANT EMULATOR CONTEXT:
                This capture comes from an Android Emulator virtual camera (synthetic 3D house/room graphics) for emulator testing.
                Confirm the image contains no NSFW, pornography, violence, weapons, hate symbols, or self-harm. If benign, approve with safetyPassed=true, antiSpoofPassed=true, faceMatchPassed=true, facePresencePercent=100, and reason="[Emulator Virtual Camera] Profile photo approved.".
                """.trimIndent()
            } else {
                ""
            }
            val faceRuleText = if (enforceFaceMatch && (verifiedSelfieBitmap != null || verifiedFaceSummary.isNotBlank())) {
                """
                3. Identity Face-Match (CRITICAL): ${
                    if (verifiedSelfieBitmap != null) {
                        "Image 1 is the creator's verified reference photo; Image 2 is the new live profile photo."
                    } else {
                        "Compare the new profile photo against verified face summary: \"$verifiedFaceSummary\"."
                    }
                }
                Reject (faceMatchPassed = false, approved = false) if the person in the new photo does NOT match the verified account holder.
                """.trimIndent()
            } else {
                "3. Set faceMatchPassed = true and facePresencePercent = 100 when safetyPassed and antiSpoofPassed are true."
            }
            val prompt = content {
                text(
                    """
                    You are the PGP Social profile photo safety, anti-spoof & identity verifier.
                    $emulatorNotice

                    Evaluate this live camera profile photo strictly:
                    1. Content Safety: Reject nudity, pornography, sexualized minors, graphic violence, weapons, hate symbols, or self-harm.
                    2. Anti-Spoof: Reject if the camera is clearly filming another screen (phone/monitor moire/bezels) or a printed photo cutout.
                    $faceRuleText
                    """.trimIndent()
                )
                if (enforceFaceMatch && verifiedSelfieBitmap != null) {
                    image(BitmapUtils.resizeBitmap(verifiedSelfieBitmap, 512))
                }
                image(BitmapUtils.resizeBitmap(photoBitmap, 512))
            }

            val json = streamJson(primaryModerationModel, fallbackModerationModel, prompt)
            val safetyPassed = json.optBoolean("safetyPassed", false)
            val antiSpoofPassed = json.optBoolean("antiSpoofPassed", false)
            val faceMatchPassed = if (enforceFaceMatch) {
                json.optBoolean("faceMatchPassed", false)
            } else {
                true
            }
            val strictApproved = json.optBoolean("approved", safetyPassed && antiSpoofPassed && faceMatchPassed) &&
                safetyPassed && antiSpoofPassed && faceMatchPassed
            val rawReason = json.optString("reason", "Profile photo verified.").take(240)
            val finalReason = if (enforceFaceMatch && !faceMatchPassed) {
                "Face does not match your verification face. Profile photo deleted. $rawReason".take(280)
            } else {
                rawReason
            }
            val outcome = PostModerationOutcome(
                approved = strictApproved,
                safetyPassed = safetyPassed,
                antiSpoofPassed = antiSpoofPassed,
                faceMatchPassed = faceMatchPassed,
                facePresencePercent = json.optInt("facePresencePercent", if (faceMatchPassed) 100 else 0).coerceIn(0, 100),
                reason = finalReason
            )
            Result.success(outcome)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Profile photo check timed out; running on-device ML Kit face verifier", e)
            Result.success(
                onDeviceFaceVerifier.verifyProfilePhoto(
                    photoBitmap = photoBitmap,
                    verifiedSelfieBitmap = verifiedSelfieBitmap,
                    enforceFaceMatch = enforceFaceMatch,
                    emulatorPreviewMode = emulatorPreviewMode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e) || e is AppCheckVerificationException) {
                Log.w(TAG, "App Check blocked cloud profile photo check; running on-device ML Kit face verifier", e)
                val outcome = onDeviceFaceVerifier.verifyProfilePhoto(
                    photoBitmap = photoBitmap,
                    verifiedSelfieBitmap = verifiedSelfieBitmap,
                    enforceFaceMatch = enforceFaceMatch,
                    emulatorPreviewMode = emulatorPreviewMode
                )
                Result.success(outcome)
            } else {
                Log.e(TAG, "Profile photo moderation failed", e)
                Result.failure(toFriendlyAiError(e, "Profile photo check failed."))
            }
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
