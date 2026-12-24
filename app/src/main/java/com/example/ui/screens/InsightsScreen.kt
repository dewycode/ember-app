package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EmberCatalog
import com.example.ui.components.EmberEmptyState
import com.example.ui.components.RestrainedLineChart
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
import kotlin.math.floor

private val BreakdownExerciseColor = Color(0xFF1F6CC7)
private val BreakdownLearningColor = Color(0xFF4B84CE)
private val BreakdownMindfulnessColor = Color(0xFF6B7B91)

private val CapsuleBarGradient = Brush.verticalGradient(
    colorStops = arrayOf(
        0.00f to Color(0xFF4D94E0),
        0.45f to Color(0xFF1865BA),
        1.00f to Color(0xFF0E458A)
    )
)

internal data class InsightsWeekRange(
    val dateKeys: List<Pair<String, String>>,
    val rangeLabel: String
)

internal fun computeInsightsWeekRange(nowMs: Long, offsetWeeks: Int): InsightsWeekRange {
    val safeOffset = offsetWeeks.coerceAtLeast(0)
    val endCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -(safeOffset * 7))
    }
    val startCal = Calendar.getInstance().apply {
        timeInMillis = endCal.timeInMillis
        add(Calendar.DAY_OF_YEAR, -6)
    }

    val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val dayFmt = SimpleDateFormat("EEE", Locale.US)
    val cursor = Calendar.getInstance().apply { timeInMillis = startCal.timeInMillis }
    val keys = List(7) {
        val pair = keyFmt.format(cursor.time) to dayFmt.format(cursor.time).take(2)
        cursor.add(Calendar.DAY_OF_YEAR, 1)
        pair
    }

    val sameYear = startCal.get(Calendar.YEAR) == endCal.get(Calendar.YEAR)
    val startLabel = if (sameYear) {
        SimpleDateFormat("MMM d", Locale.US).format(startCal.time)
    } else {
        SimpleDateFormat("MMM d, yyyy", Locale.US).format(startCal.time)
    }
    val endLabel = SimpleDateFormat("MMM d, yyyy", Locale.US).format(endCal.time)
    return InsightsWeekRange(
        dateKeys = keys,
        rangeLabel = "$startLabel – $endLabel"
    )
}

/**
 * Computes integer percentages for Exercise, Learning, and Mindfulness using the
 * largest-remainder method so non-zero breakdowns always sum to exactly 100%.
 */
internal fun computeHabitBreakdownPercents(
    exerciseCount: Int,
    learningCount: Int,
    mindfulnessCount: Int
): Triple<Int, Int, Int> {
    val counts = intArrayOf(
        exerciseCount.coerceAtLeast(0),
        learningCount.coerceAtLeast(0),
        mindfulnessCount.coerceAtLeast(0)
    )
    val total = counts.sum()
    if (total <= 0) return Triple(0, 0, 0)

    val raw = DoubleArray(3) { counts[it] * 100.0 / total }
    val floors = IntArray(3) { floor(raw[it]).toInt() }
    val remainder = 100 - floors.sum()
    val order = listOf(0, 1, 2).sortedWith(
        compareByDescending<Int> { raw[it] - floors[it] }.thenBy { it }
    )
    for (i in 0 until remainder) {
        floors[order[i]] += 1
    }
    return Triple(floors[0], floors[1], floors[2])
}

