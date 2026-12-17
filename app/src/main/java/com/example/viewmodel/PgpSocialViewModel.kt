package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiModerationRepository
import com.example.data.PgpSocialRepository
import com.example.model.AgeBracket
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CreatorEarningEvent
import com.example.model.FollowConnection
import com.example.model.IdentityVerificationOutcome
import com.example.model.MediaType
import com.example.model.PayoutProvider
import com.example.model.PayoutRequest
import com.example.model.PostModerationOutcome
import com.example.model.SocialPost
import com.example.model.SponsoredAdItem
import com.example.model.UiState
import com.example.model.UserBlock
import com.example.model.UserPrivateProfile
import com.example.util.BitmapUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface VerificationActionState {
    data object Idle : VerificationActionState
    data object Analyzing : VerificationActionState
    data class Verified(val outcome: IdentityVerificationOutcome) : VerificationActionState
    data class Rejected(val outcome: IdentityVerificationOutcome) : VerificationActionState
    data class Error(val message: String) : VerificationActionState
}

sealed interface PostPublishState {
    data object Idle : PostPublishState
    data object Moderating : PostPublishState
    data class Rejected(val outcome: PostModerationOutcome) : PostPublishState
    data class Published(val postId: String, val outcome: PostModerationOutcome) : PostPublishState
    data class Error(val message: String) : PostPublishState
}

data class WalletSummary(
    val todayThebe: Int,
    val dailyCapThebe: Int = 10_000,
    val totalEarnedThebe: Int,
    val totalRequestedThebe: Int,
    val availableThebe: Int,
    val todayPaidLikesCount: Int
)

