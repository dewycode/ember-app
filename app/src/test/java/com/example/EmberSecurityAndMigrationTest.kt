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
}
