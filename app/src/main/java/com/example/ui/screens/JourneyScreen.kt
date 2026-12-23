package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AchievementSpec
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentStatus
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberEmptyState
import com.example.ui.components.MonthlyCalendarView
import com.example.ui.components.RestrainedBarChart
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun JourneyScreen(
    data: EmberDashboardData,
    nowMs: Long,
    onSelectAchievement: (AchievementSpec) -> Unit,
    commitmentSnapshot: CommitmentDashboardSnapshot? = null,
    onOpenCommitmentStatus: () -> Unit = {},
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
    val streakStartKey = remember(profile.streakStartedAtMs) {
        if (profile.streakStartedAtMs > 0L) keyFmt.format(Date(profile.streakStartedAtMs)) else ""
    }

    val last7 = remember(nowMs / 60_000L) { EmberViewModel.last7DateKeys(nowMs) }
    val weeklyValues = remember(last7, habitMap) {
        last7.map { (key, _) -> (habitMap[key]?.completedCount ?: 0).toFloat() }
    }
    val weeklyLabels = remember(last7) { last7.map { it.second } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Current & Best Streak
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmberCard(
                    modifier = Modifier.weight(1f),
                    containerColor = EmberColors.ElevatedCard,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Text(
                        text = "Current Streak",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmberColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${streak.days}d ${streak.hours}h",
                        style = MaterialTheme.typography.headlineMedium.tabular(),
                        color = EmberColors.PrimaryBright
                    )
                    Text(
                        text = if (streak.isActive) "Active commitment" else "Not yet started",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.MutedText
                    )
                }

                EmberCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Text(
                        text = "Best Streak",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmberColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = EmberViewModel.formatDurationShort(bestSeconds),
                        style = MaterialTheme.typography.headlineMedium.tabular(),
                        color = EmberColors.MilestoneAmber
                    )
                    Text(
                        text = "All-time personal mark",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.MutedText
                    )
                }
            }

            if (commitmentSnapshot != null &&
                (commitmentSnapshot.config.status == CommitmentStatus.ACTIVE ||
                    commitmentSnapshot.config.status == CommitmentStatus.COMPLETED)
            ) {
                val isCompleted = commitmentSnapshot.config.status == CommitmentStatus.COMPLETED
                val remainingText = "${commitmentSnapshot.timer.remainingDays}d ${commitmentSnapshot.timer.remainingHours}h"
                EmberCard(
                    onClick = onOpenCommitmentStatus,
                    containerColor = EmberColors.Card,
                    borderColor = if (isCompleted) {
                        EmberColors.SuccessTeal.copy(alpha = 0.6f)
                    } else {
                        EmberColors.Primary.copy(alpha = 0.45f)
                    },
                    contentPadding = PaddingValues(14.dp),
                    modifier = Modifier.testTag("journey_commitment_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (isCompleted) EmberColors.SuccessTeal else EmberColors.PrimaryBright,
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
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = if (isCompleted) {
                                    "Tap to review completion summary or start a new commitment."
                                } else {
                                    "$remainingText remaining • ${commitmentSnapshot.interruptedMonitoredPermissions.size} interrupted"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open commitment status",
                            tint = EmberColors.SecondaryText
                        )
                    }
                }
            }

            // Monthly Calendar
            val viewingCurrentMonth = displayYear == currentYear && displayMonth == currentMonth
            MonthlyCalendarView(
                year = displayYear,
                monthZeroBased = displayMonth,
                habitMap = habitMap,
                streakStartedAtMs = profile.streakStartedAtMs,
                nowMs = nowMs,
                selectedDateKey = selectedDateKey,
                onSelectDate = { selectedDateKey = it },
                onJumpToToday = if (!viewingCurrentMonth) {
                    {
                        displayYear = currentYear
                        displayMonth = currentMonth
                        selectedDateKey = todayKey
                    }
                } else null,
                onPrevMonth = {
                    if (displayMonth == 0) {
                        displayMonth = 11
                        displayYear -= 1
                    } else {
                        displayMonth -= 1
                    }
                },
                onNextMonth = {
                    if (displayMonth == 11) {
                        displayMonth = 0
                        displayYear += 1
                    } else {
                        displayMonth += 1
                    }
                }
            )

            // Calendar Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LegendChip(color = EmberColors.ElevatedCard, label = "Tracked")
                LegendChip(color = EmberColors.Primary.copy(alpha = 0.55f), label = "1-2")
                LegendChip(color = EmberColors.SuccessTeal.copy(alpha = 0.75f), label = "All 3")
                LegendChip(color = EmberColors.DangerCoral.copy(alpha = 0.75f), label = "Reset")
            }

            // Interactive Selected Day Detail Card
            SelectedDayDetailCard(
                dateKey = selectedDateKey,
                todayKey = todayKey,
                streakStartKey = streakStartKey,
                habitDay = habitMap[selectedDateKey],
                journalCount = journalCountsByDay[selectedDateKey] ?: 0,
                supportCount = supportCountsByDay[selectedDateKey] ?: 0
            )

            // Weekly Consistency Chart
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Weekly Consistency",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "Daily habit anchors completed over the last 7 days",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(14.dp))
                RestrainedBarChart(
                    values = weeklyValues,
                    labels = weeklyLabels,
                    barColor = EmberColors.Primary
                )
            }

            // Milestones
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Milestones",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                EmberCatalog.milestones.forEachIndexed { idx, milestone ->
                    val reached = streak.days >= milestone.requiredDays || (bestSeconds / 86400L) >= milestone.requiredDays
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (reached) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (reached) EmberColors.SuccessTeal else EmberColors.MutedText,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = milestone.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (reached) EmberColors.PrimaryText else EmberColors.SecondaryText
                            )
                            Text(
                                text = milestone.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.MutedText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (reached) EmberColors.TealContainer else EmberColors.SecondaryBackground,
                            border = BorderStroke(
                                1.dp,
                                if (reached) EmberColors.SuccessTeal.copy(alpha = 0.5f) else EmberColors.Border
                            )
                        ) {
                            Text(
                                text = "${milestone.requiredDays}d",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = if (reached) EmberColors.SuccessTeal else EmberColors.MutedText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
                    color = EmberColors.PrimaryText
                )
                val rows = EmberCatalog.achievements.chunked(2)
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { spec ->
                            val unlocked = profile.unlockedAchievementIds.contains(spec.id)
                            EmberCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("achievement_card_${spec.id}"),
                                containerColor = if (unlocked) EmberColors.AmberContainer else EmberColors.Card,
                                borderColor = if (unlocked) EmberColors.MilestoneAmber.copy(alpha = 0.55f) else EmberColors.Border,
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
                                        tint = if (unlocked) EmberColors.MilestoneAmber else EmberColors.MutedText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = spec.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (unlocked) EmberColors.MilestoneAmber else EmberColors.MutedText
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = spec.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (unlocked) "Unlocked" else "In progress",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (unlocked) EmberColors.MilestoneAmber else EmberColors.MutedText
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
                    color = EmberColors.PrimaryText
                )
                if (data.streakRuns.isEmpty()) {
                    if (profile.previousStreakSeconds > 0L) {
                        EmberCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Last recorded run",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.SecondaryText
                                )
                                Text(
                                    text = EmberViewModel.formatDurationShort(profile.previousStreakSeconds),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = EmberColors.PrimaryBright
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
                        EmberCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = EmberViewModel.formatDurationShort(run.durationSeconds),
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = EmberColors.PrimaryBright
                                )
                                Text(
                                    text = dateFmt.format(Date(run.endedAtMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmberColors.MutedText
                                )
                            }
                            if (run.reflectionNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = run.reflectionNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmberColors.SecondaryText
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
private fun SelectedDayDetailCard(
    dateKey: String,
    todayKey: String,
    streakStartKey: String,
    habitDay: HabitDay?,
    journalCount: Int,
    supportCount: Int
) {
    val keyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val displayFmt = remember { SimpleDateFormat("EEEE, MMM d, yyyy", Locale.US) }
    val formattedDate = remember(dateKey) {
        runCatching { keyFmt.parse(dateKey)?.let { displayFmt.format(it) } }.getOrNull() ?: dateKey
    }
    val isFuture = dateKey > todayKey
    val wasResetDay = habitDay != null && !habitDay.trackedClean
    val inStreakWindow = streakStartKey.isNotEmpty() && dateKey >= streakStartKey && dateKey <= todayKey
    val statusLabel = when {
        wasResetDay -> "Reset logged"
        (habitDay?.completedCount ?: 0) >= 3 -> "All habits completed"
        inStreakWindow -> "Active streak day"
        isFuture -> "Upcoming day"
        habitDay != null -> "Partial day logged"
        else -> "No activity logged"
    }
    val statusColor = when {
        wasResetDay -> EmberColors.DangerCoral
        (habitDay?.completedCount ?: 0) >= 3 -> EmberColors.SuccessTeal
        inStreakWindow -> EmberColors.PrimaryBright
        else -> EmberColors.MutedText
    }

    EmberCard(
        containerColor = EmberColors.SecondaryBackground,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("journey_selected_day_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = if (dateKey == todayKey) "Today • $statusLabel" else statusLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor
                )
            }
            Text(
                text = "${habitDay?.completedCount ?: 0}/3",
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = statusColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DayHabitBadge(
                label = HabitType.EXERCISE.label,
                done = habitDay?.exerciseDone == true,
                minutes = habitDay?.exerciseMinutes ?: 0L,
                modifier = Modifier.weight(1f)
            )
            DayHabitBadge(
                label = HabitType.LEARNING.label,
                done = habitDay?.learningDone == true,
                minutes = habitDay?.learningMinutes ?: 0L,
                modifier = Modifier.weight(1f)
            )
            DayHabitBadge(
                label = HabitType.MINDFULNESS.label,
                done = habitDay?.mindfulnessDone == true,
                minutes = habitDay?.mindfulnessMinutes ?: 0L,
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
                            tint = EmberColors.Primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$journalCount journal ${if (journalCount == 1) "entry" else "entries"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                }
                if (supportCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Spa,
                            contentDescription = null,
                            tint = EmberColors.SuccessTeal,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "$supportCount support ${if (supportCount == 1) "session" else "sessions"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHabitBadge(
    label: String,
    done: Boolean,
    minutes: Long,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (done) EmberColors.TealContainer else EmberColors.Card,
        border = BorderStroke(
            1.dp,
            if (done) EmberColors.SuccessTeal.copy(alpha = 0.5f) else EmberColors.Border
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (done) EmberColors.SuccessTeal else EmberColors.MutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (done) "${minutes.coerceAtLeast(1L)}m" else "—",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = if (done) EmberColors.PrimaryText else EmberColors.MutedText
            )
        }
    }
}

@Composable
private fun LegendChip(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = EmberColors.SecondaryText
        )
    }
}
