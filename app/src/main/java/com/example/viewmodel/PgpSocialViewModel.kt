package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiModerationRepository
import com.example.data.AppCheckVerificationException
import com.example.data.HelpAssistantRepository
import com.example.data.HelpChatMessage
import com.example.data.PgpSocialRepository
import com.example.firebase.AppCheckHealthState
import com.example.ui.screens.HelpErrorBanner
import com.example.model.AdminAlert
import com.example.model.AgeBracket
import com.example.model.AppReleaseConfig
import com.example.model.ChatMessage
import com.example.model.ChatRoom
import com.example.model.CreatorEarningEvent
import com.example.model.CreatorPublicProfile
import com.example.model.CreatorSpecialty
import com.example.model.FollowConnection
import com.example.model.IdentityVerificationOutcome
import com.example.model.MediaType
import com.example.model.PayoutProvider
import com.example.model.PayoutRequest
import com.example.model.PostModerationOutcome
import com.example.model.PostStatus
import com.example.model.SafetyAlert
import com.example.model.SafetyAlertType
import com.example.model.SafetyCheckIn
import com.example.model.SocialPost
import com.example.model.SponsoredAdItem
import com.example.model.UiState
import com.example.model.UserBlock
import com.example.model.UserPrivateProfile
import com.example.model.UserReport
import com.example.util.BitmapUtils
import com.example.util.CapturedSafetyLocation
import com.example.util.MAX_IMPORTED_AUDIO_BYTES
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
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
    data class Error(val message: String, val isAppCheckError: Boolean = false) : PostPublishState
}

sealed interface EditProfileState {
    data object Idle : EditProfileState
    data object Saving : EditProfileState
    data object Saved : EditProfileState
    data class Error(val message: String) : EditProfileState
}

sealed interface DeleteAccountState {
    data object Idle : DeleteAccountState
    data object Deleting : DeleteAccountState
    data class Error(val message: String) : DeleteAccountState
}

data class WalletSummary(
    val todayThebe: Int,
    val dailyCapThebe: Int = 10_000,
    val totalEarnedThebe: Int,
    val totalRequestedThebe: Int,
    val availableThebe: Int,
    val todayPaidLikesCount: Int,
    val totalPaidLikesCount: Int = todayPaidLikesCount,
    val postVerifiedLikesCount: Int = 0,
    val loadError: String? = null
)

data class DailyEarningPoint(
    val dateKey: String,
    val dayLabel: String,
    val amountThebe: Int,
    val paidLikesCount: Int
)

data class AnalyticsSummary(
    val totalPosts: Int = 0,
    val publishedPosts: Int = 0,
    val hiddenPosts: Int = 0,
    val photoCount: Int = 0,
    val videoCount: Int = 0,
    val totalViews: Int = 0,
    val totalVerifiedLikes: Int = 0,
    val likeRatePercent: Int = 0,
    val averageFaceMatchScore: Int = 0,
    val priorityDiscoveryCount: Int = 0,
    val graduatedBaselineCount: Int = 0,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val totalPaidLikesCount: Int = 0,
    val payoutsCount: Int = 0,
    val sevenDayEarnings: List<DailyEarningPoint> = emptyList(),
    val bestPost: SocialPost? = null
)

