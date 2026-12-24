package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.UserProfile
import com.example.ui.screens.DayDotState
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.JourneyScreen
import com.example.ui.screens.computeHabitBreakdownPercents
import com.example.ui.screens.computeInsightsWeekRange
import com.example.ui.screens.computeJourneyMonthGrid
import com.example.ui.screens.resolveDayDotState
import com.example.ui.screens.shiftMonth
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WillguardJourneyInsightsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun msFor(year: Int, monthZeroBased: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun dashboardWith(
        nowMs: Long,
        streakDays: Long = 3L,
        bestDays: Long = 5L,
        habits: List<HabitDay> = emptyList()
    ): EmberDashboardData {
        return EmberDashboardData(
            profile = UserProfile(
                userId = "guest",
                displayName = "Test",
                streakStartedAtMs = nowMs - (streakDays * 86_400_000L),
                bestStreakSeconds = bestDays * 86_400L
            ),
            streakRuns = emptyList(),
            habitDays = habits,
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList()
        )
    }

    @Test
    fun journeyMonthGridHandlesLeapYearAndYearRollover() {
        val febLeap = computeJourneyMonthGrid(2024, Calendar.FEBRUARY)
        assertEquals("February 2024", febLeap.title)
        assertEquals(29, febLeap.daysInMonth)
        assertEquals(4, febLeap.leadingBlanks) // Feb 1, 2024 is Thursday
        assertEquals("2024-02-29", febLeap.dateKeys.last())

        val febCommon = computeJourneyMonthGrid(2025, Calendar.FEBRUARY)
        assertEquals("February 2025", febCommon.title)
        assertEquals(28, febCommon.daysInMonth)
        assertEquals(6, febCommon.leadingBlanks) // Feb 1, 2025 is Saturday

        val dec2026 = computeJourneyMonthGrid(2026, Calendar.DECEMBER)
        assertEquals("December 2026", dec2026.title)
        assertEquals(31, dec2026.daysInMonth)
        assertEquals(2, dec2026.leadingBlanks) // Dec 1, 2026 is Tuesday
        assertEquals(dec2026.dateKeys.size, dec2026.dateKeys.toSet().size)

        val nextFromDec = shiftMonth(2026, Calendar.DECEMBER, 1)
        assertEquals(2027 to Calendar.JANUARY, nextFromDec)
        val prevFromJan = shiftMonth(2027, Calendar.JANUARY, -1)
        assertEquals(2026 to Calendar.DECEMBER, prevFromJan)
    }

    @Test
    fun journeyDotStatesMapAccurately() {
        assertEquals(DayDotState.NONE, resolveDayDotState(null))
        assertEquals(DayDotState.NONE, resolveDayDotState(HabitDay(dateKey = "2026-12-20", trackedClean = true)))
        assertEquals(
            DayDotState.PARTIAL,
            resolveDayDotState(HabitDay(dateKey = "2026-12-21", exerciseDone = true, trackedClean = true))
        )
        assertEquals(
            DayDotState.PARTIAL,
            resolveDayDotState(
                HabitDay(dateKey = "2026-12-22", exerciseDone = true, learningDone = true, trackedClean = true)
            )
        )
        assertEquals(
            DayDotState.ALL_THREE,
            resolveDayDotState(
                HabitDay(
                    dateKey = "2026-12-23",
                    exerciseDone = true,
                    learningDone = true,
                    mindfulnessDone = true,
                    trackedClean = true
                )
            )
        )
        assertEquals(
            DayDotState.RESET,
            resolveDayDotState(HabitDay(dateKey = "2026-12-24", exerciseDone = true, trackedClean = false))
        )
    }

    @Test
    fun insightsBreakdownPercentagesAlwaysSumTo100OrZero() {
        assertEquals(Triple(0, 0, 0), computeHabitBreakdownPercents(0, 0, 0))

        // 1/3 each => largest-remainder assigns extra 1% deterministically
        val equal = computeHabitBreakdownPercents(1, 1, 1)
        assertEquals(100, equal.first + equal.second + equal.third)

        // 6, 5, 3 => 42.857, 35.714, 21.428 => 43, 36, 21 (sum 100)
        val uneven = computeHabitBreakdownPercents(6, 5, 3)
        assertEquals(Triple(43, 36, 21), uneven)
        assertEquals(100, uneven.first + uneven.second + uneven.third)

        val single = computeHabitBreakdownPercents(0, 4, 0)
        assertEquals(Triple(0, 100, 0), single)
    }

    @Test
    fun insightsWeekRangeNavigatesAcrossYearBoundary() {
        val jan2 = msFor(2026, Calendar.JANUARY, 2)
        val current = computeInsightsWeekRange(jan2, offsetWeeks = 0)
        assertEquals(7, current.dateKeys.size)
        assertEquals("2025-12-27", current.dateKeys.first().first)
        assertEquals("2026-01-02", current.dateKeys.last().first)
        assertTrue(current.rangeLabel.contains("2025") && current.rangeLabel.contains("2026"))

        val prev = computeInsightsWeekRange(jan2, offsetWeeks = 1)
        assertEquals("2025-12-20", prev.dateKeys.first().first)
        assertEquals("2025-12-26", prev.dateKeys.last().first)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
    fun journeyMonthNavSelectionHabitToggleAndMilestonesWorkAt360dp() {
        val nowMs = msFor(2026, Calendar.DECEMBER, 24)
        val habits = listOf(
            HabitDay(dateKey = "2026-12-23", exerciseDone = true, learningDone = true, mindfulnessDone = true),
            HabitDay(dateKey = "2026-12-22", exerciseDone = true, trackedClean = true),
            HabitDay(dateKey = "2026-12-16", trackedClean = false)
        )
        val toggled = mutableListOf<Pair<String, HabitType>>()

        composeRule.setContent {
            EmberTheme {
                JourneyScreen(
                    data = dashboardWith(nowMs = nowMs, streakDays = 3L, bestDays = 5L, habits = habits),
                    nowMs = nowMs,
                    onSelectAchievement = {},
                    onToggleHabit = { key, type, _ -> toggled.add(key to type) },
                    bottomContentPadding = 104.dp,
                    drawStandaloneBackground = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Current Run").assertIsDisplayed()
        composeRule.onNodeWithText("Best Mark").assertIsDisplayed()
        composeRule.onNodeWithTag("journey_calendar_month_title").assertTextEquals("December 2026")
        composeRule.onNodeWithTag("journey_selected_day_title").assertTextEquals("Thursday, Dec 24")
        composeRule.onNodeWithTag("journey_selected_day_count").assertTextEquals("0 / 3")

        // Select Dec 23 and confirm count updates to 3 / 3
        composeRule.onNodeWithTag("journey_calendar_day_2026-12-23").performClick()
        composeRule.onNodeWithTag("journey_selected_day_title").assertTextEquals("Wednesday, Dec 23")
        composeRule.onNodeWithTag("journey_selected_day_count").assertTextEquals("3 / 3")

        // Toggle Exercise pill on selected day
        composeRule.onNodeWithTag("journey_habit_pill_exercise").performClick()
        assertEquals(listOf("2026-12-23" to HabitType.EXERCISE), toggled)

        // Navigate month forward across year rollover and back via Today button
        composeRule.onNodeWithTag("journey_calendar_next_month").performClick()
        composeRule.onNodeWithTag("journey_calendar_month_title").assertTextEquals("January 2027")
        composeRule.onNodeWithTag("journey_calendar_today_btn").performClick()
        composeRule.onNodeWithTag("journey_calendar_month_title").assertTextEquals("December 2026")

        // Scroll to verify 72-Hour Reset milestone is reachable
        composeRule.onNodeWithText("72-Hour Reset").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun insightsMetricsZeroDaysAndPeriodNavigationWorkAt393dp() {
        val nowMs = msFor(2026, Calendar.DECEMBER, 24)
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val habits = listOf(
            // Current week (Dec 18..Dec 24): 6 total check-ins (ex=3, lr=2, mf=1)
            HabitDay(dateKey = "2026-12-18", exerciseDone = true, learningDone = true),
            HabitDay(dateKey = "2026-12-20", exerciseDone = true, learningDone = true, mindfulnessDone = true),
            HabitDay(dateKey = "2026-12-24", exerciseDone = true),
            // Previous week (Dec 11..Dec 17): 0 check-ins (honest zero state)
        )
        assertEquals("2026-12-24", keyFmt.format(Calendar.getInstance().apply { timeInMillis = nowMs }.time))

        composeRule.setContent {
            EmberTheme {
                InsightsScreen(
                    data = dashboardWith(nowMs = nowMs, streakDays = 3L, bestDays = 3L, habits = habits),
                    nowMs = nowMs,
                    bottomContentPadding = 104.dp,
                    drawStandaloneBackground = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Weekly Activity").assertIsDisplayed()
        composeRule.onNodeWithTag("insights_range_label").assertTextEquals("Dec 18 – Dec 24, 2026")
        composeRule.onNodeWithTag("insights_range_next").assertIsNotEnabled()
        composeRule.onNodeWithTag("insights_checkins_value").assertTextEquals("6")
        composeRule.onNodeWithTag("insights_consistency_value").assertTextEquals("28%")
        composeRule.onNodeWithTag("insights_weekly_total").assertTextEquals("6 completed")
        // Zero-activity day Dec 19 (index 1) has NO filled bar
        composeRule.onNodeWithTag("insights_bar_track_1").assertExists()
        composeRule.onNodeWithTag("insights_bar_fill_1").assertDoesNotExist()
        // Active day Dec 20 (index 2) HAS filled bar
        composeRule.onNodeWithTag("insights_bar_fill_2").assertExists()

        // Breakdown 3/2/1 => 50 / 33 / 17
        composeRule.onNodeWithTag("insights_breakdown_exercise").performScrollTo().assertTextEquals("50%")
        composeRule.onNodeWithTag("insights_breakdown_learning").assertTextEquals("33%")
        composeRule.onNodeWithTag("insights_breakdown_mindfulness").assertTextEquals("17%")

        // Milestones Reached badge
        composeRule.onNodeWithTag("insights_milestones_badge").performScrollTo().assertTextEquals("2/6")

        // Navigate back to previous week with zero activity
        composeRule.onNodeWithTag("insights_range_prev").performScrollTo().performClick()
        composeRule.onNodeWithTag("insights_range_label").assertTextEquals("Dec 11 – Dec 17, 2026")
        composeRule.onNodeWithTag("insights_checkins_value").assertTextEquals("0")
        composeRule.onNodeWithTag("insights_consistency_value").assertTextEquals("0%")
        composeRule.onNodeWithTag("insights_breakdown_exercise").performScrollTo().assertTextEquals("0%")
        composeRule.onNodeWithTag("insights_breakdown_learning").assertTextEquals("0%")
        composeRule.onNodeWithTag("insights_breakdown_mindfulness").assertTextEquals("0%")
    }
}
