package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.SamplePreviewData
import com.example.data.security.PinHashUtil
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.JourneyScreen
import com.example.ui.screens.ProtectScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.screens.UrgeSupportScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmberResponsiveLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleData() = EmberDashboardData(
        profile = SamplePreviewData.previewProfile,
        habitDays = listOf(SamplePreviewData.previewTodayHabit),
        streakRuns = emptyList(),
        journalEntries = SamplePreviewData.previewJournalEntries,
        supportSessions = emptyList(),
        challenges = emptyList()
    )

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun todayAndUrgeSupportFitWithoutClippingAt360dp() {
        composeRule.setContent {
            EmberTheme {
                TodayScreen(
                    data = sampleData(),
                    nowMs = System.currentTimeMillis(),
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        val urgeCard = composeRule.onNodeWithTag("today_urge_support_card")
        urgeCard.performScrollTo().assertIsDisplayed()
        val bounds = urgeCard.getUnclippedBoundsInRoot()
        assertTrue("Card right bound ${bounds.right} exceeds 360dp", bounds.right <= 360.dp)
        composeRule.onNodeWithTag("habit_card_exercise").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun urgeSupportGridFitsAt393dp() {
        composeRule.setContent {
            EmberTheme {
                UrgeSupportScreen(onBack = {}, onSelectExercise = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Take a moment.").assertIsDisplayed()
        val grounding = composeRule.onNodeWithTag("support_card_grounding")
        grounding.performScrollTo().assertIsDisplayed()
        assertTrue(grounding.getUnclippedBoundsInRoot().right <= 393.dp)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w430dp-h932dp-xxhdpi")
    fun protectFitsAt430dp() {
        val now = System.currentTimeMillis()
        composeRule.setContent {
            EmberTheme {
                ProtectScreen(
                    data = sampleData(),
                    nowMs = now,
                    hasLocalPin = false,
                    canUseDeviceAuth = false,
                    onUpdateProtectMode = {},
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
        val strictBtn = composeRule.onNodeWithTag("protect_mode_strict")
        strictBtn.performScrollTo().assertIsDisplayed()
        assertTrue(strictBtn.getUnclippedBoundsInRoot().right <= 430.dp)
        composeRule.onNodeWithTag("protect_digital_wellbeing_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun journalRendersCleanlyAt360dp() {
        composeRule.setContent {
            EmberTheme {
                JournalScreen(
                    data = sampleData(),
                    onSaveEntry = { _, _, _, _, _, _, _, _, _ -> },
                    onToggleTask = { _, _ -> },
                    onDeleteEntry = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_fab_create").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_section_schedule").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun journeyRendersCleanlyAt393dp() {
        val now = System.currentTimeMillis()
        composeRule.setContent {
            EmberTheme {
                JourneyScreen(
                    data = sampleData(),
                    nowMs = now,
                    onSelectAchievement = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Current Streak").assertIsDisplayed()
        composeRule.onNodeWithText("Milestones").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w430dp-h932dp-xxhdpi")
    fun insightsRendersCleanlyAt430dp() {
        val now = System.currentTimeMillis()
        composeRule.setContent {
            EmberTheme {
                InsightsScreen(data = sampleData(), nowMs = now)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Support Sessions").assertIsDisplayed()
        composeRule.onNodeWithText("Weekly Habit Anchors").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun streakBreakdownAndPinHashComputeAccurately() {
        val start = 1_700_000_000_000L
        val now = start + (2L * 86_400_000L) + (3L * 3_600_000L) + (15L * 60_000L) + 42_000L
        val breakdown = EmberViewModel.computeStreak(start, now)
        assertTrue(breakdown.isActive)
        assertEquals(2L, breakdown.days)
        assertEquals(3L, breakdown.hours)
        assertEquals(15L, breakdown.minutes)
        assertEquals(42L, breakdown.seconds)

        val hash1 = PinHashUtil.hashPin("1234")
        val hash2 = PinHashUtil.hashPin("1234")
        assertNotEquals(hash1, hash2)
        assertTrue(PinHashUtil.verifyPin("1234", hash1))
        assertTrue(PinHashUtil.verifyPin("1234", hash2))
        assertFalse(PinHashUtil.verifyPin("0000", hash1))
    }
}
