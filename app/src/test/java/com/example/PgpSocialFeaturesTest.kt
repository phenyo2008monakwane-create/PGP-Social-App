package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.FaceSignatureVector
import com.example.data.GeminiKeyStore
import com.example.data.HelpAssistantRepository
import com.example.data.HelpChatMessage
import com.example.data.HelpGuidesCatalog
import com.example.data.OnDeviceFaceVerifier
import com.example.firebase.AppCheckDiagnosticsStore
import com.example.firebase.AppCheckHealthState
import com.example.firebase.configureAppCheck
import com.example.model.AdminAlert
import com.example.model.AppReleaseConfig
import com.example.model.CreatorEarningEvent
import com.example.model.MediaType
import com.example.model.PayoutRequest
import com.example.model.PostModerationOutcome
import com.example.model.PostStatus
import com.example.model.SocialPost
import com.example.model.UiState
import com.example.model.UserPrivateProfile
import com.example.model.UserReport
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import com.example.ui.components.AppUpdatesProfileCard
import com.example.ui.components.CeoAdminAlertsSection
import com.example.ui.components.CeoAppReleasePublisherCard
import com.example.ui.components.ImportMusicPickerCard
import com.example.ui.components.ProfileIdentityBadges
import com.example.ui.components.resolveClipFallbackBadgeLabel
import com.example.ui.screens.AnalyticsLandingScreen
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.HelpErrorBanner
import com.example.ui.screens.HelpLandingScreen
import com.example.ui.screens.ProfileLandingScreen
import com.example.ui.screens.ReportsAndSafetyLandingScreen
import com.example.ui.screens.WalletPayoutsScreen
import com.example.ui.theme.PgpSocialTheme
import com.example.util.BitmapUtils
import com.example.util.IdentityLockHelper
import com.example.util.ImportedAudioHelper
import com.example.util.ImportedAudioTrack
import com.example.util.ImportedMusicPlayerController
import com.example.viewmodel.AnalyticsCalculator
import com.example.viewmodel.DeleteAccountState
import com.example.viewmodel.PostPublishState
import com.example.viewmodel.WalletSummary
import java.io.File
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PgpSocialFeaturesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testProfile = UserPrivateProfile(
        id = "uid_tester",
        userId = "uid_tester",
        displayName = "Kabo Motswana",
        handle = "kabom",
        phoneE164 = "+26771234567",
        city = "Gaborone",
        yellowBadge = true,
        ceoBadge = true
    )

    @Test
    fun `verified like payout defaults to 50 thebe and shows P0_50 in Feed`() {
        val earningEvent = CreatorEarningEvent()
        assertEquals(50, earningEvent.amountThebe)

        composeTestRule.setContent {
            PgpSocialTheme {
                FeedScreen(
                    myProfile = testProfile,
                    postsState = UiState.Success(emptyList()),
                    follows = emptyList(),
                    sponsoredAds = emptyList(),
                    onTrackImpression = {},
                    onLikePost = {},
                    onFollowAndChat = {},
                    onBlockAndReport = { _, _, _, _, _, _, _, _, _ -> },
                    onHideOwnPost = {},
                    onOpenCapture = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("P0.50 / Verified Like").assertIsDisplayed()
    }

    @Test
    fun `wallet payouts copy shows P0_50 per verified like`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                WalletPayoutsScreen(
                    profile = testProfile,
                    walletSummary = WalletSummary(
                        todayThebe = 100,
                        totalEarnedThebe = 250,
                        totalRequestedThebe = 0,
                        availableThebe = 250,
                        todayPaidLikesCount = 2
                    ),
                    payoutsState = UiState.Success(emptyList()),
                    onRequestPayout = { _, _, _ -> },
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(
            "Only Yellow-Badged likes from other users earn P0.50 (max 2 paid likes per supporter/day). Minimum withdrawal: P20.00.",
            substring = false
        ).assertIsDisplayed()
    }

    @Test
    fun `wallet payouts screen shows verified likes breakdown and clean ledger header`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                WalletPayoutsScreen(
                    profile = testProfile,
                    walletSummary = WalletSummary(
                        todayThebe = 0,
                        dailyCapThebe = 10_000,
                        totalEarnedThebe = 0,
                        totalRequestedThebe = 0,
                        availableThebe = 0,
                        todayPaidLikesCount = 0,
                        totalPaidLikesCount = 0,
                        postVerifiedLikesCount = 3
                    ),
                    payoutsState = UiState.Success(emptyList()),
                    onRequestPayout = { _, _, _ -> },
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Pula Earnings Ledger").assertIsDisplayed()
        composeTestRule.onNodeWithText("50% Ad-Pool").assertIsDisplayed()
        composeTestRule.onNodeWithText("All-time: 0 paid (P0.00)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("wallet_verified_likes_breakdown").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Your posts have 3 verified likes (0 paid in ledger).",
            substring = true
        ).assertIsDisplayed()
    }

    @Test
    fun `wallet payouts screen shows error banner when ledger fails to load`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                WalletPayoutsScreen(
                    profile = testProfile,
                    walletSummary = WalletSummary(
                        todayThebe = 0,
                        dailyCapThebe = 10_000,
                        totalEarnedThebe = 0,
                        totalRequestedThebe = 0,
                        availableThebe = 0,
                        todayPaidLikesCount = 0,
                        loadError = "Network unavailable"
                    ),
                    payoutsState = UiState.Success(emptyList()),
                    onRequestPayout = { _, _, _ -> },
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("wallet_load_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Could not load earnings ledger: Network unavailable",
            substring = false
        ).assertIsDisplayed()
    }

    @Test
    fun `front camera mirrors horizontally and back camera remains unmirrored across rotations`() {
        val source = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, Color.RED)
        source.setPixel(1, 0, Color.GREEN)
        source.setPixel(2, 0, Color.YELLOW)
        source.setPixel(3, 0, Color.BLUE)
        source.setPixel(0, 1, Color.BLACK)
        source.setPixel(1, 1, Color.WHITE)
        source.setPixel(2, 1, Color.GRAY)
        source.setPixel(3, 1, Color.CYAN)

        // Back camera at 0° rotation: unmirrored, left stays RED, right stays BLUE
        val back0 = BitmapUtils.transformBitmap(source, rotationDegrees = 0f, mirrorHorizontally = false)
        assertEquals(Color.RED, back0.getPixel(0, 0))
        assertEquals(Color.BLUE, back0.getPixel(3, 0))
        assertEquals(Color.CYAN, back0.getPixel(3, 1))

        // Front camera at 0° rotation: horizontally mirrored so selfie matches preview
        val front0 = BitmapUtils.transformBitmap(source, rotationDegrees = 0f, mirrorHorizontally = true)
        assertEquals(Color.BLUE, front0.getPixel(0, 0))
        assertEquals(Color.YELLOW, front0.getPixel(1, 0))
        assertEquals(Color.GREEN, front0.getPixel(2, 0))
        assertEquals(Color.RED, front0.getPixel(3, 0))
        assertEquals(Color.CYAN, front0.getPixel(0, 1))
        assertEquals(Color.BLACK, front0.getPixel(3, 1))

        // 90° and 270° clockwise rotations: back vs front stay strict horizontal mirrors of each other
        for (deg in listOf(90f, 180f, 270f)) {
            val backRot = BitmapUtils.transformBitmap(source, rotationDegrees = deg, mirrorHorizontally = false)
            val frontRot = BitmapUtils.transformBitmap(source, rotationDegrees = deg, mirrorHorizontally = true)
            assertEquals(backRot.width, frontRot.width)
            assertEquals(backRot.height, frontRot.height)
            for (y in 0 until backRot.height) {
                for (x in 0 until backRot.width) {
                    assertEquals(
                        "Mismatch at deg=$deg ($x,$y)",
                        backRot.getPixel(x, y),
                        frontRot.getPixel(backRot.width - 1 - x, y)
                    )
                }
            }
        }
        val back90 = BitmapUtils.transformBitmap(source, rotationDegrees = 90f, mirrorHorizontally = false)
        assertEquals(Color.BLACK, back90.getPixel(0, 0))
        assertEquals(Color.RED, back90.getPixel(1, 0))
        assertEquals(Color.BLUE, back90.getPixel(1, 3))
    }

    @Test
    fun `imported audio helper formats metadata and ImportMusicPickerCard supports import and remove`() {
        assertEquals("mp3", ImportedAudioHelper.resolveSafeExtension("audio/mpeg", "song.mp3"))
        assertEquals("m4a", ImportedAudioHelper.resolveSafeExtension("audio/mp4", "beat.m4a"))
        assertEquals("wav", ImportedAudioHelper.resolveSafeExtension("audio/wav", "clip.wav"))
        assertEquals("ogg", ImportedAudioHelper.resolveSafeExtension("audio/ogg", "voice.ogg"))
        assertEquals("mp3", ImportedAudioHelper.resolveSafeExtension("application/octet-stream", "noext"))

        assertEquals("00:05", ImportedAudioHelper.formatDurationMs(5_000L))
        assertEquals("02:15", ImportedAudioHelper.formatDurationMs(135_000L))
        assertEquals("512 KB", ImportedAudioHelper.formatFileSize(512L * 1024L))
        assertEquals("2.5 MB", ImportedAudioHelper.formatFileSize((2.5 * 1024.0 * 1024.0).toLong()))

        val dummyFile = File.createTempFile("pgp_test_audio", ".mp3").apply {
            writeBytes(ByteArray(2048))
            deleteOnExit()
        }
        val sampleTrack = ImportedAudioTrack(
            localFile = dummyFile,
            title = "Gaborone Night Drive",
            artist = "My Phone Track",
            mimeType = "audio/mpeg",
            fileExt = "mp3",
            durationMs = 95_000L,
            sizeBytes = 2_097_152L
        )
        var lastTrack: ImportedAudioTrack? = sampleTrack

        composeTestRule.setContent {
            PgpSocialTheme {
                ImportMusicPickerCard(
                    isVideoClipMode = true,
                    importedTrack = lastTrack,
                    customTitle = sampleTrack.title,
                    customArtist = sampleTrack.artist,
                    volumePercent = 35,
                    onTrackImported = { lastTrack = it },
                    onCustomTitleChange = {},
                    onCustomArtistChange = {},
                    onVolumePercentChange = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("imported_music_selected_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_music_volume_slider").assertIsDisplayed()
        composeTestRule.onNodeWithText("Music Vol: 35%").assertIsDisplayed()
        composeTestRule.onNodeWithTag("studio_remove_imported_music_button").performClick()
        assertEquals(null, lastTrack)
    }

    @Test
    fun `import music picker shows upload CTA when no device track is selected`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                ImportMusicPickerCard(
                    isVideoClipMode = false,
                    importedTrack = null,
                    customTitle = "",
                    customArtist = "",
                    volumePercent = 90,
                    onTrackImported = {},
                    onCustomTitleChange = {},
                    onCustomArtistChange = {},
                    onVolumePercentChange = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_import_music_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("import_music_from_device_button").assertIsDisplayed()
    }

    @Test
    fun `ceo and reporter can view archived reported content, chat violations, and hidden flagged posts`() {
        val sampleBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }
        val thumbDataUri = BitmapUtils.toBase64DataUri(sampleBmp, maxDimension = 32, quality = 60)

        val archivedReport = UserReport(
            id = "rep_archived_1",
            reporterId = "uid_tester",
            targetUserId = "uid_bad_actor",
            postId = "deleted_post_999",
            category = "Harassment",
            details = "Offensive language in removed clip",
            reportedCreatorName = "Bad Actor",
            reportedCreatorHandle = "badactor",
            reportedContentType = "POST_VIDEO",
            reportedTextPreview = "Archived caption showing exact offending words",
            reportedMediaFrameBase64 = thumbDataUri,
            status = "PENDING"
        )
        val hiddenPost = SocialPost(
            id = "hidden_post_1",
            creatorId = "uid_bad_actor",
            creatorName = "Bad Actor",
            creatorHandle = "badactor",
            caption = "Hidden violating post preview",
            mediaType = MediaType.PHOTO.name,
            faceMatchScore = 18,
            faceMatchNote = "AI flagged face mismatch",
            moderationPassed = false,
            status = "HIDDEN",
            mediaFrameBase64 = thumbDataUri
        )

        composeTestRule.setContent {
            PgpSocialTheme {
                ReportsAndSafetyLandingScreen(
                    profile = testProfile,
                    isCeo = true,
                    ceoReportsState = UiState.Success(listOf(archivedReport)),
                    mySubmittedReportsState = UiState.Success(listOf(archivedReport)),
                    ceoCreatorsState = UiState.Success(emptyList()),
                    ceoPostsMap = mapOf(hiddenPost.id to hiddenPost),
                    mySafetyCheckIn = null,
                    safetyAlerts = emptyList(),
                    safetyAlertsState = UiState.Success(emptyList()),
                    ceoSafetyCheckInsState = UiState.Success(emptyList()),
                    onRemoveReportedPost = { _, _ -> },
                    onHideReportedPost = { _, _ -> },
                    onDismissReport = {},
                    onRecordSafetyCheckIn = { _, _, _, _ -> },
                    onSubmitSafetyAlert = { _, _, _, _, _, _, _, _ -> },
                    onResolveSafetyAlert = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // CEO sees archived violation preview even though deleted_post_999 is absent from ceoPostsMap
        composeTestRule.onNodeWithTag("ceo_archived_violation_rep_archived_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ceo_flagged_post_hidden_post_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("my_report_view_content_rep_archived_1").performScrollTo().assertIsDisplayed()

        // Clicking View opens dialog displaying the exact violating caption excerpt
        composeTestRule.onNodeWithTag("ceo_view_reported_post_rep_archived_1").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Inspect Archived Violation").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Archived caption showing exact offending words").assertCountEquals(3)
    }

    @Test
    fun `studio rejection card shows check breakdown and detailed violation reason`() {
        val outcome = PostModerationOutcome(
            approved = false,
            safetyPassed = true,
            antiSpoofPassed = false,
            faceMatchPassed = false,
            facePresencePercent = 22,
            reason = "Captured selfie looks sideways or blurred against registered Omang face."
        )

        composeTestRule.setContent {
            PgpSocialTheme {
                CameraStudioScreen(
                    profile = testProfile,
                    publishState = PostPublishState.Rejected(outcome),
                    onModerateAndPublish = { _, _, _, _, _, _, _, _, _, _ -> },
                    onResetState = {},
                    onPostPublished = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("studio_rejected_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Checks • Safety: Passed • Anti-Spoof: Screen/Spoof • Face: Mismatch (22%)"
        ).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(outcome.reason).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `configureAppCheck persists debug token synchronously into SharedPreferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val token = "11111111-2222-3333-4444-555555555555"
        val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", token)

        configureAppCheck(context, intent)

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        val stored = prefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null)
        assertNotNull(stored)
        assertEquals(token, stored)
    }

    @Test
    fun `analytics calculator aggregates real posts earnings followers and 7-day trend`() {
        val refTime = 1_765_000_000_000L
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val todayKey = fmt.format(Date(refTime))
        val twoDaysAgoKey = Calendar.getInstance().apply {
            timeInMillis = refTime
            add(Calendar.DAY_OF_YEAR, -2)
        }.let { fmt.format(it.time) }

        val posts = listOf(
            SocialPost(
                id = "post_boost",
                creatorId = testProfile.userId,
                caption = "Gaborone Sunset Vibe",
                mediaType = MediaType.VIDEO_CLIP.name,
                faceMatchScore = 92,
                status = PostStatus.PUBLISHED.name,
                viewCount = 40,
                baselineTarget = 100,
                verifiedLikeCount = 8,
                musicTrackTitle = "Kwasa Groove"
            ),
            SocialPost(
                id = "post_graduated",
                creatorId = testProfile.userId,
                caption = "Maun Mokoro Morning",
                mediaType = MediaType.PHOTO.name,
                faceMatchScore = 88,
                status = PostStatus.PUBLISHED.name,
                viewCount = 160,
                baselineTarget = 100,
                verifiedLikeCount = 32
            ),
            SocialPost(
                id = "post_hidden",
                creatorId = testProfile.userId,
                caption = "Hidden Draft",
                mediaType = MediaType.PHOTO.name,
                faceMatchScore = 60,
                status = PostStatus.HIDDEN.name,
                viewCount = 0,
                baselineTarget = 100,
                verifiedLikeCount = 0
            )
        )
        val earnings = listOf(
            CreatorEarningEvent(id = "e1", dateKey = todayKey, amountThebe = 50),
            CreatorEarningEvent(id = "e2", dateKey = todayKey, amountThebe = 50),
            CreatorEarningEvent(id = "e3", dateKey = twoDaysAgoKey, amountThebe = 50)
        )
        val payouts = listOf(PayoutRequest(id = "pay1", amountThebe = 2000))

        val summary = AnalyticsCalculator.compute(
            myPosts = posts,
            earnings = earnings,
            payouts = payouts,
            followersCount = 14,
            followingCount = 9,
            referenceTimeMillis = refTime
        )

        assertEquals(3, summary.totalPosts)
        assertEquals(2, summary.publishedPosts)
        assertEquals(1, summary.hiddenPosts)
        assertEquals(2, summary.photoCount)
        assertEquals(1, summary.videoCount)
        assertEquals(200, summary.totalViews)
        assertEquals(40, summary.totalVerifiedLikes)
        assertEquals(20, summary.likeRatePercent)
        assertEquals(80, summary.averageFaceMatchScore)
        assertEquals(1, summary.priorityDiscoveryCount)
        assertEquals(1, summary.graduatedBaselineCount)
        assertEquals(14, summary.followersCount)
        assertEquals(9, summary.followingCount)
        assertEquals(3, summary.totalPaidLikesCount)
        assertEquals(1, summary.payoutsCount)
        assertEquals("post_graduated", summary.bestPost?.id)
        assertEquals(7, summary.sevenDayEarnings.size)
        assertEquals(100, summary.sevenDayEarnings.last().amountThebe)
        assertEquals(50, summary.sevenDayEarnings[4].amountThebe)
    }

    @Test
    fun `analytics landing screen displays creator metrics, 7-day chart, and empty studio CTA`() {
        val samplePosts = listOf(
            SocialPost(
                id = "analytics_post_1",
                creatorId = testProfile.userId,
                caption = "Botswana Independence Dance",
                mediaType = MediaType.VIDEO_CLIP.name,
                faceMatchScore = 95,
                status = PostStatus.PUBLISHED.name,
                viewCount = 65,
                baselineTarget = 100,
                verifiedLikeCount = 12,
                musicTrackTitle = "Kwaito Pulse"
            )
        )
        val populatedSummary = AnalyticsCalculator.compute(
            myPosts = samplePosts,
            earnings = listOf(
                CreatorEarningEvent(
                    id = "ev1",
                    dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
                    amountThebe = 50
                )
            ),
            payouts = emptyList(),
            followersCount = 21,
            followingCount = 7
        )
        val walletSummary = WalletSummary(
            todayThebe = 50,
            totalEarnedThebe = 1500,
            totalRequestedThebe = 0,
            availableThebe = 1500,
            todayPaidLikesCount = 1
        )

        composeTestRule.setContent {
            PgpSocialTheme {
                AnalyticsLandingScreen(
                    profile = testProfile.copy(specialtyCounts = mapOf("DANCER" to 3)),
                    isCeo = true,
                    summary = populatedSummary,
                    walletSummary = walletSummary,
                    myPostsState = UiState.Success(samplePosts),
                    onOpenStudio = {},
                    onOpenWallet = {},
                    onOpenVerification = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("analytics_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("65").assertIsDisplayed()
        composeTestRule.onNodeWithTag("analytics_earnings_chart_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analytics_milestones_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("3/5 clips").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analytics_post_card_analytics_post_1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Botswana Independence Dance").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `analytics landing screen empty state shows studio CTA and triggers navigation`() {
        var studioOpened = false
        val emptySummary = AnalyticsCalculator.compute(emptyList(), emptyList(), emptyList(), 0, 0)
        composeTestRule.setContent {
            PgpSocialTheme {
                AnalyticsLandingScreen(
                    profile = testProfile.copy(yellowBadge = false),
                    isCeo = false,
                    summary = emptySummary,
                    walletSummary = WalletSummary(0, 10_000, 0, 0, 0, 0),
                    myPostsState = UiState.Success(emptyList()),
                    onOpenStudio = { studioOpened = true },
                    onOpenWallet = {},
                    onOpenVerification = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("analytics_empty_posts_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("analytics_record_first_clip_button").performScrollTo().performClick()
        assertTrue(studioOpened)
    }

    @Test
    fun `profile landing screen shows analytics card and invokes callback`() {
        var openedAnalytics = false
        val summary = AnalyticsCalculator.compute(
            myPosts = listOf(
                SocialPost(id = "p1", viewCount = 88, verifiedLikeCount = 14)
            ),
            earnings = emptyList(),
            payouts = emptyList(),
            followersCount = 5,
            followingCount = 3
        )

        composeTestRule.setContent {
            PgpSocialTheme {
                ProfileLandingScreen(
                    profile = testProfile,
                    walletSummary = WalletSummary(0, 10_000, 0, 0, 0, 0),
                    analyticsSummary = summary,
                    isCeo = true,
                    deleteAccountState = DeleteAccountState.Idle,
                    onOpenVerification = {},
                    onEditProfile = {},
                    onOpenAnalytics = { openedAnalytics = true },
                    onOpenWallet = {},
                    onOpenReportsHub = {},
                    onSignOut = {},
                    onDeleteAccount = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("88 views • 14 likes • 1 posts").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_open_analytics_card").performClick()
        assertTrue(openedAnalytics)
    }

    @Test
    fun `app check diagnostics store applies and clears cooldown cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppCheckDiagnosticsStore.resetForTest()

        val baseTime = 1_765_000_000_000L
        AppCheckDiagnosticsStore.recordFailure(
            context = context,
            rawDetail = "Error returned from API. code: 403 body: App attestation failed.",
            nowMs = baseTime
        )
        assertTrue(AppCheckDiagnosticsStore.remainingCooldownSeconds(baseTime + 5_000L) > 100L)

        // Hydrate simulates process restart while cooldown is still active
        AppCheckDiagnosticsStore.hydrate(context, nowMs = baseTime + 10_000L)
        assertTrue(AppCheckDiagnosticsStore.healthState.value is AppCheckHealthState.Failed)

        AppCheckDiagnosticsStore.recordSuccess(context, nowMs = baseTime + 20_000L)
        assertEquals(0L, AppCheckDiagnosticsStore.remainingCooldownSeconds(baseTime + 20_000L))
        assertTrue(AppCheckDiagnosticsStore.healthState.value is AppCheckHealthState.Verified)
    }

    @Test
    fun `studio renders guided app check banner on app check error`() {
        val failedState = AppCheckHealthState.Failed(
            provider = "reCAPTCHA Enterprise",
            versionLabel = "v2.7 (Build 9)",
            rawDetail = "code: 403 body: App attestation failed.",
            cooldownUntilMs = 0L
        )
        composeTestRule.setContent {
            PgpSocialTheme {
                CameraStudioScreen(
                    profile = testProfile,
                    publishState = PostPublishState.Error(
                        message = "App Check verification failed",
                        isAppCheckError = true
                    ),
                    onModerateAndPublish = { _, _, _, _, _, _, _, _, _, _ -> },
                    onResetState = {},
                    onPostPublished = {},
                    appCheckHealthState = failedState
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("appcheck_status_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("appcheck_fix_setup_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("appcheck_test_connection_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `help landing screen renders quick prompts, filters offline guides, and opens reports hub`() {
        var askedPrompt = ""
        var openedReports = false
        composeTestRule.setContent {
            PgpSocialTheme {
                HelpLandingScreen(
                    profile = testProfile,
                    messages = listOf(
                        HelpChatMessage(id = "m1", isUser = true, text = "How do I earn Pula?"),
                        HelpChatMessage(id = "m2", isUser = false, text = "Earn P0.50 per verified Yellow-Badge like.")
                    ),
                    isGenerating = false,
                    errorBanner = null,
                    onAskQuestion = { askedPrompt = it },
                    onClearChat = {},
                    onDismissError = {},
                    onOpenReportsHub = { openedReports = true },
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("help_landing_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("help_quick_prompt_0").performClick()
        assertEquals(HelpGuidesCatalog.quickPrompts.first(), askedPrompt)

        composeTestRule.onNodeWithTag("help_list").performScrollToNode(hasTestTag("help_guide_search_input"))
        composeTestRule.onNodeWithTag("help_guide_search_input").performTextInput("payout")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("help_list").performScrollToNode(hasTestTag("help_guide_card_wallet_payouts"))
        composeTestRule.onNodeWithTag("help_guide_card_wallet_payouts").assertIsDisplayed()

        composeTestRule.onNodeWithTag("help_list").performScrollToNode(hasTestTag("help_open_reports_button"))
        composeTestRule.onNodeWithTag("help_open_reports_button").performClick()
        assertTrue(openedReports)
    }

    @Test
    fun `help landing screen shows admin controls only to CEO and hides key UI from regular users`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                HelpLandingScreen(
                    profile = testProfile,
                    messages = emptyList(),
                    isGenerating = false,
                    isCeo = true,
                    errorBanner = HelpErrorBanner(
                        message = "Admin notice: Keyless Firebase AI needs App Check finished.",
                        isAppCheckError = true
                    ),
                    onAskQuestion = {},
                    onClearChat = {},
                    onDismissError = {},
                    onOpenReportsHub = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("help_settings_key_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("help_list").performScrollToNode(hasTestTag("help_error_banner"))
        composeTestRule.onNodeWithTag("help_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("help_admin_controls_button").assertIsDisplayed()
    }

    @Test
    fun `help landing screen hides all key and admin controls from regular users`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                HelpLandingScreen(
                    profile = testProfile.copy(ceoBadge = false),
                    messages = emptyList(),
                    isGenerating = false,
                    isCeo = false,
                    errorBanner = HelpErrorBanner(
                        message = "Gemini is warming up right now. Please try again later.",
                        isAppCheckError = true,
                        isGeminiKeyError = true
                    ),
                    onAskQuestion = {},
                    onClearChat = {},
                    onDismissError = {},
                    onOpenReportsHub = {},
                    onNavigateBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(0, composeTestRule.onAllNodesWithText("Admin Controls").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("Connect Gemini").fetchSemanticsNodes().size)
        composeTestRule.onNodeWithTag("help_list").performScrollToNode(hasTestTag("help_error_banner"))
        composeTestRule.onNodeWithTag("help_error_banner").assertIsDisplayed()
    }

    @Test
    fun `on-device face verifier approves same face, rejects different face, and blocks unsafe captions`() {
        val refPatch = FloatArray(256) { i -> kotlin.math.sin(i * 0.25f) }
        val samePersonSlightlyLit = FloatArray(256) { i -> kotlin.math.sin(i * 0.25f) + 0.08f }
        val differentPersonPatch = FloatArray(256) { i -> -kotlin.math.cos(i * 0.7f) }

        val refSig = FaceSignatureVector(
            ratios = floatArrayOf(0.55f, 0.02f, 1.15f, 0.85f, 1.80f, 0.02f),
            lumaPatch = refPatch,
            chromaVector = floatArrayOf(0.42f, 0.34f, 0.24f),
            hasLandmarks = true
        )
        val samePersonSig = FaceSignatureVector(
            ratios = floatArrayOf(0.57f, 0.03f, 1.13f, 0.83f, 1.78f, 0.03f),
            lumaPatch = samePersonSlightlyLit,
            chromaVector = floatArrayOf(0.41f, 0.34f, 0.25f),
            hasLandmarks = true
        )
        val differentPersonSig = FaceSignatureVector(
            ratios = floatArrayOf(0.95f, 0.28f, 1.65f, 1.35f, 2.40f, 0.30f),
            lumaPatch = differentPersonPatch,
            chromaVector = floatArrayOf(0.28f, 0.35f, 0.37f),
            hasLandmarks = true
        )

        val sameScore = OnDeviceFaceVerifier.combineMatchScore(refSig, samePersonSig)
        val diffScore = OnDeviceFaceVerifier.combineMatchScore(refSig, differentPersonSig)
        assertTrue("Expected same-face match >= threshold, got $sameScore", sameScore >= OnDeviceFaceVerifier.FACE_MATCH_THRESHOLD_PERCENT)
        assertTrue("Expected different-face match < threshold, got $diffScore", diffScore < OnDeviceFaceVerifier.FACE_MATCH_THRESHOLD_PERCENT)

        assertNotNull(OnDeviceFaceVerifier.checkCaptionSafety("Check out these nudes"))
        assertEquals(null, OnDeviceFaceVerifier.checkCaptionSafety("Sunny afternoon in Gaborone!"))
    }

    @Test
    fun `feed header shows prominent Help AI button and triggers navigation`() {
        var helpOpened = false
        composeTestRule.setContent {
            PgpSocialTheme {
                FeedScreen(
                    myProfile = testProfile,
                    postsState = UiState.Success(emptyList()),
                    follows = emptyList(),
                    sponsoredAds = emptyList(),
                    onTrackImpression = {},
                    onLikePost = {},
                    onFollowAndChat = {},
                    onBlockAndReport = { _, _, _, _, _, _, _, _, _ -> },
                    onHideOwnPost = {},
                    onOpenCapture = {},
                    onOpenHelp = { helpOpened = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Help AI").assertIsDisplayed()
        composeTestRule.onNodeWithTag("feed_open_help_button").performClick()
        assertTrue(helpOpened)
    }

    @Test
    fun `synced music restarts on clip loop or clip end and stays steady mid-clip`() {
        assertTrue(
            "Expected music restart when clip wraps back to start",
            ImportedMusicPlayerController.shouldRestartSyncedMusic(
                clipPosMs = 200,
                lastClipPosMs = 7800,
                clipDurationMs = 8000,
                musicPosMs = 7800
            )
        )
        assertTrue(
            "Expected music cutoff/restart when music reaches clip duration",
            ImportedMusicPlayerController.shouldRestartSyncedMusic(
                clipPosMs = 7950,
                lastClipPosMs = 7850,
                clipDurationMs = 8000,
                musicPosMs = 7920
            )
        )
        assertFalse(
            "Expected music to continue uninterrupted mid-clip",
            ImportedMusicPlayerController.shouldRestartSyncedMusic(
                clipPosMs = 3000,
                lastClipPosMs = 2900,
                clipDurationMs = 8000,
                musicPosMs = 3000
            )
        )
        assertTrue(
            "Expected strict cutoff when music reaches clip end boundary",
            ImportedMusicPlayerController.hasReachedClipEnd(musicPosMs = 7950, maxDurationMs = 8000)
        )
        assertFalse(
            "Expected music to keep playing before clip end boundary",
            ImportedMusicPlayerController.hasReachedClipEnd(musicPosMs = 5000, maxDurationMs = 8000)
        )
    }

    @Test
    fun `direct gemini sse parser extracts text and key store rejects placeholders`() {
        val sseLine = """data: {"candidates":[{"content":{"parts":[{"text":"Dumela! "},{"text":"How can I help?"}]}}]}"""
        assertEquals("Dumela! How can I help?", HelpAssistantRepository.parseGeminiSseLine(sseLine))
        assertEquals(null, HelpAssistantRepository.parseGeminiSseLine("data: [DONE]"))
        assertEquals(null, HelpAssistantRepository.parseGeminiSseLine(": keep-alive"))

        assertFalse(GeminiKeyStore.isPlausibleApiKey("REPLACE_WITH_GEMINI_API_KEY"))
        assertFalse(GeminiKeyStore.isPlausibleApiKey("short"))
        assertTrue(GeminiKeyStore.isPlausibleApiKey("AIzaSyTestExampleKey1234567890"))
    }

    @Test
    fun `clip fallback badge shows retry or motion status instead of misleading no audio stream`() {
        assertEquals(
            "TAP TO RETRY",
            resolveClipFallbackBadgeLabel(
                mp4Failed = true,
                chunkDownloadFailed = false,
                frameCount = 1,
                hasImportedAudio = true
            )
        )
        assertEquals(
            "RETRY VIDEO",
            resolveClipFallbackBadgeLabel(
                mp4Failed = false,
                chunkDownloadFailed = true,
                frameCount = 1,
                hasImportedAudio = true
            )
        )
        assertEquals(
            "MOTION CLIP",
            resolveClipFallbackBadgeLabel(
                mp4Failed = true,
                chunkDownloadFailed = false,
                frameCount = 4,
                hasImportedAudio = true
            )
        )
        assertEquals(
            "PREVIEW READY",
            resolveClipFallbackBadgeLabel(
                mp4Failed = false,
                chunkDownloadFailed = false,
                frameCount = 1,
                hasImportedAudio = true
            )
        )
        assertEquals(
            "NO VIDEO STREAM",
            resolveClipFallbackBadgeLabel(
                mp4Failed = false,
                chunkDownloadFailed = false,
                frameCount = 1,
                hasImportedAudio = false
            )
        )
    }

    @Test
    fun `local clip persistence saves and retrieves recorded mp4 before publish`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val postId = "clip_test_post_v34"
        val sourceFile = File(context.cacheDir, "test_recorded_source.mp4")
        try {
            sourceFile.writeBytes(ByteArray(2048) { idx -> (idx % 127).toByte() })
            val saved = IdentityLockHelper.persistLocalClipFile(context, postId, sourceFile.absolutePath)
            assertNotNull(saved)
            val retrieved = IdentityLockHelper.getLocalClipFile(context, postId)
            assertNotNull(retrieved)
            assertEquals(2048L, retrieved?.length())
        } finally {
            sourceFile.delete()
            IdentityLockHelper.clearAllLocalClips(context)
        }
    }

    @Test
    fun `app release config detects newer https updates and rejects http or older builds`() {
        val newerHttps = AppReleaseConfig(
            latestVersionCode = 20,
            latestVersionName = "3.8",
            downloadUrl = "https://drive.google.com/file/d/abc/view"
        )
        val sameBuild = newerHttps.copy(latestVersionCode = 18)
        val insecureHttp = newerHttps.copy(downloadUrl = "http://example.com/pgp.apk")

        assertTrue(newerHttps.isNewerThan(18))
        assertFalse(sameBuild.isNewerThan(18))
        assertFalse(insecureHttp.isNewerThan(18))
    }

    @Test
    fun `ceo admin alerts section renders payout request and marks settled`() {
        var resolvedId = ""
        val payoutAlert = AdminAlert(
            id = "alert_payout_1",
            alertType = "PAYOUT_REQUEST",
            title = "Payment Request: P25.00 (Orange Money)",
            message = "Kabo (@kabom) requested P25.00 to +26771234567 via Orange Money.",
            actorUserId = "uid_kabo",
            actorName = "Kabo",
            actorHandle = "kabom",
            amountThebe = 2500,
            payoutProvider = "ORANGE_MONEY",
            destinationPhone = "+26771234567",
            status = "OPEN"
        )

        composeTestRule.setContent {
            PgpSocialTheme {
                CeoAdminAlertsSection(
                    adminAlertsState = UiState.Success(listOf(payoutAlert)),
                    onResolveAlert = { resolvedId = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ceo_admin_alerts_section").assertIsDisplayed()
        composeTestRule.onNodeWithText("Payment Request: P25.00 (Orange Money)").assertIsDisplayed()
        composeTestRule.onNodeWithText("P25.00 • ORANGE MONEY • +26771234567").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ceo_resolve_admin_alert_alert_payout_1").performClick()
        assertEquals("alert_payout_1", resolvedId)
    }

    @Test
    fun `profile app updates card triggers update link and manual check`() {
        var openedUrl = ""
        var checked = false
        val release = AppReleaseConfig(
            latestVersionCode = 20,
            latestVersionName = "3.8",
            downloadUrl = "https://drive.google.com/file/d/pgp38/view",
            releaseNotes = "Faster video loading and instant admin payout alerts."
        )

        composeTestRule.setContent {
            PgpSocialTheme {
                AppUpdatesProfileCard(
                    latestRelease = release,
                    isChecking = false,
                    currentVersionCode = 18,
                    currentVersionName = "3.6",
                    onCheckForUpdates = { checked = true },
                    onOpenUpdateLink = { openedUrl = it }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("profile_app_updates_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_update_now_button").performClick()
        assertEquals(release.downloadUrl, openedUrl)
        composeTestRule.onNodeWithTag("profile_check_updates_button").performClick()
        assertTrue(checked)
    }

    @Test
    fun `ceo app release publisher validates https link before publishing`() {
        var publishedVersionCode = 0
        composeTestRule.setContent {
            PgpSocialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CeoAppReleasePublisherCard(
                        currentRelease = null,
                        isPublishing = false,
                        onPublishRelease = { code, _, _, _, _ -> publishedVersionCode = code }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ceo_release_url_input").performScrollTo().performTextInput("http://bad-link.com/app.apk")
        composeTestRule.onNodeWithTag("ceo_publish_release_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Download link must start with https://").performScrollTo().assertIsDisplayed()
        assertEquals(0, publishedVersionCode)
    }

    @Test
    fun `founder and ceo badge renders updated label`() {
        composeTestRule.setContent {
            PgpSocialTheme {
                ProfileIdentityBadges(
                    yellowBadge = true,
                    ceoBadge = true
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ceo_role_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("FOUNDER & CEO").assertIsDisplayed()
    }
}

