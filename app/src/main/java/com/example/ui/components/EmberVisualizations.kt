package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.ui.theme.EmberColors
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.StreakBreakdown
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun StreakHeroRing(
    streak: StreakBreakdown,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalReducedMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = if (streak.isActive) streak.progressToNext24h.coerceAtLeast(0.03f) else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 450),
        label = "streakRingProgress"
    )

    Box(
        modifier = modifier
            .size(216.dp)
            .semantics {
                contentDescription = if (streak.isActive) {
                    "Current streak ${streak.days} days ${streak.hours} hours ${streak.minutes} minutes"
                } else {
                    "Streak ready to start"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 12.dp.toPx()
            val inset = strokePx / 2f + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Outer hairline frame
            drawArc(
                color = EmberColors.Border.copy(alpha = 0.55f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )

            // Track ring
            drawArc(
                color = EmberColors.ElevatedCard,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active cyan-to-teal progress sweep
            if (animatedProgress > 0f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            EmberColors.Primary,
                            EmberColors.PrimaryBright,
                            EmberColors.SuccessTeal,
                            EmberColors.Primary
                        )
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (streak.isActive) "CURRENT STREAK" else "READY TO BEGIN",
                style = MaterialTheme.typography.labelSmall,
                color = EmberColors.SecondaryText
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${streak.days}",
                style = MaterialTheme.typography.displayLarge.tabular(),
                color = EmberColors.PrimaryText
            )
            Text(
                text = if (streak.days == 1L) "DAY" else "DAYS",
                style = MaterialTheme.typography.labelMedium,
                color = EmberColors.PrimaryBright
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "%02dh : %02dm : %02ds",
                    streak.hours,
                    streak.minutes,
                    streak.seconds
                ),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = EmberColors.SecondaryText
            )
        }
    }
}

