package com.example

import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.auth.clearCredentialSession
import com.example.auth.reauthenticateWithGoogle
import com.example.auth.signOut
import com.example.data.AiModerationRepository
import com.example.data.PgpSocialRepository
import com.example.firebase.AppCheckDiagnosticsStore
import com.example.firebase.configureAppCheck
import com.example.firebase.readAppCheckConfigSnapshot
import com.example.model.UiState
import com.example.ui.components.AppUpdatePromptDialog
import com.example.ui.components.openHttpsUpdateLink
import com.example.ui.screens.AnalyticsLandingScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.EditProfileScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.HelpLandingScreen
import com.example.ui.screens.LaunchSplashOverlay
import com.example.ui.screens.OmangVerificationScreen
import com.example.ui.screens.ProfileLandingScreen
import com.example.ui.screens.ReportsAndSafetyLandingScreen
import com.example.ui.screens.WalletPayoutsScreen
import com.example.ui.theme.PgpSocialTheme
import com.example.util.IdentityLockHelper
import com.example.util.ImportedMusicPlayerController
import com.example.util.ReportNotificationHelper
import com.example.util.SafetyLocationHelper
import com.example.viewmodel.PgpSocialViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val ROUTE_WALLET = "wallet"
private const val ROUTE_ANALYTICS = "analytics"
private const val ROUTE_HELP = "help"

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    FEED("feed", "Feed", Icons.Filled.DynamicFeed),
    CAPTURE("capture", "Studio", Icons.Filled.CameraAlt),
    CHATS("chats", "Chats", Icons.Filled.ChatBubble),
    REPORTS("reports", "Reports", Icons.Filled.Shield),
    PROFILE("profile", "Profile", Icons.Filled.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)
        AppCheckDiagnosticsStore.hydrate(this)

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")) {
            configureAppCheck(this, intent)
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
                credentialManager = credentialManager,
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
    credentialManager: CredentialManager,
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
                    currentUserId = currentUserId,
                    onAppCheckSuccess = {
                        AppCheckDiagnosticsStore.recordSuccess(app)
                    },
                    onAppCheckFailure = { rawDetail, applyCooldown ->
                        AppCheckDiagnosticsStore.recordFailure(
                            context = app,
                            rawDetail = rawDetail,
                            applyCooldown = applyCooldown
                        )
                    },
                    onProbeAppCheck = {
                        AppCheckDiagnosticsStore.probeConnection(app)
                    }
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val verificationState by viewModel.verificationState.collectAsStateWithLifecycle()
    val editProfileState by viewModel.editProfileState.collectAsStateWithLifecycle()
    val deleteAccountState by viewModel.deleteAccountState.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val context = LocalContext.current
    val deviceHash = remember(context) { IdentityLockHelper.getDeviceLockHash(context) }
    val performAccountDeletion: (com.example.model.UserPrivateProfile?) -> Unit = { activeProfile ->
        ImportedMusicPlayerController.stop()
        viewModel.deleteMyAccount(
            profile = activeProfile,
            deviceHash = deviceHash,
            onNeedReauth = { reauthenticateWithGoogle(context, credentialManager) },
            onAccountDeletedCleanup = {
                IdentityLockHelper.clearAllLocalClips(context)
                context.getSharedPreferences("pgp_admin_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .apply()
                clearCredentialSession(credentialManager)
            }
        )
    }
    val singleAccountConflict by viewModel.singleAccountConflict.collectAsStateWithLifecycle()
    val ceoReportsState by viewModel.ceoReportsState.collectAsStateWithLifecycle()
    val ceoCreatorsState by viewModel.ceoCreatorsState.collectAsStateWithLifecycle()
    val safetyAlertsState by viewModel.safetyAlertsState.collectAsStateWithLifecycle()
    val adminAlertsState by viewModel.adminAlertsState.collectAsStateWithLifecycle()
    val latestAppRelease by viewModel.latestAppReleaseState.collectAsStateWithLifecycle()
    val mySafetyCheckInState by viewModel.mySafetyCheckInState.collectAsStateWithLifecycle()
    val knownReportIds = remember(currentUserId) { mutableSetOf<String>() }
    var initializedReportsSnapshot by remember(currentUserId) { mutableStateOf(false) }
    val knownSafetyAlertIds = remember(currentUserId) { mutableSetOf<String>() }
    var initializedSafetyAlertsSnapshot by remember(currentUserId) { mutableStateOf(false) }
    val knownAdminAlertIds = remember(currentUserId) { mutableSetOf<String>() }
    var initializedAdminAlertsSnapshot by remember(currentUserId) { mutableStateOf(false) }
    var newUsersAlertCount by remember(currentUserId) { mutableIntStateOf(0) }
    var didAutoSessionCheckIn by remember(currentUserId) { mutableStateOf(false) }
    var dismissedUpdateVersionCode by remember(currentUserId) { mutableIntStateOf(0) }

    LaunchedEffect(currentUserId, deviceHash) {
        viewModel.checkDeviceSingleAccountLock(deviceHash)
    }

    LaunchedEffect(viewModel.isCeo) {
        if (viewModel.isCeo) {
            viewModel.syncCeoBadgeIfNeeded()
            ReportNotificationHelper.ensureChannel(context)
        }
    }

    LaunchedEffect(profileState, mySafetyCheckInState) {
        if (didAutoSessionCheckIn) return@LaunchedEffect
        val profile = (profileState as? UiState.Success)?.data ?: return@LaunchedEffect
        val checkIn = (mySafetyCheckInState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (checkIn.trackingEnabled && SafetyLocationHelper.hasLocationPermission(context)) {
            didAutoSessionCheckIn = true
            SafetyLocationHelper.getCurrentForegroundLocation(context, profile.city)?.let { loc ->
                viewModel.recordSafetyCheckIn(
                    profile = profile,
                    location = loc,
                    trackingEnabled = true,
                    status = "SAFE_CHECKIN",
                    emergencyNote = checkIn.emergencyNote
                )
            }
        }
    }

    LaunchedEffect(viewModel.isCeo, ceoReportsState) {
        if (!viewModel.isCeo) return@LaunchedEffect
        val reports = (ceoReportsState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (!initializedReportsSnapshot) {
            knownReportIds.addAll(reports.map { it.id })
            initializedReportsSnapshot = true
            if (reports.isNotEmpty()) {
                val pending = reports.count { it.status == "PENDING" || it.status.isBlank() }
                if (pending > 0) {
                    snackbarHostState.showSnackbar(
                        "CEO Inbox: $pending pending report(s) available in Reports."
                    )
                }
            }
        } else {
            val newlyArrived = reports.filter { it.id.isNotBlank() && it.id !in knownReportIds }
            if (newlyArrived.isNotEmpty()) {
                newlyArrived.forEach { report ->
                    knownReportIds.add(report.id)
                    ReportNotificationHelper.showNewReportNotification(context, report)
                }
                val latest = newlyArrived.first()
                snackbarHostState.showSnackbar(
                    "New Report (${latest.category}): Open Reports to review."
                )
            }
        }
    }

    LaunchedEffect(viewModel.isCeo, safetyAlertsState) {
        if (!viewModel.isCeo) return@LaunchedEffect
        val alerts = (safetyAlertsState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (!initializedSafetyAlertsSnapshot) {
            knownSafetyAlertIds.addAll(alerts.map { it.id })
            initializedSafetyAlertsSnapshot = true
        } else {
            val newlyArrived = alerts.filter {
                it.id.isNotBlank() && it.id !in knownSafetyAlertIds && it.status == "ACTIVE"
            }
            if (newlyArrived.isNotEmpty()) {
                newlyArrived.forEach { alert ->
                    knownSafetyAlertIds.add(alert.id)
                    ReportNotificationHelper.showNewSafetyAlertNotification(context, alert)
                }
                val latest = newlyArrived.first()
                snackbarHostState.showSnackbar(
                    "Botswana Safety Alert (${latest.locality}): Open Reports to review."
                )
            }
        }
    }

    LaunchedEffect(viewModel.isCeo, ceoCreatorsState) {
        if (!viewModel.isCeo) return@LaunchedEffect
        val creators = (ceoCreatorsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val prefs = context.getSharedPreferences("pgp_admin_prefs", Context.MODE_PRIVATE)
        val prefsKey = "known_creator_uids_$currentUserId"
        val seededKey = "known_creator_seeded_$currentUserId"
        val isSeeded = prefs.getBoolean(seededKey, false)
        val storedIds = prefs.getStringSet(prefsKey, emptySet())?.toMutableSet() ?: mutableSetOf()

        if (!isSeeded) {
            val allOtherIds = creators.map { it.userId }.filter { it.isNotBlank() && it != currentUserId }
            prefs.edit()
                .putStringSet(prefsKey, allOtherIds.toSet())
                .putBoolean(seededKey, true)
                .apply()
        } else {
            val newlyJoined = creators.filter {
                it.userId.isNotBlank() && it.userId != currentUserId && it.userId !in storedIds
            }
            if (newlyJoined.isNotEmpty()) {
                newlyJoined.forEach { newCreator ->
                    storedIds.add(newCreator.userId)
                    ReportNotificationHelper.showNewUserNotification(context, newCreator)
                }
                newUsersAlertCount += newlyJoined.size
                prefs.edit().putStringSet(prefsKey, storedIds.toSet()).apply()
                val latest = newlyJoined.first()
                snackbarHostState.showSnackbar(
                    if (newlyJoined.size == 1) {
                        "New PGP User Joined: ${latest.displayName} (@${latest.handle}, ${latest.city})"
                    } else {
                        "${newlyJoined.size} New PGP Users Joined! Open Reports to view."
                    }
                )
            }
        }
    }

    LaunchedEffect(viewModel.isCeo, adminAlertsState) {
        if (!viewModel.isCeo) return@LaunchedEffect
        val alerts = (adminAlertsState as? UiState.Success)?.data ?: return@LaunchedEffect
        if (!initializedAdminAlertsSnapshot) {
            knownAdminAlertIds.addAll(alerts.map { it.id })
            initializedAdminAlertsSnapshot = true
            val openPayouts = alerts.count {
                it.status == "OPEN" && it.alertType == com.example.model.AdminAlertType.PAYOUT_REQUEST.firestoreValue
            }
            if (openPayouts > 0) {
                snackbarHostState.showSnackbar(
                    "Admin Inbox: $openPayouts pending payment request(s) in Reports."
                )
            }
        } else {
            val newlyArrived = alerts.filter {
                it.id.isNotBlank() && it.id !in knownAdminAlertIds && it.status == "OPEN"
            }
            if (newlyArrived.isNotEmpty()) {
                newlyArrived.forEach { alert ->
                    knownAdminAlertIds.add(alert.id)
                    ReportNotificationHelper.showAdminAlertNotification(context, alert)
                }
                val latest = newlyArrived.first()
                snackbarHostState.showSnackbar(
                    "${latest.title} — Open Reports to review."
                )
            }
        }
    }

    LaunchedEffect(latestAppRelease) {
        val release = latestAppRelease ?: return@LaunchedEffect
        if (release.isNewerThan(BuildConfig.VERSION_CODE)) {
            val prefs = context.getSharedPreferences("pgp_update_prefs", Context.MODE_PRIVATE)
            val notifiedCode = prefs.getInt("last_notified_version_code", 0)
            if (release.latestVersionCode > notifiedCode) {
                ReportNotificationHelper.showAppUpdateNotification(context, release)
                prefs.edit().putInt("last_notified_version_code", release.latestVersionCode).apply()
            }
        }
    }

    var showVerificationFlow by remember { mutableStateOf(false) }
    var showEditProfile by remember { mutableStateOf(false) }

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
                    onSubmitVerification = { name, handle, phone, city, omangLast4, omangHash, bracket, gConsent, gPhone, dpaConsent, prompt, omangBmp, selfieFrames, emulatorMode ->
                        viewModel.verifyAndSaveIdentity(
                            displayName = name,
                            handle = handle,
                            phoneE164 = phone,
                            city = city,
                            omangLast4 = omangLast4,
                            omangHash = omangHash,
                            deviceHash = deviceHash,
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
                                city = city,
                                deviceHash = deviceHash
                            )
                        }
                    },
                    skipButtonLabel = if (profile != null) "Back to App" else "Skip for Now",
                    singleAccountConflictMessage = if (profile == null) singleAccountConflict else null,
                    deleteAccountState = deleteAccountState,
                    onDeleteAccount = { performAccountDeletion(profile) },
                    onSignOut = onSignOut
                )
            } else if (showEditProfile) {
                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    contentWindowInsets = WindowInsets.safeDrawing
                ) { innerPadding ->
                    EditProfileScreen(
                        profile = profile,
                        editProfileState = editProfileState,
                        deleteAccountState = deleteAccountState,
                        onSaveProfile = { name, handle, city, newPhoto, removePhoto, emulatorMode ->
                            viewModel.updateUserProfile(
                                displayName = name,
                                handle = handle,
                                city = city,
                                newPhotoBitmap = newPhoto,
                                removePhoto = removePhoto,
                                emulatorPreviewMode = emulatorMode
                            )
                        },
                        onDeleteAccount = { performAccountDeletion(profile) },
                        onNavigateBack = {
                            viewModel.resetEditProfileState()
                            showEditProfile = false
                        },
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            } else {
                VerifiedMainShell(
                    profile = profile,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState,
                    newUsersAlertCount = newUsersAlertCount,
                    onOpenVerification = {
                        viewModel.resetVerificationState()
                        showVerificationFlow = true
                    },
                    onEditProfile = {
                        viewModel.resetEditProfileState()
                        showEditProfile = true
                    },
                    onDeleteAccount = { performAccountDeletion(profile) },
                    onSignOut = onSignOut
                )
            }
        }
    }

    val activeUpdate = latestAppRelease
    if (activeUpdate != null &&
        activeUpdate.isNewerThan(BuildConfig.VERSION_CODE) &&
        (activeUpdate.forceUpdate || dismissedUpdateVersionCode != activeUpdate.latestVersionCode)
    ) {
        AppUpdatePromptDialog(
            release = activeUpdate,
            onUpdateNow = { url ->
                if (!openHttpsUpdateLink(context, url)) {
                    android.widget.Toast.makeText(
                        context,
                        "Update link is invalid. Please contact admin.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = {
                dismissedUpdateVersionCode = activeUpdate.latestVersionCode
            }
        )
    }
}

@Composable
private fun VerifiedMainShell(
    profile: com.example.model.UserPrivateProfile,
    viewModel: PgpSocialViewModel,
    snackbarHostState: SnackbarHostState,
    newUsersAlertCount: Int = 0,
    onOpenVerification: () -> Unit,
    onEditProfile: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: MainTab.FEED.route

    val postsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val followsState by viewModel.followsState.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val walletSummary by viewModel.walletSummaryState.collectAsStateWithLifecycle()
    val analyticsSummary by viewModel.analyticsSummaryState.collectAsStateWithLifecycle()
    val myPostsState by viewModel.myPostsState.collectAsStateWithLifecycle()
    val payoutsState by viewModel.payoutsState.collectAsStateWithLifecycle()
    val publishState by viewModel.publishState.collectAsStateWithLifecycle()
    val ceoReportsState by viewModel.ceoReportsState.collectAsStateWithLifecycle()
    val mySubmittedReportsState by viewModel.mySubmittedReportsState.collectAsStateWithLifecycle()
    val ceoCreatorsState by viewModel.ceoCreatorsState.collectAsStateWithLifecycle()
    val ceoPostsMap by viewModel.ceoPostsMapState.collectAsStateWithLifecycle()
    val safetyAlertsState by viewModel.safetyAlertsState.collectAsStateWithLifecycle()
    val adminAlertsState by viewModel.adminAlertsState.collectAsStateWithLifecycle()
    val latestAppRelease by viewModel.latestAppReleaseState.collectAsStateWithLifecycle()
    val isCheckingForUpdate by viewModel.isCheckingForUpdate.collectAsStateWithLifecycle()
    val isPublishingRelease by viewModel.isPublishingRelease.collectAsStateWithLifecycle()
    val mySafetyCheckInState by viewModel.mySafetyCheckInState.collectAsStateWithLifecycle()
    val ceoSafetyCheckInsState by viewModel.ceoSafetyCheckInsState.collectAsStateWithLifecycle()
    val deleteAccountState by viewModel.deleteAccountState.collectAsStateWithLifecycle()
    val helpMessages by viewModel.helpMessages.collectAsStateWithLifecycle()
    val helpGenerating by viewModel.helpGenerating.collectAsStateWithLifecycle()
    val helpError by viewModel.helpError.collectAsStateWithLifecycle()
    val appCheckHealthState by AppCheckDiagnosticsStore.healthState.collectAsStateWithLifecycle()
    val appCheckConfig = remember(context, appCheckHealthState) {
        readAppCheckConfigSnapshot(context)
    }
    val snackbarScope = rememberCoroutineScope()
    val onCopyFeedback: (String) -> Unit = { msg ->
        snackbarScope.launch { snackbarHostState.showSnackbar(msg) }
    }

    val safetyAlertsList = (safetyAlertsState as? UiState.Success)?.data.orEmpty()
    val mySafetyCheckIn = (mySafetyCheckInState as? UiState.Success)?.data
    val ceoAlertBadgeCount = if (viewModel.isCeo) {
        val pendingReports = (ceoReportsState as? UiState.Success)?.data?.count {
            it.status == "PENDING" || it.status.isBlank()
        } ?: 0
        val activeSafetyCount = safetyAlertsList.count { it.status == "ACTIVE" }
        val openAdminAlerts = (adminAlertsState as? UiState.Success)?.data?.count { it.status == "OPEN" } ?: 0
        pendingReports + activeSafetyCount + openAdminAlerts + newUsersAlertCount
    } else 0

    val followsList = (followsState as? UiState.Success)?.data.orEmpty()
    val useNavigationRail = LocalConfiguration.current.screenWidthDp >= 600
    val isSubLandingRoute = currentRoute == ROUTE_WALLET || currentRoute == ROUTE_ANALYTICS || currentRoute == ROUTE_HELP
    val isProfileRoute = currentRoute == MainTab.PROFILE.route || isSubLandingRoute

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (!useNavigationRail && !isSubLandingRoute) {
                NavigationBar {
                    MainTab.entries.forEach { tab ->
                        val selected = if (tab == MainTab.PROFILE) isProfileRoute else currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (tab != MainTab.FEED && tab != MainTab.CAPTURE) {
                                    ImportedMusicPlayerController.stop()
                                }
                                navController.navigate(tab.route) {
                                    popUpTo(MainTab.FEED.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (tab == MainTab.REPORTS && ceoAlertBadgeCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(ceoAlertBadgeCount.toString()) }
                                        }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label, maxLines = 1) }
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
            if (useNavigationRail && !isSubLandingRoute) {
                NavigationRail {
                    MainTab.entries.forEach { tab ->
                        val selected = if (tab == MainTab.PROFILE) isProfileRoute else currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                if (tab != MainTab.FEED && tab != MainTab.CAPTURE) {
                                    ImportedMusicPlayerController.stop()
                                }
                                navController.navigate(tab.route) {
                                    popUpTo(MainTab.FEED.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                if (tab == MainTab.REPORTS && ceoAlertBadgeCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge { Text(ceoAlertBadgeCount.toString()) }
                                        }
                                    ) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label, maxLines = 1) }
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
                        onBlockAndReport = { targetId, targetName, postId, category, details, creatorHandle, contentType, textPreview, mediaFrameBase64 ->
                            viewModel.blockAndReport(
                                targetUserId = targetId,
                                targetName = targetName,
                                postId = postId,
                                category = category,
                                details = details,
                                reportedCreatorName = targetName,
                                reportedCreatorHandle = creatorHandle,
                                reportedContentType = contentType,
                                reportedTextPreview = textPreview,
                                reportedMediaFrameBase64 = mediaFrameBase64
                            )
                        },
                        onHideOwnPost = viewModel::hideOwnPost,
                        onOpenCapture = {
                            navController.navigate(MainTab.CAPTURE.route) {
                                popUpTo(MainTab.FEED.route) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenVerification = onOpenVerification,
                        isCeo = viewModel.isCeo,
                        safetyAlerts = safetyAlertsList,
                        onOpenSafetyHub = {
                            navController.navigate(MainTab.REPORTS.route) {
                                popUpTo(MainTab.FEED.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenAnalytics = {
                            navController.navigate(ROUTE_ANALYTICS) {
                                launchSingleTop = true
                            }
                        },
                        onOpenHelp = {
                            navController.navigate(ROUTE_HELP) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(MainTab.CAPTURE.route) {
                    CameraStudioScreen(
                        profile = profile,
                        publishState = publishState,
                        onModerateAndPublish = { caption, mediaType, groupRule, frames, emulatorMode, capturedLocation, requestedSpecialty, durationSeconds, videoFilePath, music ->
                            viewModel.moderateAndPublishPost(
                                profile = profile,
                                caption = caption,
                                mediaType = mediaType,
                                groupVideoRuleEnabled = groupRule,
                                capturedFrames = frames,
                                emulatorPreviewMode = emulatorMode,
                                capturedLocation = capturedLocation,
                                requestedSpecialty = requestedSpecialty,
                                durationSeconds = durationSeconds,
                                videoFilePath = videoFilePath,
                                musicTrackTitle = music.title,
                                musicArtist = music.artist,
                                audioFilePath = music.localFilePath,
                                audioFileExt = music.fileExt,
                                audioMimeType = music.mimeType,
                                musicVolumePercent = music.volumePercent,
                                onPersistLocalClip = { postId ->
                                    IdentityLockHelper.persistLocalClipFile(context, postId, videoFilePath)
                                },
                                onPersistLocalAudio = { postId ->
                                    IdentityLockHelper.persistLocalAudioFile(
                                        context,
                                        postId,
                                        music.localFilePath,
                                        music.fileExt
                                    )
                                }
                            )
                        },
                        onResetState = viewModel::resetPublishState,
                        onPostPublished = {
                            navController.navigate(MainTab.FEED.route) {
                                popUpTo(MainTab.FEED.route) { inclusive = true }
                            }
                        },
                        onOpenVerification = onOpenVerification,
                        onOpenHelp = {
                            navController.navigate(ROUTE_HELP) {
                                launchSingleTop = true
                            }
                        },
                        appCheckHealthState = appCheckHealthState,
                        appCheckConfig = appCheckConfig,
                        onTestAppCheckConnection = viewModel::testAppCheckConnection,
                        onCopyFeedback = onCopyFeedback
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
                        onBlockAndReport = { targetId, targetName, category, details, textPreview ->
                            viewModel.blockAndReport(
                                targetUserId = targetId,
                                targetName = targetName,
                                postId = null,
                                category = category,
                                details = details,
                                reportedCreatorName = targetName,
                                reportedContentType = "CHAT_MESSAGE",
                                reportedTextPreview = textPreview
                            )
                        }
                    )
                }

                composable(MainTab.REPORTS.route) {
                    val visiblePostsMap = remember(viewModel.isCeo, ceoPostsMap, postsState) {
                        if (viewModel.isCeo && ceoPostsMap.isNotEmpty()) {
                            ceoPostsMap
                        } else {
                            (postsState as? UiState.Success)?.data?.associateBy { it.id }.orEmpty()
                        }
                    }
                    ReportsAndSafetyLandingScreen(
                        profile = profile,
                        isCeo = viewModel.isCeo,
                        ceoReportsState = ceoReportsState,
                        mySubmittedReportsState = mySubmittedReportsState,
                        ceoCreatorsState = ceoCreatorsState,
                        ceoPostsMap = visiblePostsMap,
                        mySafetyCheckIn = mySafetyCheckIn,
                        safetyAlerts = safetyAlertsList,
                        safetyAlertsState = safetyAlertsState,
                        ceoSafetyCheckInsState = ceoSafetyCheckInsState,
                        onRemoveReportedPost = { postId, reportId ->
                            viewModel.removeReportedPostAsCeo(postId, reportId)
                        },
                        onHideReportedPost = { postId, reportId ->
                            viewModel.hideReportedPostAsCeo(postId, reportId)
                        },
                        onDismissReport = { reportId ->
                            viewModel.dismissReportAsCeo(reportId)
                        },
                        onRecordSafetyCheckIn = { location, enabled, status, note ->
                            viewModel.recordSafetyCheckIn(
                                profile = profile,
                                location = location,
                                trackingEnabled = enabled,
                                status = status,
                                emergencyNote = note
                            )
                        },
                        onSubmitSafetyAlert = viewModel::submitSafetyAlert,
                        onResolveSafetyAlert = viewModel::resolveSafetyAlert,
                        adminAlertsState = adminAlertsState,
                        onResolveAdminAlert = viewModel::resolveAdminAlertAsCeo,
                        currentRelease = latestAppRelease,
                        isPublishingRelease = isPublishingRelease,
                        onPublishRelease = { vCode, vName, url, notes, force ->
                            viewModel.publishAppReleaseAsCeo(
                                versionCode = vCode,
                                versionName = vName,
                                downloadUrl = url,
                                releaseNotes = notes,
                                forceUpdate = force
                            )
                        }
                    )
                }

                composable(MainTab.PROFILE.route) {
                    ProfileLandingScreen(
                        profile = profile,
                        walletSummary = walletSummary,
                        analyticsSummary = analyticsSummary,
                        isCeo = viewModel.isCeo,
                        deleteAccountState = deleteAccountState,
                        onOpenVerification = onOpenVerification,
                        onEditProfile = onEditProfile,
                        onOpenAnalytics = {
                            navController.navigate(ROUTE_ANALYTICS) {
                                launchSingleTop = true
                            }
                        },
                        onOpenWallet = {
                            navController.navigate(ROUTE_WALLET) {
                                launchSingleTop = true
                            }
                        },
                        onOpenReportsHub = {
                            navController.navigate(MainTab.REPORTS.route) {
                                popUpTo(MainTab.FEED.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onSignOut = {
                            ImportedMusicPlayerController.stop()
                            onSignOut()
                        },
                        onDeleteAccount = onDeleteAccount,
                        onOpenHelp = {
                            navController.navigate(ROUTE_HELP) {
                                launchSingleTop = true
                            }
                        },
                        appCheckHealthState = appCheckHealthState,
                        appCheckConfig = appCheckConfig,
                        onTestAppCheckConnection = viewModel::testAppCheckConnection,
                        onCopyFeedback = onCopyFeedback,
                        latestRelease = latestAppRelease,
                        isCheckingForUpdate = isCheckingForUpdate,
                        onCheckForUpdates = {
                            viewModel.checkForAppUpdate(BuildConfig.VERSION_CODE) { found ->
                                if (!openHttpsUpdateLink(context, found.downloadUrl)) {
                                    onCopyFeedback("Update link is invalid. Please contact admin.")
                                }
                            }
                        },
                        onOpenUpdateLink = { url ->
                            if (!openHttpsUpdateLink(context, url)) {
                                onCopyFeedback("Update link is invalid. Please contact admin.")
                            }
                        }
                    )
                }

                composable(ROUTE_ANALYTICS) {
                    AnalyticsLandingScreen(
                        profile = profile,
                        isCeo = viewModel.isCeo,
                        summary = analyticsSummary,
                        walletSummary = walletSummary,
                        myPostsState = myPostsState,
                        onOpenStudio = {
                            navController.navigate(MainTab.CAPTURE.route) {
                                popUpTo(MainTab.FEED.route) { saveState = true }
                                launchSingleTop = true
                            }
                        },
                        onOpenWallet = {
                            navController.navigate(ROUTE_WALLET) {
                                launchSingleTop = true
                            }
                        },
                        onOpenVerification = onOpenVerification,
                        onNavigateBack = {
                            navController.popBackStack()
                        }
                    )
                }

                composable(ROUTE_WALLET) {
                    WalletPayoutsScreen(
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
                        onNavigateBack = {
                            navController.popBackStack()
                        }
                    )
                }

                composable(ROUTE_HELP) {
                    val helpCtx = LocalContext.current
                    HelpLandingScreen(
                        profile = profile,
                        messages = helpMessages,
                        isGenerating = helpGenerating,
                        errorBanner = helpError,
                        isCeo = viewModel.isCeo,
                        appCheckHealthState = appCheckHealthState,
                        appCheckConfig = appCheckConfig,
                        onAskQuestion = { prompt ->
                            viewModel.askHelpAssistant(
                                context = helpCtx,
                                question = prompt,
                                userCity = profile.city,
                                isVerified = profile.yellowBadge
                            )
                        },
                        onAskWithImage = { prompt, imgBase64 ->
                            viewModel.askHelpAssistant(
                                context = helpCtx,
                                question = prompt,
                                userCity = profile.city,
                                isVerified = profile.yellowBadge,
                                attachedImageBase64 = imgBase64
                            )
                        },
                        onClearChat = viewModel::clearHelpChat,
                        onDismissError = viewModel::dismissHelpError,
                        onOpenReportsHub = {
                            navController.navigate(MainTab.REPORTS.route) {
                                popUpTo(MainTab.FEED.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onTestAppCheckConnection = viewModel::testAppCheckConnection,
                        onCopyFeedback = onCopyFeedback,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }
}
