package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.firebase.EmberRepository
import com.example.data.firebase.FirestoreCloudGateway
import com.example.data.firebase.onGoogleSignInClicked
import com.example.data.firebase.signOutUser
import com.example.data.local.AndroidConnectivityMonitor
import com.example.data.local.EmberDatabase
import com.example.data.local.EmberMigrationEngine
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.model.AchievementSpec
import com.example.data.model.MigrationPhase
import com.example.data.model.SupportExerciseType
import com.example.data.model.UiState
import com.example.data.model.safeEnumValueOf
import com.example.data.security.AndroidKeystoreFieldCipher
import com.example.data.security.AppSessionStore
import com.example.data.security.DeviceAuthHelper
import com.example.data.security.LocalSecurityStore
import com.example.data.security.LockPolicy
import com.example.data.security.PersistedSessionMode
import com.example.ui.components.EmberBottomBar
import com.example.ui.components.EmberErrorState
import com.example.ui.components.EmberLoadingState
import com.example.ui.components.EmberNavigationDrawerSheet
import com.example.ui.components.EmberTab
import com.example.ui.components.EmberTopAppBar
import com.example.ui.screens.AchievementDetailDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChallengesScreen
import com.example.ui.screens.GuestMigrationScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.JourneyScreen
import com.example.ui.screens.LessonsScreen
import com.example.ui.screens.MeditationScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProtectScreen
import com.example.ui.screens.ResetConfirmationDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SupportCompletionDialog
import com.example.ui.screens.SupportExerciseSessionScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.UnavailableModuleScreen
import com.example.ui.screens.UrgeSupportScreen
import com.example.ui.screens.VerifyPinDialog
import com.example.ui.theme.EmberColors
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun EmberAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val localDb = remember(appContext) { EmberDatabase.getInstance(appContext) }
    val sessionStore = remember(appContext) { AppSessionStore(appContext) }
    val localSecurityStore = remember(appContext) { LocalSecurityStore(appContext) }
    val cipher = remember { AndroidKeystoreFieldCipher() }
    val connectivityMonitor = remember(appContext) { AndroidConnectivityMonitor(appContext) }
    val firestore = remember(appContext) {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val cloudGateway = remember(firestore, auth) { FirestoreCloudGateway(firestore, auth) }
    val repository = remember(localDb, cloudGateway, cipher, localSecurityStore, sessionStore, connectivityMonitor) {
        EmberRepository(
            localDb = localDb,
            cloudGateway = cloudGateway,
            cipher = cipher,
            localSecurityStore = localSecurityStore,
            sessionStore = sessionStore,
            connectivityMonitor = connectivityMonitor
        )
    }
    val migrationEngine = remember(localDb, cloudGateway, cipher, localSecurityStore, sessionStore) {
        EmberMigrationEngine(
            db = localDb,
            cloudGateway = cloudGateway,
            cipher = cipher,
            localSecurityStore = localSecurityStore,
            sessionStore = sessionStore
        )
    }

    var currentUser by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val persistedSessionMode by sessionStore.sessionMode.collectAsStateWithLifecycle(initialValue = null)
    val migrationState by migrationEngine.uiState.collectAsStateWithLifecycle()

    var hasGuestDataForAuth by remember { mutableStateOf(false) }
    var migrationCheckCompleteForUid by remember { mutableStateOf<String?>(null) }
    var suppressAutoSignIn by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser?.uid, persistedSessionMode) {
        val user = currentUser
        if (user == null) {
            migrationCheckCompleteForUid = null
            hasGuestDataForAuth = migrationEngine.hasUnmigratedGuestData()
        } else {
            val uid = user.uid
            if (migrationCheckCompleteForUid != uid) {
                migrationEngine.dismiss()
                val needsMigration = migrationEngine.getResumableMigration(uid) != null ||
                    migrationEngine.hasUnmigratedGuestData()
                if (needsMigration) {
                    migrationEngine.beginInspection(uid, user.email.orEmpty())
                } else {
                    sessionStore.setGuestMode(false)
                }
                migrationCheckCompleteForUid = uid
            }
        }
    }

    val user = currentUser
    when {
        persistedSessionMode == null -> {
            EmberTheme {
                Box(modifier = Modifier.fillMaxSize().background(EmberColors.Background)) {
                    EmberLoadingState(message = "Opening EMBER...")
                }
            }
        }

        user != null -> {
            val uid = user.uid
            if (migrationCheckCompleteForUid != uid) {
                EmberTheme {
                    Box(modifier = Modifier.fillMaxSize().background(EmberColors.Background)) {
                        EmberLoadingState(message = "Checking account status...")
                    }
                }
            } else if (
                migrationState.phase != MigrationPhase.IDLE &&
                migrationState.phase != MigrationPhase.COMPLETED
            ) {
                EmberTheme {
                    GuestMigrationScreen(
                        state = migrationState,
                        onSelectStrategy = { migrationEngine.updateSelection(strategy = it) },
                        onToggleIncludeJournal = { migrationEngine.updateSelection(includePrivateJournal = it) },
                        onConfirmMigrate = {
                            scope.launch {
                                migrationEngine.executeMigration(
                                    targetUid = uid,
                                    strategy = migrationState.selectedStrategy,
                                    includePrivateJournal = migrationState.includePrivateJournal
                                )
                            }
                        },
                        onCancelStayGuest = {
                            scope.launch {
                                suppressAutoSignIn = true
                                migrationEngine.dismiss()
                                sessionStore.setGuestMode(true)
                                signOutUser(credentialManager, scope) {
                                    currentUser = auth.currentUser
                                }
                            }
                        }
                    )
                }
            } else {
                val defaultName = user.displayName?.split(" ")?.firstOrNull().orEmpty()
                key(uid) {
                    EmberSessionShell(
                        ownerKey = uid,
                        initialDisplayName = defaultName,
                        repository = repository,
                        localSecurityStore = localSecurityStore,
                        onConnectGoogle = {},
                        onExitGuestToWelcome = {},
                        onSignOut = {
                            scope.launch {
                                suppressAutoSignIn = true
                                sessionStore.setGuestMode(false)
                                signOutUser(credentialManager, scope) {
                                    currentUser = auth.currentUser
                                }
                            }
                        }
                    )
                }
            }
        }

        persistedSessionMode == PersistedSessionMode.GUEST -> {
            key(GUEST_OWNER_KEY) {
                EmberSessionShell(
                    ownerKey = GUEST_OWNER_KEY,
                    initialDisplayName = "",
                    repository = repository,
                    localSecurityStore = localSecurityStore,
                    onConnectGoogle = { onError ->
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                currentUser = auth.currentUser
                            },
                            onAuthError = onError,
                            scope = scope
                        )
                    },
                    onExitGuestToWelcome = {
                        scope.launch {
                            suppressAutoSignIn = true
                            sessionStore.setGuestMode(false)
                        }
                    },
                    onSignOut = {
                        scope.launch {
                            suppressAutoSignIn = true
                            sessionStore.setGuestMode(false)
                        }
                    }
                )
            }
        }

        else -> {
            EmberTheme {
                AuthScreen(
                    onAuthSuccess = { currentUser = auth.currentUser },
                    onContinueAsGuest = {
                        scope.launch { sessionStore.setGuestMode(true) }
                    },
                    hasExistingGuestData = hasGuestDataForAuth,
                    attemptSilentSignIn = !suppressAutoSignIn && !hasGuestDataForAuth
                )
            }
        }
    }
}

