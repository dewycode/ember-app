package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AchievementSpec
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentStatus
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.ui.components.EmberEmptyState
import com.example.ui.theme.EmberColors
import com.example.ui.theme.HarborGlassCard
import com.example.ui.theme.HarborGlassLevel
import com.example.ui.theme.WillguardHomeTokens
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val DotPartialColor = Color(0xFF6E7887)
private val DotAllDoneColor = Color(0xFF2882E0)
private val DotResetColor = Color(0xFFC2644B)

internal enum class DayDotState {
    NONE,
    PARTIAL,
    ALL_THREE,
    RESET
}

internal data class JourneyMonthGrid(
    val year: Int,
    val monthZeroBased: Int,
    val title: String,
    val leadingBlanks: Int,
    val daysInMonth: Int,
    val dateKeys: List<String>
)

internal fun shiftMonth(year: Int, monthZeroBased: Int, delta: Int): Pair<Int, Int> {
    val cal = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        add(Calendar.MONTH, delta)
    }
    return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
}

internal fun computeJourneyMonthGrid(year: Int, monthZeroBased: Int): JourneyMonthGrid {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
    }
    val leadingBlanks = (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY).coerceIn(0, 6)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val title = SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val keys = List(daysInMonth) { idx ->
        cal.set(Calendar.DAY_OF_MONTH, idx + 1)
        keyFmt.format(cal.time)
    }
    return JourneyMonthGrid(
        year = year,
        monthZeroBased = monthZeroBased,
        title = title,
        leadingBlanks = leadingBlanks,
        daysInMonth = daysInMonth,
        dateKeys = keys
    )
}

internal fun resolveDayDotState(habitDay: HabitDay?): DayDotState {
    if (habitDay == null) return DayDotState.NONE
    if (!habitDay.trackedClean) return DayDotState.RESET
    val count = habitDay.completedCount
    return when {
        count >= 3 -> DayDotState.ALL_THREE
        count in 1..2 -> DayDotState.PARTIAL
        else -> DayDotState.NONE
    }
}

