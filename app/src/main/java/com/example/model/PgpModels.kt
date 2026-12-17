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
    val ageBracket: String = AgeBracket.AGE_18_PLUS.name,
    val guardianConsent: Boolean = false,
    val guardianPhone: String? = null,
    val dataProtectionConsent: Boolean = false,
    val yellowBadge: Boolean = false,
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
    val creatorAvatarBase64: String? = null,
    val city: String = "Gaborone",
    val caption: String = "",
    val mediaType: String = MediaType.PHOTO.name,
    val groupVideoRuleEnabled: Boolean = false,
    val faceMatchScore: Int = 0,
    val faceMatchNote: String = "",
    val moderationPassed: Boolean = false,
    val status: String = PostStatus.PUBLISHED.name,
    val mediaFrameBase64: String = "",
    val viewCount: Int = 0,
    val baselineTarget: Int = 100,
    val verifiedLikeCount: Int = 0,
    val roundRobinSeed: Int = 0,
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
data class CreatorEarningEvent(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val likerId: String = "",
    val postId: String = "",
    val dateKey: String = "",
    val pairIndex: Int = 1,
    val amountThebe: Int = 10,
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
    val reason: String
)