@Composable
private fun EmberSessionShell(
    ownerKey: String,
    initialDisplayName: String,
    repository: EmberRepository,
    localSecurityStore: LocalSecurityStore,
    onConnectGoogle: (onError: (String) -> Unit) -> Unit,
    onExitGuestToWelcome: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: EmberViewModel = viewModel(
        key = ownerKey,
        factory = viewModelFactory {
            initializer {
                EmberViewModel(
                    repository = repository,
                    localSecurityStore = localSecurityStore,
                    currentOwnerKey = ownerKey,
                    initialDisplayName = initialDisplayName
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hasLocalPin by viewModel.hasLocalPin.collectAsStateWithLifecycle()
    val canUseDeviceAuth = remember(context) { DeviceAuthHelper.canUseDeviceAuthentication(context) }
    val nowMs by viewModel.nowMillis.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()

    val reducedMotion = (uiState as? UiState.Success)?.data?.profile?.reducedMotion ?: false

    EmberTheme(reducedMotion = reducedMotion) {
        when (val state = uiState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize().background(EmberColors.Background)) {
                    EmberLoadingState(
                        message = if (ownerKey == GUEST_OWNER_KEY) {
                            "Preparing your device sanctuary..."
                        } else {
                            "Syncing your sanctuary..."
                        }
                    )
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize().background(EmberColors.Background)) {
                    EmberErrorState(
                        message = state.message,
                        onRetry = null
                    )
                }
            }
            is UiState.Success -> {
                val data = state.data
                val streakDays = EmberViewModel.computeStreak(data.profile.streakStartedAtMs, nowMs).days
                LaunchedEffect(streakDays) {
                    if (streakDays >= 1L) {
                        viewModel.syncStreakAchievements(streakDays, data.profile.unlockedAchievementIds)
                    }
                }

                if (!data.profile.onboardingCompleted) {
                    OnboardingScreen(
                        initialDisplayName = data.profile.displayName.ifBlank { initialDisplayName },
                        isSaving = isMutating,
                        onComplete = { startNow, name ->
                            viewModel.completeOnboarding(startNow, name, data.profile.streakStartedAtMs)
                        }
                    )
                } else {
                    MainEmberNavigator(
                        data = data,
                        nowMs = nowMs,
                        hasLocalPin = hasLocalPin,
                        canUseDeviceAuth = canUseDeviceAuth,
                        actionMessage = actionMessage,
                        onClearMessage = { viewModel.clearMessage() },
                        viewModel = viewModel,
                        onConnectGoogle = onConnectGoogle,
                        onExitGuestToWelcome = onExitGuestToWelcome,
                        onSignOut = {
                            viewModel.stopSync()
                            onSignOut()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MainEmberNavigator(
    data: EmberDashboardData,
    nowMs: Long,
    hasLocalPin: Boolean,
    canUseDeviceAuth: Boolean,
    actionMessage: String?,
    onClearMessage: () -> Unit,
    viewModel: EmberViewModel,
    onConnectGoogle: (onError: (String) -> Unit) -> Unit,
    onExitGuestToWelcome: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var showResetDialog by remember { mutableStateOf(false) }
    var showPinForReset by remember { mutableStateOf(false) }
    var selectedAchievement by remember { mutableStateOf<AchievementSpec?>(null) }
    var pendingCompletion by remember { mutableStateOf<Triple<SupportExerciseType, Long, Long>?>(null) }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            snackbarHostState.showSnackbar(actionMessage)
            onClearMessage()
        }
    }

    val isImmersiveUrgeRoute = currentRoute == "urge_support" || currentRoute?.startsWith("support_exercise/") == true
    val isPrimaryTab = EmberTab.entries.any { it.route == currentRoute }

    val topBarTitle = when {
        currentRoute == EmberTab.TODAY.route -> "Today"
        currentRoute == EmberTab.JOURNEY.route -> "Journey"
        currentRoute == EmberTab.PROTECT.route -> "Protect"
        currentRoute == EmberTab.JOURNAL.route -> "Journal"
        currentRoute == EmberTab.INSIGHTS.route -> "Insights"
        currentRoute == "meditation" -> "Meditation"
        currentRoute == "lessons" -> "Lessons"
        currentRoute == "challenges" -> "Challenges"
        currentRoute == "settings" -> "Settings"
        currentRoute == "ai_mentor" -> "AI Mentor"
        currentRoute == "community" -> "Community"
        else -> "EMBER"
    }

    fun triggerConnectGoogle() {
        onConnectGoogle { err ->
            scope.launch { snackbarHostState.showSnackbar(err) }
        }
    }

    fun requestResetFlow() {
        val hasActiveLock = LockPolicy.hasActiveLock(
            inAppSettingsLock = data.profile.inAppSettingsLock,
            biometricLockEnabled = data.profile.biometricLockEnabled,
            hasLocalPin = hasLocalPin,
            canUseDeviceAuth = canUseDeviceAuth
        )
        if (!hasActiveLock) {
            showResetDialog = true
            return
        }
        if (LockPolicy.shouldUseDeviceCredentialFirst(data.profile.biometricLockEnabled, canUseDeviceAuth)) {
            DeviceAuthHelper.authenticateWithDeviceCredential(
                context = context,
                title = "Verify EMBER Safeguard",
                subtitle = "Confirm your device lock before resetting your streak.",
                onSuccess = { showResetDialog = true },
                onFallbackToPin = {
                    if (hasLocalPin) {
                        showPinForReset = true
                    } else {
                        scope.launch { snackbarHostState.showSnackbar("Device lock unavailable.") }
                    }
                },
                onError = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            )
        } else if (hasLocalPin) {
            showPinForReset = true
        } else {
            showResetDialog = true
        }
    }

    fun navigateTopTab(tab: EmberTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isImmersiveUrgeRoute,
        drawerContent = {
            EmberNavigationDrawerSheet(
                currentRoute = currentRoute,
                userDisplayName = data.profile.displayName,
                isGuest = data.isGuest,
                onNavigate = { route ->
                    scope.launch { drawerState.close() }
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                },
                onConnectGoogle = {
                    scope.launch { drawerState.close() }
                    triggerConnectGoogle()
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    onSignOut()
                }
            )
        }
    ) {
        Scaffold(
            containerColor = EmberColors.Background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (!isImmersiveUrgeRoute) {
                    EmberTopAppBar(
                        title = topBarTitle,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onUrgeSupportClick = {
                            navController.navigate("urge_support") { launchSingleTop = true }
                        },
                        onSettingsClick = {
                            navController.navigate("settings") { launchSingleTop = true }
                        }
                    )
                }
            },
            bottomBar = {
                if (!isImmersiveUrgeRoute && isPrimaryTab) {
                    EmberBottomBar(
                        currentRoute = currentRoute,
                        onSelectTab = { navigateTopTab(it) }
                    )
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = EmberTab.TODAY.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(EmberTab.TODAY.route) {
                    TodayScreen(
                        data = data,
                        nowMs = nowMs,
                        onStartStreak = { viewModel.startStreak() },
                        onRequestResetStreak = { requestResetFlow() },
                        onOpenUrgeSupport = {
                            navController.navigate("urge_support") { launchSingleTop = true }
                        },
                        onToggleHabit = { habitType, currentDay ->
                            viewModel.toggleHabit(
                                dateKey = EmberViewModel.todayDateKey(nowMs),
                                habitType = habitType,
                                currentDay = currentDay,
                                unlockedIds = data.profile.unlockedAchievementIds
                            )
                        },
                        onOpenJournal = { navigateTopTab(EmberTab.JOURNAL) }
                    )
                }

                composable(EmberTab.JOURNEY.route) {
                    JourneyScreen(
                        data = data,
                        nowMs = nowMs,
                        onSelectAchievement = { selectedAchievement = it }
                    )
                }

                composable(EmberTab.PROTECT.route) {
                    ProtectScreen(
                        data = data,
                        nowMs = nowMs,
                        hasLocalPin = hasLocalPin,
                        canUseDeviceAuth = canUseDeviceAuth,
                        onUpdateProtectMode = { viewModel.updateProtectSettings(protectMode = it) },
                        onToggleSettingsLock = { viewModel.updateProtectSettings(inAppSettingsLock = it) },
                        onToggleBiometricLock = { viewModel.updateProtectSettings(biometricLockEnabled = it) },
                        onSavePin = { pin -> viewModel.saveLocalPin(pin) },
                        onClearPin = { viewModel.clearLocalPin() },
                        onVerifyLocalPin = { pin -> viewModel.verifyLocalPin(pin) },
                        onUpdateWebsiteStatus = { viewModel.updateProtectSettings(websiteStatus = it) },
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                    )
                }

                composable(EmberTab.JOURNAL.route) {
                    JournalScreen(
                        data = data,
                        onSaveEntry = { existingId, section, title, body, mood, dateKey, timeLabel, reminderMin, onSaved ->
                            viewModel.saveJournalEntry(
                                existingId = existingId,
                                section = section,
                                title = title,
                                body = body,
                                mood = mood,
                                scheduledDateKey = dateKey,
                                dueTimeLabel = timeLabel,
                                reminderMinutesBefore = reminderMin,
                                unlockedIds = data.profile.unlockedAchievementIds,
                                onSaved = onSaved
                            )
                        },
                        onToggleTask = { id, completed -> viewModel.toggleTaskCompletion(id, completed) },
                        onDeleteEntry = { id -> viewModel.deleteJournalEntry(id) }
                    )
                }

                composable(EmberTab.INSIGHTS.route) {
                    InsightsScreen(data = data, nowMs = nowMs)
                }

                composable("urge_support") {
                    UrgeSupportScreen(
                        onBack = { navController.popBackStack() },
                        onSelectExercise = { type ->
                            navController.navigate("support_exercise/${type.name}") {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable("support_exercise/{type}") { entry ->
                    val raw = entry.arguments?.getString("type")
                    val type = safeEnumValueOf(raw, SupportExerciseType.PACED_BREATHING)
                    SupportExerciseSessionScreen(
                        exerciseType = type,
                        onBack = { navController.popBackStack() },
                        onFinished = { durationSec, score ->
                            pendingCompletion = Triple(type, durationSec, score)
                        }
                    )
                }

                composable("meditation") {
                    MeditationScreen(
                        data = data,
                        onBack = { navController.popBackStack() },
                        onCompleteMeditation = { id, durationSec ->
                            viewModel.completeMeditation(
                                meditationId = id,
                                durationSeconds = durationSec,
                                currentIds = data.profile.completedMeditationIds,
                                unlockedIds = data.profile.unlockedAchievementIds
                            )
                        }
                    )
                }

                composable("lessons") {
                    LessonsScreen(
                        data = data,
                        onBack = { navController.popBackStack() },
                        onCompleteLesson = { id ->
                            viewModel.completeLesson(id, data.profile.completedLessonIds)
                        }
                    )
                }

                composable("challenges") {
                    ChallengesScreen(
                        data = data,
                        onBack = { navController.popBackStack() },
                        onCreateChallenge = { title, desc, days, onSaved ->
                            viewModel.createChallenge(title, desc, days, onSaved)
                        },
                        onIncrementDay = { ch -> viewModel.incrementChallengeDay(ch) }
                    )
                }

                composable("settings") {
                    SettingsScreen(
                        data = data,
                        onBack = { navController.popBackStack() },
                        onUpdatePreferences = { name, reduced ->
                            viewModel.updatePreferences(name, reduced)
                        },
                        onRequestResetStreak = { requestResetFlow() },
                        onConnectGoogle = { triggerConnectGoogle() },
                        onExitGuestToWelcome = onExitGuestToWelcome,
                        onSyncNow = { viewModel.syncNow() },
                        onToggleJournalCloudSync = { viewModel.setCloudJournalSyncConsent(it) },
                        onDeleteLocalData = {
                            viewModel.deleteLocalData {
                                if (!data.isGuest) {
                                    onSignOut()
                                }
                            }
                        },
                        onDeleteAccountAndCloudData = {
                            viewModel.deleteAccountAndLocalData {
                                onSignOut()
                            }
                        },
                        onSignOut = onSignOut
                    )
                }

                composable("ai_mentor") {
                    UnavailableModuleScreen(
                        isAiMentor = true,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("community") {
                    UnavailableModuleScreen(
                        isAiMentor = false,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

    if (showPinForReset) {
        VerifyPinDialog(
            onVerifyPin = { pin -> viewModel.verifyLocalPin(pin) },
            onDismiss = { showPinForReset = false },
            onVerified = {
                showPinForReset = false
                showResetDialog = true
            }
        )
    }

    if (showResetDialog) {
        ResetConfirmationDialog(
            onDismiss = { showResetDialog = false },
            onConfirmReset = { note, restartNow ->
                showResetDialog = false
                viewModel.resetStreak(note, restartNow)
            }
        )
    }

    val achievement = selectedAchievement
    if (achievement != null) {
        AchievementDetailDialog(
            spec = achievement,
            isUnlocked = data.profile.unlockedAchievementIds.contains(achievement.id),
            onDismiss = { selectedAchievement = null }
        )
    }

    val completion = pendingCompletion
    if (completion != null) {
        val (type, durSec, score) = completion
        SupportCompletionDialog(
            exerciseType = type,
            durationSeconds = durSec,
            score = score,
            onDismiss = {
                pendingCompletion = null
                navController.popBackStack()
            },
            onSave = { before, after, note ->
                viewModel.logSupportSession(
                    exerciseType = type,
                    durationSeconds = durSec,
                    score = score,
                    urgeBefore = before,
                    urgeAfter = after,
                    outcomeNote = note,
                    unlockedIds = data.profile.unlockedAchievementIds,
                    onSaved = {
                        pendingCompletion = null
                        navController.popBackStack()
                    }
                )
            }
        )
    }
}
