package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.AiModerationRepository
import com.example.data.PgpSocialRepository
import com.example.firebase.configureAppCheck
import com.example.model.UiState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.LaunchSplashOverlay
import com.example.ui.screens.OmangVerificationScreen
import com.example.ui.screens.WalletAndProfileScreen
import com.example.ui.theme.PgpSocialTheme
import com.example.viewmodel.PgpSocialViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    FEED("feed", "Feed", Icons.Filled.DynamicFeed),
    CAPTURE("capture", "Capture", Icons.Filled.CameraAlt),
    CHATS("chats", "Chats", Icons.Filled.ChatBubble),
    WALLET("wallet", "Wallet", Icons.Filled.AccountBalanceWallet)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            PgpSocialTheme {
                var showLaunchAnimation by remember { mutableStateOf(true) }
                Box(modifier = Modifier.fillMaxSize()) {
                    AppNavigation()
                    LaunchSplashOverlay(
                        visible = showLaunchAnimation,
                        onFinished = { showLaunchAnimation = false }
                    )
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = Firebase.auth
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var checkedAutoSignIn by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!checkedAutoSignIn && auth.currentUser == null) {
            checkedAutoSignIn = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedPgpApp(
                currentUserId = user.uid,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedPgpApp(
    currentUserId: String,
    onSignOut: () -> Unit
) {
    val viewModel: PgpSocialViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PgpSocialViewModel(
                    repository = PgpSocialRepository(db),
                    aiRepository = AiModerationRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    var showVerificationFlow by remember { mutableStateOf(false) }

    LaunchedEffect(profileState) {
        val currentProfile = (profileState as? UiState.Success)?.data
        if (currentProfile?.yellowBadge == true) {
            showVerificationFlow = false
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        is UiState.Success -> {
            val profile = pState.data
            if (profile == null || showVerificationFlow) {
                BackHandler(enabled = profile != null) {
                    showVerificationFlow = false
                }
                OmangVerificationScreen(
                    verificationState = verificationState,
                    onSubmitVerification = { name, handle, phone, city, omangLast4, bracket, gConsent, gPhone, dpaConsent, prompt, omangBmp, selfieFrames, emulatorMode ->
                        viewModel.verifyAndSaveIdentity(
                            displayName = name,
                            handle = handle,
                            phoneE164 = phone,
                            city = city,
                            omangLast4 = omangLast4,
                            ageBracket = bracket,
                            guardianConsent = gConsent,
                            guardianPhone = gPhone,
                            dataProtectionConsent = dpaConsent,
                            livenessPrompt = prompt,
                            omangBitmap = omangBmp,
                            selfieFrames = selfieFrames,
                            emulatorPreviewMode = emulatorMode
                        )
                    },
                    onSkipVerification = { name, handle, phoneDigits, city ->
                        if (profile != null) {
                            showVerificationFlow = false
                        } else {
                            viewModel.skipVerification(
                                displayName = name,
                                handle = handle,
                                phoneDigits = phoneDigits,
                                city = city
                            )
                        }
                    },
                    skipButtonLabel = if (profile != null) "Back to App" else "Skip for Now",
                    onSignOut = onSignOut
                )
            } else {
                VerifiedMainShell(
                    profile = profile,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    onOpenVerification = {
                        viewModel.resetVerificationState()
                        showVerificationFlow = true
                    },
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun VerifiedMainShell(
    profile: com.example.model.UserPrivateProfile,
    viewModel: PgpSocialViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenVerification: () -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: MainTab.FEED.route

    val postsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val followsState by viewModel.followsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val walletSummary by viewModel.walletSummaryState.collectAsStateWithLifecycle()
    val payoutsState by viewModel.payoutsState.collectAsStateWithLifecycle()
    val publishState by viewModel.publishState.collectAsStateWithLifecycle()

    val followsList = (followsState as? UiState.Success)?.data.orEmpty()
    val useNavigationRail = LocalConfiguration.current.screenWidthDp >= 600

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!useNavigationRail) {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(MainTab.FEED.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavigationRail) {
                NavigationRail {
                    MainTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(MainTab.FEED.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            NavHost(
                navController = navController,
                startDestination = MainTab.FEED.route,
                modifier = Modifier.weight(1f)
            ) {
                composable(MainTab.FEED.route) {
                    FeedScreen(
                        myProfile = profile,
                        postsState = postsState,
                        follows = followsList,
                        sponsoredAds = viewModel.sponsoredAds,
                        onTrackImpression = viewModel::trackImpressionOnce,
                        onLikePost = { post -> viewModel.likePost(post, profile) },
                        onFollowAndChat = { post ->
                            viewModel.permanentFollowAndOpenChat(profile, post) {
                                navController.navigate(MainTab.CHATS.route) {
                                    popUpTo(MainTab.FEED.route) { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onBlockAndReport = { targetId, targetName, postId, category, details ->
                            viewModel.blockAndReport(targetId, targetName, postId, category, details)
                        },
                        onHideOwnPost = viewModel::hideOwnPost,
                        onOpenCapture = {
                            navController.navigate(MainTab.CAPTURE.route) {
                                popUpTo(MainTab.FEED.route) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenVerification = onOpenVerification
                    )
                }

                composable(MainTab.CAPTURE.route) {
                    CameraStudioScreen(
                        profile = profile,
                        publishState = publishState,
                        onModerateAndPublish = { caption, mediaType, groupRule, frames, emulatorMode ->
                            viewModel.moderateAndPublishPost(
                                profile = profile,
                                caption = caption,
                                mediaType = mediaType,
                                groupVideoRuleEnabled = groupRule,
                                capturedFrames = frames,
                                emulatorPreviewMode = emulatorMode
                            )
                        },
                        onResetState = viewModel::resetPublishState,
                        onPostPublished = {
                            navController.navigate(MainTab.FEED.route) {
                                popUpTo(MainTab.FEED.route) { inclusive = true }
                            }
                        },
                        onOpenVerification = onOpenVerification
                    )
                }

                composable(MainTab.CHATS.route) {
                    ChatsScreen(
                        myProfile = profile,
                        chatsState = chatsState,
                        selectedChatId = selectedChatId,
                        messagesState = activeMessagesState,
                        onSelectChat = viewModel::selectChat,
                        onSendMessage = { room, text ->
                            viewModel.sendMessage(room, profile.displayName, text)
                        },
                        onBlockAndReport = { targetId, targetName, category, details ->
                            viewModel.blockAndReport(targetId, targetName, null, category, details)
                        }
                    )
                }

                composable(MainTab.WALLET.route) {
                    WalletAndProfileScreen(
                        profile = profile,
                        walletSummary = walletSummary,
                        payoutsState = payoutsState,
                        onRequestPayout = { provider, destPhone, amountThebe ->
                            viewModel.requestPayout(
                                profile = profile,
                                provider = provider,
                                destinationPhone = destPhone,
                                amountThebe = amountThebe,
                                availableThebe = walletSummary.availableThebe
                            )
                        },
                        onSignOut = onSignOut,
                        onOpenVerification = onOpenVerification
                    )
                }
            }
        }
    }
}