@Composable
fun WeeklyActivityStrip(
    last7Days: List<Pair<String, String>>,
    habitMap: Map<String, HabitDay>,
    streakStartedAtMs: Long,
    nowMs: Long,
    modifier: Modifier = Modifier
) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val startKey = remember(streakStartedAtMs) {
        if (streakStartedAtMs > 0L) fmt.format(streakStartedAtMs) else ""
    }
    val todayKey = remember(nowMs / 60_000L) { fmt.format(nowMs) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        last7Days.forEach { (dateKey, dayLabel) ->
            val dayHabit = habitMap[dateKey]
            val habitsDoneCount = dayHabit?.completedCount ?: 0
            val isTrackedDay = startKey.isNotEmpty() && dateKey >= startKey && dateKey <= todayKey
            val isToday = dateKey == todayKey

            val indicatorColor = when {
                habitsDoneCount >= 3 -> EmberColors.SuccessTeal
                habitsDoneCount > 0 -> EmberColors.Primary
                isTrackedDay -> EmberColors.SecondaryBlue.copy(alpha = 0.55f)
                else -> EmberColors.ElevatedCard
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) EmberColors.PrimaryBright else EmberColors.MutedText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(indicatorColor)
                        .border(
                            width = if (isToday) 1.5.dp else 1.dp,
                            color = if (isToday) EmberColors.PrimaryBright else EmberColors.Border,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (habitsDoneCount > 0) {
                        Text(
                            text = "$habitsDoneCount",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = EmberColors.OnPrimaryDark,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (isTrackedDay) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(EmberColors.PrimaryText)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HabitProgressCard(
    habitType: HabitType,
    isCompleted: Boolean,
    loggedMinutes: Long,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (habitType) {
        HabitType.EXERCISE -> Icons.Outlined.FitnessCenter
        HabitType.LEARNING -> Icons.AutoMirrored.Outlined.MenuBook
        HabitType.MINDFULNESS -> Icons.Outlined.SelfImprovement
    }
    val progress = if (isCompleted) 1f else (loggedMinutes.toFloat() / habitType.targetMinutes.toFloat()).coerceIn(0f, 0.9f)
    val accent = if (isCompleted) EmberColors.SuccessTeal else EmberColors.Primary

    EmberCard(
        modifier = modifier.testTag("habit_card_${habitType.name.lowercase()}"),
        containerColor = if (isCompleted) EmberColors.TealContainer else EmberColors.Card,
        borderColor = if (isCompleted) EmberColors.SuccessTeal.copy(alpha = 0.5f) else EmberColors.Border,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmberColors.ElevatedCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = habitType.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isCompleted) {
                        "Completed • ${maxOf(loggedMinutes, habitType.targetMinutes.toLong())}m"
                    } else {
                        "${habitType.subtitle} • ${habitType.targetMinutes}m goal"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = accent,
                    trackColor = EmberColors.ElevatedCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                imageVector = if (isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isCompleted) "${habitType.label} completed" else "Mark ${habitType.label} complete",
                tint = if (isCompleted) EmberColors.SuccessTeal else EmberColors.MutedText,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun MonthlyCalendarView(
    year: Int,
    monthZeroBased: Int,
    habitMap: Map<String, HabitDay>,
    streakStartedAtMs: Long,
    nowMs: Long,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    selectedDateKey: String? = null,
    onSelectDate: (String) -> Unit = {},
    onJumpToToday: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.US) }
    val keyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val monthInfo = remember(year, monthZeroBased) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        Triple(
            monthFmt.format(cal.time),
            cal.getActualMaximum(Calendar.DAY_OF_MONTH),
            (cal.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY + 7) % 7
        )
    }
    val monthTitle = monthInfo.first
    val daysInMonth = monthInfo.second
    val leadingBlanks = monthInfo.third

    val todayKey = remember(nowMs / 60_000L) { keyFmt.format(nowMs) }
    val streakStartKey = remember(streakStartedAtMs) {
        if (streakStartedAtMs > 0L) keyFmt.format(streakStartedAtMs) else ""
    }

    EmberCard(modifier = modifier, contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrevMonth, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Outlined.ChevronLeft,
                    contentDescription = "Previous month",
                    tint = EmberColors.SecondaryText
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                if (onJumpToToday != null) {
                    TextButton(
                        onClick = onJumpToToday,
                        modifier = Modifier.testTag("calendar_jump_today")
                    ) {
                        Text(
                            text = "Jump to Today",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.PrimaryBright
                        )
                    }
                }
            }
            IconButton(onClick = onNextMonth, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Next month",
                    tint = EmberColors.SecondaryText
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                Text(
                    text = d,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.MutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        val totalCells = leadingBlanks + daysInMonth
        val rows = (totalCells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (c in 0 until 7) {
                        val idx = r * 7 + c
                        val dayNum = idx - leadingBlanks + 1
                        if (dayNum < 1 || dayNum > daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, monthZeroBased + 1, dayNum)
                            val habit = habitMap[dateKey]
                            val completed = habit?.completedCount ?: 0
                            val isToday = dateKey == todayKey
                            val isSelected = dateKey == selectedDateKey
                            val isFuture = dateKey > todayKey
                            val wasResetDay = habit != null && !habit.trackedClean
                            val isStreakDay = streakStartKey.isNotEmpty() && dateKey >= streakStartKey && dateKey <= todayKey
                            val bg = when {
                                wasResetDay -> EmberColors.DangerCoral.copy(alpha = 0.18f)
                                completed >= 3 -> EmberColors.SuccessTeal.copy(alpha = 0.28f)
                                completed > 0 -> EmberColors.Primary.copy(alpha = 0.24f)
                                isStreakDay -> EmberColors.ElevatedCard
                                else -> EmberColors.SecondaryBackground
                            }
                            val border = when {
                                isSelected -> EmberColors.PrimaryBright
                                isToday -> EmberColors.Primary
                                wasResetDay -> EmberColors.DangerCoral.copy(alpha = 0.6f)
                                completed >= 3 -> EmberColors.SuccessTeal.copy(alpha = 0.7f)
                                isStreakDay -> EmberColors.Primary.copy(alpha = 0.4f)
                                else -> EmberColors.Border.copy(alpha = 0.6f)
                            }
                            val dayDescription = buildString {
                                append("$dateKey, ")
                                when {
                                    wasResetDay -> append("reset logged")
                                    completed > 0 -> append("$completed of 3 habits completed")
                                    isStreakDay -> append("tracked streak day")
                                    isFuture -> append("upcoming day")
                                    else -> append("no habits logged")
                                }
                                if (isToday) append(", today")
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = border,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSelectDate(dateKey) }
                                    .semantics { contentDescription = dayDescription }
                                    .testTag("calendar_day_$dateKey"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$dayNum",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = when {
                                            isSelected || isToday -> EmberColors.PrimaryBright
                                            isFuture -> EmberColors.MutedText.copy(alpha = 0.55f)
                                            else -> EmberColors.PrimaryText
                                        }
                                    )
                                    if (wasResetDay || isToday) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (wasResetDay) EmberColors.DangerCoral else EmberColors.PrimaryBright
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RestrainedBarChart(
    values: List<Float>,
    labels: List<String>,
    barColor: Color = EmberColors.Primary,
    modifier: Modifier = Modifier
) {
    val safeValues = if (values.isEmpty()) listOf(0f) else values
    val maxVal = (safeValues.maxOrNull() ?: 1f).coerceAtLeast(1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val count = safeValues.size
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.44f).coerceAtMost(24.dp.toPx())

            // Restrained horizontal baseline & midpoint gridlines
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                val y = size.height * (1f - frac)
                drawLine(
                    color = EmberColors.Border.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            safeValues.forEachIndexed { index, value ->
                val ratio = (value / maxVal).coerceIn(0f, 1f)
                val barHeight = (size.height * ratio).coerceAtLeast(if (value > 0f) 6.dp.toPx() else 2.dp.toPx())
                val left = index * slotWidth + (slotWidth - barWidth) / 2f
                val top = size.height - barHeight
                drawRoundRect(
                    color = if (value > 0f) barColor else EmberColors.ElevatedCard,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = EmberColors.MutedText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun RestrainedLineChart(
    values: List<Float>,
    labels: List<String>,
    lineColor: Color = EmberColors.SuccessTeal,
    modifier: Modifier = Modifier
) {
    val safeValues = if (values.size < 2) listOf(0f, 0f) else values
    val maxVal = (safeValues.maxOrNull() ?: 1f).coerceAtLeast(1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = size.height * (1f - frac)
                drawLine(
                    color = EmberColors.Border.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val stepX = size.width / (safeValues.size - 1).coerceAtLeast(1)
            val points = safeValues.mapIndexed { idx, v ->
                val x = idx * stepX
                val y = size.height - (v / maxVal).coerceIn(0f, 1f) * (size.height - 12.dp.toPx()) - 6.dp.toPx()
                Offset(x, y)
            }

            val path = Path().apply {
                points.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            points.forEach { pt ->
                drawCircle(color = EmberColors.Background, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = lineColor, radius = 3.dp.toPx(), center = pt)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = EmberColors.MutedText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