object AnalyticsCalculator {
    fun compute(
        myPosts: List<SocialPost>,
        earnings: List<CreatorEarningEvent>,
        payouts: List<PayoutRequest>,
        followersCount: Int,
        followingCount: Int,
        referenceTimeMillis: Long = System.currentTimeMillis()
    ): AnalyticsSummary {
        val publishedPosts = myPosts.count { it.status == PostStatus.PUBLISHED.name }
        val hiddenPosts = myPosts.count { it.status != PostStatus.PUBLISHED.name }
        val photoCount = myPosts.count { it.mediaType == MediaType.PHOTO.name }
        val videoCount = myPosts.count { it.mediaType == MediaType.VIDEO_CLIP.name }
        val totalViews = myPosts.sumOf { it.viewCount.coerceAtLeast(0) }
        val totalVerifiedLikes = myPosts.sumOf { it.verifiedLikeCount.coerceAtLeast(0) }
        val likeRatePercent = if (totalViews > 0) {
            ((totalVerifiedLikes * 100.0) / totalViews).toInt().coerceIn(0, 100)
        } else 0
        val averageFaceMatchScore = if (myPosts.isNotEmpty()) {
            myPosts.map { it.faceMatchScore.coerceIn(0, 100) }.average().toInt()
        } else 0
        val priorityDiscoveryCount = myPosts.count {
            it.status == PostStatus.PUBLISHED.name && it.viewCount < it.baselineTarget
        }
        val graduatedBaselineCount = myPosts.count {
            it.status == PostStatus.PUBLISHED.name && it.viewCount >= it.baselineTarget
        }

        val keyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFormatter = SimpleDateFormat("EEE", Locale.US)
        val earningsByDate = earnings.groupBy { it.dateKey }
        val cal = Calendar.getInstance()
        val sevenDayPoints = (-6..0).map { offset ->
            cal.timeInMillis = referenceTimeMillis
            cal.add(Calendar.DAY_OF_YEAR, offset)
            val date = cal.time
            val key = keyFormatter.format(date)
            val label = dayFormatter.format(date)
            val dayEvents = earningsByDate[key].orEmpty()
            DailyEarningPoint(
                dateKey = key,
                dayLabel = label,
                amountThebe = dayEvents.sumOf { it.amountThebe.coerceAtLeast(0) }.coerceAtMost(10_000),
                paidLikesCount = dayEvents.size
            )
        }

        val bestPost = myPosts.maxWithOrNull(
            compareBy<SocialPost> { it.verifiedLikeCount }
                .thenBy { it.viewCount }
                .thenBy { it.faceMatchScore }
        )

        return AnalyticsSummary(
            totalPosts = myPosts.size,
            publishedPosts = publishedPosts,
            hiddenPosts = hiddenPosts,
            photoCount = photoCount,
            videoCount = videoCount,
            totalViews = totalViews,
            totalVerifiedLikes = totalVerifiedLikes,
            likeRatePercent = likeRatePercent,
            averageFaceMatchScore = averageFaceMatchScore,
            priorityDiscoveryCount = priorityDiscoveryCount,
            graduatedBaselineCount = graduatedBaselineCount,
            followersCount = followersCount.coerceAtLeast(0),
            followingCount = followingCount.coerceAtLeast(0),
            totalPaidLikesCount = earnings.size,
            payoutsCount = payouts.size,
            sevenDayEarnings = sevenDayPoints,
            bestPost = bestPost
        )
    }
}