@Composable
fun InsightsScreen(
    data: EmberDashboardData,
    nowMs: Long,
    bottomContentPadding: Dp = 104.dp,
    drawStandaloneBackground: Boolean = true,
    modifier: Modifier = Modifier
) {
    val profile = data.profile
    val streak = remember(profile.streakStartedAtMs, nowMs) {
        EmberViewModel.computeStreak(profile.streakStartedAtMs, nowMs)
    }
    val longestSec = maxOf(profile.bestStreakSeconds, streak.totalSeconds)
    val habitMap = remember(data.habitDays) { data.habitDays.associateBy { it.dateKey } }

    var periodOffsetWeeks by remember { mutableIntStateOf(0) }
    val weekRange = remember(nowMs / 60_000L, periodOffsetWeeks) {
        computeInsightsWeekRange(nowMs, periodOffsetWeeks)
    }

    val weeklyCounts = remember(weekRange, habitMap) {
        weekRange.dateKeys.map { (key, _) -> (habitMap[key]?.completedCount ?: 0).coerceIn(0, 3) }
    }
    val weeklyLabels = remember(weekRange) { weekRange.dateKeys.map { it.second } }
    val totalCheckIns = remember(weeklyCounts) { weeklyCounts.sum() }
    val consistencyPct = remember(totalCheckIns) {
        ((totalCheckIns.toFloat() / 21f) * 100f).toInt()
    }

    // Habit breakdown from the exact same 7-day window
    val (exerciseCount, learningCount, mindfulnessCount) = remember(weekRange, habitMap) {
        var ex = 0
        var lr = 0
        var mf = 0
        weekRange.dateKeys.forEach { (key, _) ->
            val day = habitMap[key]
            if (day?.exerciseDone == true) ex += 1
            if (day?.learningDone == true) lr += 1
            if (day?.mindfulnessDone == true) mf += 1
        }
        Triple(ex, lr, mf)
    }
    val breakdownPercents = remember(exerciseCount, learningCount, mindfulnessCount) {
        computeHabitBreakdownPercents(exerciseCount, learningCount, mindfulnessCount)
    }
    val breakdownTotal = exerciseCount + learningCount + mindfulnessCount

    // Monthly 4-week bucketed activity trend
    val monthlyBuckets = remember(data.habitDays, nowMs / 60_000L) {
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
            // Frosted Date Range Selector Capsule
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF132642).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, WillguardHomeTokens.GlassBorderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("insights_date_range_capsule")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { periodOffsetWeeks += 1 },
                        modifier = Modifier.testTag("insights_range_prev")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(0x336D9ED8))
                                .border(1.dp, WillguardHomeTokens.GlassBorderCool, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous week",
                                tint = WillguardHomeTokens.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = weekRange.rangeLabel,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = WillguardHomeTokens.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insights_range_label")
                    )

                    val canAdvance = periodOffsetWeeks > 0
                    IconButton(
                        onClick = { if (canAdvance) periodOffsetWeeks -= 1 },
                        enabled = canAdvance,
                        modifier = Modifier.testTag("insights_range_next")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (canAdvance) Color(0x336D9ED8) else Color(0x146D9ED8))
                                .border(
                                    1.dp,
                                    if (canAdvance) WillguardHomeTokens.GlassBorderCool else Color(0x1FFFFFFF),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next week",
                                tint = if (canAdvance) {
                                    WillguardHomeTokens.TextPrimary
                                } else {
                                    WillguardHomeTokens.TextMuted.copy(alpha = 0.45f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Weekly Activity Card (replaces "Hero Chart Report" per spec)
            HarborGlassCard(
                level = HarborGlassLevel.MEDIUM,
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.testTag("insights_weekly_activity_card")
            ) {
                Text(
                    text = "Weekly Activity",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    color = WillguardHomeTokens.TextPrimary
                )

                Spacer(modifier = Modifier.height(14.dp))

                // 3-column divided summary metrics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WeeklySummaryStat(
                        label = "Check-ins",
                        value = totalCheckIns.toString(),
                        valueTag = "insights_checkins_value",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryVerticalDivider()
                    WeeklySummaryStat(
                        label = "Consistency",
                        value = "$consistencyPct%",
                        valueTag = "insights_consistency_value",
                        modifier = Modifier.weight(1f)
                    )
                    SummaryVerticalDivider()
                    WeeklySummaryStat(
                        label = "Best Run",
                        value = EmberViewModel.formatDurationShort(longestSec),
                        valueTag = "insights_best_run_value",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // 7-day vertical capsule bar chart (0..3 scale)
                WeeklyCapsuleBarChart(
                    counts = weeklyCounts,
                    labels = weeklyLabels
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = WillguardHomeTokens.HairlineDivider
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Weekly Habit Anchors",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WillguardHomeTokens.TextMuted
                    )
                    Text(
                        text = "$totalCheckIns completed",
                        style = MaterialTheme.typography.bodyMedium.tabular().copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = WillguardHomeTokens.BlueGlow,
                        modifier = Modifier.testTag("insights_weekly_total")
                    )
                }
            }

            // Habit Breakdown Card
            HarborGlassCard(
                level = HarborGlassLevel.SUBTLE,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.testTag("insights_habit_breakdown_card")
            ) {
                Text(
                    text = "Habit Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    color = WillguardHomeTokens.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Segmented horizontal proportional bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(WillguardHomeTokens.HomeSurface3)
                        .border(1.dp, WillguardHomeTokens.HomeBorder, RoundedCornerShape(50))
                ) {
                    if (breakdownTotal > 0) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (exerciseCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .weight(exerciseCount.toFloat())
                                        .fillMaxHeight()
                                        .background(BreakdownExerciseColor)
                                )
                            }
                            if (learningCount > 0) {
                                if (exerciseCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.5.dp)
                                            .fillMaxHeight()
                                            .background(WillguardHomeTokens.ObsidianBg)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(learningCount.toFloat())
                                        .fillMaxHeight()
                                        .background(BreakdownLearningColor)
                                )
                            }
                            if (mindfulnessCount > 0) {
                                if (exerciseCount > 0 || learningCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .width(1.5.dp)
                                            .fillMaxHeight()
                                            .background(WillguardHomeTokens.ObsidianBg)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(mindfulnessCount.toFloat())
                                        .fillMaxHeight()
                                        .background(BreakdownMindfulnessColor)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BreakdownLegendItem(
                        color = BreakdownExerciseColor,
                        label = "Exercise",
                        percent = breakdownPercents.first,
                        tag = "insights_breakdown_exercise",
                        modifier = Modifier.weight(1f)
                    )
                    BreakdownLegendItem(
                        color = BreakdownLearningColor,
                        label = "Learning",
                        percent = breakdownPercents.second,
                        tag = "insights_breakdown_learning",
                        modifier = Modifier.weight(1f)
                    )
                    BreakdownLegendItem(
                        color = BreakdownMindfulnessColor,
                        label = "Mindfulness",
                        percent = breakdownPercents.third,
                        tag = "insights_breakdown_mindfulness",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Milestones Reached compact grouped card
            HarborGlassCard(
                level = HarborGlassLevel.SUBTLE,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.testTag("insights_milestones_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Milestones Reached",
                        style = MaterialTheme.typography.titleMedium,
                        color = WillguardHomeTokens.TextPrimary
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = WillguardHomeTokens.HomeSurface3,
                        border = BorderStroke(1.dp, WillguardHomeTokens.HomeBorder)
                    ) {
                        Text(
                            text = "$milestonesReached/${EmberCatalog.milestones.size}",
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            color = WillguardHomeTokens.TextSecondary,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("insights_milestones_badge")
                        )
                    }
                }
            }

            // Monthly Momentum (preserved secondary trend chart)
            HarborGlassCard(
                level = HarborGlassLevel.SUBTLE,
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Monthly Momentum",
                    style = MaterialTheme.typography.titleMedium,
                    color = WillguardHomeTokens.TextPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Habit completions grouped across the past 4 weeks",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextMuted
                )
                Spacer(modifier = Modifier.height(16.dp))
                RestrainedLineChart(
                    values = monthlyBuckets.first,
                    labels = monthlyBuckets.second,
                    lineColor = WillguardHomeTokens.BlueGlow
                )
            }

            // Exercise & Support History (preserved secondary section)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Exercise & Support History",
                    style = MaterialTheme.typography.titleMedium,
                    color = WillguardHomeTokens.TextPrimary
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
                                    text = session.exerciseEnum.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = WillguardHomeTokens.TextPrimary
                                )
                                Text(
                                    text = dateFmt.format(session.createdAt?.toDate() ?: Date()),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = WillguardHomeTokens.TextMuted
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
                                    color = WillguardHomeTokens.BlueGlow
                                )
                                Text(
                                    text = "Urge ${session.urgeIntensityBefore} → ${session.urgeIntensityAfter}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = if (session.urgeIntensityAfter <= session.urgeIntensityBefore) {
                                        WillguardHomeTokens.Cyan
                                    } else {
                                        WillguardHomeTokens.TextSecondary
                                    }
                                )
                                if (session.score > 0L) {
                                    Text(
                                        text = "Score ${session.score}",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = WillguardHomeTokens.IceBlue
                                    )
                                }
                            }
                            if (session.outcomeNote.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = session.outcomeNote,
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
private fun WeeklySummaryStat(
    label: String,
    value: String,
    valueTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = WillguardHomeTokens.TextMuted,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabular().copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            ),
            color = WillguardHomeTokens.TextPrimary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag(valueTag)
        )
    }
}

