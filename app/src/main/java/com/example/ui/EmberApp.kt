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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.firebase.EmberRepository
import com.example.data.journal.JournalReminderNotifier
import com.example.data.journal.WorkManagerJournalReminderScheduler
import com.example.data.local.AndroidConnectivityMonitor
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.model.AchievementSpec
import com.example.data.model.SupportExerciseType
import com.example.data.model.UiState
import com.example.data.model.safeEnumValueOf
import com.example.data.security.AndroidKeystoreFieldCipher
import com.example.data.security.AppSessionStore
import com.example.data.security.DeviceAuthCapability
import com.example.data.security.DeviceAuthHelper
import com.example.data.security.LocalSecurityStore
import com.example.data.security.LockPolicy
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.ui.components.EmberErrorState
import com.example.ui.components.EmberNavigationDrawerSheet
import com.example.ui.components.EmberTab
import com.example.ui.components.EmberTopAppBar
import com.example.ui.components.WillguardFloatingBottomBar
import com.example.ui.components.WillguardHomeTopBar
import com.example.ui.components.WillguardSplashScreen
import com.example.ui.screens.AchievementDetailDialog
import com.example.ui.screens.ChallengesScreen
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
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.TodayAtmosphereBackground
import com.example.ui.theme.WillguardBottomFadeMask
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.commitment.AndroidProtectionNotifier
import com.example.data.commitment.CommitmentProtectionRepository
import com.example.data.commitment.ProtectionSettingsIntents
import com.example.data.commitment.ProtectionWorkScheduler
import com.example.data.accountability.AccountabilityNotifier
import com.example.data.accountability.AccountabilityRepository
import com.example.data.dns.KeywordShieldNotifier
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.ProtectedFeature
import com.example.data.model.ProtectionPermissionType
import com.example.ui.screens.AccountabilityScreen
import com.example.ui.screens.CommitmentCompletionScreen
import com.example.ui.screens.CommitmentDashboardScreen
import com.example.ui.screens.CommitmentSetupScreen
import com.example.ui.screens.DnsProtectionScreen
import com.example.ui.screens.EmergencyRecoveryDialog
import com.example.ui.screens.FriendApprovalRequestDialog
import com.example.ui.screens.MyselfChallengeDialog
import com.example.ui.screens.TimeDelayRequestDialog
import com.example.data.backup.BackupFormatConstants
import com.example.data.backup.BackupMetadataStore
import com.example.data.backup.LocalBackupManager
import com.example.data.onboarding.OnboardingPreferencesStore
import com.example.data.study.AndroidStudyClock
import com.example.data.study.StudyPreferencesStore
import com.example.data.study.StudyRepository
import com.example.data.study.StudyTimerNotifier
import com.example.data.study.WorkManagerStudyTimerScheduler
import com.example.ui.screens.BackupDialogsHost
import com.example.ui.screens.FlipClockScreen
import com.example.ui.screens.StudyModeScreen
import com.example.ui.viewmodel.AccountabilityViewModel
import com.example.ui.viewmodel.BackupViewModel
import com.example.ui.viewmodel.CommitmentViewModel
import com.example.ui.viewmodel.DnsProtectionViewModel
import com.example.ui.viewmodel.StudyModeViewModel
import kotlinx.coroutines.launch

@Composable
fun EmberAppRoot(
    pendingOpenRoute: String? = null,
    onPendingOpenRouteConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext

    val localDb = remember(appContext) { EmberDatabase.getInstance(appContext) }
    val sessionStore = remember(appContext) { AppSessionStore(appContext) }
    val localSecurityStore = remember(appContext) { LocalSecurityStore(appContext) }
    val onboardingStore = remember(appContext) { OnboardingPreferencesStore(appContext) }
    val cipher = remember { AndroidKeystoreFieldCipher() }
    val connectivityMonitor = remember(appContext) { AndroidConnectivityMonitor(appContext) }
    val reminderScheduler = remember(appContext) { WorkManagerJournalReminderScheduler(appContext) }
    val repository = remember(localDb, cipher, localSecurityStore, sessionStore, connectivityMonitor, reminderScheduler) {
        EmberRepository(
            localDb = localDb,
            cipher = cipher,
            localSecurityStore = localSecurityStore,
            sessionStore = sessionStore,
            connectivityMonitor = connectivityMonitor,
            reminderScheduler = reminderScheduler
        )
    }

    DisposableEffect(repository) {
        onDispose { repository.close() }
    }

    // Launch directly into the local-first device sanctuary under GUEST_OWNER_KEY so
    // all existing Room data stored on device is immediately preserved and accessible
    // with zero login screen, account gate, or network requirement.
    key(GUEST_OWNER_KEY) {
        EmberSessionShell(
            ownerKey = GUEST_OWNER_KEY,
            initialDisplayName = "",
            repository = repository,
            localSecurityStore = localSecurityStore,
            onboardingStore = onboardingStore,
            pendingOpenRoute = pendingOpenRoute,
            onPendingOpenRouteConsumed = onPendingOpenRouteConsumed
        )
    }
}

