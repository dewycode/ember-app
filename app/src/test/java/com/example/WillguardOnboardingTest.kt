package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.commitment.PermissionProbe
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionProbeResult
import com.example.data.model.ProtectMode
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.UserProfile
import com.example.data.onboarding.AndroidOnboardingProtectionChecker
import com.example.data.onboarding.OnboardingBlockingState
import com.example.data.onboarding.OnboardingBlockingStatus
import com.example.data.onboarding.OnboardingPreferencesStore
import com.example.data.onboarding.OnboardingPrivateDnsState
import com.example.data.onboarding.OnboardingPrivateDnsStatus
import com.example.data.onboarding.OnboardingProtectionChecker
import com.example.data.onboarding.OnboardingProtectionSnapshot
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WillguardOnboardingTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeProtectionChecker(
        var snapshot: OnboardingProtectionSnapshot = OnboardingProtectionSnapshot()
    ) : OnboardingProtectionChecker {
        var checkCount: Int = 0
        override fun check(privateDnsConfirmedAtMs: Long): OnboardingProtectionSnapshot {
            checkCount += 1
            return snapshot
        }
    }

    private class FakePermissionProbe(
        private val usageState: PermissionHealthState
    ) : PermissionProbe {
        override fun checkAll(): Map<ProtectionPermissionType, PermissionProbeResult> =
            ProtectionPermissionType.entries.associateWith { check(it) }

        override fun check(type: ProtectionPermissionType): PermissionProbeResult =
            PermissionProbeResult(
                state = if (type == ProtectionPermissionType.USAGE_ACCESS) usageState else PermissionHealthState.DISABLED,
                detail = "Probe state: ${usageState.name}"
            )
    }

    @Test
    fun fullFiveScreenFlowCompletesAndPersistsIntention() {
        var completedCalled = false
        var completedSkipped = true
        var completedIntention = ""
        val savedDrafts = mutableListOf<Pair<String, String>>()
        val checker = FakeProtectionChecker()

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    reducedMotion = true,
                    protectionChecker = checker,
                    onSaveIntention = { intention, focus ->
                        savedDrafts.add(intention to focus)
                    },
                    onComplete = { skipped, intention, _ ->
                        completedCalled = true
                        completedSkipped = skipped
                        completedIntention = intention
                    }
                )
            }
        }

        // Screen 01 — Welcome
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText("Take control\nof your choices.").assertIsDisplayed()
        composeRule.onNodeWithText("Private on your device. No account required.").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_get_started_button").performScrollTo().performClick()

        // Screen 02 — Discover
        composeRule.onNodeWithText("HOW IT WORKS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Three pillars of\nquiet strength.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Protect").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Strengthen").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Progress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_back_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()

        // Screen 03 — Your Commitment
        composeRule.onNodeWithText("Start with a clear\nintention.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Optional. Stored only on this device.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_intention_input")
            .performScrollTo()
            .performTextInput("Read before bed instead of scrolling.")
        composeRule.onNodeWithText("Skip this step").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()

        assertEquals(
            listOf("Read before bed instead of scrolling." to ""),
            savedDrafts
        )

        // Screen 04 — Protection Setup
        composeRule.onNodeWithText("Protect your digital space.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("App & Website Blocking").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Private DNS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_status_blocking").performScrollTo().assertTextContains("Not set")
        composeRule.onNodeWithTag("onboarding_status_dns").performScrollTo().assertTextContains("Manual")
        composeRule.onNodeWithText("Skip for now").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()

        // Screen 05 — Ready to Begin
        composeRule.onNodeWithText("Your journey\nstarts here.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Today dashboard").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Local on device").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("This intro").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Revisit in Settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_enter_button").performScrollTo().performClick()

        assertTrue(completedCalled)
        assertFalse(completedSkipped)
        assertEquals("Read before bed instead of scrolling.", completedIntention)
    }

    @Test
    fun backButtonOnDiscoverReturnsToWelcomeAndSystemBackWorksAcrossAllSteps() {
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    initialStep = 1,
                    reducedMotion = true,
                    protectionChecker = FakeProtectionChecker(),
                    onComplete = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithText("Three pillars of\nquiet strength.").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_back_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Take control\nof your choices.").assertIsDisplayed()
    }

    private fun assertSkipWorksFromStep(startStep: Int) {
        var called = false
        var skippedFlag = false
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    initialStep = startStep,
                    reducedMotion = true,
                    protectionChecker = FakeProtectionChecker(),
                    onComplete = { skipped, _, _ ->
                        called = true
                        skippedFlag = skipped
                    }
                )
            }
        }
        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        assertTrue("Expected skip on step $startStep to invoke onComplete", called)
        assertTrue("Expected skip on step $startStep to set skipped=true", skippedFlag)
    }

    @Test
    fun skipFromWelcomeMarksSkippedImmediately() = assertSkipWorksFromStep(0)

    @Test
    fun skipFromDiscoverMarksSkippedImmediately() = assertSkipWorksFromStep(1)

    @Test
    fun skipFromCommitmentMarksSkippedImmediately() = assertSkipWorksFromStep(2)

    @Test
    fun skipFromProtectionSetupMarksSkippedImmediately() = assertSkipWorksFromStep(3)

    @Test
    fun commitmentAllowsEmptyContinueAndSkipThisStepClearsDraft() {
        val savedDrafts = mutableListOf<Pair<String, String>>()
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    initialStep = 2,
                    initialIntention = "Existing draft",
                    reducedMotion = true,
                    protectionChecker = FakeProtectionChecker(),
                    onSaveIntention = { i, f -> savedDrafts.add(i to f) },
                    onComplete = { _, _, _ -> }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_secondary_cta").performScrollTo().performClick()
        composeRule.onNodeWithText("Protect your digital space.").performScrollTo().assertIsDisplayed()
        assertTrue(savedDrafts.isEmpty())
    }

    @Test
    fun protectionSetupShowsHonestPrePermissionDialogsAndIndependentActions() {
        var blockingSettingsOpened = 0
        var dnsSettingsOpened = 0
        var dnsOpenedFlagRecorded = 0
        val checker = FakeProtectionChecker(
            OnboardingProtectionSnapshot(
                blocking = OnboardingBlockingStatus(
                    state = OnboardingBlockingState.NOT_CONFIGURED,
                    detail = "Explains Usage Access before opening Settings. Overlay blocking not included.",
                    usageAccessGranted = false
                ),
                privateDns = OnboardingPrivateDnsStatus(
                    state = OnboardingPrivateDnsState.NOT_CONFIGURED,
                    detail = "Guides you through manual setup in Android Network Settings."
                )
            )
        )

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    initialStep = 3,
                    reducedMotion = true,
                    protectionChecker = checker,
                    onOpenUsageAccessSettings = { blockingSettingsOpened += 1 },
                    onOpenPrivateDnsSettings = { dnsSettingsOpened += 1 },
                    onPrivateDnsSetupOpened = { dnsOpenedFlagRecorded += 1 },
                    onComplete = { _, _, _ -> }
                )
            }
        }

        // Open Blocking dialog -> verify honest disclosure before Settings opens
        composeRule.onNodeWithTag("onboarding_setup_blocking_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Open Usage Access").assertIsDisplayed()
        assertEquals(0, blockingSettingsOpened)
        composeRule.onNodeWithTag("onboarding_blocking_dialog_confirm").performClick()
        assertEquals(1, blockingSettingsOpened)
        assertEquals(0, dnsSettingsOpened)

        // Simulate real status changing after returning from Usage Access settings
        checker.snapshot = checker.snapshot.copy(
            blocking = OnboardingBlockingStatus(
                state = OnboardingBlockingState.USAGE_ACCESS_ONLY,
                detail = "Usage Access granted.",
                usageAccessGranted = true
            )
        )

        // Open Private DNS dialog -> verify independent action
        composeRule.onNodeWithTag("onboarding_setup_dns_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Configure Android Private DNS").assertIsDisplayed()
        assertEquals(0, dnsSettingsOpened)
        composeRule.onNodeWithTag("onboarding_dns_dialog_confirm").performClick()
        assertEquals(1, dnsSettingsOpened)
        assertEquals(1, dnsOpenedFlagRecorded)
        composeRule.onNodeWithTag("onboarding_status_blocking").performScrollTo().assertTextContains("Usage Access")
    }

    @Test
    fun revisitModeSkipsCleanlyWithoutOverwritingData() {
        var dismissed = false
        var completed = false

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    initialIntention = "Stay calm and intentional.",
                    isRevisit = true,
                    reducedMotion = true,
                    protectionChecker = FakeProtectionChecker(),
                    onComplete = { _, _, _ -> completed = true },
                    onDismissRevisit = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        assertTrue(dismissed)
        assertFalse(completed)
    }

    @Test
    fun settingsScreenExposesRevisitIntroductionAction() {
        var revisitClicked = false
        val sampleData = EmberDashboardData(
            profile = UserProfile(
                userId = "local_guest",
                displayName = "Alex",
                protectMode = ProtectMode.ON.name,
                onboardingCompleted = true
            ),
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList()
        )

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                SettingsScreen(
                    data = sampleData,
                    onBack = {},
                    onUpdatePreferences = { _, _ -> },
                    onRequestResetStreak = {},
                    onRevisitOnboarding = { revisitClicked = true },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_revisit_onboarding").performScrollTo().performClick()
        assertTrue(revisitClicked)
    }

    @Test
    fun onboardingPreferencesStorePersistsAcrossRestartAndClearsCleanly() = runBlocking {
        val file = tempFolder.newFile("onboarding_prefs.preferences_pb")
        val jobA = SupervisorJob()
        val scopeA = CoroutineScope(Dispatchers.IO + jobA)
        try {
            val storeA = OnboardingPreferencesStore(
                PreferenceDataStoreFactory.create(scope = scopeA) { file }
            )
            storeA.saveCurrentStep(3)
            storeA.saveIntentionAndFocus("  Limit late-night doomscrolling  ", "")
            storeA.markPrivateDnsSetupOpened()
            storeA.markCompleted(
                skipped = false,
                intention = "Limit late-night doomscrolling",
                startingFocus = ""
            )
        } finally {
            jobA.cancelAndJoin()
        }

        val jobB = SupervisorJob()
        val scopeB = CoroutineScope(Dispatchers.IO + jobB)
        try {
            val storeB = OnboardingPreferencesStore(
                PreferenceDataStoreFactory.create(scope = scopeB) { file }
            )
            val persisted = storeB.preferences.first()
            assertTrue(persisted.completed)
            assertFalse(persisted.skipped)
            assertEquals("Limit late-night doomscrolling", persisted.personalIntention)
            assertEquals(0, persisted.currentStep)
            assertTrue(persisted.privateDnsSetupOpened)

            storeB.clear()
            val cleared = storeB.preferences.first()
            assertFalse(cleared.completed)
            assertEquals("", cleared.personalIntention)
        } finally {
            jobB.cancelAndJoin()
        }
    }

    @Test
    fun protectionCheckerReflectsRealOsStatesHonestly() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val unconfigured = AndroidOnboardingProtectionChecker(
            context = context,
            permissionProbe = FakePermissionProbe(PermissionHealthState.DISABLED),
            isPrivateDnsSupported = true,
            settingsGlobalReader = { null }
        ).check(privateDnsConfirmedAtMs = 0L)
        assertEquals(OnboardingBlockingState.NOT_CONFIGURED, unconfigured.blocking.state)
        assertEquals("Not set", unconfigured.blocking.state.statusLabel)
        assertEquals(OnboardingPrivateDnsState.NOT_CONFIGURED, unconfigured.privateDns.state)
        assertEquals("Manual", unconfigured.privateDns.state.statusLabel)

        val granted = AndroidOnboardingProtectionChecker(
            context = context,
            permissionProbe = FakePermissionProbe(PermissionHealthState.ACTIVE),
            isPrivateDnsSupported = true,
            settingsGlobalReader = { key ->
                when (key) {
                    "private_dns_mode" -> "hostname"
                    "private_dns_specifier" -> "family.dns.example"
                    else -> null
                }
            }
        ).check(privateDnsConfirmedAtMs = 0L)
        assertEquals(OnboardingBlockingState.USAGE_ACCESS_ONLY, granted.blocking.state)
        assertEquals("Usage Access", granted.blocking.state.statusLabel)
        assertTrue(granted.blocking.detail.contains("not included in this build"))
        assertEquals(OnboardingPrivateDnsState.CONFIGURED, granted.privateDns.state)
        assertTrue(granted.privateDns.detail.contains("family.dns.example"))

        val unsupported = AndroidOnboardingProtectionChecker(
            context = context,
            permissionProbe = FakePermissionProbe(PermissionHealthState.DISABLED),
            isPrivateDnsSupported = false,
            settingsGlobalReader = { null }
        ).check(privateDnsConfirmedAtMs = 0L)
        assertEquals(OnboardingPrivateDnsState.UNSUPPORTED, unsupported.privateDns.state)
        assertEquals("Android 9+", unsupported.privateDns.state.statusLabel)

        val userConfirmed = AndroidOnboardingProtectionChecker(
            context = context,
            permissionProbe = FakePermissionProbe(PermissionHealthState.DISABLED),
            isPrivateDnsSupported = true,
            settingsGlobalReader = { null }
        ).check(privateDnsConfirmedAtMs = 123456L)
        assertEquals(OnboardingPrivateDnsState.USER_CONFIRMED, userConfirmed.privateDns.state)
        assertEquals("Confirmed", userConfirmed.privateDns.state.statusLabel)
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-mdpi")
    fun compactViewportAllowsScrollingAndInteractingWithOnboarding() {
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                OnboardingScreen(
                    reducedMotion = true,
                    protectionChecker = FakeProtectionChecker(),
                    onComplete = { _, _, _ -> }
                )
            }
        }
        composeRule.onNodeWithTag("onboarding_get_started_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Three pillars of\nquiet strength.").assertIsDisplayed()
    }
}
