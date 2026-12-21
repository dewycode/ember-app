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
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AchievementSpec
import com.example.data.model.EmberCatalog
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
    modifier: Modifier = Modifier
) {
    val profile = data.profile
    val streak = remember(profile.streakStartedAtMs, nowMs) {
        EmberViewModel.computeStreak(profile.streakStartedAtMs, nowMs)
    }
    val bestSeconds = maxOf(profile.bestStreakSeconds, streak.totalSeconds)
    val habitMap = remember(data.habitDays) { data.habitDays.associateBy { it.dateKey } }

    val initialCal = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }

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

            // Monthly Calendar
            MonthlyCalendarView(
                year = displayYear,
                monthZeroBased = displayMonth,
                habitMap = habitMap,
                streakStartedAtMs = profile.streakStartedAtMs,
                nowMs = nowMs,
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
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                LegendChip(color = EmberColors.ElevatedCard, label = "Tracked Day")
                LegendChip(color = EmberColors.Primary.copy(alpha = 0.5f), label = "1-2 Habits")
                LegendChip(color = EmberColors.SuccessTeal.copy(alpha = 0.7f), label = "All 3 Habits")
            }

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
                    EmberEmptyState(
                        icon = Icons.Outlined.History,
                        title = "No prior runs logged",
                        subtitle = "Completed or reset runs appear here with your reflection notes so every attempt informs the next."
                    )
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