@Composable
private fun EmberSessionShell(
    ownerKey: String,
    initialDisplayName: String,
    repository: EmberRepository,
    localSecurityStore: LocalSecurityStore,
    onboardingStore: OnboardingPreferencesStore,
    pendingOpenRoute: String? = null,
    onPendingOpenRouteConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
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
    val onboardingPrefs by onboardingStore.preferences.collectAsStateWithLifecycle(initialValue = null)
    val dnsConfigEntity by remember(appContext) {
        EmberDatabase.getInstance(appContext).dnsProtectionConfigDao().observeConfig()
    }.collectAsStateWithLifecycle(initialValue = null)
    var showOnboardingRevisit by rememberSaveable { mutableStateOf(false) }

    val hasLocalPin by viewModel.hasLocalPin.collectAsStateWithLifecycle()
    var deviceAuthCapability by remember(context) { mutableStateOf(DeviceAuthHelper.probeCapability(context)) }
    val canUseDeviceAuth = deviceAuthCapability.canAuthenticate
    val nowMs by viewModel.nowMillis.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()

    val reducedMotion = (uiState as? UiState.Success)?.data?.profile?.reducedMotion ?: false

    EmberTheme(darkTheme = true, reducedMotion = reducedMotion) {
        when (val state = uiState) {
            is UiState.Loading -> {
                WillguardSplashScreen(statusMessage = "Opening WILLGUARD...")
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
                val prefs = onboardingPrefs
                if (prefs == null) {
                    WillguardSplashScreen(statusMessage = "Opening WILLGUARD...")
                } else {
                    val data = state.data
                    val streakDays = EmberViewModel.computeStreak(data.profile.streakStartedAtMs, nowMs).days
                    LaunchedEffect(streakDays) {
                        if (streakDays >= 1L) {
                            viewModel.syncStreakAchievements(streakDays, data.profile.unlockedAchievementIds)
                        }
                    }

                    val isFirstRunPending = !data.profile.onboardingCompleted && !prefs.completed
                    val isRevisitMode = showOnboardingRevisit && !isFirstRunPending

                    if (isFirstRunPending || showOnboardingRevisit) {
                        OnboardingScreen(
                            initialIntention = prefs.personalIntention,
                            initialStartingFocus = prefs.startingFocus,
                            initialStep = if (isRevisitMode) 0 else prefs.currentStep,
                            isRevisit = isRevisitMode,
                            isSaving = isMutating,
                            reducedMotion = reducedMotion,
                            privateDnsConfirmedAtMs = dnsConfigEntity?.privateDnsConfirmedAtMs ?: 0L,
                            onStepChanged = { step ->
                                if (!isRevisitMode) {
                                    scope.launch { onboardingStore.saveCurrentStep(step) }
                                }
                            },
                            onSaveIntention = { intention, focus ->
                                scope.launch { onboardingStore.saveIntentionAndFocus(intention, focus) }
                            },
                            onPrivateDnsSetupOpened = {
                                scope.launch { onboardingStore.markPrivateDnsSetupOpened() }
                            },
                            onComplete = { skipped, intention, focus ->
                                if (isRevisitMode) {
                                    if (!skipped) {
                                        scope.launch {
                                            onboardingStore.saveIntentionAndFocus(intention, focus)
                                        }
                                    }
                                    showOnboardingRevisit = false
                                } else {
                                    scope.launch {
                                        onboardingStore.markCompleted(
                                            skipped = skipped,
                                            intention = if (skipped) null else intention,
                                            startingFocus = if (skipped) null else focus
                                        )
                                    }
                                    viewModel.completeOnboarding(
                                        startStreakNow = false,
                                        displayName = null,
                                        currentStreakStartedAtMs = data.profile.streakStartedAtMs
                                    )
                                }
                            },
                            onDismissRevisit = { showOnboardingRevisit = false }
                        )
                    } else {
                        MainEmberNavigator(
                            data = data,
                            nowMs = nowMs,
                            hasLocalPin = hasLocalPin,
                            canUseDeviceAuth = canUseDeviceAuth,
                            deviceAuthCapability = deviceAuthCapability,
                            onRefreshDeviceAuthCapability = {
                                deviceAuthCapability = DeviceAuthHelper.probeCapability(context)
                            },
                            actionMessage = actionMessage,
                            onClearMessage = { viewModel.clearMessage() },
                            viewModel = viewModel,
                            onboardingStore = onboardingStore,
                            onRevisitOnboarding = { showOnboardingRevisit = true },
                            pendingOpenRoute = pendingOpenRoute,
                            onPendingOpenRouteConsumed = onPendingOpenRouteConsumed
                        )
                    }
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
    deviceAuthCapability: DeviceAuthCapability,
    onRefreshDeviceAuthCapability: () -> Unit,
    actionMessage: String?,
    onClearMessage: () -> Unit,
    viewModel: EmberViewModel,
    onboardingStore: OnboardingPreferencesStore,
    onRevisitOnboarding: () -> Unit = {},
    pendingOpenRoute: String? = null,
    onPendingOpenRouteConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val commitmentRepository = remember(appContext) {
        CommitmentProtectionRepository.getInstance(appContext)
    }
    val commitmentViewModel: CommitmentViewModel = viewModel(
        key = "device_commitment",
        factory = viewModelFactory {
            initializer { CommitmentViewModel(commitmentRepository) }
        }
    )
    val commitmentSnapshot by commitmentViewModel.snapshot.collectAsStateWithLifecycle()
    val commitmentBusy by commitmentViewModel.isBusy.collectAsStateWithLifecycle()
    val commitmentMessage by commitmentViewModel.statusMessage.collectAsStateWithLifecycle()

    val dnsViewModel: DnsProtectionViewModel = viewModel(key = "device_dns_protection")
    val dnsDashboard by dnsViewModel.dashboard.collectAsStateWithLifecycle()
    val dnsMessage by dnsViewModel.message.collectAsStateWithLifecycle()

    val accountabilityKey = "acc_local"
    val accountabilityRepository = remember(appContext, accountabilityKey) {
        val db = EmberDatabase.getInstance(appContext)
        AccountabilityRepository(
            localStore = db,
            remoteGateway = null,
            accessibilityProbeProvider = { AccountabilityRepository.probeAccessibility(appContext) }
        )
    }
    val accountabilityViewModel: AccountabilityViewModel = viewModel(
        key = accountabilityKey,
        factory = viewModelFactory {
            initializer { AccountabilityViewModel(accountabilityRepository, appContext) }
        }
    )
    val accountabilityDashboard by accountabilityViewModel.dashboard.collectAsStateWithLifecycle()
    val accountabilityMessage by accountabilityViewModel.message.collectAsStateWithLifecycle()
    val activeChallenge by accountabilityViewModel.activeChallenge.collectAsStateWithLifecycle()

    val studyPreferencesStore = remember(appContext) { StudyPreferencesStore(appContext) }
    val studyClock = remember(appContext) { AndroidStudyClock(appContext) }
    val studyTimerScheduler = remember(appContext) { WorkManagerStudyTimerScheduler(appContext) }
    val studyRepository = remember(appContext, studyPreferencesStore, studyClock, studyTimerScheduler) {
        StudyRepository(
            database = EmberDatabase.getInstance(appContext),
            preferencesStore = studyPreferencesStore,
            clock = studyClock,
            timerScheduler = studyTimerScheduler
        )
    }
    val studyViewModel: StudyModeViewModel = viewModel(
        key = "study_mode",
        factory = viewModelFactory {
            initializer { StudyModeViewModel(studyRepository, studyClock) }
        }
    )
    val studyUiState by studyViewModel.uiState.collectAsStateWithLifecycle()
    val studyMessage by studyViewModel.message.collectAsStateWithLifecycle()

    val backupMetadataStore = remember(appContext) { BackupMetadataStore(appContext) }
    val localBackupManager = remember(appContext, backupMetadataStore, onboardingStore, studyPreferencesStore) {
        LocalBackupManager(
            database = EmberDatabase.getInstance(appContext),
            cipher = AndroidKeystoreFieldCipher(),
            localSecurityStore = LocalSecurityStore(appContext),
            sessionStore = AppSessionStore(appContext),
            backupMetadataStore = backupMetadataStore,
            onboardingStore = onboardingStore,
            studyPreferencesStore = studyPreferencesStore,
            onStopRuntimeServices = { LocalBackupManager.stopAndroidRuntimeServices(appContext) }
        )
    }
    val backupViewModel: BackupViewModel = viewModel(
        key = "local_backup",
        factory = viewModelFactory {
            initializer {
                BackupViewModel(
                    backupManager = localBackupManager,
                    metadataStore = backupMetadataStore,
                    ownerKey = GUEST_OWNER_KEY
                )
            }
        }
    )
    val lastBackupInfo by backupViewModel.lastBackupInfo.collectAsStateWithLifecycle()
    val backupDialogState by backupViewModel.dialogState.collectAsStateWithLifecycle()
    val appVersionName = remember(appContext) {
        runCatching {
            appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "1.0"
        }.getOrDefault("1.0")
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupFormatConstants.MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            backupViewModel.performExportToUri(
                context = appContext,
                uri = uri,
                appVersionName = appVersionName
            )
        } else {
            backupViewModel.clearPendingExportPassword()
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            backupViewModel.inspectSelectedBackupFile(appContext, uri)
        }
    }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            dnsViewModel.startLocalVpnAfterConsent()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("VPN permission declined. WILLGUARD Local VPN was not started.")
            }
        }
        dnsViewModel.refresh()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        commitmentViewModel.refreshPermissions(source = "notification_permission_result")
        if (!granted) {
            ProtectionSettingsIntents.openPermissionSettings(appContext, ProtectionPermissionType.NOTIFICATIONS)
        }
    }

    fun openPermissionRestore(type: ProtectionPermissionType) {
        if (type == ProtectionPermissionType.NOTIFICATIONS &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val opened = ProtectionSettingsIntents.openPermissionSettings(appContext, type)
            if (!opened) {
                scope.launch {
                    snackbarHostState.showSnackbar("Could not open Settings on this device.")
                }
            }
        }
    }

    // Schedule conservative periodic WorkManager checks once per session.
    LaunchedEffect(appContext) {
        AndroidProtectionNotifier.ensureChannel(appContext)
        StudyTimerNotifier.ensureChannel(appContext)
        try {
            ProtectionWorkScheduler.schedulePeriodic(appContext)
        } catch (_: RuntimeException) {
            // Keep UI functional even if WorkManager is unavailable in tests.
        }
        commitmentViewModel.refreshPermissions(source = "app_start")
    }

    // Re-check permissions & expiration on every ON_RESUME (no continuous timer required).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshDeviceAuthCapability()
                commitmentViewModel.refreshPermissions(source = "app_resume")
                dnsViewModel.refresh()
                accountabilityViewModel.refresh()
                studyViewModel.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingOpenRoute) {
        when (pendingOpenRoute) {
            AndroidProtectionNotifier.ROUTE_COMMITMENT_STATUS -> {
                navController.navigate("commitment_status") { launchSingleTop = true }
                onPendingOpenRouteConsumed()
            }
            KeywordShieldNotifier.ROUTE_DNS_PROTECTION -> {
                navController.navigate("dns_protection") { launchSingleTop = true }
                onPendingOpenRouteConsumed()
            }
            AccountabilityNotifier.ROUTE_ACCOUNTABILITY -> {
                navController.navigate("accountability") { launchSingleTop = true }
                onPendingOpenRouteConsumed()
            }
            JournalReminderNotifier.ROUTE_JOURNAL -> {
                navController.navigate(EmberTab.JOURNAL.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                onPendingOpenRouteConsumed()
            }
            StudyTimerNotifier.ROUTE_STUDY -> {
                navController.navigate(StudyTimerNotifier.ROUTE_STUDY) { launchSingleTop = true }
                onPendingOpenRouteConsumed()
            }
        }
    }

    LaunchedEffect(commitmentMessage) {
        if (commitmentMessage != null) {
            snackbarHostState.showSnackbar(commitmentMessage!!)
            commitmentViewModel.clearMessage()
        }
    }

    LaunchedEffect(dnsMessage) {
        if (dnsMessage != null) {
            snackbarHostState.showSnackbar(dnsMessage!!)
            dnsViewModel.clearMessage()
        }
    }

    LaunchedEffect(accountabilityMessage) {
        if (accountabilityMessage != null) {
            snackbarHostState.showSnackbar(accountabilityMessage!!)
            accountabilityViewModel.clearMessage()
        }
    }

    LaunchedEffect(studyMessage) {
        studyMessage?.let {
            snackbarHostState.showSnackbar(it)
            studyViewModel.clearMessage()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var showResetDialog by remember { mutableStateOf(false) }
    var showPinForReset by remember { mutableStateOf(false) }
    var selectedAchievement by remember { mutableStateOf<AchievementSpec?>(null) }
    var pendingCompletion by remember { mutableStateOf<Triple<SupportExerciseType, Long, Long>?>(null) }
    var pendingAccountabilityGate by remember { mutableStateOf<Pair<ProtectedFeature, () -> Unit>?>(null) }
    var showGlobalEmergencyRecovery by remember { mutableStateOf(false) }

    fun runAccountabilityGate(feature: ProtectedFeature, action: () -> Unit) {
        if (!accountabilityDashboard.config.isFeatureProtected(feature)) {
            action()
            return
        }
        when (accountabilityDashboard.config.mode) {
            AccountabilityMode.NONE -> action()
            AccountabilityMode.MYSELF -> {
                accountabilityViewModel.startNewChallenge()
                pendingAccountabilityGate = feature to action
            }
            AccountabilityMode.TIME_DELAY,
            AccountabilityMode.FRIEND -> {
                pendingAccountabilityGate = feature to action
            }
        }
    }

    LaunchedEffect(actionMessage) {
        if (actionMessage != null) {
            snackbarHostState.showSnackbar(actionMessage)
            onClearMessage()
        }
    }

    val isImmersiveUrgeRoute = currentRoute == "urge_support" || currentRoute?.startsWith("support_exercise/") == true
    val isFlipClockRoute = currentRoute == StudyTimerNotifier.ROUTE_STUDY_FLIP_CLOCK
    val usesStandaloneStudyChrome = currentRoute == StudyTimerNotifier.ROUTE_STUDY || isFlipClockRoute
    val hideGlobalChrome = isImmersiveUrgeRoute || usesStandaloneStudyChrome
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
        currentRoute == "commitment_setup" -> "Commitment Setup"
        currentRoute == "commitment_status" -> "Protection Status"
        currentRoute == "commitment_completion" -> "Commitment Complete"
        currentRoute == "dns_protection" -> "DNS Protection"
        currentRoute == "accountability" -> "Accountability"
        currentRoute == StudyTimerNotifier.ROUTE_STUDY -> "Study Mode"
        currentRoute == "ai_mentor" -> "AI Mentor"
        currentRoute == "community" -> "Community"
        else -> "WILLGUARD"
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
                title = "Verify WILLGUARD Safeguard",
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

    val isTodayRoute = currentRoute == EmberTab.TODAY.route || currentRoute == null
    val usesAtmosphericChrome = isPrimaryTab || currentRoute == null
    val todayScrollState = rememberScrollState()
    val isTodayScrolled by remember { derivedStateOf { todayScrollState.value > 80 } }

    val view = LocalView.current
    val isThemeDark = HarborSteelTheme.isDark
    SideEffect {
        if (isFlipClockRoute) return@SideEffect
        val activity = view.context as? Activity ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val useDarkBarIcons = !usesAtmosphericChrome && !isThemeDark
        controller.isAppearanceLightStatusBars = useDarkBarIcons
        controller.isAppearanceLightNavigationBars = useDarkBarIcons
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !hideGlobalChrome,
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
                onConnectGoogle = {},
                onSignOut = {}
            )
        }
    ) {
        val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val showPersistentBottomNav = !isImmersiveUrgeRoute && usesAtmosphericChrome
        val sharedBottomClearance = 104.dp + navBarBottomPadding

        val scaffoldContent: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    containerColor = if (usesAtmosphericChrome) Color.Transparent else EmberColors.Background,
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = if (showPersistentBottomNav) {
                                Modifier.padding(bottom = 96.dp + navBarBottomPadding)
                            } else {
                                Modifier
                            }
                        )
                    },
                    topBar = {
                        if (!hideGlobalChrome) {
                            if (isTodayRoute) {
                                WillguardHomeTopBar(
                                    isScrolled = isTodayScrolled,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onUrgeSupportClick = {
                                        navController.navigate("urge_support") { launchSingleTop = true }
                                    },
                                    onSettingsClick = {
                                        navController.navigate("settings") { launchSingleTop = true }
                                    }
                                )
                            } else {
                                EmberTopAppBar(
                                    title = topBarTitle,
                                    transparentBackdrop = usesAtmosphericChrome,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onUrgeSupportClick = {
                                        navController.navigate("urge_support") { launchSingleTop = true }
                                    },
                                    onSettingsClick = {
                                        navController.navigate("settings") { launchSingleTop = true }
                                    }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = EmberTab.TODAY.route,
                        modifier = when {
                            showPersistentBottomNav -> Modifier.padding(top = innerPadding.calculateTopPadding())
                            usesStandaloneStudyChrome -> Modifier
                            else -> Modifier.padding(innerPadding)
                        }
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
                                studySummaryText = studyUiState.todaySummary.subtitleText,
                                onOpenStudyMode = {
                                    navController.navigate(StudyTimerNotifier.ROUTE_STUDY) { launchSingleTop = true }
                                },
                                onToggleHabit = { habitType, currentDay ->
                                    viewModel.toggleHabit(
                                        dateKey = EmberViewModel.todayDateKey(nowMs),
                                        habitType = habitType,
                                        currentDay = currentDay,
                                        unlockedIds = data.profile.unlockedAchievementIds
                                    )
                                },
                                onOpenJournal = { navigateTopTab(EmberTab.JOURNAL) },
                                onOpenProtect = { navigateTopTab(EmberTab.PROTECT) },
                                commitmentSnapshot = commitmentSnapshot,
                                onOpenCommitmentStatus = {
                                    navController.navigate("commitment_status") { launchSingleTop = true }
                                },
                                onOpenCommitmentCompletion = {
                                    navController.navigate("commitment_completion") { launchSingleTop = true }
                                },
                                onRestorePermission = { type -> openPermissionRestore(type) },
                                scrollState = todayScrollState,
                                topContentPadding = 6.dp,
                                bottomContentPadding = sharedBottomClearance,
                                drawStandaloneBackground = false
                            )
                        }

                composable(EmberTab.JOURNEY.route) {
                    JourneyScreen(
                        data = data,
                        nowMs = nowMs,
                        onSelectAchievement = { selectedAchievement = it },
                        onToggleHabit = { dateKey, habitType, currentDay ->
                            viewModel.toggleHabit(
                                dateKey = dateKey,
                                habitType = habitType,
                                currentDay = currentDay,
                                unlockedIds = data.profile.unlockedAchievementIds
                            )
                        },
                        commitmentSnapshot = commitmentSnapshot,
                        onOpenCommitmentStatus = {
                            navController.navigate("commitment_status") { launchSingleTop = true }
                        },
                        bottomContentPadding = sharedBottomClearance,
                        drawStandaloneBackground = false
                    )
                }

                composable(EmberTab.PROTECT.route) {
                    ProtectScreen(
                        data = data,
                        nowMs = nowMs,
                        hasLocalPin = hasLocalPin,
                        canUseDeviceAuth = canUseDeviceAuth,
                        deviceAuthCapability = deviceAuthCapability,
                        onUpdateProtectMode = { targetMode ->
                            val isDowngrade = targetMode.ordinal < data.profile.protectModeEnum.ordinal
                            if (isDowngrade) {
                                runAccountabilityGate(ProtectedFeature.PROTECT_MODE) {
                                    viewModel.updateProtectSettings(protectMode = targetMode)
                                }
                            } else {
                                viewModel.updateProtectSettings(protectMode = targetMode)
                            }
                        },
                        onToggleSettingsLock = { viewModel.updateProtectSettings(inAppSettingsLock = it) },
                        onToggleBiometricLock = { viewModel.updateProtectSettings(biometricLockEnabled = it) },
                        onSavePin = { pin -> viewModel.saveLocalPin(pin) },
                        onClearPin = { viewModel.clearLocalPin() },
                        onVerifyLocalPin = { pin -> viewModel.verifyLocalPin(pin) },
                        onUpdateWebsiteStatus = { viewModel.updateProtectSettings(websiteStatus = it) },
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        commitmentSnapshot = commitmentSnapshot,
                        onOpenCommitmentSetup = {
                            navController.navigate("commitment_setup") { launchSingleTop = true }
                        },
                        onOpenCommitmentStatus = {
                            navController.navigate("commitment_status") { launchSingleTop = true }
                        },
                        onRestorePermission = { type -> openPermissionRestore(type) },
                        onOpenUrgeSupport = {
                            navController.navigate("urge_support") { launchSingleTop = true }
                        },
                        onOpenMeditation = {
                            navController.navigate("meditation") { launchSingleTop = true }
                        },
                        dnsDashboard = dnsDashboard,
                        onOpenDnsProtection = {
                            navController.navigate("dns_protection") { launchSingleTop = true }
                        },
                        accountabilityDashboard = accountabilityDashboard,
                        onOpenAccountability = {
                            navController.navigate("accountability") { launchSingleTop = true }
                        },
                        bottomContentPadding = sharedBottomClearance,
                        drawStandaloneBackground = false
                    )
                }

                composable("accountability") {
                    AccountabilityScreen(
                        dashboard = accountabilityDashboard,
                        isGuest = data.isGuest,
                        userDisplayName = data.profile.displayName,
                        activeChallenge = activeChallenge,
                        onBack = { navController.popBackStack() },
                        onConnectGoogle = {},
                        onSelectMode = { accountabilityViewModel.setMode(it) },
                        onToggleProtectedFeature = { feature, enabled ->
                            accountabilityViewModel.toggleProtectedFeature(feature, enabled)
                        },
                        onUpdateMyselfSettings = { len, sec, attempts ->
                            accountabilityViewModel.updateMyselfSettings(len, sec, attempts)
                        },
                        onStartNewChallenge = { accountabilityViewModel.startNewChallenge() },
                        onSubmitChallenge = { input -> accountabilityViewModel.submitChallengeAttempt(input) },
                        onClearChallenge = { accountabilityViewModel.clearChallenge() },
                        onCreateTimeDelayRequest = { feature, reason, isEmergency ->
                            accountabilityViewModel.createTimeDelayRequest(feature, reason, isEmergency)
                        },
                        onCancelTimeDelayRequest = { reqId ->
                            accountabilityViewModel.cancelTimeDelayRequest(reqId)
                        },
                        onConfirmTimeDelayRequest = { reqId, onConfirmed ->
                            accountabilityViewModel.confirmTimeDelayRequest(reqId) { feature, isEmergency ->
                                onConfirmed(feature, isEmergency)
                                when {
                                    isEmergency -> accountabilityViewModel.setMode(AccountabilityMode.NONE)
                                    feature == ProtectedFeature.COMMITMENT_PROTECTION ->
                                        commitmentViewModel.endCommitmentEarly {}
                                    feature == ProtectedFeature.PROTECT_MODE ->
                                        viewModel.updateProtectSettings(protectMode = com.example.data.model.ProtectMode.OFF)
                                    feature == ProtectedFeature.DNS_PROTECTION -> {
                                        dnsViewModel.stopLocalVpn()
                                        dnsViewModel.setKeywordShieldEnabled(false, false)
                                    }
                                }
                            }
                        },
                        onSetBlockTelegramSearch = { enabled, disclosure ->
                            accountabilityViewModel.setBlockTelegramSearch(enabled, disclosure)
                        },
                        onCreatePartnerInvite = { ownerName ->
                            accountabilityViewModel.createPartnerInvite(ownerName)
                        },
                        onAcceptPartnerInvite = { token, partnerName ->
                            accountabilityViewModel.acceptPartnerInvite(token, partnerName)
                        },
                        onRevokePartnerLink = { linkId ->
                            accountabilityViewModel.revokePartnerLink(linkId)
                        },
                        onRequestFriendApproval = { ownerName, feature, reason ->
                            accountabilityViewModel.requestFriendApproval(ownerName, feature, reason)
                        },
                        onDecideIncomingRequest = { req, approve ->
                            accountabilityViewModel.decideIncomingRequest(req, approve)
                        },
                        onCancelOutgoingFriendRequest = { reqId ->
                            accountabilityViewModel.cancelOutgoingFriendRequest(reqId)
                        },
                        onMarkFriendRequestExpired = { reqId ->
                            accountabilityViewModel.markFriendRequestExpired(reqId)
                        },
                        onConsumeApprovedFriendRequest = { req, onAllowed ->
                            accountabilityViewModel.consumeApprovedFriendRequest(req, onAllowed)
                        },
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                    )
                }

                composable("dns_protection") {
                    DnsProtectionScreen(
                        dashboard = dnsDashboard,
                        onBack = { navController.popBackStack() },
                        onSelectMethod = { method ->
                            val isStoppingActiveVpn =
                                dnsDashboard.config.method == com.example.data.model.DnsProtectionMethod.EMBER_LOCAL_VPN &&
                                    method != com.example.data.model.DnsProtectionMethod.EMBER_LOCAL_VPN &&
                                    (dnsDashboard.vpnRuntime.phase == com.example.data.model.VpnRuntimePhase.RUNNING ||
                                        dnsDashboard.vpnRuntime.phase == com.example.data.model.VpnRuntimePhase.STARTING)
                            if (isStoppingActiveVpn) {
                                runAccountabilityGate(ProtectedFeature.DNS_PROTECTION) {
                                    dnsViewModel.selectMethod(method)
                                }
                            } else {
                                dnsViewModel.selectMethod(method)
                            }
                        },
                        onConfirmPrivateDns = { dnsViewModel.confirmPrivateDnsSetup(it) },
                        onSelectVerifiedPreset = { dnsViewModel.selectVerifiedPreset(it) },
                        onSaveCustomProvider = { name, hostname ->
                            dnsViewModel.saveCustomDnsProvider(
                                name = name,
                                hostname = hostname,
                                onError = { err -> scope.launch { snackbarHostState.showSnackbar(err) } },
                                onSaved = {}
                            )
                        },
                        onConfirmCustomDns = { dnsViewModel.confirmCustomDnsSetup(it) },
                        onRequestStartLocalVpn = {
                            val prepareIntent = dnsViewModel.prepareVpnIntent()
                            if (prepareIntent != null) {
                                vpnPrepareLauncher.launch(prepareIntent)
                            } else {
                                dnsViewModel.startLocalVpnAfterConsent()
                            }
                        },
                        onStopLocalVpn = {
                            runAccountabilityGate(ProtectedFeature.DNS_PROTECTION) {
                                dnsViewModel.stopLocalVpn()
                            }
                        },
                        onSaveUpstream = { ipv4, ipv6 ->
                            dnsViewModel.updateVpnUpstream(
                                ipv4 = ipv4,
                                ipv6 = ipv6,
                                onError = { err -> scope.launch { snackbarHostState.showSnackbar(err) } },
                                onSaved = {}
                            )
                        },
                        onToggleBuiltInCategory = { category, enabled ->
                            when (category) {
                                com.example.data.model.BuiltInDomainCategory.ADULT_CONTENT ->
                                    dnsViewModel.setBuiltInCategory(adult = enabled)
                                com.example.data.model.BuiltInDomainCategory.GAMBLING ->
                                    dnsViewModel.setBuiltInCategory(gambling = enabled)
                                com.example.data.model.BuiltInDomainCategory.MALWARE_PHISHING ->
                                    dnsViewModel.setBuiltInCategory(malware = enabled)
                            }
                        },
                        onAddCustomDnsRule = { domain, ruleType ->
                            dnsViewModel.addCustomDnsRule(
                                domain = domain,
                                ruleType = ruleType,
                                note = "",
                                onError = { err -> scope.launch { snackbarHostState.showSnackbar(err) } },
                                onSaved = {}
                            )
                        },
                        onToggleCustomDnsRule = { id, enabled ->
                            dnsViewModel.toggleCustomDnsRule(id, enabled)
                        },
                        onDeleteCustomDnsRule = { id ->
                            dnsViewModel.deleteCustomDnsRule(id)
                        },
                        onSetKeywordShieldEnabled = { enabled, disclosureAccepted ->
                            if (!enabled) {
                                runAccountabilityGate(ProtectedFeature.DNS_PROTECTION) {
                                    dnsViewModel.setKeywordShieldEnabled(false, disclosureAccepted)
                                }
                            } else {
                                dnsViewModel.setKeywordShieldEnabled(true, disclosureAccepted)
                            }
                        },
                        onAddKeywordRule = { keyword, matchMode ->
                            dnsViewModel.addKeywordRule(
                                keyword = keyword,
                                matchMode = matchMode,
                                onError = { err -> scope.launch { snackbarHostState.showSnackbar(err) } },
                                onSaved = {}
                            )
                        },
                        onToggleKeywordRule = { id, enabled ->
                            dnsViewModel.toggleKeywordRule(id, enabled)
                        },
                        onDeleteKeywordRule = { id ->
                            dnsViewModel.deleteKeywordRule(id)
                        },
                        onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                    )
                }

                composable("commitment_setup") {
                    CommitmentSetupScreen(
                        snapshot = commitmentSnapshot,
                        isBusy = commitmentBusy,
                        onActivate = { duration, enabled, disclosureAccepted ->
                            commitmentViewModel.activateCommitment(
                                duration = duration,
                                enabledPermissions = enabled,
                                accessibilityDisclosureAccepted = disclosureAccepted,
                                onActivated = {
                                    navController.navigate("commitment_status") {
                                        popUpTo("commitment_setup") { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        },
                        onOpenPermissionSettings = { type -> openPermissionRestore(type) },
                        onAcceptDisclosureForSettings = {
                            commitmentViewModel.recordAccessibilityDisclosureAccepted()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("commitment_status") {
                    CommitmentDashboardScreen(
                        snapshot = commitmentSnapshot,
                        isBusy = commitmentBusy,
                        onRefreshPermissions = {
                            commitmentViewModel.refreshPermissions(source = "manual_recheck")
                        },
                        onOpenPermissionSettings = { type -> openPermissionRestore(type) },
                        onAcceptDisclosureForSettings = {
                            commitmentViewModel.recordAccessibilityDisclosureAccepted()
                        },
                        onEndEarly = {
                            runAccountabilityGate(ProtectedFeature.COMMITMENT_PROTECTION) {
                                commitmentViewModel.endCommitmentEarly {
                                    navController.popBackStack()
                                }
                            }
                        },
                        onStartNewCommitment = {
                            commitmentViewModel.startNewCommitment {
                                navController.navigate("commitment_setup") {
                                    popUpTo("commitment_status") { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onOpenCompletion = {
                            navController.navigate("commitment_completion") { launchSingleTop = true }
                        }
                    )
                }

                composable("commitment_completion") {
                    CommitmentCompletionScreen(
                        snapshot = commitmentSnapshot,
                        onStartAnotherCommitment = {
                            commitmentViewModel.startNewCommitment {
                                navController.navigate("commitment_setup") {
                                    popUpTo("commitment_completion") { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onBackToToday = {
                            commitmentViewModel.acknowledgeCompletion {
                                navigateTopTab(EmberTab.TODAY)
                            }
                        }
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
                        onDeleteEntry = { id -> viewModel.deleteJournalEntry(id) },
                        bottomContentPadding = sharedBottomClearance,
                        drawStandaloneBackground = false
                    )
                }

                composable(EmberTab.INSIGHTS.route) {
                    InsightsScreen(
                        data = data,
                        nowMs = nowMs,
                        bottomContentPadding = sharedBottomClearance,
                        drawStandaloneBackground = false
                    )
                }

                composable("urge_support") {
                    UrgeSupportScreen(
                        onBack = { navController.popBackStack() },
                        onSelectExercise = { type ->
                            navController.navigate("support_exercise/${type.name}") {
                                launchSingleTop = true
                            }
                        },
                        onOpenMeditation = {
                            navController.navigate("meditation") { launchSingleTop = true }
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

                composable(StudyTimerNotifier.ROUTE_STUDY) {
                    StudyModeScreen(
                        state = studyUiState,
                        onBack = { navController.popBackStack() },
                        onSelectSection = { studyViewModel.selectSection(it) },
                        onSelectMode = { studyViewModel.selectMode(it) },
                        onSelectFocusMinutes = { studyViewModel.selectFocusMinutes(it) },
                        onSelectSubject = { studyViewModel.selectSubject(it) },
                        onQuickStartFreeStudy = { studyViewModel.quickStartFreeStudy(it) },
                        onStartPrimary = {
                            val openFlip = studyUiState.preferences.flipClockEnabled
                            studyViewModel.startPrimarySession(
                                onStarted = {
                                    if (openFlip) {
                                        navController.navigate(StudyTimerNotifier.ROUTE_STUDY_FLIP_CLOCK) {
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            )
                        },
                        onPause = { studyViewModel.pauseSession() },
                        onResume = { studyViewModel.resumeSession() },
                        onFinish = { studyViewModel.finishSession() },
                        onDiscard = { studyViewModel.discardSession() },
                        onConfirmNextPomodoro = { studyViewModel.confirmNextPomodoroPhase() },
                        onDeleteSession = { studyViewModel.deleteSession(it) },
                        onToggleSearch = { studyViewModel.toggleSearch(it) },
                        onSearchQueryChange = { studyViewModel.updateSearchQuery(it) },
                        onOpenDetail = { studyViewModel.openDetail(it) },
                        onOpenChapter = { studyViewModel.openChapterChecklist(it) },
                        onNavigateBackInternal = { studyViewModel.navigateBackInternal() },
                        onCreateSubject = { studyViewModel.createSubject(it) },
                        onRenameSubject = { id, name -> studyViewModel.renameSubject(id, name) },
                        onSetSubjectArchived = { id, archived -> studyViewModel.setSubjectArchived(id, archived) },
                        onCreatePaper = { subjectId, name -> studyViewModel.createPaper(subjectId, name) },
                        onRenamePaper = { id, name -> studyViewModel.renamePaper(id, name) },
                        onSetPaperArchived = { id, archived -> studyViewModel.setPaperArchived(id, archived) },
                        onCreateChapter = { subjectId, paperId, name, useTemplate ->
                            studyViewModel.createChapter(subjectId, paperId, name, useTemplate)
                        },
                        onRenameChapter = { id, name -> studyViewModel.renameChapter(id, name) },
                        onSetChapterArchived = { id, archived -> studyViewModel.setChapterArchived(id, archived) },
                        onToggleCheckpoint = { id, completed -> studyViewModel.toggleCheckpoint(id, completed) },
                        onAddCustomCheckpoint = { chapterId, title -> studyViewModel.addCustomCheckpoint(chapterId, title) },
                        onRenameCheckpoint = { id, title -> studyViewModel.renameCheckpoint(id, title) },
                        onDeleteCheckpoint = { id -> studyViewModel.deleteCheckpoint(id) },
                        onSaveSettings = { goal, pFocus, pShort, pLong, pCycles, label, notif ->
                            studyViewModel.updateStudySettings(
                                dailyGoalMinutes = goal,
                                pomodoroFocusMinutes = pFocus,
                                pomodoroShortBreakMinutes = pShort,
                                pomodoroLongBreakMinutes = pLong,
                                pomodoroCycles = pCycles,
                                syllabusPeriodLabel = label,
                                notificationsEnabled = notif
                            )
                        },
                        onApplyPomodoroSession = { cycles, shortBreak, autoStartBreaks ->
                            studyViewModel.applyPomodoroSession(
                                cycles = cycles,
                                shortBreakMinutes = shortBreak,
                                autoStartBreaks = autoStartBreaks
                            )
                        },
                        onToggleFlipClock = { enabled ->
                            studyViewModel.setFlipClockEnabled(enabled)
                        },
                        onOpenFlipClock = {
                            navController.navigate(StudyTimerNotifier.ROUTE_STUDY_FLIP_CLOCK) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(StudyTimerNotifier.ROUTE_STUDY_FLIP_CLOCK) {
                    FlipClockScreen(
                        displayDurationMs = studyUiState.flipClockDisplayMs,
                        initialAmbientVolume = studyUiState.preferences.ambientSoundVolume,
                        onAmbientVolumeChange = { studyViewModel.setAmbientSoundVolume(it) },
                        onExit = { navController.popBackStack() }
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
                        lastBackupInfo = lastBackupInfo,
                        onExportBackup = { backupViewModel.openExportPasswordDialog() },
                        onRestoreBackup = {
                            restoreBackupLauncher.launch(arrayOf(BackupFormatConstants.MIME_TYPE, "*/*"))
                        },
                        onDeleteLocalData = {
                            backupViewModel.deleteAllLocalData(
                                onDeleted = {
                                    commitmentViewModel.refreshPermissions(source = "local_wipe")
                                    dnsViewModel.refresh()
                                    accountabilityViewModel.refresh()
                                },
                                onError = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        },
                        onRevisitOnboarding = onRevisitOnboarding,
                        onSignOut = {}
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

                if (showPersistentBottomNav) {
                    WillguardBottomFadeMask(
                        height = 104.dp + navBarBottomPadding,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                    WillguardFloatingBottomBar(
                        currentRoute = currentRoute ?: EmberTab.TODAY.route,
                        onSelectTab = { navigateTopTab(it) },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        if (usesAtmosphericChrome) {
            TodayAtmosphereBackground(modifier = Modifier.fillMaxSize()) {
                scaffoldContent()
            }
        } else {
            scaffoldContent()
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

    val globalGate = pendingAccountabilityGate
    if (globalGate != null) {
        val (feature, action) = globalGate
        when (accountabilityDashboard.config.mode) {
            AccountabilityMode.MYSELF -> {
                activeChallenge?.let { ch ->
                    MyselfChallengeDialog(
                        featureTitle = feature.title,
                        challenge = ch,
                        nowMs = accountabilityDashboard.nowMs,
                        onSubmit = { accountabilityViewModel.submitChallengeAttempt(it) },
                        onRegenerate = { accountabilityViewModel.startNewChallenge() },
                        onPassed = {
                            pendingAccountabilityGate = null
                            accountabilityViewModel.clearChallenge()
                            action()
                        },
                        onDismiss = {
                            pendingAccountabilityGate = null
                            accountabilityViewModel.clearChallenge()
                        }
                    )
                }
            }
            AccountabilityMode.TIME_DELAY -> {
                TimeDelayRequestDialog(
                    feature = feature,
                    delayHours = accountabilityDashboard.config.timeDelayHours,
                    onCreate = { reason ->
                        pendingAccountabilityGate = null
                        accountabilityViewModel.createTimeDelayRequest(feature, reason, false)
                    },
                    onDismiss = { pendingAccountabilityGate = null }
                )
            }
            AccountabilityMode.FRIEND -> {
                val approved = accountabilityDashboard.outgoingRequests.firstOrNull {
                    it.featureEnum == feature &&
                        it.statusEnum == AccountabilityRequestStatus.APPROVED &&
                        it.expiresAtMs > accountabilityDashboard.nowMs
                }
                FriendApprovalRequestDialog(
                    feature = feature,
                    partnerName = accountabilityDashboard.partnerLinkAsOwner?.partnerDisplayName.orEmpty(),
                    approvedRequest = approved,
                    onSendRequest = { reason ->
                        pendingAccountabilityGate = null
                        accountabilityViewModel.requestFriendApproval(data.profile.displayName, feature, reason)
                    },
                    onUseApproved = { req ->
                        pendingAccountabilityGate = null
                        accountabilityViewModel.consumeApprovedFriendRequest(req, action)
                    },
                    onEmergencyRecovery = {
                        pendingAccountabilityGate = null
                        showGlobalEmergencyRecovery = true
                    },
                    onDismiss = { pendingAccountabilityGate = null }
                )
            }
            AccountabilityMode.NONE -> pendingAccountabilityGate = null
        }
    }

    if (showGlobalEmergencyRecovery) {
        EmergencyRecoveryDialog(
            onConfirm = { reason ->
                showGlobalEmergencyRecovery = false
                accountabilityViewModel.createTimeDelayRequest(
                    ProtectedFeature.ACCOUNTABILITY_SETTINGS,
                    reason,
                    isEmergencyRecovery = true
                )
            },
            onDismiss = { showGlobalEmergencyRecovery = false }
        )
    }

    BackupDialogsHost(
        state = backupDialogState,
        onDismiss = { backupViewModel.dismissDialog() },
        onExportPasswordConfirmed = { password ->
            backupViewModel.stageExportPassword(password)
            exportBackupLauncher.launch(LocalBackupManager.suggestedFileName())
        },
        onUnlockBackup = { prompt, password ->
            backupViewModel.unlockAndValidateBackup(
                context = appContext,
                uri = prompt.uri,
                fileName = prompt.fileName,
                header = prompt.header,
                password = password
            )
        },
        onConfirmRestore = { preview ->
            backupViewModel.confirmAndRestore(
                validated = preview.validated,
                fileName = preview.fileName,
                onRestored = {
                    commitmentViewModel.refreshPermissions(source = "backup_restore")
                    dnsViewModel.refresh()
                    accountabilityViewModel.refresh()
                }
            )
        }
    )
}