@Composable
fun JourneyScreen(
    data: EmberDashboardData,
    nowMs: Long,
    onSelectAchievement: (AchievementSpec) -> Unit,
    onToggleHabit: (dateKey: String, habitType: HabitType, currentDay: HabitDay?) -> Unit = { _, _, _ -> },
    commitmentSnapshot: CommitmentDashboardSnapshot? = null,
    onOpenCommitmentStatus: () -> Unit = {},
    bottomContentPadding: Dp = 104.dp,
    drawStandaloneBackground: Boolean = true,
    modifier: Modifier = Modifier
) {
    val profile = data.profile
    val streak = remember(profile.streakStartedAtMs, nowMs) {
        EmberViewModel.computeStreak(profile.streakStartedAtMs, nowMs)
    }
    val bestSeconds = maxOf(profile.bestStreakSeconds, streak.totalSeconds)
    val habitMap = remember(data.habitDays) { data.habitDays.associateBy { it.dateKey } }

    val keyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val todayKey = remember(nowMs / 60_000L) { EmberViewModel.todayDateKey(nowMs) }
    val initialCal = remember { Calendar.getInstance().apply { timeInMillis = nowMs } }
    val currentYear = remember(todayKey) { Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.YEAR) }
    val currentMonth = remember(todayKey) { Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.MONTH) }
    var displayYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var selectedDateKey by remember { mutableStateOf(todayKey) }

    val journalCountsByDay = remember(data.journalEntries) {
        data.journalEntries.mapNotNull { entry ->
            entry.createdAt?.toDate()?.let { keyFmt.format(it) }
        }.groupingBy { it }.eachCount()
    }
    val supportCountsByDay = remember(data.supportSessions) {
        data.supportSessions.mapNotNull { session ->
            session.createdAt?.toDate()?.let { keyFmt.format(it) }
        }.groupingBy { it }.eachCount()
    }

    val viewingCurrentMonth = displayYear == currentYear && displayMonth == currentMonth

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (drawStandaloneBackground) Modifier.background(WillguardHomeTokens.ObsidianBg) else Modifier),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = bottomContentPadding
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Unified Streak Summary Card (Current Run | Best Mark)
            HarborGlassCard(
                level = HarborGlassLevel.MEDIUM,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.testTag("journey_streak_summary_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Current Run",
                            style = MaterialTheme.typography.labelMedium,
                            color = WillguardHomeTokens.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${streak.days}d ${streak.hours}h",
                            style = MaterialTheme.typography.titleLarge.tabular().copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = WillguardHomeTokens.TextPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(38.dp)
                            .background(WillguardHomeTokens.HairlineDivider)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Best Mark",
                            style = MaterialTheme.typography.labelMedium,
                            color = WillguardHomeTokens.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = EmberViewModel.formatDurationShort(bestSeconds),
                            style = MaterialTheme.typography.titleLarge.tabular().copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = WillguardHomeTokens.TextPrimary
                        )
                    }
                }
            }

            if (commitmentSnapshot != null &&
                (commitmentSnapshot.config.status == CommitmentStatus.ACTIVE ||
                    commitmentSnapshot.config.status == CommitmentStatus.COMPLETED)
            ) {
                val isCompleted = commitmentSnapshot.config.status == CommitmentStatus.COMPLETED
                val remainingText = "${commitmentSnapshot.timer.remainingDays}d ${commitmentSnapshot.timer.remainingHours}h"
                HarborGlassCard(
                    level = if (isCompleted) HarborGlassLevel.SUBTLE else HarborGlassLevel.URGENT_BLUE,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(14.dp),
                    onClick = onOpenCommitmentStatus,
                    modifier = Modifier.testTag("journey_commitment_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (isCompleted) WillguardHomeTokens.Cyan else WillguardHomeTokens.IceBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCompleted) {
                                    "${commitmentSnapshot.config.durationDays}-Day Commitment Completed"
                                } else {
                                    "${commitmentSnapshot.config.durationDays}-Day Commitment Active"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = WillguardHomeTokens.TextPrimary
                            )
                            Text(
                                text = if (isCompleted) {
                                    "Tap to review completion summary or start a new commitment."
                                } else {
                                    "$remainingText remaining • ${commitmentSnapshot.interruptedMonitoredPermissions.size} interrupted"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = WillguardHomeTokens.TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open commitment status",
                            tint = WillguardHomeTokens.TextSecondary
                        )
                    }
                }
            }

            // Dynamic Monthly Calendar Card
            JourneyCalendarCard(
                year = displayYear,
                monthZeroBased = displayMonth,
                todayKey = todayKey,
                selectedDateKey = selectedDateKey,
                habitMap = habitMap,
                showJumpToToday = !viewingCurrentMonth,
                onSelectDate = { selectedDateKey = it },
                onPrevMonth = {
                    val (y, m) = shiftMonth(displayYear, displayMonth, -1)
                    displayYear = y
                    displayMonth = m
                },
                onNextMonth = {
                    val (y, m) = shiftMonth(displayYear, displayMonth, 1)
                    displayYear = y
                    displayMonth = m
                },
                onJumpToToday = {
                    displayYear = currentYear
                    displayMonth = currentMonth
                    selectedDateKey = todayKey
                }
            )

            // Interactive Selected-Day Habits Card
            val selectedHabitDay = habitMap[selectedDateKey]
            SelectedDayHabitsCard(
                dateKey = selectedDateKey,
                currentYear = currentYear,
                habitDay = selectedHabitDay,
                journalCount = journalCountsByDay[selectedDateKey] ?: 0,
                supportCount = supportCountsByDay[selectedDateKey] ?: 0,
                onToggleHabit = { habitType ->
                    onToggleHabit(selectedDateKey, habitType, selectedHabitDay)
                }
            )

            // Milestones (Inset-Grouped Matte Dark Card)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Milestones",
                    style = MaterialTheme.typography.titleMedium,
                    color = WillguardHomeTokens.TextPrimary
                )
                HarborGlassCard(
                    level = HarborGlassLevel.SUBTLE,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("journey_milestones_card")
                ) {
                    EmberCatalog.milestones.forEachIndexed { idx, milestone ->
                        val reached = streak.days >= milestone.requiredDays ||
                            (bestSeconds / 86400L) >= milestone.requiredDays
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp)
                                .testTag("journey_milestone_${milestone.requiredDays}d"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (reached) {
                                            Modifier.background(WillguardHomeTokens.Cyan)
                                        } else {
                                            Modifier.border(
                                                width = 1.5.dp,
                                                color = Color(0xFF475160),
                                                shape = CircleShape
                                            )
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (reached) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Reached",
                                        tint = WillguardHomeTokens.DateSelectedText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = milestone.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                    color = if (reached) {
                                        WillguardHomeTokens.TextPrimary
                                    } else {
                                        WillguardHomeTokens.TextPrimary.copy(alpha = 0.92f)
                                    }
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = milestone.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WillguardHomeTokens.TextMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (reached) {
                                    Color(0xFF14355B)
                                } else {
                                    WillguardHomeTokens.HomeSurface3
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (reached) {
                                        WillguardHomeTokens.Cyan.copy(alpha = 0.5f)
                                    } else {
                                        WillguardHomeTokens.HomeBorder
                                    }
                                )
                            ) {
                                Text(
                                    text = "${milestone.requiredDays}d",
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = if (reached) {
                                        WillguardHomeTokens.IceBlue
                                    } else {
                                        WillguardHomeTokens.TextSecondary
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (idx < EmberCatalog.milestones.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = WillguardHomeTokens.HairlineDivider
                            )
                        }
                    }
                }
            }

            // Personal Achievements
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Personal Achievements",
                    style = MaterialTheme.typography.titleMedium,
                    color = WillguardHomeTokens.TextPrimary
                )
                val rows = EmberCatalog.achievements.chunked(2)
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { spec ->
                            val unlocked = profile.unlockedAchievementIds.contains(spec.id)
                            HarborGlassCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("achievement_card_${spec.id}"),
                                level = if (unlocked) HarborGlassLevel.MEDIUM else HarborGlassLevel.SUBTLE,
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(14.dp),
                                onClick = { onSelectAchievement(spec) }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (unlocked) Icons.Outlined.EmojiEvents else Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = if (unlocked) EmberColors.MilestoneAmber else WillguardHomeTokens.TextMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = spec.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (unlocked) EmberColors.MilestoneAmber else WillguardHomeTokens.TextMuted
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = spec.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = WillguardHomeTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (unlocked) "Unlocked" else "In progress",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (unlocked) EmberColors.MilestoneAmber else WillguardHomeTokens.TextMuted
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Previous Runs
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Previous Runs",
                    style = MaterialTheme.typography.titleMedium,
                    color = WillguardHomeTokens.TextPrimary
                )
                if (data.streakRuns.isEmpty()) {
                    if (profile.previousStreakSeconds > 0L) {
                        HarborGlassCard(
                            level = HarborGlassLevel.SUBTLE,
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Last recorded run",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = WillguardHomeTokens.TextSecondary
                                )
                                Text(
                                    text = EmberViewModel.formatDurationShort(profile.previousStreakSeconds),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = WillguardHomeTokens.BlueGlow
                                )
                            }
                        }
                    } else {
                        EmberEmptyState(
                            icon = Icons.Outlined.History,
                            title = "No prior runs logged",
                            subtitle = "Completed or reset runs appear here with your reflection notes so every attempt informs the next."
                        )
                    }
                } else {
                    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.US) }
                    data.streakRuns.forEach { run ->
                        HarborGlassCard(
                            level = HarborGlassLevel.SUBTLE,
                            cornerRadius = 16.dp,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = EmberViewModel.formatDurationShort(run.durationSeconds),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = WillguardHomeTokens.BlueGlow
                                )
                                Text(
                                    text = dateFmt.format(Date(run.endedAtMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WillguardHomeTokens.TextMuted
                                )
                            }
                            if (run.reflectionNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = run.reflectionNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WillguardHomeTokens.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun JourneyCalendarCard(
    year: Int,
    monthZeroBased: Int,
    todayKey: String,
    selectedDateKey: String,
    habitMap: Map<String, HabitDay>,
    showJumpToToday: Boolean,
    onSelectDate: (String) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit
) {
    val grid = remember(year, monthZeroBased) { computeJourneyMonthGrid(year, monthZeroBased) }
    val weekdayLabels = remember { listOf("S", "M", "T", "W", "T", "F", "S") }

    HarborGlassCard(
        level = HarborGlassLevel.SUBTLE,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        modifier = Modifier.testTag("journey_calendar_card")
    ) {
        // Month/Year Header + Previous/Next arrows
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = grid.title,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                color = WillguardHomeTokens.TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("journey_calendar_month_title")
            )
            if (showJumpToToday) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = WillguardHomeTokens.HomeSurface3,
                    border = BorderStroke(1.dp, WillguardHomeTokens.GlassBorderCool),
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onJumpToToday)
                        .testTag("journey_calendar_today_btn")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelSmall,
                            color = WillguardHomeTokens.IceBlue
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
            IconButton(
                onClick = onPrevMonth,
                modifier = Modifier.testTag("journey_calendar_prev_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = WillguardHomeTokens.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onNextMonth,
                modifier = Modifier.testTag("journey_calendar_next_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = WillguardHomeTokens.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Weekday headers
        Row(modifier = Modifier.fillMaxWidth()) {
            weekdayLabels.forEach { dayLetter ->
                Text(
                    text = dayLetter,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp
                    ),
                    color = WillguardHomeTokens.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Dynamic month rows
        val totalSlots = grid.leadingBlanks + grid.daysInMonth
        val weekRows = (totalSlots + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (week in 0 until weekRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (dow in 0 until 7) {
                        val slot = week * 7 + dow
                        val dayIndex = slot - grid.leadingBlanks
                        if (dayIndex < 0 || dayIndex >= grid.daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                            val dateKey = grid.dateKeys[dayIndex]
                            val dayNumber = dayIndex + 1
                            val isSelected = dateKey == selectedDateKey
                            val isToday = dateKey == todayKey
                            val isFuture = dateKey > todayKey
                            val dotState = resolveDayDotState(habitMap[dateKey])
                            val dotColor = when (dotState) {
                                DayDotState.PARTIAL -> DotPartialColor
                                DayDotState.ALL_THREE -> DotAllDoneColor
                                DayDotState.RESET -> DotResetColor
                                DayDotState.NONE -> Color.Transparent
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        role = Role.Button,
                                        onClick = { onSelectDate(dateKey) }
                                    )
                                    .semantics {
                                        contentDescription = buildString {
                                            append(dateKey)
                                            if (isToday) append(", Today")
                                            if (isSelected) append(", Selected")
                                            when (dotState) {
                                                DayDotState.ALL_THREE -> append(", All 3 habits done")
                                                DayDotState.PARTIAL -> append(", Partial habits done")
                                                DayDotState.RESET -> append(", Reset logged")
                                                DayDotState.NONE -> Unit
                                            }
                                        }
                                    }
                                    .testTag("journey_calendar_day_$dateKey"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(34.dp)
                                            .height(30.dp)
                                            .then(
                                                if (isSelected) {
                                                    Modifier
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(WillguardHomeTokens.DateSelectedFill)
                                                } else if (isToday) {
                                                    Modifier
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .border(
                                                            1.dp,
                                                            WillguardHomeTokens.GlassBorderCool,
                                                            RoundedCornerShape(9.dp)
                                                        )
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNumber.toString(),
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.sp,
                                                fontWeight = if (isSelected || isToday) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Normal
                                                }
                                            ),
                                            color = when {
                                                isSelected -> WillguardHomeTokens.DateSelectedText
                                                isFuture -> WillguardHomeTokens.TextPrimary.copy(alpha = 0.72f)
                                                else -> WillguardHomeTokens.TextPrimary
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact centered semantic legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CalendarLegendItem(color = DotPartialColor, label = "1–2")
            Spacer(modifier = Modifier.width(18.dp))
            CalendarLegendItem(color = DotAllDoneColor, label = "All 3")
            Spacer(modifier = Modifier.width(18.dp))
            CalendarLegendItem(color = DotResetColor, label = "Reset")
        }
    }
}

@Composable
private fun CalendarLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = WillguardHomeTokens.TextMuted
        )
    }
}

@Composable
private fun SelectedDayHabitsCard(
    dateKey: String,
    currentYear: Int,
    habitDay: HabitDay?,
    journalCount: Int,
    supportCount: Int,
    onToggleHabit: (HabitType) -> Unit
) {
    val keyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val sameYearFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.US) }
    val otherYearFmt = remember { SimpleDateFormat("EEEE, MMM d, yyyy", Locale.US) }
    val formattedDate = remember(dateKey, currentYear) {
        runCatching {
            val date = keyFmt.parse(dateKey) ?: return@runCatching dateKey
            val cal = Calendar.getInstance().apply { time = date }
            if (cal.get(Calendar.YEAR) == currentYear) sameYearFmt.format(date) else otherYearFmt.format(date)
        }.getOrNull() ?: dateKey
    }
    val completedCount = habitDay?.completedCount ?: 0

    HarborGlassCard(
        level = HarborGlassLevel.SUBTLE,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("journey_selected_day_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                color = WillguardHomeTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("journey_selected_day_title")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "$completedCount / 3",
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = if (completedCount >= 3) WillguardHomeTokens.Cyan else WillguardHomeTokens.TextMuted,
                modifier = Modifier.testTag("journey_selected_day_count")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HabitTogglePill(
                type = HabitType.EXERCISE,
                done = habitDay?.exerciseDone == true,
                onClick = { onToggleHabit(HabitType.EXERCISE) },
                modifier = Modifier.weight(1f)
            )
            HabitTogglePill(
                type = HabitType.LEARNING,
                done = habitDay?.learningDone == true,
                onClick = { onToggleHabit(HabitType.LEARNING) },
                modifier = Modifier.weight(1f)
            )
            HabitTogglePill(
                type = HabitType.MINDFULNESS,
                done = habitDay?.mindfulnessDone == true,
                onClick = { onToggleHabit(HabitType.MINDFULNESS) },
                modifier = Modifier.weight(1f)
            )
        }

        if (journalCount > 0 || supportCount > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (journalCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Book,
                            contentDescription = null,
                            tint = WillguardHomeTokens.BlueGlow,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$journalCount journal ${if (journalCount == 1) "entry" else "entries"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WillguardHomeTokens.TextSecondary
                        )
                    }
                }
                if (supportCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Spa,
                            contentDescription = null,
                            tint = WillguardHomeTokens.Cyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$supportCount support ${if (supportCount == 1) "session" else "sessions"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = WillguardHomeTokens.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitTogglePill(
    type: HabitType,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (done) Color(0xFF132F52) else WillguardHomeTokens.HomeSurface2,
        border = BorderStroke(
            width = 1.dp,
            color = if (done) WillguardHomeTokens.Cyan.copy(alpha = 0.7f) else WillguardHomeTokens.HomeBorder
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(
                role = Role.Checkbox,
                onClick = onClick
            )
            .testTag("journey_habit_pill_${type.name.lowercase(Locale.US)}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .then(
                        if (done) {
                            Modifier.background(WillguardHomeTokens.Cyan)
                        } else {
                            Modifier.border(1.2.dp, Color(0xFF5A6577), CircleShape)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (done) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = WillguardHomeTokens.DateSelectedText,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = type.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = if (done) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (done) WillguardHomeTokens.IceBlue else WillguardHomeTokens.TextSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
