package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.SamplePreviewData
import com.example.ui.components.StreakHeroRing
import com.example.ui.components.WeeklyActivityStrip
import com.example.ui.theme.EmberTheme
import com.example.ui.theme.HarborGlassCard
import com.example.ui.theme.HarborGlassLevel
import com.example.ui.theme.TodayAtmosphereBackground
import com.example.ui.theme.WillguardHomeTokens
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class HomeDateItem(
    val dateKey: String,
    val dayShort: String,
    val dayNumber: String,
    val readableLabel: String,
    val isToday: Boolean,
    val isFuture: Boolean
)

@Composable
fun TodayScreen(
    data: EmberDashboardData,
    nowMs: Long,
    onStartStreak: () -> Unit,
    onRequestResetStreak: () -> Unit,
    onOpenUrgeSupport: () -> Unit,
    onToggleHabit: (HabitType, HabitDay?) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenProtect: () -> Unit = {},
    studySummaryText: String = "Focus timer · 0m · Syllabus",
    onOpenStudyMode: () -> Unit = {},
    commitmentSnapshot: CommitmentDashboardSnapshot? = null,
    onOpenCommitmentStatus: () -> Unit = {},
    onOpenCommitmentCompletion: () -> Unit = {},
    onRestorePermission: (ProtectionPermissionType) -> Unit = {},
    scrollState: ScrollState = rememberScrollState(),
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 104.dp,
    drawStandaloneBackground: Boolean = true,
    modifier: Modifier = Modifier
) {
    val profile = data.profile
    val streak = remember(profile.streakStartedAtMs, nowMs) {
        EmberViewModel.computeStreak(profile.streakStartedAtMs, nowMs)
    }
    val todayKey = remember(nowMs / 60_000L) { EmberViewModel.todayDateKey(nowMs) }
    val last7 = remember(todayKey) { EmberViewModel.last7DateKeys(nowMs) }
    val habitMap = remember(data.habitDays) { data.habitDays.associateBy { it.dateKey } }
    val todayHabit = habitMap[todayKey]

    var selectedDateKey by remember(todayKey) { mutableStateOf(todayKey) }
    val sevenDayItems = remember(todayKey) {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val numFmt = SimpleDateFormat("d", Locale.US)
        val fullFmt = SimpleDateFormat("EEEE, MMM d", Locale.US)
        (-3..3).map { offset ->
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val key = keyFmt.format(cal.time)
            HomeDateItem(
                dateKey = key,
                dayShort = dayFmt.format(cal.time),
                dayNumber = numFmt.format(cal.time),
                readableLabel = fullFmt.format(cal.time),
                isToday = offset == 0,
                isFuture = offset > 0
            )
        }
    }
    val selectedDateItem = sevenDayItems.firstOrNull { it.dateKey == selectedDateKey }
        ?: sevenDayItems.first { it.isToday }

    val formattedDate = remember(todayKey) {
        SimpleDateFormat("EEEE, MMM d", Locale.US).format(Date(nowMs))
    }

    val weeklyConsistencyPct = remember(last7, habitMap) {
        val totalSlots = 7 * 3
        val doneSlots = last7.sumOf { (key, _) -> habitMap[key]?.completedCount ?: 0 }
        ((doneSlots.toFloat() / totalSlots.toFloat()) * 100f).toInt()
    }
    val quoteIndex = remember(todayKey) {
        val dayOfYear = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.DAY_OF_YEAR)
        dayOfYear % EmberCatalog.motivationalQuotes.size
    }
    val closingQuote = remember(quoteIndex) {
        EmberCatalog.motivationalQuotes[quoteIndex]
    }

    val bestSeconds = maxOf(profile.bestStreakSeconds, streak.totalSeconds)
    val protectActive = profile.protectModeEnum.name != "OFF"

    val contentBody: @Composable () -> Unit = {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
                    .padding(top = topContentPadding, bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Date, Calm Heading & Protect Status Pill
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp).tabular(),
                        color = WillguardHomeTokens.TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "Your journey,\none day at a time.",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 24.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.3).sp
                            ),
                            color = WillguardHomeTokens.TextPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )

                        Surface(
                            onClick = onOpenProtect,
                            shape = RoundedCornerShape(50),
                            color = Color.Transparent,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color(0x4D345685),
                                            1.0f to Color(0x660B172B)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (protectActive) {
                                        Color(0x66029FD4)
                                    } else {
                                        WillguardHomeTokens.GlassBorderCool
                                    },
                                    shape = RoundedCornerShape(50)
                                )
                                .testTag("today_protect_shortcut")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (protectActive) WillguardHomeTokens.Cyan else WillguardHomeTokens.TextMuted
                                        )
                                )
                                Text(
                                    text = "Protect: ${profile.protectModeEnum.label}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = WillguardHomeTokens.TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Interactive Capsule Date Selector (7 days when space allows, 5 on narrow screens)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        val showSeven = maxWidth >= 324.dp
                        val visibleItems = if (showSeven) sevenDayItems else sevenDayItems.subList(1, 6)
                        val gapDp = when {
                            showSeven && maxWidth >= 370.dp -> 5.dp
                            showSeven -> 4.dp
                            else -> 6.dp
                        }
                        val pillShape = RoundedCornerShape(percent = 50)

                        Row(
                            modifier = Modifier
                                .widthIn(max = if (showSeven) 396.dp else 320.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(gapDp)
                        ) {
                            visibleItems.forEach { item ->
                                val isSelected = item.dateKey == selectedDateItem.dateKey
                                val ringBorderColor = when {
                                    isSelected -> Color(0x330671B5)
                                    item.isToday -> WillguardHomeTokens.Cyan.copy(alpha = 0.65f)
                                    else -> Color(0x2684A8D8)
                                }
                                val ringBorderWidth = if (isSelected) 2.25.dp else 1.5.dp

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .then(
                                            if (isSelected) {
                                                Modifier.shadow(
                                                    elevation = 6.dp,
                                                    shape = pillShape,
                                                    ambientColor = Color(0x40029FD4),
                                                    spotColor = Color(0x4D0671B5)
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clip(pillShape)
                                        .background(
                                            if (isSelected) {
                                                WillguardHomeTokens.DateSelectedFill
                                            } else {
                                                WillguardHomeTokens.DateUnselectedFill
                                            }
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (isSelected) {
                                                Color(0xD9FFFFFF)
                                            } else {
                                                WillguardHomeTokens.GlassBorderCool
                                            },
                                            shape = pillShape
                                        )
                                        .clickable(
                                            role = Role.Button,
                                            onClick = { selectedDateKey = item.dateKey }
                                        )
                                        .semantics {
                                            selected = isSelected
                                            contentDescription = buildString {
                                                append(item.readableLabel)
                                                if (item.isToday) append(", today")
                                            }
                                        }
                                        .padding(horizontal = 3.dp, vertical = 6.dp)
                                        .testTag("today_date_pill_${item.dateKey}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = item.dayShort,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                lineHeight = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                                            ),
                                            color = if (isSelected) {
                                                WillguardHomeTokens.DateSelectedText.copy(alpha = 0.72f)
                                            } else {
                                                WillguardHomeTokens.TextSecondary
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = ringBorderWidth,
                                                    color = ringBorderColor,
                                                    shape = CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = item.dayNumber,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontSize = 13.5.sp,
                                                    lineHeight = 15.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                                ).tabular(),
                                                color = if (isSelected) {
                                                    WillguardHomeTokens.DateSelectedText
                                                } else {
                                                    WillguardHomeTokens.TextPrimary
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!selectedDateItem.isToday) {
                        val previewCount = habitMap[selectedDateItem.dateKey]?.completedCount ?: 0
                        val note = if (selectedDateItem.isFuture) {
                            "${selectedDateItem.readableLabel} · Upcoming day. Controls below update today."
                        } else {
                            "${selectedDateItem.readableLabel} · $previewCount / 3 habits logged. Controls below update today."
                        }
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = WillguardHomeTokens.TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                // Existing Commitment Protection Banners
                if (commitmentSnapshot != null) {
                    if (commitmentSnapshot.shouldShowCompletionBanner) {
                        CommitmentCompletionBanner(
                            durationDays = commitmentSnapshot.config.durationDays,
                            onViewCompletion = onOpenCommitmentCompletion
                        )
                    }
                    if (commitmentSnapshot.shouldShowWarningBanner) {
                        PermissionWarningBanner(
                            interruptedPermissions = commitmentSnapshot.interruptedMonitoredPermissions,
                            onOpenStatus = onOpenCommitmentStatus,
                            onRestorePermission = onRestorePermission
                        )
                    }
                }

                // Centerpiece Strong Glass Progress Card with Watch-Face Timer
                HarborGlassCard(
                    level = HarborGlassLevel.STRONG,
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    modifier = Modifier.testTag("today_hero_card")
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        StreakHeroRing(
                            streak = streak,
                            homeWatchFace = true
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (streak.isActive) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0x52114F91),
                                border = BorderStroke(1.dp, Color(0x66538ED3))
                            ) {
                                Text(
                                    text = streak.remainingToNext24hLabel,
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = WillguardHomeTokens.IceBlue,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                            TextButton(
                                onClick = onRequestResetStreak,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("today_reset_streak_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = WillguardHomeTokens.TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Log Reset",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WillguardHomeTokens.TextSecondary
                                )
                            }
                        }
                    } else {
                        HomePrimaryActionButton(
                            text = "Begin Streak Now",
                            onClick = onStartStreak,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("today_start_streak_button")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = WillguardHomeTokens.HairlineDivider
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .testTag("today_hero_stats_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        HeroStreakStatItem(
                            icon = Icons.Outlined.WorkspacePremium,
                            label = "Best Streak",
                            value = EmberViewModel.formatDurationShort(bestSeconds),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("today_best_streak_stat")
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .padding(vertical = 4.dp)
                                .background(WillguardHomeTokens.HairlineDivider)
                        )
                        HeroStreakStatItem(
                            icon = Icons.Outlined.History,
                            label = "Previous Streak",
                            value = EmberViewModel.formatDurationShort(profile.previousStreakSeconds),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("today_previous_streak_stat")
                        )
                    }
                }

                // Prominent Urge Support Glass Panel
                HarborGlassCard(
                    level = HarborGlassLevel.URGENT_BLUE,
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    onClick = onOpenUrgeSupport,
                    modifier = Modifier.testTag("today_urge_support_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colorStops = arrayOf(
                                            0.0f to WillguardHomeTokens.Cyan,
                                            0.65f to WillguardHomeTokens.BlueBright,
                                            1.0f to WillguardHomeTokens.Blue
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color(0x80A8D5FF),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Spa,
                                contentDescription = null,
                                tint = WillguardHomeTokens.TextPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Urge Support",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = WillguardHomeTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Pause. Reset your attention.",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = WillguardHomeTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open Urge Support",
                            tint = WillguardHomeTokens.IceBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Compact Study Mode Shortcut directly below Urge Support
                HarborGlassCard(
                    level = HarborGlassLevel.SUBTLE,
                    cornerRadius = 16.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = onOpenStudyMode,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("today_study_mode_shortcut")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x3D1C3152))
                                .border(
                                    width = 1.dp,
                                    color = WillguardHomeTokens.GlassBorderCool,
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = WillguardHomeTokens.BlueGlow,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Study Mode",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = WillguardHomeTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = studySummaryText,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp).tabular(),
                                color = WillguardHomeTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open Study Mode",
                            tint = WillguardHomeTokens.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Weekly Activity Card (distinct 7-day strip)
                HarborGlassCard(
                    level = HarborGlassLevel.SUBTLE,
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.testTag("today_weekly_activity_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Weekly Activity",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = WillguardHomeTokens.TextPrimary
                        )
                        Text(
                            text = "Elapsed & daily habits",
                            style = MaterialTheme.typography.labelSmall,
                            color = WillguardHomeTokens.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    WeeklyActivityStrip(
                        last7Days = last7,
                        habitMap = habitMap,
                        streakStartedAtMs = profile.streakStartedAtMs,
                        nowMs = nowMs,
                        useHomeGlass = true
                    )
                }

                // Grouped Daily Habits Section
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedDateItem.isToday) "Daily Habits" else "Today's Daily Habits",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = WillguardHomeTokens.TextPrimary
                        )
                        val doneCount = todayHabit?.completedCount ?: 0
                        Text(
                            text = "$doneCount / 3 completed",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp).tabular(),
                            color = if (doneCount == 3) {
                                WillguardHomeTokens.Cyan
                            } else {
                                WillguardHomeTokens.TextSecondary
                            }
                        )
                    }

                    HarborGlassCard(
                        level = HarborGlassLevel.MEDIUM,
                        cornerRadius = 22.dp,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.testTag("today_habits_group_card")
                    ) {
                        HomeHabitRow(
                            habitType = HabitType.EXERCISE,
                            isCompleted = todayHabit?.exerciseDone == true,
                            loggedMinutes = todayHabit?.exerciseMinutes ?: 0L,
                            onToggle = { onToggleHabit(HabitType.EXERCISE, todayHabit) }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = WillguardHomeTokens.HairlineDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        HomeHabitRow(
                            habitType = HabitType.LEARNING,
                            isCompleted = todayHabit?.learningDone == true,
                            loggedMinutes = todayHabit?.learningMinutes ?: 0L,
                            onToggle = { onToggleHabit(HabitType.LEARNING, todayHabit) }
                        )
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = WillguardHomeTokens.HairlineDivider,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        HomeHabitRow(
                            habitType = HabitType.MINDFULNESS,
                            isCompleted = todayHabit?.mindfulnessDone == true,
                            loggedMinutes = todayHabit?.mindfulnessMinutes ?: 0L,
                            onToggle = { onToggleHabit(HabitType.MINDFULNESS, todayHabit) }
                        )
                    }
                }

                // Private Journal & Weekly Consistency Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HarborGlassCard(
                        level = HarborGlassLevel.SUBTLE,
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(16.dp),
                        onClick = onOpenJournal,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("today_journal_shortcut")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Book,
                            contentDescription = null,
                            tint = WillguardHomeTokens.BlueGlow,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "Private Journal",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = WillguardHomeTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${data.journalEntries.size} saved entries",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = WillguardHomeTokens.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    HarborGlassCard(
                        level = HarborGlassLevel.SUBTLE,
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("today_weekly_consistency_card")
                    ) {
                        Text(
                            text = "$weeklyConsistencyPct%",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.SemiBold
                            ).tabular(),
                            color = WillguardHomeTokens.Cyan,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "Weekly Consistency",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = WillguardHomeTokens.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "7-day habit average",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = WillguardHomeTokens.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Calm Closing Message Glass Card
                HarborGlassCard(
                    level = HarborGlassLevel.SUBTLE,
                    cornerRadius = 20.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    modifier = Modifier.testTag("today_closing_quote_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "\u201C",
                            fontSize = 36.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = WillguardHomeTokens.BlueGlow
                        )
                        Text(
                            text = closingQuote,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.5.sp,
                                lineHeight = 21.sp
                            ),
                            color = WillguardHomeTokens.TextSecondary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (drawStandaloneBackground) {
        TodayAtmosphereBackground(modifier = modifier.fillMaxSize()) {
            contentBody()
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            contentBody()
        }
    }
}

@Composable
private fun HomePrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(56.dp)
            .shadow(
                elevation = 16.dp,
                shape = shape,
                ambientColor = Color(0x800671B5),
                spotColor = Color(0x99029FD4)
            )
            .clip(shape)
            .background(WillguardHomeTokens.PrimaryActionGradient)
            .border(
                width = 1.dp,
                brush = WillguardHomeTokens.PrimaryActionBorder,
                shape = shape
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        // Subtle top-edge inner highlight
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.84f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.5f to Color(0x66FFFFFF),
                            1.0f to Color.Transparent
                        )
                    )
                )
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            ),
            color = WillguardHomeTokens.TextPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun HeroStreakStatItem(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = WillguardHomeTokens.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = WillguardHomeTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                color = WillguardHomeTokens.TextPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HomeHabitRow(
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
    val progress = if (isCompleted) {
        1f
    } else {
        (loggedMinutes.toFloat() / habitType.targetMinutes.toFloat()).coerceIn(0f, 0.9f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = if (isCompleted) {
                    "${habitType.label}, completed"
                } else {
                    "Mark ${habitType.label} complete"
                }
            }
            .testTag("habit_card_${habitType.name.lowercase()}")
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Subtle circular blue-glass icon badge
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(
                    if (isCompleted) {
                        Color(0x5C0671B5)
                    } else {
                        Color(0x3D1C3152)
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (isCompleted) {
                        Color(0x80029FD4)
                    } else {
                        WillguardHomeTokens.GlassBorderCool
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isCompleted) {
                    WillguardHomeTokens.IceBlue
                } else {
                    WillguardHomeTokens.TextSecondary
                },
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = habitType.label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = WillguardHomeTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isCompleted) {
                    "Completed, ${maxOf(loggedMinutes, habitType.targetMinutes.toLong())}m"
                } else {
                    "${habitType.subtitle} (${habitType.targetMinutes}m)"
                },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp).tabular(),
                color = if (isCompleted) {
                    WillguardHomeTokens.Cyan
                } else {
                    WillguardHomeTokens.TextSecondary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(9.dp))

            // Sleek inline progress track with cyan fill & marker only when progress > 0
            androidx.compose.foundation.Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
            ) {
                val trackHeight = 3.dp.toPx()
                val cy = size.height / 2f
                val corner = androidx.compose.ui.geometry.CornerRadius(trackHeight / 2f, trackHeight / 2f)
                drawRoundRect(
                    color = WillguardHomeTokens.HomeBorder.copy(alpha = 0.72f),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, cy - trackHeight / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
                    cornerRadius = corner
                )
                if (progress > 0f) {
                    val fillW = (size.width * progress.coerceIn(0f, 1f)).coerceAtLeast(trackHeight)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(WillguardHomeTokens.BlueGlow, WillguardHomeTokens.Cyan),
                            startX = 0f,
                            endX = fillW
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, cy - trackHeight / 2f),
                        size = androidx.compose.ui.geometry.Size(fillW, trackHeight),
                        cornerRadius = corner
                    )
                    drawCircle(
                        color = WillguardHomeTokens.Cyan,
                        radius = 3.dp.toPx(),
                        center = androidx.compose.ui.geometry.Offset(fillW.coerceAtMost(size.width - 3.dp.toPx()), cy)
                    )
                }
            }
        }

        // Minimum 48dp accessible circular completion toggle
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCompleted) WillguardHomeTokens.BlueBright else Color.Transparent
                    )
                    .border(
                        width = if (isCompleted) 1.5.dp else 1.5.dp,
                        color = if (isCompleted) {
                            WillguardHomeTokens.Cyan
                        } else {
                            Color(0x999EC9F7)
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = WillguardHomeTokens.TextPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 1200)
@Composable
private fun TodayScreenPreview() {
    EmberTheme(darkTheme = true) {
        TodayScreen(
            data = EmberDashboardData(
                profile = SamplePreviewData.previewProfile,
                habitDays = listOf(SamplePreviewData.previewTodayHabit),
                streakRuns = emptyList(),
                journalEntries = SamplePreviewData.previewJournalEntries,
                supportSessions = emptyList(),
                challenges = emptyList()
            ),
            nowMs = System.currentTimeMillis(),
            onStartStreak = {},
            onRequestResetStreak = {},
            onOpenUrgeSupport = {},
            onToggleHabit = { _, _ -> },
            onOpenJournal = {}
        )
    }
}