class PgpSocialViewModel(
    private val repository: PgpSocialRepository,
    private val aiRepository: AiModerationRepository,
    val currentUserId: String
) : ViewModel() {

    private fun <T> Flow<T>.toUiStateFlow(
        initialValue: UiState<T> = UiState.Loading,
        fallbackError: String
    ): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.message ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = initialValue
            )

    val profileState: StateFlow<UiState<UserPrivateProfile?>> =
        repository.observePrivateProfile(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load verification profile")

    val blocksState: StateFlow<UiState<List<UserBlock>>> =
        repository.observeMyBlocks(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load safety blocks")

    val followsState: StateFlow<UiState<List<FollowConnection>>> =
        repository.observeMyFollows(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load connections")

    val feedPostsState: StateFlow<UiState<List<SocialPost>>> =
        combine(
            repository.observePublishedPosts(),
            repository.observeMyBlocks(currentUserId)
        ) { posts, blocks ->
            val blockedIds = blocks.map { it.blockedId }.toSet()
            val visiblePosts = posts.filterNot { it.creatorId in blockedIds }
            // Chronological + Round-Robin Discovery: posts below 100 baseline views get priority fair rotation
            visiblePosts.sortedWith(
                compareByDescending<SocialPost> { it.viewCount < it.baselineTarget }
                    .thenBy { if (it.viewCount < it.baselineTarget) it.viewCount else 0 }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }.toUiStateFlow(fallbackError = "Failed to load equal-opportunity feed")

    val chatsState: StateFlow<UiState<List<ChatRoom>>> =
        combine(
            repository.observeMyChats(currentUserId),
            repository.observeMyBlocks(currentUserId)
        ) { chats, blocks ->
            val blockedIds = blocks.map { it.blockedId }.toSet()
            chats.filter { room ->
                room.blockedBy.isEmpty() && room.participantUids.none { it in blockedIds }
            }.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }.toUiStateFlow(fallbackError = "Failed to load chats")

    val earningsState: StateFlow<UiState<List<CreatorEarningEvent>>> =
        repository.observeCreatorEarnings(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load creator earnings")

    val payoutsState: StateFlow<UiState<List<PayoutRequest>>> =
        repository.observePayoutRequests(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load payout requests")

    val walletSummaryState: StateFlow<WalletSummary> =
        combine(
            repository.observeCreatorEarnings(currentUserId),
            repository.observePayoutRequests(currentUserId)
        ) { events, requests ->
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val byDate = events.groupBy { it.dateKey }
            // Enforce hard P100.00 (10,000 thebe) cap per 24-hour cycle
            val todayEvents = byDate[today].orEmpty()
            val todayThebe = todayEvents.sumOf { it.amountThebe }.coerceAtMost(10_000)
            val totalEarnedThebe = byDate.values.sumOf { dayList ->
                dayList.sumOf { it.amountThebe }.coerceAtMost(10_000)
            }
            val totalRequestedThebe = requests.sumOf { it.amountThebe }
            val available = (totalEarnedThebe - totalRequestedThebe).coerceAtLeast(0)
            WalletSummary(
                todayThebe = todayThebe,
                dailyCapThebe = 10_000,
                totalEarnedThebe = totalEarnedThebe,
                totalRequestedThebe = totalRequestedThebe,
                availableThebe = available,
                todayPaidLikesCount = todayEvents.size
            )
        }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Wallet summary error", firestoreError ?: error)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = WalletSummary(0, 10_000, 0, 0, 0, 0)
            )

    private val _selectedChatId = MutableStateFlow<String?>(null)
    val selectedChatId: StateFlow<String?> = _selectedChatId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _selectedChatId.flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                repository.observeChatMessages(chatId, currentUserId)
            }
        }.toUiStateFlow(initialValue = UiState.Success(emptyList()), fallbackError = "Failed to load messages")

    private val _verificationState = MutableStateFlow<VerificationActionState>(VerificationActionState.Idle)
    val verificationState: StateFlow<VerificationActionState> = _verificationState.asStateFlow()

    private val _publishState = MutableStateFlow<PostPublishState>(PostPublishState.Idle)
    val publishState: StateFlow<PostPublishState> = _publishState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val seenImpressionIds = mutableSetOf<String>()

    val sponsoredAds: List<SponsoredAdItem> = listOf(
        SponsoredAdItem(
            id = "ad_moko_gaborone",
            businessName = "Moko Roastery • Gaborone",
            city = "Main Mall, Gaborone",
            headline = "Morning Roast & Fresh Fat Cakes",
            body = "50% of every local ad placement funds PGP Social's P100/day creator reward pool.",
            ctaLabel = "Botswana Local Ad",
            poolContributionNote = "Supports Batswana Creators"
        ),
        SponsoredAdItem(
            id = "ad_okavango_shuttle",
            businessName = "Delta Wings Travel • Maun",
            city = "Maun & Kasane",
            headline = "Weekend Student Escapes from P650",
            body = "Show your Yellow PGP Badge at booking for instant campus group rates.",
            ctaLabel = "Local Ad Pool",
            poolContributionNote = "Funds Fair Discovery"
        )
    )

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun resetVerificationState() {
        _verificationState.value = VerificationActionState.Idle
    }

    fun resetPublishState() {
        _publishState.value = PostPublishState.Idle
    }

    fun selectChat(chatId: String?) {
        _selectedChatId.value = chatId
    }

    fun skipVerification(
        displayName: String = "",
        handle: String = "",
        phoneDigits: String = "",
        city: String = ""
    ) {
        viewModelScope.launch {
            _verificationState.value = VerificationActionState.Analyzing
            val fallbackName = Firebase.auth.currentUser?.displayName
                ?.trim()
                ?.takeIf { it.length >= 2 }
                ?: "Batswana Member"
            val cleanName = displayName.trim().takeIf { it.length in 2..50 } ?: fallbackName
            val cleanHandle = handle.trim()
                .filter { it.isLetterOrDigit() || it == '_' }
                .lowercase(Locale.US)
                .takeIf { it.length >= 2 }
                ?: "member_${currentUserId.take(6).lowercase(Locale.US)}"
            val cleanPhone = if (phoneDigits.length in 7..8) "+267$phoneDigits" else "+26770000000"
            val cleanCity = city.trim().takeIf { it.length >= 2 } ?: "Gaborone"

            val saveResult = repository.saveVerifiedProfile(
                displayName = cleanName,
                handle = cleanHandle,
                phoneE164 = cleanPhone,
                city = cleanCity,
                omangLast4 = "0000",
                ageBracket = AgeBracket.AGE_18_PLUS,
                guardianConsent = false,
                guardianPhone = null,
                dataProtectionConsent = true,
                yellowBadge = false,
                faceSignatureSummary = "Unverified browse-only account",
                avatarBase64 = null
            )
            saveResult.onSuccess {
                _verificationState.value = VerificationActionState.Idle
                _bannerMessage.value = "Browse mode active! Verify Omang anytime for your Yellow Badge."
            }.onFailure { err ->
                _verificationState.value = VerificationActionState.Error(
                    err.localizedMessage ?: "Could not skip verification right now."
                )
            }
        }
    }

    fun verifyAndSaveIdentity(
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
        emulatorPreviewMode: Boolean = false
    ) {
        viewModelScope.launch {
            _verificationState.value = VerificationActionState.Analyzing
            val aiResult = aiRepository.verifyOmangAndSelfie(
                omangBitmap = omangBitmap,
                selfieFrames = selfieFrames,
                declaredAgeBracket = ageBracket.label,
                livenessPrompt = livenessPrompt,
                emulatorPreviewMode = emulatorPreviewMode
            )
            aiResult.onSuccess { outcome ->
                if (!outcome.approved) {
                    _verificationState.value = VerificationActionState.Rejected(outcome)
                    return@launch
                }
                val primarySelfie = selfieFrames.first()
                val avatarDataUri = BitmapUtils.toBase64DataUri(primarySelfie, maxDimension = 320, quality = 70)
                val saveResult = repository.saveVerifiedProfile(
                    displayName = displayName,
                    handle = handle.lowercase(Locale.US).replace(" ", "_"),
                    phoneE164 = phoneE164,
                    city = city,
                    omangLast4 = omangLast4,
                    ageBracket = ageBracket,
                    guardianConsent = guardianConsent,
                    guardianPhone = guardianPhone,
                    dataProtectionConsent = dataProtectionConsent,
                    yellowBadge = true,
                    faceSignatureSummary = outcome.faceSignatureSummary,
                    avatarBase64 = avatarDataUri
                )
                saveResult.onSuccess {
                    _verificationState.value = VerificationActionState.Verified(outcome)
                    _bannerMessage.value = "Dumela! Yellow PGP Badge activated."
                }.onFailure { err ->
                    _verificationState.value = VerificationActionState.Error(
                        err.localizedMessage ?: "Failed to save verification profile."
                    )
                }
            }.onFailure { err ->
                _verificationState.value = VerificationActionState.Error(
                    err.localizedMessage ?: "AI verification service failed."
                )
            }
        }
    }

    fun moderateAndPublishPost(
        profile: UserPrivateProfile,
        caption: String,
        mediaType: MediaType,
        groupVideoRuleEnabled: Boolean,
        capturedFrames: List<Bitmap>,
        emulatorPreviewMode: Boolean = false
    ) {
        viewModelScope.launch {
            _publishState.value = PostPublishState.Moderating
            val ownerSelfie = BitmapUtils.fromBase64DataUri(profile.avatarBase64)
            val moderationResult = aiRepository.moderateAndFaceMatchMedia(
                capturedFrames = capturedFrames,
                ownerSelfieBitmap = ownerSelfie,
                ownerFaceSummary = profile.faceSignatureSummary,
                isVideoClip = mediaType == MediaType.VIDEO_CLIP,
                groupVideoRuleEnabled = groupVideoRuleEnabled,
                caption = caption,
                emulatorPreviewMode = emulatorPreviewMode
            )
            moderationResult.onSuccess { outcome ->
                if (!outcome.approved) {
                    _publishState.value = PostPublishState.Rejected(outcome)
                    return@launch
                }
                val frameBase64 = BitmapUtils.toBase64DataUri(
                    capturedFrames.first(),
                    maxDimension = 640,
                    quality = 72
                )
                val publishResult = repository.publishVerifiedPost(
                    profile = profile,
                    caption = caption,
                    mediaType = mediaType.name,
                    groupVideoRuleEnabled = groupVideoRuleEnabled,
                    faceMatchScore = outcome.facePresencePercent,
                    faceMatchNote = outcome.reason,
                    mediaFrameBase64 = frameBase64
                )
                publishResult.onSuccess { postId ->
                    _publishState.value = PostPublishState.Published(postId, outcome)
                    _bannerMessage.value = "Live post cleared & queued for 100 fair impressions!"
                }.onFailure { err ->
                    _publishState.value = PostPublishState.Error(
                        err.localizedMessage ?: "Could not publish verified post."
                    )
                }
            }.onFailure { err ->
                _publishState.value = PostPublishState.Error(
                    err.localizedMessage ?: "Content moderation check failed."
                )
            }
        }
    }

    fun trackImpressionOnce(post: SocialPost) {
        if (post.id.isBlank() || post.id in seenImpressionIds) return
        seenImpressionIds.add(post.id)
        viewModelScope.launch {
            repository.recordFeedImpression(post.id)
        }
    }

    fun likePost(post: SocialPost, profile: UserPrivateProfile) {
        viewModelScope.launch {
            val res = repository.likePostWithAntiFarm(post, profile)
            res.onSuccess { credited ->
                _bannerMessage.value = when {
                    post.creatorId == profile.userId -> "Liked your own post."
                    credited -> "Verified like sent! +P0.10 credited from ad pool."
                    else -> "Already liked or daily creator anti-farm limit reached."
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Unable to like post."
            }
        }
    }

    fun permanentFollowAndOpenChat(
        myProfile: UserPrivateProfile,
        post: SocialPost,
        onNavigateToChat: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.permanentFollowWithIcebreaker(
                myProfile = myProfile,
                targetId = post.creatorId,
                targetName = post.creatorName,
                targetHandle = post.creatorHandle,
                targetBadge = post.creatorBadge
            )
            res.onSuccess { chatId ->
                _selectedChatId.value = chatId
                _bannerMessage.value = "Connected permanently with ${post.creatorName}! Say Dumela."
                onNavigateToChat(chatId)
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not connect right now."
            }
        }
    }

    fun sendMessage(chat: ChatRoom, senderName: String, text: String) {
        viewModelScope.launch {
            val res = repository.sendChatMessage(chat, senderName, text)
            res.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Message failed to send."
            }
        }
    }

    fun blockAndReport(
        targetUserId: String,
        targetName: String,
        postId: String?,
        category: String,
        details: String,
        onBlocked: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.blockAndReportUser(targetUserId, postId, category, details)
            res.onSuccess {
                _selectedChatId.value = null
                _bannerMessage.value = "$targetName blocked & reported. Chat severed and feed updated."
                onBlocked()
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to block user."
            }
        }
    }

    fun hideOwnPost(postId: String) {
        viewModelScope.launch {
            repository.hideOwnPost(postId).onSuccess {
                _bannerMessage.value = "Post removed from public feed."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to hide post."
            }
        }
    }

    fun requestPayout(
        profile: UserPrivateProfile,
        provider: PayoutProvider,
        destinationPhone: String,
        amountThebe: Int,
        availableThebe: Int
    ) {
        if (amountThebe > availableThebe) {
            _bannerMessage.value = "Requested amount exceeds available balance."
            return
        }
        viewModelScope.launch {
            val res = repository.submitPayoutRequest(profile, provider, destinationPhone, amountThebe)
            res.onSuccess {
                _bannerMessage.value = "P${amountThebe / 100}.${(amountThebe % 100).toString().padStart(2, '0')} queued via ${provider.displayName}."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Payout request failed."
            }
        }
    }

    private companion object {
        const val TAG = "PgpSocialVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