@Composable
private fun SummaryVerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(34.dp)
            .background(WillguardHomeTokens.HairlineDivider)
    )
}

@Composable
private fun WeeklyCapsuleBarChart(
    counts: List<Int>,
    labels: List<String>
) {
    val barHeight = 152.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insights_weekly_chart"),
        verticalAlignment = Alignment.Top
    ) {
        // Y-axis ticks (3 down to 0)
        Column(
            modifier = Modifier
                .width(18.dp)
                .height(barHeight),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            listOf("3", "2", "1", "0").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = WillguardHomeTokens.TextMuted
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))

        // 7 vertical rounded capsule tracks
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            counts.forEachIndexed { idx, count ->
                val clamped = count.coerceIn(0, 3)
                val fraction = clamped / 3f
                val label = labels.getOrNull(idx).orEmpty()
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF131A24))
                            .border(
                                width = 1.dp,
                                color = Color(0xFF283446),
                                shape = RoundedCornerShape(50)
                            )
                            .testTag("insights_bar_track_$idx"),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (fraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(fraction)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(CapsuleBarGradient)
                                    .border(
                                        width = 0.8.dp,
                                        color = Color(0x558BC4FF),
                                        shape = RoundedCornerShape(50)
                                    )
                                    .testTag("insights_bar_fill_$idx")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = WillguardHomeTokens.TextMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownLegendItem(
    color: Color,
    label: String,
    percent: Int,
    tag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = WillguardHomeTokens.TextSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.titleSmall.tabular().copy(fontWeight = FontWeight.Bold),
            color = WillguardHomeTokens.TextPrimary,
            modifier = Modifier
                .padding(start = 13.dp)
                .testTag(tag)
        )
    }
}
