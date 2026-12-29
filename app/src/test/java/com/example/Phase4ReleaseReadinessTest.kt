package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.model.LocalTimestamp
import com.example.data.model.UserProfile
import com.example.ui.components.EmberTopAppBar
import com.example.ui.components.WillguardSplashScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Phase 4 product-completion & release-readiness verification suite.
 *
 * Verifies Journal CRUD/discard/delete confirmation flows, clean local-only copy
 * (zero cloud-sync leftovers), official splash branding, accessible top-bar back
 * button, and honest zero-activity Insights calculations.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase4ReleaseReadinessTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun emptyDashboard(entries: List<JournalEntry> = emptyList()) = EmberDashboardData(
        profile = UserProfile(
            userId = GUEST_OWNER_KEY,
            displayName = "Sam",
            onboardingCompleted = true
        ),
        habitDays = emptyList(),
        streakRuns = emptyList(),
        journalEntries = entries,
        supportSessions = emptyList(),
        challenges = emptyList(),
        isGuest = true
    )

    @Test
    fun journalCreateEditSearchAndDeleteConfirmUseCleanLocalOnlyCopy() {
        var savedTitle = ""
        var savedBody = ""
        var deletedId: String? = null
        val existing = JournalEntry(
            id = "je_001",
            userId = GUEST_OWNER_KEY,
            section = JournalSection.JOURNAL.name,
            title = "Morning Check",
            body = "Slept well and kept focus.",
            mood = "Steady",
            createdAt = LocalTimestamp(1_766_800_000L, 0)
        )

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                JournalScreen(
                    data = emptyDashboard(entries = listOf(existing)),
                    onSaveEntry = { _, _, title, body, _, _, _, _, onSaved ->
                        savedTitle = title
                        savedBody = body
                        onSaved()
                    },
                    onToggleTask = { _, _ -> },
                    onDeleteEntry = { deletedId = it },
                    drawStandaloneBackground = false
                )
            }
        }

        // Legacy "(Device only)" suffix must be gone from timestamps.
        composeRule.onNodeWithText("Device only", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Morning Check").assertIsDisplayed()

        // Search filtering works and shows honest empty state when unmatched.
        composeRule.onNodeWithTag("journal_search_input").performTextInput("zzzz")
        composeRule.onNodeWithText("No matching entries").assertIsDisplayed()
        composeRule.onNodeWithText("Clear Search").performClick()
        composeRule.onNodeWithText("Morning Check").assertIsDisplayed()

        // Open existing entry, edit, and save.
        composeRule.onNodeWithTag("journal_card_je_001").performClick()
        composeRule.onNodeWithTag("journal_editor_title")
            .performTextReplacement("Morning Check Updated")
        composeRule.onNodeWithTag("journal_editor_save")
            .performScrollTo()
            .performClick()
        assertEquals("Morning Check Updated", savedTitle)
        assertEquals("Slept well and kept focus.", savedBody)

        // Delete opens confirmation dialog with zero cloud-sync leftovers.
        composeRule.onNodeWithContentDescription("Delete entry").performClick()
        composeRule.onNodeWithText("Delete entry?").assertIsDisplayed()
        composeRule.onNodeWithText("cloud", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithTag("journal_delete_confirm").performClick()
        assertEquals("je_001", deletedId)
    }

    @Test
    fun journalEmptyStateCreatesEntryAndGuardsUnsavedDiscard() {
        var saveCalled = false
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                JournalScreen(
                    data = emptyDashboard(),
                    onSaveEntry = { _, _, _, _, _, _, _, _, onSaved ->
                        saveCalled = true
                        onSaved()
                    },
                    onToggleTask = { _, _ -> },
                    onDeleteEntry = {},
                    drawStandaloneBackground = false
                )
            }
        }

        composeRule.onNodeWithText("Your private journal is clear").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_fab_create").performClick()
        composeRule.onNodeWithTag("journal_editor_title").performTextInput("Draft Title")
        composeRule.onNodeWithContentDescription("Close editor").performClick()

        composeRule.onNodeWithText("Discard unsaved changes?").assertIsDisplayed()
        composeRule.onNodeWithTag("journal_discard_cancel").performClick()
        composeRule.onNodeWithTag("journal_editor_save").performScrollTo().performClick()
        assertTrue(saveCalled)
    }

    @Test
    fun splashScreenDisplaysOfficialWillguardBrandAndStatus() {
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                WillguardSplashScreen(statusMessage = "Opening WILLGUARD...")
            }
        }

        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText("Opening WILLGUARD...").assertIsDisplayed()
    }

    @Test
    fun topAppBarBackButtonIsAccessibleAndInvokesCallback() {
        var backClicked = false
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                EmberTopAppBar(
                    title = "Settings",
                    showBackButton = true,
                    onBackClick = { backClicked = true },
                    onOpenDrawer = {},
                    onUrgeSupportClick = {},
                    onSettingsClick = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("Back").assertIsDisplayed().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun insightsScreenHandlesEmptyPeriodAndZeroActivityHonestly() {
        val fixedNowMs = 1_766_800_000_000L
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                InsightsScreen(
                    data = emptyDashboard(),
                    nowMs = fixedNowMs,
                    drawStandaloneBackground = false
                )
            }
        }

        composeRule.onNodeWithTag("insights_checkins_value")
            .assertIsDisplayed()
            .assertTextEquals("0")
        composeRule.onNodeWithTag("insights_consistency_value")
            .assertIsDisplayed()
            .assertTextEquals("0%")
        composeRule.onNodeWithTag("insights_milestones_badge")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextEquals("0/6")
        composeRule.onNodeWithText("No support sessions recorded yet")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
