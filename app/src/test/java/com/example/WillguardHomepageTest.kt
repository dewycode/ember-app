package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.SamplePreviewData
import com.example.data.model.UserProfile
import com.example.ui.components.EmberTab
import com.example.ui.components.WillguardFloatingBottomBar
import com.example.ui.components.WillguardHomeTopBar
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WillguardHomepageTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun baseData(
        profile: UserProfile = SamplePreviewData.previewProfile.copy(streakStartedAtMs = 0L),
        habitDays: List<HabitDay> = emptyList(),
        journalEntriesCount: Int = 0
    ): EmberDashboardData = EmberDashboardData(
        profile = profile,
        habitDays = habitDays,
        streakRuns = emptyList(),
        journalEntries = SamplePreviewData.previewJournalEntries.take(journalEntriesCount),
        supportSessions = emptyList(),
        challenges = emptyList()
    )

    private fun assertAllHomepageSectionsFit(maxWidth: Dp) {
        val tags = listOf(
            "today_hero_card",
            "today_urge_support_card",
            "today_weekly_activity_card",
            "today_habits_group_card",
            "habit_card_exercise",
            "habit_card_learning",
            "habit_card_mindfulness",
            "today_journal_shortcut",
            "today_weekly_consistency_card",
            "today_closing_quote_card"
        )
        tags.forEach { tag ->
            val node = composeRule.onNodeWithTag(tag)
            node.performScrollTo().assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue(
                "Node $tag right bound ${bounds.right} exceeds $maxWidth",
                bounds.right <= maxWidth
            )
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun homepageSectionsFitAt360dp() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(),
                    nowMs = 1_766_500_000_000L,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertAllHomepageSectionsFit(360.dp)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun homepageSectionsFitAt393dp() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(),
                    nowMs = 1_766_500_000_000L,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertAllHomepageSectionsFit(393.dp)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w430dp-h932dp-xxhdpi")
    fun homepageSectionsFitAt430dp() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(),
                    nowMs = 1_766_500_000_000L,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertAllHomepageSectionsFit(430.dp)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun idleAndActiveSessionStatesInvokeRealCallbacks() {
        var startClicks = 0
        var resetClicks = 0
        val now = 1_766_500_000_000L
        val activeStart = now - (2L * 86_400_000L + 3L * 3_600_000L)
        var isActive by mutableStateOf(false)

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(
                        profile = SamplePreviewData.previewProfile.copy(
                            streakStartedAtMs = if (isActive) activeStart else 0L,
                            bestStreakSeconds = 3600L,
                            previousStreakSeconds = 1800L
                        )
                    ),
                    nowMs = now,
                    onStartStreak = {
                        startClicks++
                        isActive = true
                    },
                    onRequestResetStreak = { resetClicks++ },
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("READY TO BEGIN").assertIsDisplayed()
        composeRule.onNodeWithTag("today_start_streak_button").performScrollTo().performClick()
        assertEquals(1, startClicks)

        composeRule.waitForIdle()
        composeRule.onNodeWithText("CURRENT STREAK").assertIsDisplayed()
        composeRule.onNodeWithTag("today_reset_streak_button").performScrollTo().performClick()
        assertEquals(1, resetClicks)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun homepageCardsAndHabitsInvokeExpectedCallbacks() {
        var urgeClicks = 0
        var journalClicks = 0
        var protectClicks = 0
        val toggledHabits = mutableListOf<HabitType>()
        val now = 1_766_500_000_000L
        val todayKey = EmberViewModel.todayDateKey(now)
        val todayHabit = HabitDay(
            dateKey = todayKey,
            exerciseDone = true,
            exerciseMinutes = 20L,
            learningDone = false,
            mindfulnessDone = false
        )

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(habitDays = listOf(todayHabit), journalEntriesCount = 1),
                    nowMs = now,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = { urgeClicks++ },
                    onToggleHabit = { type, _ -> toggledHabits.add(type) },
                    onOpenJournal = { journalClicks++ },
                    onOpenProtect = { protectClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("1 / 3 completed").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 saved entries").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("today_protect_shortcut").performScrollTo().performClick()
        composeRule.onNodeWithTag("today_urge_support_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("habit_card_exercise").performScrollTo().performClick()
        composeRule.onNodeWithTag("habit_card_learning").performScrollTo().performClick()
        composeRule.onNodeWithTag("habit_card_mindfulness").performScrollTo().performClick()
        composeRule.onNodeWithTag("today_journal_shortcut").performScrollTo().performClick()

        assertEquals(1, protectClicks)
        assertEquals(1, urgeClicks)
        assertEquals(1, journalClicks)
        assertEquals(
            listOf(HabitType.EXERCISE, HabitType.LEARNING, HabitType.MINDFULNESS),
            toggledHabits
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun fiveDaySelectorSwitchesSelectionWithoutMutatingToday() {
        val now = 1_766_500_000_000L
        val tomorrowKey = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
        }.let { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it.time) }

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(),
                    nowMs = now,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_date_pill_$tomorrowKey").performClick().assertIsSelected()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Today's Daily Habits").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun capsuleDateSelectorShowsSevenDatesWithoutOverlapAt360dp() {
        val now = 1_766_500_000_000L
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val keys = (-3..3).map { offset ->
            Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.DAY_OF_YEAR, offset)
            }.let { fmt.format(it.time) }
        }

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(),
                    nowMs = now,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()

        var prevRight: Dp? = null
        keys.forEach { key ->
            val node = composeRule.onNodeWithTag("today_date_pill_$key")
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("Date pill $key overflows 360dp: ${bounds.right}", bounds.right <= 360.dp)
            if (prevRight != null) {
                assertTrue("Date pill $key overlaps previous pill", bounds.left >= prevRight!! - 0.5.dp)
            }
            prevRight = bounds.right
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w320dp-h640dp-mdpi")
    fun capsuleDateSelectorFallsBackToFiveDatesOnNarrowScreen() {
        val now = 1_766_500_000_000L
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fun keyAt(offset: Int): String = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, offset)
        }.let { fmt.format(it.time) }

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(),
                    nowMs = now,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Outer +/-3 days hidden on 320dp (inner width 288dp < 324dp)
        composeRule.onNodeWithTag("today_date_pill_${keyAt(-3)}").assertDoesNotExist()
        composeRule.onNodeWithTag("today_date_pill_${keyAt(3)}").assertDoesNotExist()

        var prevRight: Dp? = null
        (-2..2).forEach { offset ->
            val node = composeRule.onNodeWithTag("today_date_pill_${keyAt(offset)}")
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("Date pill $offset overflows 320dp: ${bounds.right}", bounds.right <= 320.dp)
            if (prevRight != null) {
                assertTrue("Date pill $offset overlaps previous pill", bounds.left >= prevRight!! - 0.5.dp)
            }
            prevRight = bounds.right
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun floatingBottomNavPreservesExactFiveRoutes() {
        var selectedTab: EmberTab? = null
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                WillguardFloatingBottomBar(
                    currentRoute = EmberTab.TODAY.route,
                    onSelectTab = { selectedTab = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_today").assertIsSelected()
        EmberTab.entries.forEach { tab ->
            composeRule.onNodeWithText(tab.label).assertIsDisplayed()
            composeRule.onNodeWithTag("nav_${tab.route}").performClick()
            assertEquals(tab, selectedTab)
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun homeTopBarSwitchesBetweenSettingsAndPauseCleanly() {
        var drawerClicks = 0
        var settingsClicks = 0
        var pauseClicks = 0
        var scrolled by mutableStateOf(false)

        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                WillguardHomeTopBar(
                    isScrolled = scrolled,
                    onOpenDrawer = { drawerClicks++ },
                    onUrgeSupportClick = { pauseClicks++ },
                    onSettingsClick = { settingsClicks++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithTag("top_bar_drawer").performClick()
        composeRule.onNodeWithTag("top_bar_settings").performClick()
        assertEquals(1, drawerClicks)
        assertEquals(1, settingsClicks)

        scrolled = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithTag("top_bar_urge_support").performClick()
        assertEquals(1, pauseClicks)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun heroCardShowsMonochromeDividedStreakStatsRow() {
        val now = 1_766_500_000_000L
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                TodayScreen(
                    data = baseData(
                        profile = SamplePreviewData.previewProfile.copy(
                            streakStartedAtMs = 0L,
                            bestStreakSeconds = 3 * 86_400L,
                            previousStreakSeconds = 86_400L
                        )
                    ),
                    nowMs = now,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_hero_stats_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("today_best_streak_stat").assertIsDisplayed()
        composeRule.onNodeWithTag("today_previous_streak_stat").assertIsDisplayed()
        composeRule.onNodeWithText("Best Streak").assertIsDisplayed()
        composeRule.onNodeWithText("Previous Streak").assertIsDisplayed()
        val bestBounds = composeRule.onNodeWithTag("today_best_streak_stat").getUnclippedBoundsInRoot()
        val prevBounds = composeRule.onNodeWithTag("today_previous_streak_stat").getUnclippedBoundsInRoot()
        assertTrue("Best Streak should sit left of Previous Streak", bestBounds.right <= prevBounds.left + 4.dp)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun floatingBottomNavReflectsActiveStateForEveryPrimaryTab() {
        var currentRoute by mutableStateOf(EmberTab.TODAY.route)
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                WillguardFloatingBottomBar(
                    currentRoute = currentRoute,
                    onSelectTab = { currentRoute = it.route }
                )
            }
        }
        EmberTab.entries.forEach { tab ->
            currentRoute = tab.route
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("nav_${tab.route}").assertIsSelected()
            EmberTab.entries.forEach { labelTab ->
                composeRule.onNodeWithText(labelTab.label).assertIsDisplayed()
            }
        }
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun streakHeroRingRendersAcrossZeroQuarterHalfAndFullProgress() {
        val fractions = listOf(0f, 0.25f, 0.5f, 1.0f)
        var fraction by mutableStateOf(0f)
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                val totalSeconds = (fraction * 86_400f).toLong()
                com.example.ui.components.StreakHeroRing(
                    streak = com.example.ui.viewmodel.StreakBreakdown(
                        isActive = fraction > 0f,
                        totalSeconds = totalSeconds,
                        days = totalSeconds / 86_400L,
                        hours = (totalSeconds % 86_400L) / 3_600L,
                        minutes = (totalSeconds % 3_600L) / 60L,
                        seconds = totalSeconds % 60L,
                        progressToNext24h = fraction,
                        remainingToNext24hLabel = if (fraction > 0f) "Next day in progress" else "Ready to begin"
                    ),
                    homeWatchFace = true
                )
            }
        }
        fractions.forEach { f ->
            fraction = f
            composeRule.waitForIdle()
            if (f == 0f) {
                composeRule.onNodeWithText("DAYS").assertIsDisplayed()
            }
        }
        composeRule.onNodeWithText("DAY").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h780dp-xhdpi")
    fun primaryTabsRenderWithSharedBackdropAt360dp() {
        val now = 1_766_500_000_000L
        var activeTab by mutableStateOf(EmberTab.JOURNEY)
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                com.example.ui.theme.TodayAtmosphereBackground {
                    when (activeTab) {
                        EmberTab.TODAY -> TodayScreen(
                            data = baseData(),
                            nowMs = now,
                            onStartStreak = {},
                            onRequestResetStreak = {},
                            onOpenUrgeSupport = {},
                            onToggleHabit = { _, _ -> },
                            onOpenJournal = {},
                            bottomContentPadding = 104.dp,
                            drawStandaloneBackground = false
                        )
                        EmberTab.JOURNEY -> com.example.ui.screens.JourneyScreen(
                            data = baseData(),
                            nowMs = now,
                            onSelectAchievement = {},
                            bottomContentPadding = 104.dp,
                            drawStandaloneBackground = false
                        )
                        EmberTab.PROTECT -> com.example.ui.screens.ProtectScreen(
                            data = baseData(),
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
                            onNotify = {},
                            bottomContentPadding = 104.dp,
                            drawStandaloneBackground = false
                        )
                        EmberTab.JOURNAL -> com.example.ui.screens.JournalScreen(
                            data = baseData(journalEntriesCount = 1),
                            onSaveEntry = { _, _, _, _, _, _, _, _, cb -> cb() },
                            onToggleTask = { _, _ -> },
                            onDeleteEntry = {},
                            bottomContentPadding = 104.dp,
                            drawStandaloneBackground = false
                        )
                        EmberTab.INSIGHTS -> com.example.ui.screens.InsightsScreen(
                            data = baseData(),
                            nowMs = now,
                            bottomContentPadding = 104.dp,
                            drawStandaloneBackground = false
                        )
                    }
                }
            }
        }
        EmberTab.entries.forEach { tab ->
            activeTab = tab
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithText("Weekly Activity").assertIsDisplayed()
    }
}
