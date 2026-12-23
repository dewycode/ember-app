package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.model.ProtectMode
import com.example.data.model.SamplePreviewData
import com.example.data.security.PinHashUtil
import com.example.ui.screens.ProtectScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmberSecurityAndMigrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun migratedUserWithoutLocalPinOrDeviceAuthIsNotLockedOutInProtectScreen() {
        var updatedMode: ProtectMode? = null
        val data = EmberDashboardData(
            profile = SamplePreviewData.previewProfile.copy(
                protectMode = ProtectMode.STRICT.name,
                inAppSettingsLock = true,
                biometricLockEnabled = true
            ),
            habitDays = listOf(SamplePreviewData.previewTodayHabit),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList()
        )

        composeRule.setContent {
            EmberTheme {
                ProtectScreen(
                    data = data,
                    nowMs = System.currentTimeMillis(),
                    hasLocalPin = false,
                    canUseDeviceAuth = false,
                    onUpdateProtectMode = { updatedMode = it },
                    onToggleSettingsLock = {},
                    onToggleBiometricLock = {},
                    onSavePin = {},
                    onClearPin = {},
                    onVerifyLocalPin = { false },
                    onUpdateWebsiteStatus = {},
                    onNotify = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("protect_mode_off").performClick()
        composeRule.waitForIdle()
        assertEquals(ProtectMode.OFF, updatedMode)
    }

    @Test
    fun protectScreenVerifiesLocalPbkdf2PinBeforeDowngrading() {
        val storedRecord = PinHashUtil.hashPin("2468")
        var updatedMode: ProtectMode? = null
        val data = EmberDashboardData(
            profile = SamplePreviewData.previewProfile.copy(
                protectMode = ProtectMode.STRICT.name,
                inAppSettingsLock = true,
                biometricLockEnabled = true
            ),
            habitDays = listOf(SamplePreviewData.previewTodayHabit),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList()
        )

        composeRule.setContent {
            EmberTheme {
                ProtectScreen(
                    data = data,
                    nowMs = System.currentTimeMillis(),
                    hasLocalPin = true,
                    canUseDeviceAuth = false,
                    onUpdateProtectMode = { updatedMode = it },
                    onToggleSettingsLock = {},
                    onToggleBiometricLock = {},
                    onSavePin = {},
                    onClearPin = {},
                    onVerifyLocalPin = { candidate -> PinHashUtil.verifyPin(candidate, storedRecord) },
                    onUpdateWebsiteStatus = {},
                    onNotify = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("protect_mode_off").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Verify In-App PIN").assertIsDisplayed()
        composeRule.onNodeWithText("PIN").performTextInput("9999")
        composeRule.onNodeWithText("Unlock").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Incorrect PIN. Please try again.").assertIsDisplayed()
        assertEquals(null, updatedMode)

        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("protect_mode_off").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PIN").performTextInput("2468")
        composeRule.onNodeWithText("Unlock").performClick()
        composeRule.waitForIdle()

        assertEquals(ProtectMode.OFF, updatedMode)
    }

    @Test
    fun authScreenDisplaysGuestOptionAndTriggersCallback() {
        var guestClicked = false
        composeRule.setContent {
            EmberTheme {
                com.example.ui.screens.AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = { guestClicked = true },
                    hasExistingGuestData = false,
                    attemptSilentSignIn = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("continue_as_guest_button").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(true, guestClicked)
    }

    @Test
    fun guestMigrationScreenDefaultsJournalSyncOffAndRequiresExplicitSelection() {
        var selectedStrategy: com.example.data.model.MergeStrategy? = null
        var journalOptIn: Boolean? = null
        var confirmed = false
        val state = com.example.data.model.MigrationUiState(
            phase = com.example.data.model.MigrationPhase.AWAITING_DECISION,
            targetUid = "uid_123",
            targetEmail = "user@example.com",
            guestSummary = com.example.data.model.AccountDataSummary(
                hasProfile = true,
                habitDaysCount = 3,
                journalCount = 2
            ),
            cloudSummary = com.example.data.model.AccountDataSummary(
                hasProfile = true,
                habitDaysCount = 5
            ),
            cloudHasExistingData = true,
            selectedStrategy = com.example.data.model.MergeStrategy.MERGE_COMBINE,
            includePrivateJournal = false
        )

        composeRule.setContent {
            EmberTheme {
                com.example.ui.screens.GuestMigrationScreen(
                    state = state,
                    onSelectStrategy = { selectedStrategy = it },
                    onToggleIncludeJournal = { journalOptIn = it },
                    onConfirmMigrate = { confirmed = true },
                    onCancelStayGuest = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("migration_strategy_merge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("migration_strategy_keep_cloud").performScrollTo().performClick()
        composeRule.onNodeWithTag("migration_include_journal_checkbox").performScrollTo().performClick()
        composeRule.onNodeWithTag("migration_confirm_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(com.example.data.model.MergeStrategy.KEEP_CLOUD_ONLY, selectedStrategy)
        assertEquals(true, journalOptIn)
        assertEquals(true, confirmed)
    }
}
