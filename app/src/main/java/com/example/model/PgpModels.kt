package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AgeBracket(val label: String) {
    AGE_16_17("16–17 Years (Guardian Linked)"),
    AGE_18_PLUS("18+ Years (Adult)")
}

enum class MediaType {
    PHOTO,
    VIDEO_CLIP
}

enum class PostStatus {
    PUBLISHED,
    HIDDEN
}

enum class CreatorSpecialty(val label: String, val firestoreValue: String) {
    COMEDIAN("Comedian", "COMEDIAN"),
    VLOGGER("Vlogger", "VLOGGER"),
    DANCER("Dancer", "DANCER"),
    SINGER("Singer", "SINGER"),
    STORYTELLER("Storyteller", "STORYTELLER");

    companion object {
        const val REQUIRED_MATCHING_CLIPS = 5

        fun fromFirestoreValue(value: String?): CreatorSpecialty? =
            entries.firstOrNull {
                it.firestoreValue.equals(value?.trim(), ignoreCase = true) ||
                    it.label.equals(value?.trim(), ignoreCase = true)
            }
    }
}

enum class PayoutProvider(val displayName: String, val networkHint: String) {
    ORANGE_MONEY("Orange Money", "Orange Botswana (+267 72/74/75/76)"),
    MYZAKA("MyZaka", "Mascom Wireless (+267 71/73/77)"),
    SMEGA("Smega", "BTC Mobile (+267 73/78)")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserPrivateProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val phoneE164: String = "",
    val city: String = "Gaborone",
    val omangLast4: String = "",
    val omangHash: String? = null,
    val ageBracket: String = AgeBracket.AGE_18_PLUS.name,
    val guardianConsent: Boolean = false,
    val guardianPhone: String? = null,
    val dataProtectionConsent: Boolean = false,
    val yellowBadge: Boolean = false,
    val ceoBadge: Boolean = false,
    val specialtyBadge: String? = null,
    val specialtyCounts: Map<String, Int> = emptyMap(),
    val faceSignatureSummary: String = "",
    val avatarBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreatorPublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val city: String = "Gaborone",
    val yellowBadge: Boolean = false,
    val ceoBadge: Boolean = false,
    val specialtyBadge: String? = null,
    val discoverable: Boolean = true,
    val avatarBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocialPost(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val creatorHandle: String = "",
    val creatorBadge: Boolean = false,
    val ceoBadge: Boolean = false,
    val creatorSpecialtyBadge: String? = null,
    val creatorAvatarBase64: String? = null,
    val city: String = "Gaborone",
    val locationArea: String? = null,
    val locationVerified: Boolean = false,
    val caption: String = "",
    val mediaType: String = MediaType.PHOTO.name,
    val clipCategory: String? = null,
    val durationSeconds: Int = 0,
    val groupVideoRuleEnabled: Boolean = false,
    val faceMatchScore: Int = 0,
    val faceMatchNote: String = "",
    val moderationPassed: Boolean = false,
    val status: String = PostStatus.PUBLISHED.name,
    val mediaFrameBase64: String = "",
    val videoClipBase64: String? = null,
    val videoChunkCount: Int = 0,
    val clipFramesBase64: List<String> = emptyList(),
    val viewCount: Int = 0,
    val baselineTarget: Int = 100,
    val verifiedLikeCount: Int = 0,
    val roundRobinSeed: Int = 0,
    val musicTrackId: String? = null,
    val musicTrackTitle: String? = null,
    val musicArtist: String? = null,
    val youtubeMusicUrl: String? = null,
    val audioChunkCount: Int = 0,
    val audioFileExt: String? = null,
    val audioMimeType: String? = null,
    val musicVolumePercent: Int = 35,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FollowConnection(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val targetId: String = "",
    val targetName: String = "",
    val targetHandle: String = "",
    val targetBadge: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRoom(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val participantNames: List<String> = emptyList(),
    val lastMessage: String = "",
    val blockedBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val participantUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val systemMessage: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserBlock(
    @DocumentId val id: String = "",
    val blockerId: String = "",
    val blockedId: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetUserId: String = "",
    val postId: String? = null,
    val category: String = "",
    val details: String = "",
    val reportedCreatorName: String? = null,
    val reportedCreatorHandle: String? = null,
    val reportedContentType: String? = null,
    val reportedTextPreview: String? = null,
    val reportedMediaFrameBase64: String? = null,
    val status: String = "PENDING",
    val adminActionNote: String? = null,
    val reviewedByCeo: Boolean = false,
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreatorEarningEvent(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val likerId: String = "",
    val postId: String = "",
    val dateKey: String = "",
    val pairIndex: Int = 1,
    val amountThebe: Int = 50,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PayoutRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val provider: String = PayoutProvider.ORANGE_MONEY.name,
    val destinationPhone: String = "",
    val amountThebe: Int = 0,
    val guardianApproved: Boolean = false,
    val status: String = "PENDING_SETTLEMENT",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class SafetyAlertType(val label: String, val firestoreValue: String) {
    MISSING_PERSON("Missing Person Alert", "MISSING_PERSON"),
    HUMAN_TRAFFICKING("Anti-Trafficking Tip", "HUMAN_TRAFFICKING"),
    SAFETY_SOS("Personal Safety SOS", "SAFETY_SOS")
}

@Keep
@IgnoreExtraProperties
data class SafetyCheckIn(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val city: String = "Gaborone",
    val locality: String = "Gaborone",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Int = 0,
    val trackingEnabled: Boolean = false,
    val status: String = "SAFE_CHECKIN",
    val emergencyNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafetyAlert(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val alertType: String = SafetyAlertType.MISSING_PERSON.firestoreValue,
    val subjectName: String = "",
    val city: String = "Gaborone",
    val locality: String = "Gaborone",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val details: String = "",
    val contactHint: String? = null,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SponsoredAdItem(
    val id: String,
    val businessName: String,
    val city: String,
    val headline: String,
    val body: String,
    val ctaLabel: String,
    val poolContributionNote: String
)

data class IdentityVerificationOutcome(
    val approved: Boolean,
    val livenessPassed: Boolean,
    val antiSpoofPassed: Boolean,
    val omangValidAnd16Plus: Boolean,
    val facesMatch: Boolean,
    val faceSignatureSummary: String,
    val reason: String
)

data class PostModerationOutcome(
    val approved: Boolean,
    val safetyPassed: Boolean,
    val antiSpoofPassed: Boolean,
    val faceMatchPassed: Boolean,
    val facePresencePercent: Int,
    val reason: String,
    val detectedCategory: String? = null,
    val categoryMatchesClip: Boolean = false
)

enum class AdminAlertType(val label: String, val firestoreValue: String) {
    PAYOUT_REQUEST("Payment Request", "PAYOUT_REQUEST"),
    IDENTITY_VERIFIED("Omang Verified", "IDENTITY_VERIFIED"),
    ACCOUNT_DELETED("Account Deleted", "ACCOUNT_DELETED"),
    IMPORTANT_EVENT("Important Alert", "IMPORTANT_EVENT");

    companion object {
        fun fromFirestoreValue(value: String?): AdminAlertType =
            entries.firstOrNull { it.firestoreValue.equals(value?.trim(), ignoreCase = true) }
                ?: IMPORTANT_EVENT
    }
}

@Keep
@IgnoreExtraProperties
data class AdminAlert(
    @DocumentId val id: String = "",
    val alertType: String = AdminAlertType.IMPORTANT_EVENT.firestoreValue,
    val title: String = "",
    val message: String = "",
    val actorUserId: String = "",
    val actorName: String = "",
    val actorHandle: String = "",
    val amountThebe: Int = 0,
    val payoutProvider: String? = null,
    val destinationPhone: String? = null,
    val referenceId: String? = null,
    val status: String = "OPEN",
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val resolvedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppReleaseConfig(
    @DocumentId val id: String = "",
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val forceUpdate: Boolean = false,
    val publishedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isNewerThan(currentVersionCode: Int): Boolean {
        return latestVersionCode > currentVersionCode &&
            downloadUrl.trim().startsWith("https://", ignoreCase = true)
    }
}

