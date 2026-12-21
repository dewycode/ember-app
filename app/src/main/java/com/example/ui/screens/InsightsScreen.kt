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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.model.EmberCatalog
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberEmptyState
import com.example.ui.components.RestrainedBarChart
import com.example.ui.components.RestrainedLineChart
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun InsightsScreen(
    data: EmberDashboardData,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val profile = data.profile
    val streak = remember(profile.streakStartedAtMs, nowMs) {
        EmberViewModel.computeStreak(profile.streakStartedAtMs, nowMs)
    }
    val longestSec = maxOf(profile.bestStreakSeconds, streak.totalSeconds)
    val habitMap = remember(data.habitDays) { data.habitDays.associateBy { it.dateKey } }

    val last7 = remember(nowMs / 60_000L) { EmberViewModel.last7DateKeys(nowMs) }
    val weeklyValues = remember(last7, habitMap) {
        last7.map { (k, _) -> (habitMap[k]?.completedCount ?: 0).toFloat() }
    }
    val weeklyLabels = remember(last7) { last7.map { it.second } }

    val habitConsistencyPct = remember(last7, habitMap) {
        val done = last7.sumOf { (k, _) -> habitMap[k]?.completedCount ?: 0 }
        ((done.toFloat() / 21f) * 100f).toInt()
    }

    // Monthly 4-week bucketed activity trend
    val monthlyBuckets = remember(data.habitDays, data.supportSessions, nowMs / 60_000L) {
        val cal = Calendar.getInstance()
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labels = listOf("W1", "W2", "W3", "W4")
        val values = List(4) { weekIdx ->
            val daysBackEnd = (3 - weekIdx) * 7
            var score = 0f
            for (d in 0 until 7) {
                cal.timeInMillis = nowMs
                cal.add(Calendar.DAY_OF_YEAR, -(daysBackEnd + d))
                val k = keyFmt.format(cal.time)
                score += (habitMap[k]?.completedCount ?: 0).toFloat()
            }
            score
        }
        values to labels
    }

    val milestonesReached = remember(streak.days, longestSec) {
        val bestDays = longestSec / 86400L
        EmberCatalog.milestones.count { streak.days >= it.requiredDays || bestDays >= it.requiredDays }
    }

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
            // 2x2 Summary Metrics
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InsightMetricCard(
                    icon = Icons.Outlined.Timer,
                    accent = EmberColors.PrimaryBright,
                    label = "Current Streak",
                    value = "${streak.days}d ${streak.hours}h",
                    modifier = Modifier.weight(1f)
                )
                InsightMetricCard(
                    icon = Icons.Outlined.EmojiEvents,
                    accent = EmberColors.MilestoneAmber,
                    label = "Longest Streak",
                    value = EmberViewModel.formatDurationShort(longestSec),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InsightMetricCard(
                    icon = Icons.Outlined.Psychology,
                    accent = EmberColors.Primary,
                    label = "Support Sessions",
                    value = "${data.supportSessions.size}",
                    modifier = Modifier.weight(1f)
                )
                InsightMetricCard(
                    icon = Icons.Outlined.CheckCircleOutline,
                    accent = EmberColors.SuccessTeal,
                    label = "Habit Consistency",
                    value = "$habitConsistencyPct%",
                    modifier = Modifier.weight(1f)
                )
            }

            // Weekly Graph
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Weekly Habit Anchors",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "Completed anchors per day (0–3 scale)",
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

            // Monthly Trend Graph
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Monthly Momentum",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "Habit completions grouped across the past 4 weeks",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(14.dp))
                RestrainedLineChart(
                    values = monthlyBuckets.first,
                    labels = monthlyBuckets.second,
                    lineColor = EmberColors.SuccessTeal
                )
            }

            // Milestones Summary
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Milestones Reached",
                            style = MaterialTheme.typography.titleMedium,
                            color = EmberColors.PrimaryText
                        )
                        Text(
                            text = "$milestonesReached of ${EmberCatalog.milestones.size} key checkpoints cleared",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmberColors.AmberContainer,
                        border = BorderStroke(1.dp, EmberColors.MilestoneAmber.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "$milestonesReached/${EmberCatalog.milestones.size}",
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = EmberColors.MilestoneAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Exercise History
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Exercise & Support History",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                if (data.supportSessions.isEmpty()) {
                    EmberEmptyState(
                        icon = Icons.Outlined.Analytics,
                        title = "No support sessions recorded yet",
                        subtitle = "Complete any Urge Support or Meditation activity to log duration, score, and urge reduction here."
                    )
                } else {
                    val dateFmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.US) }
                    data.supportSessions.take(15).forEach { session ->
                        EmberCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = session.exerciseEnum.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText
                                )
                                Text(
                                    text = dateFmt.format(session.createdAt?.toDate() ?: Date()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmberColors.MutedText
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "${session.durationSeconds}s",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = EmberColors.PrimaryBright
                                )
                                Text(
                                    text = "Urge ${session.urgeIntensityBefore} → ${session.urgeIntensityAfter}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (session.urgeIntensityAfter <= session.urgeIntensityBefore) {
                                        EmberColors.SuccessTeal
                                    } else EmberColors.SecondaryText
                                )
                                if (session.score > 0L) {
                                    Text(
                                        text = "Score ${session.score}",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = EmberColors.MilestoneAmber
                                    )
                                }
                            }
                            if (session.outcomeNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = session.outcomeNote,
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
private fun InsightMetricCard(
    icon: ImageVector,
    accent: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    EmberCard(
        modifier = modifier,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = EmberColors.SecondaryText
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.tabular(),
            color = EmberColors.PrimaryText
        )
    }
}