class PgpSocialViewModel(
    private val repository: PgpSocialRepository,
    private val aiRepository: AiModerationRepository,
    val currentUserId: String,
    private val onAppCheckSuccess: () -> Unit = {},
    private val onAppCheckFailure: (rawDetail: String, applyCooldown: Boolean) -> Unit = { _, _ -> },
    private val onProbeAppCheck: suspend () -> AppCheckHealthState = { AppCheckHealthState.Ready },
    private val helpRepository: HelpAssistantRepository = HelpAssistantRepository()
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

    val isCeo: Boolean = repository.isCurrentUserCeo()

    val profileState: StateFlow<UiState<UserPrivateProfile?>> =
        repository.observePrivateProfile(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load verification profile")

    val ceoReportsState: StateFlow<UiState<List<UserReport>>> =
        if (isCeo) {
            repository.observeCeoReports()
                .toUiStateFlow(fallbackError = "Failed to load moderation reports")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val mySubmittedReportsState: StateFlow<UiState<List<UserReport>>> =
        repository.observeMySubmittedReports(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load your submitted reports")

    val ceoPostsMapState: StateFlow<Map<String, SocialPost>> =
        if (isCeo) {
            repository.observeAllPostsForCeo()
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Failed loading CEO post previews", error)
                    emit(emptyMap())
                }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    initialValue = emptyMap()
                )
        } else {
            MutableStateFlow(emptyMap())
        }

    val ceoCreatorsState: StateFlow<UiState<List<CreatorPublicProfile>>> =
        if (isCeo) {
            repository.observeAllCreatorsForAdmin()
                .toUiStateFlow(fallbackError = "Failed to load community users")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val mySafetyCheckInState: StateFlow<UiState<SafetyCheckIn?>> =
        repository.observeMySafetyCheckIn(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load safety check-in")

    val safetyAlertsState: StateFlow<UiState<List<SafetyAlert>>> =
        repository.observeSafetyAlerts()
            .toUiStateFlow(fallbackError = "Failed to load Botswana safety alerts")

    val ceoSafetyCheckInsState: StateFlow<UiState<List<SafetyCheckIn>>> =
        if (isCeo) {
            repository.observeAllSafetyCheckInsForCeo()
                .toUiStateFlow(fallbackError = "Failed to load safety check-ins")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val adminAlertsState: StateFlow<UiState<List<AdminAlert>>> =
        if (isCeo) {
            repository.observeAdminAlertsForCeo()
                .toUiStateFlow(fallbackError = "Failed to load admin alerts")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val latestAppReleaseState: StateFlow<AppReleaseConfig?> =
        repository.observeLatestAppRelease()
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Failed to observe app release config", error)
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = null
            )

    private val _isCheckingForUpdate = MutableStateFlow(false)
    val isCheckingForUpdate: StateFlow<Boolean> = _isCheckingForUpdate.asStateFlow()

    private val _isPublishingRelease = MutableStateFlow(false)
    val isPublishingRelease: StateFlow<Boolean> = _isPublishingRelease.asStateFlow()

    val blocksState: StateFlow<UiState<List<UserBlock>>> =
        repository.observeMyBlocks(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load safety blocks")

    val followsState: StateFlow<UiState<List<FollowConnection>>> =
        repository.observeMyFollows(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load connections")

    val followersState: StateFlow<UiState<List<FollowConnection>>> =
        repository.observeMyFollowers(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load followers")

    val myPostsState: StateFlow<UiState<List<SocialPost>>> =
        repository.observeMyPosts(currentUserId)
            .toUiStateFlow(fallbackError = "Failed to load your posts")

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
            earningsState,
            payoutsState,
            myPostsState
        ) { earningsUi, payoutsUi, myPostsUi ->
            val events = (earningsUi as? UiState.Success)?.data.orEmpty()
            val requests = (payoutsUi as? UiState.Success)?.data.orEmpty()
            val myPosts = (myPostsUi as? UiState.Success)?.data.orEmpty()
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val byDate = events.groupBy { it.dateKey }
            // Enforce hard P100.00 (10,000 thebe) cap per 24-hour cycle
            val todayEvents = byDate[today].orEmpty()
            val todayThebe = todayEvents.sumOf { it.amountThebe.coerceAtLeast(0) }.coerceAtMost(10_000)
            val totalEarnedThebe = byDate.values.sumOf { dayList ->
                dayList.sumOf { it.amountThebe.coerceAtLeast(0) }.coerceAtMost(10_000)
            }
            val totalRequestedThebe = requests.sumOf { it.amountThebe.coerceAtLeast(0) }
            val available = (totalEarnedThebe - totalRequestedThebe).coerceAtLeast(0)
            val postVerifiedLikes = myPosts.sumOf { it.verifiedLikeCount.coerceAtLeast(0) }
            val loadError = (earningsUi as? UiState.Error)?.message
                ?: (payoutsUi as? UiState.Error)?.message
            WalletSummary(
                todayThebe = todayThebe,
                dailyCapThebe = 10_000,
                totalEarnedThebe = totalEarnedThebe,
                totalRequestedThebe = totalRequestedThebe,
                availableThebe = available,
                todayPaidLikesCount = todayEvents.size,
                totalPaidLikesCount = events.size,
                postVerifiedLikesCount = postVerifiedLikes,
                loadError = loadError
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = WalletSummary(0, 10_000, 0, 0, 0, 0)
        )

    val analyticsSummaryState: StateFlow<AnalyticsSummary> =
        combine(
            myPostsState,
            earningsState,
            payoutsState,
            followersState,
            followsState
        ) { postsUi, earningsUi, payoutsUi, followersUi, followsUi ->
            AnalyticsCalculator.compute(
                myPosts = (postsUi as? UiState.Success)?.data.orEmpty(),
                earnings = (earningsUi as? UiState.Success)?.data.orEmpty(),
                payouts = (payoutsUi as? UiState.Success)?.data.orEmpty(),
                followersCount = (followersUi as? UiState.Success)?.data?.size ?: 0,
                followingCount = (followsUi as? UiState.Success)?.data?.size ?: 0
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = AnalyticsCalculator.compute(
                myPosts = emptyList(),
                earnings = emptyList(),
                payouts = emptyList(),
                followersCount = 0,
                followingCount = 0
            )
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

    private val _editProfileState = MutableStateFlow<EditProfileState>(EditProfileState.Idle)
    val editProfileState: StateFlow<EditProfileState> = _editProfileState.asStateFlow()

    private val _deleteAccountState = MutableStateFlow<DeleteAccountState>(DeleteAccountState.Idle)
    val deleteAccountState: StateFlow<DeleteAccountState> = _deleteAccountState.asStateFlow()

    private val _helpMessages = MutableStateFlow<List<HelpChatMessage>>(emptyList())
    val helpMessages: StateFlow<List<HelpChatMessage>> = _helpMessages.asStateFlow()

    private val _helpGenerating = MutableStateFlow(false)
    val helpGenerating: StateFlow<Boolean> = _helpGenerating.asStateFlow()

    private val _helpError = MutableStateFlow<HelpErrorBanner?>(null)
    val helpError: StateFlow<HelpErrorBanner?> = _helpError.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _singleAccountConflict = MutableStateFlow<String?>(null)
    val singleAccountConflict: StateFlow<String?> = _singleAccountConflict.asStateFlow()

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

    fun resetEditProfileState() {
        _editProfileState.value = EditProfileState.Idle
    }

    fun selectChat(chatId: String?) {
        _selectedChatId.value = chatId
    }

    fun checkDeviceSingleAccountLock(deviceHash: String) {
        viewModelScope.launch {
            repository.checkDeviceLockForNewAccount(deviceHash)
                .onSuccess { _singleAccountConflict.value = null }
                .onFailure { err ->
                    _singleAccountConflict.value = err.localizedMessage
                        ?: "One account per person: this device is already registered to another account."
                }
        }
    }

    fun skipVerification(
        displayName: String = "",
        handle: String = "",
        phoneDigits: String = "",
        city: String = "",
        deviceHash: String = ""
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
                omangHash = null,
                deviceHash = deviceHash.takeIf { it.length == 64 },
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

    fun updateUserProfile(
        displayName: String,
        handle: String,
        city: String,
        newPhotoBitmap: Bitmap?,
        removePhoto: Boolean,
        emulatorPreviewMode: Boolean = false
    ) {
        viewModelScope.launch {
            _editProfileState.value = EditProfileState.Saving
            var encodedAvatar: String? = null
            if (newPhotoBitmap != null && !removePhoto) {
                val activeProfile = (profileState.value as? UiState.Success)?.data
                val verifiedSelfie = BitmapUtils.fromBase64DataUri(activeProfile?.avatarBase64)
                val photoCheck = aiRepository.moderateProfilePhoto(
                    photoBitmap = newPhotoBitmap,
                    verifiedSelfieBitmap = verifiedSelfie,
                    verifiedFaceSummary = activeProfile?.faceSignatureSummary.orEmpty(),
                    enforceFaceMatch = activeProfile?.yellowBadge == true,
                    emulatorPreviewMode = emulatorPreviewMode
                )
                val outcome = photoCheck.getOrElse { err ->
                    _editProfileState.value = EditProfileState.Error(
                        err.localizedMessage ?: "Profile photo check failed."
                    )
                    return@launch
                }
                if (!outcome.approved || !outcome.faceMatchPassed) {
                    val errorMsg = if (!outcome.faceMatchPassed) {
                        "Face does not match the face used for verification. Photo deleted."
                    } else {
                        outcome.reason
                    }
                    _editProfileState.value = EditProfileState.Error(errorMsg)
                    _bannerMessage.value = errorMsg
                    return@launch
                }
                encodedAvatar = BitmapUtils.toBase64DataUri(newPhotoBitmap, maxDimension = 320, quality = 70)
            }

            val saveResult = repository.updateProfileDetails(
                displayName = displayName,
                handle = handle,
                city = city,
                newAvatarBase64 = encodedAvatar,
                removeAvatar = removePhoto
            )
            saveResult.onSuccess {
                _editProfileState.value = EditProfileState.Saved
                _bannerMessage.value = "Profile updated!"
            }.onFailure { err ->
                _editProfileState.value = EditProfileState.Error(
                    err.localizedMessage ?: "Could not save profile changes."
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
        omangHash: String = "",
        deviceHash: String = "",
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
                    omangHash = omangHash.takeIf { it.length == 64 },
                    deviceHash = deviceHash.takeIf { it.length == 64 },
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
        emulatorPreviewMode: Boolean = false,
        capturedLocation: CapturedSafetyLocation? = null,
        requestedSpecialty: CreatorSpecialty? = null,
        durationSeconds: Int = 0,
        videoFilePath: String? = null,
        musicTrackId: String? = null,
        musicTrackTitle: String? = null,
        musicArtist: String? = null,
        audioFilePath: String? = null,
        audioFileExt: String? = null,
        audioMimeType: String? = null,
        musicVolumePercent: Int = 35,
        onPersistLocalClip: (String) -> Unit = {},
        onPersistLocalAudio: (String) -> Unit = {}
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
                requestedSpecialty = requestedSpecialty,
                emulatorPreviewMode = emulatorPreviewMode
            )
            moderationResult.onSuccess { outcome ->
                val usedOnDevice = outcome.reason.contains("On-Device", ignoreCase = true)
                if (!usedOnDevice) {
                    onAppCheckSuccess()
                }
                if (!outcome.approved || !outcome.faceMatchPassed || !outcome.safetyPassed || !outcome.antiSpoofPassed) {
                    _publishState.value = PostPublishState.Rejected(outcome)
                    _bannerMessage.value = if (!outcome.faceMatchPassed) {
                        "Face does not match your verification face. Content deleted."
                    } else {
                        "Content blocked & deleted by safety check."
                    }
                    return@launch
                }

                val isVideo = mediaType == MediaType.VIDEO_CLIP
                val frameBase64 = BitmapUtils.toBase64DataUri(
                    capturedFrames.first(),
                    maxDimension = if (isVideo) 480 else 640,
                    quality = 70
                )

                val encodedVideoPayload = if (isVideo && !videoFilePath.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        try {
                            val file = File(videoFilePath)
                            if (file.exists() && file.length() in 1025L..360_000L) {
                                val inline = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                                    .takeIf { it.length <= 520_000 }
                                Pair(inline, emptyList<String>())
                            } else if (file.exists() && file.length() in 360_001L..19_000_000L) {
                                val rawBytes = file.readBytes()
                                val chunkSize = 340_000
                                val chunks = mutableListOf<String>()
                                var offset = 0
                                while (offset < rawBytes.size && chunks.size < 58) {
                                    val end = minOf(offset + chunkSize, rawBytes.size)
                                    val slice = rawBytes.copyOfRange(offset, end)
                                    chunks.add(Base64.encodeToString(slice, Base64.NO_WRAP))
                                    offset = end
                                }
                                Pair(null, chunks)
                            } else {
                                Pair(null, emptyList())
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed preparing MP4 payload: ${e.message}")
                            Pair(null, emptyList())
                        }
                    }
                } else {
                    Pair(null, emptyList())
                }
                val videoClipBase64 = encodedVideoPayload.first
                val videoChunksBase64 = encodedVideoPayload.second

                val clipFramesBase64 = if (isVideo && capturedFrames.isNotEmpty()) {
                    withContext(Dispatchers.Default) {
                        val hasFullMp4 = videoClipBase64 != null || videoChunksBase64.isNotEmpty()
                        val targetCount = if (hasFullMp4) 4 else 12
                        val maxDim = if (hasFullMp4) 200 else 220
                        val jpegQuality = if (hasFullMp4) 45 else 50
                        val maxEncodedChars = if (hasFullMp4) 20_000 else 28_000
                        val sourceFrames = if (hasFullMp4 && capturedFrames.size > targetCount) {
                            (0 until targetCount).map { idx ->
                                val srcIdx = (idx * (capturedFrames.size - 1)) / (targetCount - 1)
                                capturedFrames[srcIdx]
                            }
                        } else {
                            capturedFrames.take(targetCount)
                        }
                        sourceFrames.mapNotNull { bmp ->
                            BitmapUtils.toBase64DataUri(bmp, maxDimension = maxDim, quality = jpegQuality)
                                .takeIf { it.length <= maxEncodedChars }
                        }
                    }
                } else {
                    emptyList()
                }

                val audioChunksBase64 = if (!audioFilePath.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        try {
                            val file = File(audioFilePath)
                            if (file.exists() && file.length() in 256L..MAX_IMPORTED_AUDIO_BYTES) {
                                val rawBytes = file.readBytes()
                                val chunkSize = 340_000
                                val chunks = mutableListOf<String>()
                                var offset = 0
                                while (offset < rawBytes.size && chunks.size < 38) {
                                    val end = minOf(offset + chunkSize, rawBytes.size)
                                    val slice = rawBytes.copyOfRange(offset, end)
                                    chunks.add(Base64.encodeToString(slice, Base64.NO_WRAP))
                                    offset = end
                                }
                                chunks
                            } else {
                                emptyList()
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed preparing imported audio payload: ${e.message}")
                            emptyList()
                        }
                    }
                } else {
                    emptyList()
                }

                val verifiedCategory = if (isVideo) {
                    val detected = CreatorSpecialty.fromFirestoreValue(outcome.detectedCategory)
                    when {
                        outcome.categoryMatchesClip && detected != null -> detected.firestoreValue
                        else -> "GENERAL"
                    }
                } else {
                    null
                }

                val postId = repository.generatePostId()
                // Persist local media BEFORE writing to Firestore so the Feed listener
                // immediately finds the local MP4 & audio the instant the post appears.
                if (isVideo && !videoFilePath.isNullOrBlank()) {
                    withContext(Dispatchers.IO) {
                        onPersistLocalClip(postId)
                    }
                }
                if (!audioFilePath.isNullOrBlank() && audioChunksBase64.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        onPersistLocalAudio(postId)
                    }
                }
                val publishResult = repository.publishVerifiedPost(
                    profile = profile,
                    caption = caption,
                    mediaType = mediaType.name,
                    groupVideoRuleEnabled = groupVideoRuleEnabled,
                    faceMatchScore = outcome.facePresencePercent,
                    faceMatchNote = outcome.reason,
                    mediaFrameBase64 = frameBase64,
                    locationArea = capturedLocation?.locality,
                    locationVerified = capturedLocation != null,
                    clipCategory = verifiedCategory,
                    durationSeconds = durationSeconds,
                    videoClipBase64 = videoClipBase64,
                    videoChunksBase64 = videoChunksBase64,
                    clipFramesBase64 = clipFramesBase64,
                    musicTrackId = musicTrackId,
                    musicTrackTitle = musicTrackTitle,
                    musicArtist = musicArtist,
                    audioChunksBase64 = audioChunksBase64,
                    audioFileExt = audioFileExt,
                    audioMimeType = audioMimeType,
                    musicVolumePercent = musicVolumePercent,
                    postId = postId
                )
                publishResult.onSuccess { published ->
                    if (capturedLocation != null) {
                        repository.upsertSafetyCheckIn(
                            profile = profile,
                            city = capturedLocation.city,
                            locality = capturedLocation.locality,
                            latitude = capturedLocation.latitude,
                            longitude = capturedLocation.longitude,
                            accuracyMeters = capturedLocation.accuracyMeters,
                            trackingEnabled = true,
                            status = "SAFE_CHECKIN"
                        )
                    }
                    _publishState.value = PostPublishState.Published(published.postId, outcome)
                    val matchedSpec = CreatorSpecialty.fromFirestoreValue(published.clipCategory)
                    _bannerMessage.value = when {
                        matchedSpec != null && published.newCategoryCount == CreatorSpecialty.REQUIRED_MATCHING_CLIPS ->
                            "Congrats! 5/5 ${matchedSpec.label} clips matched — ${matchedSpec.label} badge unlocked!"
                        matchedSpec != null && published.newCategoryCount > 0 ->
                            "${matchedSpec.label} clip verified (${published.newCategoryCount}/5 toward badge) & queued for 100 fair views!"
                        else ->
                            "Live post cleared & queued for 100 fair impressions!"
                    }
                }.onFailure { err ->
                    _publishState.value = PostPublishState.Error(
                        err.localizedMessage ?: "Could not publish verified post."
                    )
                }
            }.onFailure { err ->
                if (err is AppCheckVerificationException) {
                    onAppCheckFailure(err.rawDetail, err.isThrottleOrAttestationFailure)
                    _publishState.value = PostPublishState.Error(
                        message = err.localizedMessage ?: "Firebase App Check verification failed.",
                        isAppCheckError = true
                    )
                } else {
                    _publishState.value = PostPublishState.Error(
                        err.localizedMessage ?: "Content moderation check failed."
                    )
                }
            }
        }
    }

    fun testAppCheckConnection() {
        viewModelScope.launch {
            onProbeAppCheck()
        }
    }

    fun recordSafetyCheckIn(
        profile: UserPrivateProfile,
        location: CapturedSafetyLocation?,
        trackingEnabled: Boolean,
        status: String = "SAFE_CHECKIN",
        emergencyNote: String? = null
    ) {
        viewModelScope.launch {
            val city = location?.city ?: profile.city.ifBlank { "Gaborone" }
            val locality = location?.locality ?: city
            val lat = location?.latitude ?: 0.0
            val lng = location?.longitude ?: 0.0
            val acc = location?.accuracyMeters ?: 0
            repository.upsertSafetyCheckIn(
                profile = profile,
                city = city,
                locality = locality,
                latitude = lat,
                longitude = lng,
                accuracyMeters = acc,
                trackingEnabled = trackingEnabled,
                status = status,
                emergencyNote = emergencyNote
            ).onSuccess {
                _bannerMessage.value = if (trackingEnabled) {
                    "Safety location updated: $locality"
                } else {
                    "Safety location tracking paused."
                }
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update safety location."
            }
        }
    }

    fun submitSafetyAlert(
        alertType: SafetyAlertType,
        subjectName: String,
        city: String,
        locality: String,
        latitude: Double,
        longitude: Double,
        details: String,
        contactHint: String?
    ) {
        viewModelScope.launch {
            repository.submitSafetyAlert(
                alertType = alertType,
                subjectName = subjectName,
                city = city,
                locality = locality,
                latitude = latitude,
                longitude = longitude,
                details = details,
                contactHint = contactHint
            ).onSuccess {
                _bannerMessage.value = "${alertType.label} logged with location ($locality)."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not submit safety alert."
            }
        }
    }

    fun resolveSafetyAlert(alertId: String) {
        viewModelScope.launch {
            repository.resolveSafetyAlert(alertId).onSuccess {
                _bannerMessage.value = "Safety alert marked resolved."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to update safety alert."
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
                    post.creatorId == profile.userId -> "Liked your own post — self-likes don't earn P0.50 (anti-farm rule)."
                    credited -> "Verified like sent! +P0.50 credited from ad pool."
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
        reportedCreatorName: String? = targetName,
        reportedCreatorHandle: String? = null,
        reportedContentType: String? = null,
        reportedTextPreview: String? = null,
        reportedMediaFrameBase64: String? = null,
        onBlocked: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val safeSnapshotMedia = reportedMediaFrameBase64?.let { raw ->
                if (raw.length <= 220_000) {
                    raw
                } else {
                    BitmapUtils.fromBase64DataUri(raw)?.let { bmp ->
                        BitmapUtils.toBase64DataUri(bmp, maxDimension = 320, quality = 60)
                    }
                }
            }
            val res = repository.blockAndReportUser(
                targetUserId = targetUserId,
                postId = postId,
                category = category,
                details = details,
                reportedCreatorName = reportedCreatorName,
                reportedCreatorHandle = reportedCreatorHandle,
                reportedContentType = reportedContentType,
                reportedTextPreview = reportedTextPreview,
                reportedMediaFrameBase64 = safeSnapshotMedia
            )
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

    fun hideReportedPostAsCeo(postId: String, reportId: String? = null) {
        viewModelScope.launch {
            repository.hideReportedPostAsCeo(postId, reportId).onSuccess {
                _bannerMessage.value = "Reported post hidden from public feed."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to hide reported post."
            }
        }
    }

    fun removeReportedPostAsCeo(postId: String, reportId: String? = null) {
        viewModelScope.launch {
            repository.removeReportedPostAsCeo(postId, reportId).onSuccess {
                _bannerMessage.value = "Reported content permanently removed."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to remove reported content."
            }
        }
    }

    fun dismissReportAsCeo(reportId: String) {
        viewModelScope.launch {
            repository.dismissReportAsCeo(reportId).onSuccess {
                _bannerMessage.value = "Report marked reviewed & dismissed."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Failed to dismiss report."
            }
        }
    }

    fun deleteMyAccount(
        profile: UserPrivateProfile?,
        deviceHash: String?,
        onNeedReauth: (suspend () -> Result<Unit>)? = null,
        onAccountDeletedCleanup: suspend () -> Unit
    ) {
        viewModelScope.launch {
            _deleteAccountState.value = DeleteAccountState.Deleting
            val res = repository.deleteMyAccountPermanently(
                profile = profile,
                deviceHash = deviceHash,
                onNeedReauth = onNeedReauth
            )
            res.onSuccess { authDeleted ->
                onAccountDeletedCleanup()
                _deleteAccountState.value = DeleteAccountState.Idle
                _bannerMessage.value = if (authDeleted) {
                    "Your PGP Social account and data have been permanently deleted."
                } else {
                    "Your PGP Social profile and data were permanently deleted."
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to delete account."
                _deleteAccountState.value = DeleteAccountState.Error(msg)
                _bannerMessage.value = msg
            }
        }
    }

    fun syncCeoBadgeIfNeeded() {
        if (!isCeo) return
        viewModelScope.launch {
            repository.syncCeoBadgeOnExistingProfile()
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
                _bannerMessage.value = "P${amountThebe / 100}.${(amountThebe % 100).toString().padStart(2, '0')} queued via ${provider.displayName}. Admin has been notified."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Payout request failed."
            }
        }
    }

    fun resolveAdminAlertAsCeo(alertId: String, note: String = "Settled / handled by CEO") {
        viewModelScope.launch {
            repository.resolveAdminAlertAsCeo(alertId, note).onSuccess {
                _bannerMessage.value = "Alert marked as handled."
            }.onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Could not update alert."
            }
        }
    }

    fun checkForAppUpdate(currentVersionCode: Int, onUpdateFound: (AppReleaseConfig) -> Unit = {}) {
        if (_isCheckingForUpdate.value) return
        viewModelScope.launch {
            _isCheckingForUpdate.value = true
            try {
                repository.fetchLatestAppReleaseOnce().onSuccess { release ->
                    if (release != null && release.isNewerThan(currentVersionCode)) {
                        _bannerMessage.value = "Update available: PGP Social v${release.latestVersionName}!"
                        onUpdateFound(release)
                    } else {
                        _bannerMessage.value = "You're already on the latest version of PGP Social."
                    }
                }.onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not check for updates right now."
                }
            } finally {
                _isCheckingForUpdate.value = false
            }
        }
    }

    fun publishAppReleaseAsCeo(
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean,
        onPublished: () -> Unit = {}
    ) {
        if (_isPublishingRelease.value) return
        viewModelScope.launch {
            _isPublishingRelease.value = true
            try {
                repository.publishAppReleaseAsCeo(
                    versionCode = versionCode,
                    versionName = versionName,
                    downloadUrl = downloadUrl,
                    releaseNotes = releaseNotes,
                    forceUpdate = forceUpdate
                ).onSuccess {
                    _bannerMessage.value = "Update v$versionName (Build $versionCode) published to all users!"
                    onPublished()
                }.onFailure { err ->
                    _bannerMessage.value = err.localizedMessage ?: "Could not publish app update."
                }
            } finally {
                _isPublishingRelease.value = false
            }
        }
    }

    fun askHelpAssistant(
        context: android.content.Context,
        question: String,
        userCity: String,
        isVerified: Boolean,
        attachedImageBase64: String? = null
    ) {
        val cleaned = question.trim()
        if ((cleaned.isEmpty() && attachedImageBase64.isNullOrBlank()) || _helpGenerating.value) return
        val priorHistory = _helpMessages.value
        val userMsgId = "u_${System.currentTimeMillis()}"
        val aiMsgId = "a_${System.currentTimeMillis() + 1}"
        val displayQuestion = cleaned.ifBlank { "Help me with this photo" }
        val usedPersonalAdminKey = isCeo && com.example.data.GeminiKeyStore.hasAdminPersonalKey(context)

        _helpError.value = null
        _helpGenerating.value = true
        _helpMessages.value = priorHistory + listOf(
            HelpChatMessage(
                id = userMsgId,
                isUser = true,
                text = displayQuestion,
                attachedImageBase64 = attachedImageBase64
            ),
            HelpChatMessage(id = aiMsgId, isUser = false, text = "", isStreaming = true)
        )

        viewModelScope.launch {
            try {
                helpRepository.streamHelpAnswer(
                    context = context.applicationContext,
                    question = displayQuestion,
                    recentHistory = priorHistory,
                    userCity = userCity,
                    isVerified = isVerified,
                    isCeo = isCeo,
                    attachedImageBase64 = attachedImageBase64
                ).collect { partialText ->
                    _helpMessages.value = _helpMessages.value.map { msg ->
                        if (msg.id == aiMsgId) msg.copy(text = partialText, isStreaming = true) else msg
                    }
                }
                if (!usedPersonalAdminKey) {
                    onAppCheckSuccess()
                }
                _helpMessages.value = _helpMessages.value.map { msg ->
                    if (msg.id == aiMsgId) msg.copy(isStreaming = false) else msg
                }
            } catch (e: CancellationException) {
                _helpMessages.value = _helpMessages.value.filterNot { it.id == aiMsgId && it.text.isBlank() }
                    .map { msg -> if (msg.id == aiMsgId) msg.copy(isStreaming = false) else msg }
                throw e
            } catch (e: AppCheckVerificationException) {
                onAppCheckFailure(e.rawDetail, e.isThrottleOrAttestationFailure)
                _helpMessages.value = _helpMessages.value.filterNot { it.id == aiMsgId && it.text.isBlank() }
                    .map { msg -> if (msg.id == aiMsgId) msg.copy(isStreaming = false) else msg }
                _helpError.value = HelpErrorBanner(
                    message = if (isCeo) {
                        e.localizedMessage ?: "Admin notice: Keyless Firebase AI needs App Check finished."
                    } else {
                        "Gemini is warming up right now. Please try again later or browse the Instant Self-Help Guides below."
                    },
                    isAppCheckError = isCeo,
                    isGeminiKeyError = false
                )
            } catch (e: com.example.data.GeminiApiException) {
                _helpMessages.value = _helpMessages.value.filterNot { it.id == aiMsgId && it.text.isBlank() }
                    .map { msg -> if (msg.id == aiMsgId) msg.copy(isStreaming = false) else msg }
                _helpError.value = HelpErrorBanner(
                    message = if (isCeo) e.friendlyMessage else "Gemini could not respond right now. Please try again.",
                    isAppCheckError = false,
                    isGeminiKeyError = isCeo && e.isKeyMissingOrInvalid
                )
            } catch (e: Exception) {
                _helpMessages.value = _helpMessages.value.filterNot { it.id == aiMsgId && it.text.isBlank() }
                    .map { msg -> if (msg.id == aiMsgId) msg.copy(isStreaming = false) else msg }
                _helpError.value = HelpErrorBanner(
                    message = e.localizedMessage ?: "Could not reach Gemini. Check your connection and retry.",
                    isAppCheckError = false,
                    isGeminiKeyError = false
                )
            } finally {
                _helpGenerating.value = false
            }
        }
    }

    fun clearHelpChat() {
        _helpMessages.value = emptyList()
        _helpError.value = null
    }

    fun dismissHelpError() {
        _helpError.value = null
    }

    private companion object {
        const val TAG = "PgpSocialVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
