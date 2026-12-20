package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AdminAlert
import com.example.model.AdminAlertType
import com.example.model.AgeBracket
import com.example.model.AppReleaseConfig
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CreatorEarningEvent
import com.example.model.CreatorPublicProfile
import com.example.model.CreatorSpecialty
import com.example.model.FollowConnection
import com.example.model.MediaType
import com.example.model.PayoutProvider
import com.example.model.PayoutRequest
import com.example.model.PostStatus
import com.example.model.SafetyAlert
import com.example.model.SafetyAlertType
import com.example.model.SafetyCheckIn
import com.example.model.SocialPost
import com.example.model.UserBlock
import com.example.model.UserPrivateProfile
import com.example.model.UserReport
import com.example.util.IdentityLockHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class PublishedPostResult(
    val postId: String,
    val clipCategory: String? = null,
    val newCategoryCount: Int = 0,
    val awardedSpecialtyBadge: String? = null
)

class PgpSocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun isCurrentUserCeo(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(CEO_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun deterministicChatId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    private fun <T> Flow<T>.handleFirestoreStreamErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- 1. USER PROFILE & VERIFICATION ---

    fun observePrivateProfile(userId: String): Flow<UserPrivateProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user profile stream." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserPrivateProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleFirestoreStreamErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun checkDeviceLockForNewAccount(deviceHash: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val userSnap = db.collection("users").document(uid).get().await()
            val lockRef = db.collection("deviceLocks").document(deviceHash)
            val lockSnap = lockRef.get().await()
            if (userSnap.exists()) {
                // Pre-existing single account: claim unclaimed device lock safely without locking them out.
                if (!lockSnap.exists()) {
                    try {
                        lockRef.set(
                            mapOf(
                                "ownerUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } catch (e: Exception) {
                        Log.w("PgpRepo", "Device lock backfill note: ${e.message}")
                    }
                }
                return Result.success(Unit)
            }
            if (lockSnap.exists()) {
                val ownerUid = lockSnap.getString("ownerUid")
                if (!ownerUid.isNullOrBlank() && ownerUid != uid) {
                    return Result.failure(
                        IllegalStateException(
                            "One account per person: This device already belongs to an existing PGP Social account. Multiple accounts are not allowed."
                        )
                    )
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PgpRepo", "Device lock precheck skipped: ${e.message}")
            Result.success(Unit)
        }
    }

    private suspend fun verifySingleAccountLocks(
        uid: String,
        omangHash: String?,
        phoneE164: String,
        deviceHash: String?
    ): Triple<Boolean, Boolean, Boolean> {
        var needDeviceClaim = false
        var needPhoneClaim = false
        var needOmangClaim = false

        if (!deviceHash.isNullOrBlank() && deviceHash.length == 64) {
            val snap = db.collection("deviceLocks").document(deviceHash).get().await()
            if (snap.exists()) {
                val ownerUid = snap.getString("ownerUid")
                require(ownerUid == uid) {
                    "One account per person: This device is already linked to another PGP Social account. Multiple accounts are not allowed."
                }
            } else {
                needDeviceClaim = true
            }
        }

        val cleanPhone = phoneE164.trim()
        val phoneKey = IdentityLockHelper.normalizePhoneKey(cleanPhone)
        val isRealPhone = cleanPhone != "+26770000000" && Regex("^267[0-9]{7,8}$").matches(phoneKey)
        if (isRealPhone) {
            val snap = db.collection("phoneLocks").document(phoneKey).get().await()
            if (snap.exists()) {
                val ownerUid = snap.getString("ownerUid")
                require(ownerUid == uid) {
                    "One account per person: +267 number $cleanPhone is already registered to another account. Multiple accounts are not allowed."
                }
            } else {
                needPhoneClaim = true
            }
        }

        if (!omangHash.isNullOrBlank() && omangHash.length == 64) {
            val snap = db.collection("identityLocks").document(omangHash).get().await()
            if (snap.exists()) {
                val ownerUid = snap.getString("ownerUid")
                require(ownerUid == uid) {
                    "One account per person: This Botswana Omang ID is already verified on another account. Multiple accounts are not allowed."
                }
            } else {
                needOmangClaim = true
            }
        }

        return Triple(needDeviceClaim, needPhoneClaim, needOmangClaim)
    }

    suspend fun saveVerifiedProfile(
        displayName: String,
        handle: String,
        phoneE164: String,
        city: String,
        omangLast4: String,
        omangHash: String? = null,
        deviceHash: String? = null,
        ageBracket: AgeBracket,
        guardianConsent: Boolean,
        guardianPhone: String?,
        dataProtectionConsent: Boolean,
        yellowBadge: Boolean,
        faceSignatureSummary: String,
        avatarBase64: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        val creatorPath = "creators/$uid"
        return try {
            require(displayName.trim().length in 2..50) { "Name must be 2–50 characters." }
            require(handle.trim().length in 2..32) { "Handle must be 2–32 characters." }
            require(Regex("^\\+267[0-9]{7,8}$").matches(phoneE164.trim())) {
                "Enter a valid Botswana +267 number."
            }
            require(Regex("^[0-9]{4}$").matches(omangLast4.trim())) {
                "Enter the last 4 digits of your Omang ID."
            }
            require(dataProtectionConsent) { "Botswana Data Protection consent is required." }
            if (ageBracket == AgeBracket.AGE_16_17) {
                require(guardianConsent) { "Guardian consent is required for ages 16–17." }
            }

            val validOmangHash = omangHash?.takeIf { it.length == 64 }
            val validDeviceHash = deviceHash?.takeIf { it.length == 64 }
            val (claimDevice, claimPhone, claimOmang) = verifySingleAccountLocks(
                uid = uid,
                omangHash = validOmangHash,
                phoneE164 = phoneE164,
                deviceHash = validDeviceHash
            )

            val existingUserSnap = db.collection("users").document(uid).get().await()
            val existingCreatorSnap = db.collection("creators").document(uid).get().await()

            val batch = db.batch()
            val safeAvatar = avatarBase64?.takeIf { it.length <= 280_000 }
            val safeGuardianPhone = guardianPhone?.trim()?.takeIf { it.isNotBlank() }
            val safeCity = city.trim().let { if (it.length < 2) "Gaborone" else it.take(40) }
            val isCeo = isCurrentUserCeo()

            if (!existingUserSnap.exists()) {
                val userMap = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "phoneE164" to phoneE164.trim(),
                    "city" to safeCity,
                    "omangLast4" to omangLast4.trim(),
                    "omangHash" to validOmangHash,
                    "ageBracket" to ageBracket.name,
                    "guardianConsent" to guardianConsent,
                    "guardianPhone" to safeGuardianPhone,
                    "dataProtectionConsent" to dataProtectionConsent,
                    "yellowBadge" to yellowBadge,
                    "ceoBadge" to if (isCeo) true else null,
                    "faceSignatureSummary" to faceSignatureSummary.take(550),
                    "avatarBase64" to safeAvatar,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(db.collection("users").document(uid), userMap)
            } else {
                val updateMap = mapOf(
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "phoneE164" to phoneE164.trim(),
                    "city" to safeCity,
                    "omangLast4" to omangLast4.trim(),
                    "omangHash" to validOmangHash,
                    "ageBracket" to ageBracket.name,
                    "guardianConsent" to guardianConsent,
                    "guardianPhone" to safeGuardianPhone,
                    "dataProtectionConsent" to dataProtectionConsent,
                    "yellowBadge" to yellowBadge,
                    "ceoBadge" to if (isCeo) true else null,
                    "faceSignatureSummary" to faceSignatureSummary.take(550),
                    "avatarBase64" to safeAvatar,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(db.collection("users").document(uid), updateMap)
            }

            if (!existingCreatorSnap.exists()) {
                val creatorMap = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "city" to safeCity,
                    "yellowBadge" to yellowBadge,
                    "ceoBadge" to if (isCeo) true else null,
                    "discoverable" to true,
                    "avatarBase64" to safeAvatar,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(db.collection("creators").document(uid), creatorMap)
            } else {
                val creatorUpdate = mapOf(
                    "displayName" to displayName.trim(),
                    "handle" to handle.trim(),
                    "city" to safeCity,
                    "yellowBadge" to yellowBadge,
                    "ceoBadge" to if (isCeo) true else null,
                    "discoverable" to true,
                    "avatarBase64" to safeAvatar,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(db.collection("creators").document(uid), creatorUpdate)
            }

            val lockPayload = mapOf(
                "ownerUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (claimDevice && validDeviceHash != null) {
                batch.set(db.collection("deviceLocks").document(validDeviceHash), lockPayload)
            }
            if (claimPhone) {
                val phoneKey = IdentityLockHelper.normalizePhoneKey(phoneE164)
                batch.set(db.collection("phoneLocks").document(phoneKey), lockPayload)
            }
            if (claimOmang && validOmangHash != null) {
                batch.set(db.collection("identityLocks").document(validOmangHash), lockPayload)
            }

            val wasAlreadyVerified = existingUserSnap.exists() && (existingUserSnap.getBoolean("yellowBadge") == true)
            if (yellowBadge && !wasAlreadyVerified && !isCeo) {
                val alertRef = db.collection("adminAlerts").document()
                batch.set(
                    alertRef,
                    mapOf(
                        "alertType" to AdminAlertType.IDENTITY_VERIFIED.firestoreValue,
                        "title" to "New Omang Verified Creator".take(120),
                        "message" to "${displayName.trim()} (@${handle.trim()}) earned their Yellow PGP Badge in $safeCity.".take(500),
                        "actorUserId" to uid,
                        "actorName" to displayName.trim().take(80),
                        "actorHandle" to handle.trim().take(40),
                        "referenceId" to uid,
                        "status" to "OPEN",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$userPath | $creatorPath")
            Result.failure(e)
        }
    }

    suspend fun updateProfileDetails(
        displayName: String,
        handle: String,
        city: String,
        newAvatarBase64: String?,
        removeAvatar: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val userPath = "users/$uid"
        val creatorPath = "creators/$uid"
        return try {
            val cleanName = displayName.trim()
            val cleanHandle = handle.trim().lowercase(Locale.US).replace(" ", "_")
            val cleanCity = city.trim()
            require(cleanName.length in 2..50) { "Display name must be 2–50 characters." }
            require(cleanHandle.length in 2..32 && Regex("^[a-z0-9_]+$").matches(cleanHandle)) {
                "Handle must be 2–32 lowercase letters, numbers, or underscores."
            }
            require(cleanCity.length in 2..40) { "City/village must be 2–40 characters." }

            val userRef = db.collection("users").document(uid)
            val creatorRef = db.collection("creators").document(uid)
            val existingUserSnap = userRef.get().await()
            require(existingUserSnap.exists()) { "Profile record not found." }
            val existingCreatorSnap = creatorRef.get().await()

            val safeNewAvatar = newAvatarBase64?.takeIf { it.length in 10..280_000 }
            val isCeo = isCurrentUserCeo()
            val batch = db.batch()

            val userUpdate = mutableMapOf<String, Any>(
                "displayName" to cleanName,
                "handle" to cleanHandle,
                "city" to cleanCity,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCeo) {
                userUpdate["ceoBadge"] = true
            }
            if (removeAvatar) {
                userUpdate["avatarBase64"] = FieldValue.delete()
            } else if (safeNewAvatar != null) {
                userUpdate["avatarBase64"] = safeNewAvatar
            }
            batch.update(userRef, userUpdate)

            if (existingCreatorSnap.exists()) {
                val creatorUpdate = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "city" to cleanCity,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isCeo) {
                    creatorUpdate["ceoBadge"] = true
                }
                if (removeAvatar) {
                    creatorUpdate["avatarBase64"] = FieldValue.delete()
                } else if (safeNewAvatar != null) {
                    creatorUpdate["avatarBase64"] = safeNewAvatar
                }
                batch.update(creatorRef, creatorUpdate)
            } else {
                val yellowBadge = existingUserSnap.getBoolean("yellowBadge") ?: false
                val creatorCreate = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "city" to cleanCity,
                    "yellowBadge" to yellowBadge,
                    "discoverable" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isCeo) {
                    creatorCreate["ceoBadge"] = true
                }
                if (!removeAvatar && safeNewAvatar != null) {
                    creatorCreate["avatarBase64"] = safeNewAvatar
                }
                batch.set(creatorRef, creatorCreate)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$userPath | $creatorPath")
            Result.failure(e)
        }
    }

    suspend fun syncCeoBadgeOnExistingProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (!isCurrentUserCeo()) return Result.success(Unit)
        return try {
            val userRef = db.collection("users").document(uid)
            val creatorRef = db.collection("creators").document(uid)
            val userSnap = userRef.get().await()
            val creatorSnap = creatorRef.get().await()
            val batch = db.batch()
            var needsCommit = false
            if (userSnap.exists() && userSnap.getBoolean("ceoBadge") != true) {
                batch.update(
                    userRef,
                    mapOf("ceoBadge" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
                needsCommit = true
            }
            if (creatorSnap.exists() && creatorSnap.getBoolean("ceoBadge") != true) {
                batch.update(
                    creatorRef,
                    mapOf("ceoBadge" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
                needsCommit = true
            }
            if (needsCommit) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PgpRepo", "CEO badge sync skipped: ${e.message}")
            Result.failure(e)
        }
    }

    // --- 2. EQUAL-OPPORTUNITY DISCOVERY FEED & POSTS ---

    fun observePublishedPosts(): Flow<List<SocialPost>> = flow {
        val uid = requireUserId()
        val path = "posts"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", PostStatus.PUBLISHED.name)
                .whereEqualTo("moderationPassed", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyPosts(userId: String): Flow<List<SocialPost>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user posts analytics stream." }
        val path = "posts"
        emitAll(
            db.collection(path)
                .whereEqualTo("creatorId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun generatePostId(): String = db.collection("posts").document().id

    suspend fun publishVerifiedPost(
        profile: UserPrivateProfile,
        caption: String,
        mediaType: String,
        groupVideoRuleEnabled: Boolean,
        faceMatchScore: Int,
        faceMatchNote: String,
        mediaFrameBase64: String,
        locationArea: String? = null,
        locationVerified: Boolean = false,
        clipCategory: String? = null,
        durationSeconds: Int = 0,
        videoClipBase64: String? = null,
        videoChunksBase64: List<String> = emptyList(),
        clipFramesBase64: List<String> = emptyList(),
        musicTrackId: String? = null,
        musicTrackTitle: String? = null,
        musicArtist: String? = null,
        audioChunksBase64: List<String> = emptyList(),
        audioFileExt: String? = null,
        audioMimeType: String? = null,
        musicVolumePercent: Int = 35,
        postId: String = generatePostId()
    ): Result<PublishedPostResult> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("posts").document(postId)
        return try {
            require(profile.yellowBadge) { "Yellow PGP Badge verification is required to publish." }
            require(caption.trim().length in 1..400) { "Caption must be 1–400 characters." }
            require(mediaFrameBase64.length in 10..440_000) { "Captured image payload out of size bounds." }

            val isVideo = mediaType == MediaType.VIDEO_CLIP.name
            val detectedSpecialty = if (isVideo) CreatorSpecialty.fromFirestoreValue(clipCategory) else null
            val safeClipCategory = when {
                !isVideo -> null
                detectedSpecialty != null -> detectedSpecialty.firestoreValue
                else -> "GENERAL"
            }

            val userRef = db.collection("users").document(uid)
            val creatorRef = db.collection("creators").document(uid)
            val userSnap = userRef.get().await()
            val creatorSnap = creatorRef.get().await()

            val updatedCounts = mutableMapOf<String, Int>()
            (userSnap.get("specialtyCounts") as? Map<*, *>)?.forEach { (k, v) ->
                val validKey = CreatorSpecialty.fromFirestoreValue(k as? String)?.firestoreValue ?: return@forEach
                val count = (v as? Number)?.toInt() ?: 0
                if (count >= 0) updatedCounts[validKey] = count
            }

            var newCategoryCount = 0
            if (isVideo && detectedSpecialty != null) {
                newCategoryCount = (updatedCounts[detectedSpecialty.firestoreValue] ?: 0) + 1
                updatedCounts[detectedSpecialty.firestoreValue] = newCategoryCount
            }

            val existingBadge = CreatorSpecialty.fromFirestoreValue(
                userSnap.getString("specialtyBadge") ?: profile.specialtyBadge
            )?.firestoreValue
            val qualifyingCategories = updatedCounts.filterValues {
                it >= CreatorSpecialty.REQUIRED_MATCHING_CLIPS
            }
            val awardedSpecialtyBadge = when {
                qualifyingCategories.isNotEmpty() -> {
                    qualifyingCategories.maxByOrNull { entry ->
                        val tieBreaker = if (entry.key == detectedSpecialty?.firestoreValue) 1 else 0
                        entry.value * 10 + tieBreaker
                    }?.key
                }
                else -> existingBadge
            }

            val safeVideoClip = videoClipBase64?.takeIf { it.length in 10..520_000 }
            val safeVideoChunks = if (isVideo && safeVideoClip == null) {
                videoChunksBase64.filter { it.length in 1..520_000 }.take(58)
            } else {
                emptyList()
            }
            val safeClipFrames = clipFramesBase64
                .filter { it.length in 10..40_000 }
                .take(16)
                .takeIf { it.isNotEmpty() }
            val safeAudioChunks = audioChunksBase64.filter { it.length in 1..520_000 }.take(38)
            val safeAudioExt = audioFileExt?.trim()?.lowercase(Locale.US)?.takeIf { it.matches(Regex("^[a-z0-9]{2,8}$")) }
            val safeAudioMime = audioMimeType?.trim()?.takeIf { it.startsWith("audio/") }?.take(80)

            val payload = mapOf(
                "creatorId" to uid,
                "creatorName" to profile.displayName,
                "creatorHandle" to profile.handle,
                "creatorBadge" to profile.yellowBadge,
                "ceoBadge" to if (isCurrentUserCeo()) true else null,
                "creatorSpecialtyBadge" to awardedSpecialtyBadge,
                "creatorAvatarBase64" to profile.avatarBase64?.takeIf { it.length <= 280_000 },
                "city" to profile.city,
                "locationArea" to locationArea?.trim()?.takeIf { it.isNotBlank() }?.take(80),
                "locationVerified" to locationVerified,
                "caption" to caption.trim(),
                "mediaType" to mediaType,
                "clipCategory" to safeClipCategory,
                "durationSeconds" to if (isVideo) durationSeconds.coerceIn(0, 300) else null,
                "groupVideoRuleEnabled" to groupVideoRuleEnabled,
                "faceMatchScore" to faceMatchScore.coerceIn(0, 100),
                "faceMatchNote" to faceMatchNote.take(280).ifBlank { "Verified live camera capture" },
                "moderationPassed" to true,
                "status" to PostStatus.PUBLISHED.name,
                "mediaFrameBase64" to mediaFrameBase64,
                "videoClipBase64" to safeVideoClip,
                "videoChunkCount" to if (safeVideoChunks.isNotEmpty()) safeVideoChunks.size else null,
                "clipFramesBase64" to safeClipFrames,
                "viewCount" to 0,
                "baselineTarget" to 100,
                "verifiedLikeCount" to 0,
                "roundRobinSeed" to (System.currentTimeMillis() % 1000).toInt(),
                "musicTrackId" to musicTrackId?.trim()?.takeIf { it.isNotBlank() }?.take(80),
                "musicTrackTitle" to musicTrackTitle?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                "musicArtist" to musicArtist?.trim()?.takeIf { it.isNotBlank() }?.take(100),
                "audioChunkCount" to if (safeAudioChunks.isNotEmpty()) safeAudioChunks.size else null,
                "audioFileExt" to if (safeAudioChunks.isNotEmpty()) (safeAudioExt ?: "m4a") else null,
                "audioMimeType" to if (safeAudioChunks.isNotEmpty()) safeAudioMime else null,
                "musicVolumePercent" to if (safeAudioChunks.isNotEmpty()) musicVolumePercent.coerceIn(5, 100) else null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(docRef, payload)
            if (isVideo && detectedSpecialty != null && userSnap.exists()) {
                val userUpdate = mutableMapOf<String, Any>(
                    "specialtyCounts" to updatedCounts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (awardedSpecialtyBadge != null) {
                    userUpdate["specialtyBadge"] = awardedSpecialtyBadge
                }
                batch.update(userRef, userUpdate)

                if (creatorSnap.exists() && awardedSpecialtyBadge != null) {
                    batch.update(
                        creatorRef,
                        mapOf(
                            "specialtyBadge" to awardedSpecialtyBadge,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            val firstBatchChunks = safeVideoChunks.take(8)
            firstBatchChunks.forEachIndexed { idx, chunkData ->
                val chunkRef = docRef.collection("videoChunks").document(idx.toString())
                batch.set(
                    chunkRef,
                    mapOf(
                        "creatorId" to uid,
                        "postId" to postId,
                        "chunkIndex" to idx,
                        "dataBase64" to chunkData,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            if (safeVideoChunks.size > 8) {
                safeVideoChunks.withIndex().drop(8).chunked(8).forEach { chunkGroup ->
                    val chunkBatch = db.batch()
                    chunkGroup.forEach { (idx, chunkData) ->
                        val chunkRef = docRef.collection("videoChunks").document(idx.toString())
                        chunkBatch.set(
                            chunkRef,
                            mapOf(
                                "creatorId" to uid,
                                "postId" to postId,
                                "chunkIndex" to idx,
                                "dataBase64" to chunkData,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    chunkBatch.commit().await()
                }
            }

            if (safeAudioChunks.isNotEmpty()) {
                safeAudioChunks.withIndex().chunked(8).forEach { chunkGroup ->
                    val audioBatch = db.batch()
                    chunkGroup.forEach { (idx, chunkData) ->
                        val chunkRef = docRef.collection("audioChunks").document(idx.toString())
                        audioBatch.set(
                            chunkRef,
                            mapOf(
                                "creatorId" to uid,
                                "postId" to postId,
                                "chunkIndex" to idx,
                                "dataBase64" to chunkData,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    audioBatch.commit().await()
                }
            }

            Result.success(
                PublishedPostResult(
                    postId = docRef.id,
                    clipCategory = safeClipCategory,
                    newCategoryCount = newCategoryCount,
                    awardedSpecialtyBadge = awardedSpecialtyBadge
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordFeedImpression(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "viewCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("PgpRepo", "Impression update skipped for $postId: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun hideOwnPost(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "status" to PostStatus.HIDDEN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 3. VERIFIED LIKES & ANTI-FARM EARNINGS LEDGER ---

    suspend fun likePostWithAntiFarm(
        post: SocialPost,
        likerProfile: UserPrivateProfile
    ): Result<Boolean> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!likerProfile.yellowBadge) {
            return Result.failure(IllegalStateException("Only Yellow-Badged verified accounts can cast paid likes."))
        }
        val likeDocRef = db.collection("posts").document(post.id).collection("likes").document(uid)
        return try {
            val existingLike = likeDocRef.get().await()
            if (existingLike.exists()) {
                return Result.success(false)
            }

            val dateKey = todayKey()
            var creditedPula = false
            val batch = db.batch()
            batch.set(
                likeDocRef,
                mapOf(
                    "postId" to post.id,
                    "likerId" to uid,
                    "creatorId" to post.creatorId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("posts").document(post.id),
                mapOf(
                    "verifiedLikeCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Anti-farm protection: cannot earn from liking own post, and max 2 paid likes per liker-creator pair/day
            if (post.creatorId != uid) {
                val existingEvents = db.collection("creatorEarningEvents")
                    .whereEqualTo("likerId", uid)
                    .get()
                    .await()
                val usedIndices = existingEvents.documents.mapNotNull { doc ->
                    val sameCreator = doc.getString("creatorId") == post.creatorId
                    val sameDay = doc.getString("dateKey") == dateKey
                    if (sameCreator && sameDay) doc.getLong("pairIndex")?.toInt() else null
                }.toSet()
                val targetPairIndex = when {
                    1 !in usedIndices -> 1
                    2 !in usedIndices -> 2
                    else -> null
                }
                if (targetPairIndex != null) {
                    val eventId = "${dateKey}_${post.creatorId}_${uid}_$targetPairIndex"
                    batch.set(
                        db.collection("creatorEarningEvents").document(eventId),
                        mapOf(
                            "creatorId" to post.creatorId,
                            "likerId" to uid,
                            "postId" to post.id,
                            "dateKey" to dateKey,
                            "pairIndex" to targetPairIndex,
                            "amountThebe" to 50,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    creditedPula = true
                }
            }

            batch.commit().await()
            Result.success(creditedPula)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, likeDocRef.path)
            Result.failure(e)
        }
    }

    fun observeCreatorEarnings(creatorId: String): Flow<List<CreatorEarningEvent>> = flow {
        val uid = requireUserId()
        check(uid == creatorId) { "Refusing cross-user earnings stream." }
        val path = "creatorEarningEvents"
        emitAll(
            db.collection(path)
                .whereEqualTo("creatorId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CreatorEarningEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observePayoutRequests(userId: String): Flow<List<PayoutRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user payout stream." }
        val path = "users/$uid/payoutRequests"
        emitAll(
            db.collection("users").document(uid).collection("payoutRequests")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun submitPayoutRequest(
        profile: UserPrivateProfile,
        provider: PayoutProvider,
        destinationPhone: String,
        amountThebe: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reqRef = db.collection("users").document(uid).collection("payoutRequests").document()
        return try {
            require(profile.yellowBadge) { "Yellow PGP Badge verification required for payouts." }
            require(amountThebe >= 2000) { "Minimum withdrawal is P20.00." }
            require(amountThebe <= 100_000) { "Request exceeds single-transfer limit." }
            require(Regex("^\\+267[0-9]{7,8}$").matches(destinationPhone.trim())) {
                "Enter a valid Botswana +267 mobile money number."
            }
            val guardianApproved = if (profile.ageBracket == AgeBracket.AGE_16_17.name) {
                profile.guardianConsent
            } else true
            require(guardianApproved) { "Guardian-linked payout consent is required for ages 16–17." }

            val cleanPhone = destinationPhone.trim()
            val pulaFormatted = "P${amountThebe / 100}.${(amountThebe % 100).toString().padStart(2, '0')}"
            val alertRef = db.collection("adminAlerts").document()
            val batch = db.batch()
            batch.set(
                reqRef,
                mapOf(
                    "userId" to uid,
                    "provider" to provider.name,
                    "destinationPhone" to cleanPhone,
                    "amountThebe" to amountThebe,
                    "guardianApproved" to guardianApproved,
                    "status" to "PENDING_SETTLEMENT",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                alertRef,
                mapOf(
                    "alertType" to AdminAlertType.PAYOUT_REQUEST.firestoreValue,
                    "title" to "Payment Request: $pulaFormatted (${provider.displayName})".take(120),
                    "message" to "${profile.displayName.ifBlank { "Creator" }} (@${profile.handle.ifBlank { "member" }}) requested $pulaFormatted to $cleanPhone via ${provider.displayName}.".take(500),
                    "actorUserId" to uid,
                    "actorName" to profile.displayName.trim().take(80),
                    "actorHandle" to profile.handle.trim().take(40),
                    "amountThebe" to amountThebe,
                    "payoutProvider" to provider.name,
                    "destinationPhone" to cleanPhone.take(20),
                    "referenceId" to reqRef.id,
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, reqRef.path)
            Result.failure(e)
        }
    }

    // --- 4. PERMANENT FOLLOW + INSTANT ICEBREAKER CHAT ---

    fun observeMyFollows(userId: String): Flow<List<FollowConnection>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user follows stream." }
        val path = "follows"
        emitAll(
            db.collection(path)
                .whereEqualTo("followerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FollowConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyFollowers(userId: String): Flow<List<FollowConnection>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user followers stream." }
        val path = "follows"
        emitAll(
            db.collection(path)
                .whereEqualTo("targetId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FollowConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun permanentFollowWithIcebreaker(
        myProfile: UserPrivateProfile,
        targetId: String,
        targetName: String,
        targetHandle: String,
        targetBadge: Boolean
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid == targetId) return Result.failure(IllegalArgumentException("Cannot follow yourself."))
        val followId = "${uid}_$targetId"
        val chatId = deterministicChatId(uid, targetId)

        return try {
            val existingFollows = db.collection("follows")
                .whereEqualTo("followerId", uid)
                .whereEqualTo("targetId", targetId)
                .get()
                .await()
            if (!existingFollows.isEmpty) {
                return Result.success(chatId)
            }

            val icebreakerText = "You two are now connected! Say Dumela and introduce yourself."
            val batch = db.batch()
            batch.set(
                db.collection("follows").document(followId),
                mapOf(
                    "followerId" to uid,
                    "targetId" to targetId,
                    "targetName" to targetName.take(50),
                    "targetHandle" to targetHandle.take(32),
                    "targetBadge" to targetBadge,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val existingChats = db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            val chatExists = existingChats.documents.any { it.id == chatId }
            val sortedParticipants = listOf(uid, targetId).sorted()
            val sortedNames = if (sortedParticipants[0] == uid) {
                listOf(myProfile.displayName, targetName)
            } else {
                listOf(targetName, myProfile.displayName)
            }

            if (!chatExists) {
                batch.set(
                    db.collection("chats").document(chatId),
                    mapOf(
                        "participantUids" to sortedParticipants,
                        "participantNames" to sortedNames,
                        "lastMessage" to icebreakerText,
                        "blockedBy" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val iceMsgId = "ice_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                batch.set(
                    db.collection("chats").document(chatId).collection("messages").document(iceMsgId),
                    mapOf(
                        "chatId" to chatId,
                        "participantUids" to sortedParticipants,
                        "senderId" to "SYSTEM",
                        "senderName" to "PGP Social",
                        "text" to icebreakerText,
                        "systemMessage" to true,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "follows/$followId")
            Result.failure(e)
        }
    }

    fun observeMyChats(userId: String): Flow<List<ChatRoom>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user chats stream." }
        val path = "chats"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user messages stream." }
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun sendChatMessage(
        chat: ChatRoom,
        senderName: String,
        text: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanText = text.trim()
        if (cleanText.isEmpty() || cleanText.length > 500) {
            return Result.failure(IllegalArgumentException("Message must be 1–500 characters."))
        }
        val msgRef = db.collection("chats").document(chat.id).collection("messages").document()
        return try {
            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "chatId" to chat.id,
                    "participantUids" to chat.participantUids,
                    "senderId" to uid,
                    "senderName" to senderName.take(50),
                    "text" to cleanText,
                    "systemMessage" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("chats").document(chat.id),
                mapOf(
                    "lastMessage" to cleanText.take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, msgRef.path)
            Result.failure(e)
        }
    }

    // --- 5. BLOCK & REPORT SAFETY SUITE ---

    fun observeMyBlocks(userId: String): Flow<List<UserBlock>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user blocks stream." }
        val path = "blocks"
        emitAll(
            db.collection(path)
                .whereEqualTo("blockerId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserBlock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun blockAndReportUser(
        targetUserId: String,
        postId: String?,
        category: String,
        details: String,
        reportedCreatorName: String? = null,
        reportedCreatorHandle: String? = null,
        reportedContentType: String? = null,
        reportedTextPreview: String? = null,
        reportedMediaFrameBase64: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (uid == targetUserId) return Result.failure(IllegalArgumentException("Cannot block yourself."))
        val blockId = "${uid}_$targetUserId"
        val chatId = deterministicChatId(uid, targetUserId)
        val reportRef = db.collection("reports").document()

        return try {
            val existingBlocks = db.collection("blocks")
                .whereEqualTo("blockerId", uid)
                .whereEqualTo("blockedId", targetUserId)
                .get()
                .await()
            val existingChats = db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .get()
                .await()
            val chatDoc = existingChats.documents.firstOrNull { it.id == chatId }
            val batch = db.batch()
            if (existingBlocks.isEmpty) {
                batch.set(
                    db.collection("blocks").document(blockId),
                    mapOf(
                        "blockerId" to uid,
                        "blockedId" to targetUserId,
                        "reason" to category.take(200),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                reportRef,
                mapOf(
                    "reporterId" to uid,
                    "targetUserId" to targetUserId,
                    "postId" to postId?.takeIf { it.isNotBlank() },
                    "category" to category.take(60),
                    "details" to details.trim().ifBlank { category }.take(400),
                    "reportedCreatorName" to reportedCreatorName?.trim()?.takeIf { it.isNotEmpty() }?.take(60),
                    "reportedCreatorHandle" to reportedCreatorHandle?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                    "reportedContentType" to reportedContentType?.trim()?.takeIf { it.isNotEmpty() }?.take(32),
                    "reportedTextPreview" to reportedTextPreview?.trim()?.takeIf { it.isNotEmpty() }?.take(600),
                    "reportedMediaFrameBase64" to reportedMediaFrameBase64?.takeIf { it.isNotBlank() && it.length <= 250_000 },
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            )
            if (chatDoc != null) {
                val currentBlockedBy = (chatDoc.get("blockedBy") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.toMutableSet() ?: mutableSetOf()
                currentBlockedBy.add(uid)
                batch.update(
                    db.collection("chats").document(chatId),
                    mapOf(
                        "blockedBy" to currentBlockedBy.toList().take(2),
                        "lastMessage" to "Conversation severed by safety block.",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "blocks/$blockId")
            Result.failure(e)
        }
    }

    // --- 6. CEO MODERATION REPORTS INBOX ---

    fun observeAllCreatorsForAdmin(): Flow<List<CreatorPublicProfile>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserCeo()) {
            emit(emptyList())
            return@flow
        }
        val path = "creators"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CreatorPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMySubmittedReports(userId: String): Flow<List<UserReport>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user submitted reports stream." }
        val path = "reports"
        emitAll(
            db.collection(path)
                .whereEqualTo("reporterId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeCeoReports(): Flow<List<UserReport>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserCeo()) {
            emit(emptyList())
            return@flow
        }
        val path = "reports"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeAllPostsForCeo(): Flow<Map<String, SocialPost>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserCeo()) {
            emit(emptyMap())
            return@flow
        }
        val path = "posts"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SocialPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .associateBy { it.id }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun hideReportedPostAsCeo(
        postId: String,
        reportId: String? = null,
        note: String = "Hidden from public feed by CEO moderation."
    ): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            require(isCurrentUserCeo()) { "Only CEO account can moderate reported posts." }
            val batch = db.batch()
            val postRef = db.collection("posts").document(postId)
            if (postRef.get().await().exists()) {
                batch.update(
                    postRef,
                    mapOf(
                        "status" to PostStatus.HIDDEN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (!reportId.isNullOrBlank()) {
                batch.update(
                    db.collection("reports").document(reportId),
                    mapOf(
                        "status" to "CONTENT_HIDDEN",
                        "adminActionNote" to note.take(240),
                        "reviewedByCeo" to true,
                        "reviewedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeReportedPostAsCeo(
        postId: String,
        reportId: String? = null,
        note: String = "Content permanently removed by CEO moderation."
    ): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            require(isCurrentUserCeo()) { "Only CEO account can remove reported posts." }
            val postRef = db.collection("posts").document(postId)
            val chunksSnap = postRef.collection("videoChunks").get().await()
            chunksSnap.documents.chunked(20).forEach { chunkGroup ->
                val chunkBatch = db.batch()
                chunkGroup.forEach { doc -> chunkBatch.delete(doc.reference) }
                chunkBatch.commit().await()
            }
            val audioChunksSnap = postRef.collection("audioChunks").get().await()
            audioChunksSnap.documents.chunked(20).forEach { chunkGroup ->
                val chunkBatch = db.batch()
                chunkGroup.forEach { doc -> chunkBatch.delete(doc.reference) }
                chunkBatch.commit().await()
            }
            val finalBatch = db.batch()
            if (postRef.get().await().exists()) {
                finalBatch.delete(postRef)
            }
            if (!reportId.isNullOrBlank()) {
                finalBatch.update(
                    db.collection("reports").document(reportId),
                    mapOf(
                        "status" to "CONTENT_REMOVED",
                        "adminActionNote" to note.take(240),
                        "reviewedByCeo" to true,
                        "reviewedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            finalBatch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun dismissReportAsCeo(
        reportId: String,
        note: String = "Reviewed by CEO — no violation found."
    ): Result<Unit> {
        val path = "reports/$reportId"
        return try {
            requireUserId()
            require(isCurrentUserCeo()) { "Only CEO account can resolve moderation reports." }
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to "DISMISSED",
                    "adminActionNote" to note.take(240),
                    "reviewedByCeo" to true,
                    "reviewedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyAccountPermanently(
        profile: UserPrivateProfile?,
        deviceHash: String?,
        onNeedReauth: (suspend () -> Result<Unit>)? = null
    ): Result<Boolean> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = user.uid
        return try {
            // 1. Delete user's own posts and video chunks
            val myPosts = db.collection("posts").whereEqualTo("creatorId", uid).get().await()
            for (postDoc in myPosts.documents) {
                try {
                    val chunks = postDoc.reference.collection("videoChunks").get().await()
                    chunks.documents.chunked(20).forEach { chunkGroup ->
                        val b = db.batch()
                        chunkGroup.forEach { c -> b.delete(c.reference) }
                        b.commit().await()
                    }
                    val audioChunks = postDoc.reference.collection("audioChunks").get().await()
                    audioChunks.documents.chunked(20).forEach { chunkGroup ->
                        val b = db.batch()
                        chunkGroup.forEach { c -> b.delete(c.reference) }
                        b.commit().await()
                    }
                    postDoc.reference.delete().await()
                } catch (e: Exception) {
                    Log.w("PgpRepo", "Post cleanup warning ${postDoc.id}: ${e.message}")
                }
            }

            // 2. Delete blocks created by uid
            try {
                val myBlocks = db.collection("blocks").whereEqualTo("blockerId", uid).get().await()
                myBlocks.documents.chunked(20).forEach { blockGroup ->
                    val b = db.batch()
                    blockGroup.forEach { blk -> b.delete(blk.reference) }
                    b.commit().await()
                }
            } catch (e: Exception) {
                Log.w("PgpRepo", "Blocks cleanup warning: ${e.message}")
            }

            // 3. Delete user profile, creator card, safety check-in, and single-account locks owned by uid
            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val omangHash = (profile?.omangHash ?: userSnap.getString("omangHash"))?.takeIf { it.length == 64 }
            val cleanPhone = (profile?.phoneE164 ?: userSnap.getString("phoneE164")).orEmpty().trim()
            val phoneKey = IdentityLockHelper.normalizePhoneKey(cleanPhone)

            val batch = db.batch()
            val safetyRef = db.collection("safetyCheckIns").document(uid)
            if (safetyRef.get().await().exists()) {
                batch.delete(safetyRef)
            }
            val creatorRef = db.collection("creators").document(uid)
            if (creatorRef.get().await().exists()) {
                batch.delete(creatorRef)
            }
            if (userSnap.exists()) {
                batch.delete(userRef)
            }

            if (omangHash != null) {
                val omangLockRef = db.collection("identityLocks").document(omangHash)
                val omangLockSnap = omangLockRef.get().await()
                if (omangLockSnap.exists() && omangLockSnap.getString("ownerUid") == uid) {
                    batch.delete(omangLockRef)
                }
            }

            if (cleanPhone != "+26770000000" && Regex("^267[0-9]{7,8}$").matches(phoneKey)) {
                val phoneLockRef = db.collection("phoneLocks").document(phoneKey)
                val phoneLockSnap = phoneLockRef.get().await()
                if (phoneLockSnap.exists() && phoneLockSnap.getString("ownerUid") == uid) {
                    batch.delete(phoneLockRef)
                }
            }

            val validDevice = deviceHash?.takeIf { it.length == 64 }
            if (validDevice != null) {
                val devLockRef = db.collection("deviceLocks").document(validDevice)
                val devLockSnap = devLockRef.get().await()
                if (devLockSnap.exists() && devLockSnap.getString("ownerUid") == uid) {
                    batch.delete(devLockRef)
                }
            }
            if (!isCurrentUserCeo()) {
                val deletedName = (profile?.displayName ?: userSnap.getString("displayName") ?: "Member").trim()
                val deletedHandle = (profile?.handle ?: userSnap.getString("handle") ?: "member").trim()
                val deletedCity = (profile?.city ?: userSnap.getString("city") ?: "Botswana").trim()
                batch.set(
                    db.collection("adminAlerts").document(),
                    mapOf(
                        "alertType" to AdminAlertType.ACCOUNT_DELETED.firestoreValue,
                        "title" to "Account Permanently Deleted".take(120),
                        "message" to "$deletedName (@$deletedHandle, $deletedCity) permanently deleted their PGP Social account.".take(500),
                        "actorUserId" to uid,
                        "actorName" to deletedName.take(80),
                        "actorHandle" to deletedHandle.take(40),
                        "status" to "OPEN",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            // 4. Delete Firebase Auth account, prompting Google re-authentication if required
            var authDeleted = true
            try {
                user.delete().await()
            } catch (recentEx: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
                Log.w("PgpRepo", "Recent login required for user.delete(); attempting Google re-auth", recentEx)
                val reauthSuccess = onNeedReauth?.invoke()?.isSuccess == true
                if (reauthSuccess) {
                    try {
                        auth.currentUser?.delete()?.await()
                    } catch (retryEx: Exception) {
                        Log.w("PgpRepo", "Firebase Auth user.delete after re-auth note: ${retryEx.message}")
                        authDeleted = false
                    }
                } else {
                    authDeleted = false
                }
            } catch (authEx: Exception) {
                Log.w("PgpRepo", "Firebase Auth user.delete note: ${authEx.message}")
                authDeleted = false
            }
            Result.success(authDeleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- 7. BOTSWANA ANTI-TRAFFICKING & MISSING PERSONS SAFETY LOCATION ---

    fun observeMySafetyCheckIn(userId: String): Flow<SafetyCheckIn?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Refusing cross-user safety check-in stream." }
        val path = "safetyCheckIns/$uid"
        emitAll(
            db.collection("safetyCheckIns").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(SafetyCheckIn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleFirestoreStreamErrors(uid, OperationType.GET, path)
        )
    }

    fun observeAllSafetyCheckInsForCeo(): Flow<List<SafetyCheckIn>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserCeo()) {
            emit(emptyList())
            return@flow
        }
        val path = "safetyCheckIns"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SafetyCheckIn::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun upsertSafetyCheckIn(
        profile: UserPrivateProfile,
        city: String,
        locality: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Int,
        trackingEnabled: Boolean,
        status: String = "SAFE_CHECKIN",
        emergencyNote: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("safetyCheckIns").document(uid)
        return try {
            val safeCity = city.trim().take(40).ifBlank { profile.city.ifBlank { "Gaborone" } }
            val safeLocality = locality.trim().take(120).ifBlank { safeCity }
            val safeStatus = status.takeIf { it in setOf("SAFE_CHECKIN", "MISSING_ALERT", "TRAFFICKING_SOS") }
                ?: "SAFE_CHECKIN"
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to profile.displayName.take(50).ifBlank { "Member" },
                    "city" to safeCity,
                    "locality" to safeLocality,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0, 50_000),
                    "trackingEnabled" to trackingEnabled,
                    "status" to safeStatus,
                    "emergencyNote" to emergencyNote?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val update = mapOf(
                    "displayName" to profile.displayName.take(50).ifBlank { "Member" },
                    "city" to safeCity,
                    "locality" to safeLocality,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0, 50_000),
                    "trackingEnabled" to trackingEnabled,
                    "status" to safeStatus,
                    "emergencyNote" to emergencyNote?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeSafetyAlerts(): Flow<List<SafetyAlert>> = flow {
        val uid = requireUserId()
        val path = "safetyAlerts"
        if (isCurrentUserCeo()) {
            emitAll(
                db.collection(path)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(SafetyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    }
                    .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
            )
        } else {
            val activeMissingFlow = db.collection(path)
                .whereEqualTo("alertType", SafetyAlertType.MISSING_PERSON.firestoreValue)
                .whereEqualTo("status", "ACTIVE")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SafetyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
            val myAlertsFlow = db.collection(path)
                .whereEqualTo("reporterId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SafetyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
            emitAll(
                combine(activeMissingFlow, myAlertsFlow) { missing, mine ->
                    (missing + mine)
                        .distinctBy { it.id }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
            )
        }
    }

    suspend fun submitSafetyAlert(
        alertType: SafetyAlertType,
        subjectName: String,
        city: String,
        locality: String,
        latitude: Double,
        longitude: Double,
        details: String,
        contactHint: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("safetyAlerts").document()
        return try {
            val cleanSubject = subjectName.trim()
            val cleanDetails = details.trim()
            require(cleanSubject.length in 2..80) { "Subject or case title must be 2–80 characters." }
            require(cleanDetails.length in 2..500) { "Case details must be 2–500 characters." }
            val safeCity = city.trim().take(40).ifBlank { "Gaborone" }
            val safeLocality = locality.trim().take(120).ifBlank { safeCity }

            val payload = mapOf(
                "reporterId" to uid,
                "alertType" to alertType.firestoreValue,
                "subjectName" to cleanSubject,
                "city" to safeCity,
                "locality" to safeLocality,
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "details" to cleanDetails,
                "contactHint" to contactHint?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun resolveSafetyAlert(alertId: String): Result<Unit> {
        val path = "safetyAlerts/$alertId"
        return try {
            requireUserId()
            db.collection("safetyAlerts").document(alertId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- 8. CEO ADMIN ALERTS & IN-APP RELEASE CONFIG ---

    fun observeAdminAlertsForCeo(): Flow<List<AdminAlert>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserCeo()) {
            emit(emptyList())
            return@flow
        }
        val path = "adminAlerts"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<AdminAlert> { if (it.status == "OPEN") 0 else 1 }
                                .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .handleFirestoreStreamErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun resolveAdminAlertAsCeo(
        alertId: String,
        note: String = "Handled by CEO"
    ): Result<Unit> {
        val path = "adminAlerts/$alertId"
        return try {
            requireUserId()
            require(isCurrentUserCeo()) { "Only CEO account can update admin alerts." }
            db.collection("adminAlerts").document(alertId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "adminNote" to note.trim().take(240).ifBlank { "Handled by CEO" },
                    "resolvedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeLatestAppRelease(): Flow<AppReleaseConfig?> = flow {
        val uid = requireUserId()
        val path = "appConfig/$LATEST_RELEASE_DOC_ID"
        emitAll(
            db.collection("appConfig").document(LATEST_RELEASE_DOC_ID)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AppReleaseConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .handleFirestoreStreamErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun fetchLatestAppReleaseOnce(): Result<AppReleaseConfig?> {
        val path = "appConfig/$LATEST_RELEASE_DOC_ID"
        return try {
            requireUserId()
            val snap = db.collection("appConfig").document(LATEST_RELEASE_DOC_ID).get().await()
            val release = if (snap.exists()) {
                snap.toObject(AppReleaseConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(release)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun publishAppReleaseAsCeo(
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean
    ): Result<Unit> {
        val path = "appConfig/$LATEST_RELEASE_DOC_ID"
        return try {
            val uid = requireUserId()
            require(isCurrentUserCeo()) { "Only CEO account can publish app updates." }
            val cleanName = versionName.trim()
            val cleanUrl = downloadUrl.trim()
            val cleanNotes = releaseNotes.trim()
            require(versionCode in 1..100_000) { "Build number must be between 1 and 100000." }
            require(cleanName.length in 1..32) { "Enter a valid version name (e.g. 3.7)." }
            require(cleanUrl.startsWith("https://", ignoreCase = true) && cleanUrl.length in 10..500) {
                "Download link must start with https://"
            }
            require(cleanNotes.length <= 500) { "Release notes must be 500 characters or fewer." }

            db.collection("appConfig").document(LATEST_RELEASE_DOC_ID).set(
                mapOf(
                    "latestVersionCode" to versionCode,
                    "latestVersionName" to cleanName,
                    "downloadUrl" to cleanUrl,
                    "releaseNotes" to cleanNotes,
                    "forceUpdate" to forceUpdate,
                    "publishedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val CEO_EMAIL = "phenyoyaonemonakwane@gmail.com"
        const val LATEST_RELEASE_DOC_ID = "latestRelease"
    }
}
