package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.ui.theme.HarborRadii
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.WillguardHomeTokens
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.StreakBreakdown
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun StreakHeroRing(
    streak: StreakBreakdown,
    modifier: Modifier = Modifier,
    homeWatchFace: Boolean = false
) {
    val c = HarborSteelTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = if (streak.isActive) streak.progressToNext24h.coerceAtLeast(0.03f) else 0f,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 450),
        label = "streakRingProgress"
    )
    val frameColor = if (homeWatchFace) WillguardHomeTokens.GlassBorderCool else c.separator
    val trackColor = if (homeWatchFace) WillguardHomeTokens.HomeBorder else c.surface2
    val progressColor = if (homeWatchFace) WillguardHomeTokens.BlueGlow else c.accentGraphic

    Box(
        modifier = modifier
            .size(if (homeWatchFace) 226.dp else 208.dp)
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
            val center = Offset(size.width / 2f, size.height / 2f)

            if (homeWatchFace) {
                val outerRadius = size.minDimension / 2f - 4.dp.toPx()
                val dialInset = 18.dp.toPx()
                val arcSize = Size(size.width - dialInset * 2f, size.height - dialInset * 2f)
                val topLeft = Offset(dialInset, dialInset)
                val trackRadius = arcSize.width / 2f

                // Soft atmospheric inner halo behind the dial
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x2E0671B5),
                            0.6f to Color(0x120B356E),
                            1.0f to Color.Transparent
                        ),
                        center = center,
                        radius = trackRadius * 1.08f
                    ),
                    radius = trackRadius * 1.08f,
                    center = center
                )

                // Precision external tick marks (60 ticks, subtle quarter & 5-tick emphasis)
                for (i in 0 until 60) {
                    val angleRad = Math.toRadians((i * 6.0) - 90.0)
                    val isQuarter = i % 15 == 0
                    val isMajor = i % 5 == 0
                    val tickLen = when {
                        isQuarter -> 6.dp.toPx()
                        isMajor -> 4.dp.toPx()
                        else -> 2.5.dp.toPx()
                    }
                    val tickStart = outerRadius - tickLen
                    val tickColor = when {
                        isQuarter -> Color(0x8A9EC9F7)
                        isMajor -> Color(0x4D84A8D8)
                        else -> Color(0x2984A8D8)
                    }
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()
                    drawLine(
                        color = tickColor,
                        start = Offset(center.x + cosA * tickStart, center.y + sinA * tickStart),
                        end = Offset(center.x + cosA * outerRadius, center.y + sinA * outerRadius),
                        strokeWidth = if (isQuarter) 1.5.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Subtle inactive dial rim
                drawArc(
                    color = trackColor.copy(alpha = 0.72f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                // Crisp inner hairline circle for instrument feel
                val innerInset = 24.dp.toPx()
                drawArc(
                    color = Color(0x2484A8D8),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                    style = Stroke(width = 0.75.dp.toPx())
                )

                // Luminous progress arc (rotated so gradient begins at 12 o'clock)
                if (animatedProgress > 0f) {
                    val sweep = 360f * animatedProgress
                    rotate(degrees = -90f, pivot = center) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colorStops = arrayOf(
                                    0.0f to WillguardHomeTokens.BlueGlow,
                                    (animatedProgress * 0.65f).coerceIn(0.05f, 0.90f) to WillguardHomeTokens.BlueBright,
                                    animatedProgress.coerceIn(0.06f, 0.99f) to WillguardHomeTokens.Cyan,
                                    1.0f to WillguardHomeTokens.BlueGlow
                                ),
                                center = center
                            ),
                            startAngle = 0f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                // Small luminous position marker dot at 12 o'clock (idle) or arc tip (active)
                val markerAngleDeg = -90.0 + (360.0 * animatedProgress)
                val markerRad = Math.toRadians(markerAngleDeg)
                val markerCenter = Offset(
                    x = center.x + (cos(markerRad) * trackRadius).toFloat(),
                    y = center.y + (sin(markerRad) * trackRadius).toFloat()
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xCC029FD4),
                            0.45f to Color(0x590671B5),
                            1.0f to Color.Transparent
                        ),
                        center = markerCenter,
                        radius = 16.dp.toPx()
                    ),
                    radius = 16.dp.toPx(),
                    center = markerCenter
                )
                drawCircle(
                    color = WillguardHomeTokens.Cyan,
                    radius = 6.dp.toPx(),
                    center = markerCenter
                )
                drawCircle(
                    color = Color(0xFFEAF6FF),
                    radius = 3.2.dp.toPx(),
                    center = markerCenter
                )
            } else {
                val strokePx = 10.dp.toPx()
                val inset = strokePx / 2f + 6.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                // Subtle hairline outer frame
                drawArc(
                    color = frameColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                    size = Size(size.width - 4.dp.toPx(), size.height - 4.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Track ring
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Flat Steel Blue progress arc (no gradient)
                if (animatedProgress > 0f) {
                    drawArc(
                        color = progressColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (streak.isActive) "CURRENT STREAK" else "READY TO BEGIN",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (homeWatchFace) 11.sp else 12.sp,
                    letterSpacing = if (homeWatchFace) 1.0.sp else 0.2.sp
                ),
                color = if (homeWatchFace) WillguardHomeTokens.TextSecondary else c.label2
            )
            Spacer(modifier = Modifier.height(if (homeWatchFace) 2.dp else 4.dp))
            Text(
                text = "${streak.days}",
                style = if (homeWatchFace) {
                    MaterialTheme.typography.displayLarge.copy(
                        fontSize = 54.sp,
                        lineHeight = 58.sp,
                        fontWeight = FontWeight.SemiBold
                    ).tabular()
                } else {
                    MaterialTheme.typography.displayLarge.tabular()
                },
                color = if (homeWatchFace) WillguardHomeTokens.TextPrimary else c.label
            )
            Text(
                text = if (streak.days == 1L) "DAY" else "DAYS",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = if (homeWatchFace) 1.1.sp else 0.2.sp
                ),
                color = if (homeWatchFace) WillguardHomeTokens.Cyan else c.accentText
            )
            Spacer(modifier = Modifier.height(if (homeWatchFace) 8.dp else 8.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "%02dh : %02dm : %02ds",
                    streak.hours,
                    streak.minutes,
                    streak.seconds
                ),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = if (homeWatchFace) 14.5.sp else 14.sp
                ).tabular(),
                color = if (homeWatchFace) WillguardHomeTokens.TextPrimary.copy(alpha = 0.90f) else c.label2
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
    modifier: Modifier = Modifier,
    useHomeGlass: Boolean = false
) {
    val c = HarborSteelTheme.colors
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

            val indicatorColor = if (useHomeGlass) {
                when {
                    habitsDoneCount >= 3 -> WillguardHomeTokens.BlueBright
                    habitsDoneCount > 0 -> Color(0x52029FD4)
                    isTrackedDay -> Color(0x33114F91)
                    else -> Color(0x4D0C1320)
                }
            } else {
                when {
                    habitsDoneCount >= 3 -> c.accent
                    habitsDoneCount > 0 -> c.accentSoft
                    isTrackedDay -> c.surface2
                    else -> c.surface
                }
            }
            val borderColor = if (useHomeGlass) {
                when {
                    isToday -> WillguardHomeTokens.Cyan
                    habitsDoneCount >= 3 -> WillguardHomeTokens.BlueGlow
                    habitsDoneCount > 0 -> Color(0x8A538ED3)
                    else -> WillguardHomeTokens.HomeBorder
                }
            } else {
                when {
                    isToday -> c.accentGraphic
                    habitsDoneCount >= 3 -> c.accent
                    habitsDoneCount > 0 -> c.accentGraphic
                    else -> c.separator
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (useHomeGlass) {
                        if (isToday) WillguardHomeTokens.IceBlue else WillguardHomeTokens.TextSecondary
                    } else {
                        if (isToday) c.accentText else c.label3
                    },
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier.size(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (useHomeGlass && isToday) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.55f to Color(0x40029FD4),
                                        1.0f to Color.Transparent
                                    )
                                )
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(indicatorColor)
                            .border(
                                width = if (isToday) 1.8.dp else 1.dp,
                                color = borderColor,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (habitsDoneCount > 0) {
                            Text(
                                text = "$habitsDoneCount",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = if (useHomeGlass) {
                                    WillguardHomeTokens.TextPrimary
                                } else {
                                    if (habitsDoneCount >= 3) c.accentOn else c.accentText
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        } else if (isTrackedDay) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (useHomeGlass) WillguardHomeTokens.Cyan else c.accentGraphic
                                    )
                            )
                        }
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
    val c = HarborSteelTheme.colors
    val icon = when (habitType) {
        HabitType.EXERCISE -> Icons.Outlined.FitnessCenter
        HabitType.LEARNING -> Icons.AutoMirrored.Outlined.MenuBook
        HabitType.MINDFULNESS -> Icons.Outlined.SelfImprovement
    }
    val progress = if (isCompleted) 1f else (loggedMinutes.toFloat() / habitType.targetMinutes.toFloat()).coerceIn(0f, 0.9f)
    val accentColor = if (isCompleted) c.accentGraphic else c.label2

    EmberCard(
        modifier = modifier.testTag("habit_card_${habitType.name.lowercase()}"),
        containerColor = if (isCompleted) c.accentSoft else c.surface,
        borderColor = if (isCompleted) c.accentGraphic else c.separator,
        cornerRadius = HarborRadii.Surface,
        contentPadding = PaddingValues(16.dp),
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = habitType.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isCompleted) {
                        "Completed, ${maxOf(loggedMinutes, habitType.targetMinutes.toLong())}m"
                    } else {
                        "${habitType.subtitle} (${habitType.targetMinutes}m goal)"
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = if (isCompleted) c.accentText else c.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = c.accentGraphic,
                    trackColor = c.surface2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Icon(
                imageVector = if (isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isCompleted) "${habitType.label} completed" else "Mark ${habitType.label} complete",
                tint = if (isCompleted) c.accentGraphic else c.borderCtrl,
                modifier = Modifier.size(24.dp)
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
    val c = HarborSteelTheme.colors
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
            IconButton(onClick = onPrevMonth) {
                Icon(
                    imageVector = Icons.Outlined.ChevronLeft,
                    contentDescription = "Previous month",
                    tint = c.label2
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = c.label
                )
                if (onJumpToToday != null) {
                    TextButton(
                        onClick = onJumpToToday,
                        modifier = Modifier.testTag("calendar_jump_today")
                    ) {
                        Text(
                            text = "Jump to Today",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accentText
                        )
                    }
                }
            }
            IconButton(onClick = onNextMonth) {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = "Next month",
                    tint = c.label2
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                Text(
                    text = d,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.label3,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        val totalCells = leadingBlanks + daysInMonth
        val rows = (totalCells + 6) / 7
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (col in 0 until 7) {
                        val idx = r * 7 + col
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
                            val cellBg = when {
                                wasResetDay -> c.dangerSoft
                                completed >= 3 -> c.accent
                                completed > 0 -> c.accentSoft
                                isStreakDay -> c.surface2
                                else -> c.surface
                            }
                            val cellBorder = when {
                                isSelected -> c.focusRing
                                isToday -> c.accentGraphic
                                wasResetDay -> c.danger
                                completed >= 3 -> c.accent
                                completed > 0 -> c.accentGraphic
                                else -> c.separator
                            }
                            val numColor = when {
                                completed >= 3 -> c.accentOn
                                wasResetDay -> c.dangerText
                                isSelected || isToday || completed > 0 -> c.accentText
                                isFuture -> c.label3
                                else -> c.label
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
                                    .clip(RoundedCornerShape(HarborRadii.Chip))
                                    .background(cellBg)
                                    .border(
                                        width = if (isSelected || isToday) 1.5.dp else 1.dp,
                                        color = cellBorder,
                                        shape = RoundedCornerShape(HarborRadii.Chip)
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
                                        color = numColor
                                    )
                                    if (wasResetDay || isToday) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        completed >= 3 -> c.accentOn
                                                        wasResetDay -> c.danger
                                                        else -> c.accentGraphic
                                                    }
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
    barColor: Color = HarborSteelTheme.colors.accentGraphic,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val safeValues = if (values.isEmpty()) listOf(0f) else values
    val maxVal = (safeValues.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val gridColor = c.separator
    val mutedBar = c.barMuted

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val count = safeValues.size
            val slotWidth = size.width / count.toFloat()
            val barWidth = (slotWidth * 0.44f).coerceAtMost(24.dp.toPx())

            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                val y = size.height * (1f - frac)
                drawLine(
                    color = gridColor,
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
                    color = if (value > 0f) barColor else mutedBar,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = c.label3,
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
    lineColor: Color = HarborSteelTheme.colors.accentGraphic,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val safeValues = if (values.size < 2) listOf(0f, 0f) else values
    val maxVal = (safeValues.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val gridColor = c.separator
    val pointCutout = c.surface

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            listOf(0f, 0.5f, 1f).forEach { frac ->
                val y = size.height * (1f - frac)
                drawLine(
                    color = gridColor,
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
                drawCircle(color = pointCutout, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = lineColor, radius = 3.dp.toPx(), center = pt)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = c.label3,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
