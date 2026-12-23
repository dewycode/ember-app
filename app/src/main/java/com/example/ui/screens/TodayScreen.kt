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
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.SamplePreviewData
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.HabitProgressCard
import com.example.ui.components.StreakHeroRing
import com.example.ui.components.WeeklyActivityStrip
import com.example.ui.theme.EmberColors
import com.example.ui.theme.EmberTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
    commitmentSnapshot: CommitmentDashboardSnapshot? = null,
    onOpenCommitmentStatus: () -> Unit = {},
    onOpenCommitmentCompletion: () -> Unit = {},
    onRestorePermission: (ProtectionPermissionType) -> Unit = {},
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

    val greeting = remember(nowMs / 3_600_000L) {
        val hour = Calendar.getInstance().apply { timeInMillis = nowMs }.get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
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

    val bestSeconds = maxOf(profile.bestStreakSeconds, streak.totalSeconds)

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
            // Greeting & Today's Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (profile.displayName.isNotBlank()) "$greeting, ${profile.displayName}" else greeting,
                        style = MaterialTheme.typography.headlineSmall,
                        color = EmberColors.PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
                Surface(
                    onClick = onOpenProtect,
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.Card,
                    border = BorderStroke(
                        1.dp,
                        if (profile.protectModeEnum.name == "OFF") EmberColors.Border else EmberColors.Primary.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("today_protect_shortcut")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = "Open Protect settings",
                            tint = if (profile.protectModeEnum.name == "OFF") EmberColors.MutedText else EmberColors.PrimaryBright,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Protect: ${profile.protectModeEnum.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (profile.protectModeEnum.name == "OFF") EmberColors.MutedText else EmberColors.PrimaryBright
                        )
                    }
                }
            }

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

            // Hero Streak Card
            EmberCard(
                containerColor = EmberColors.Card,
                borderColor = EmberColors.Border,
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(20.dp)
            ) {
                Text(
                    text = "Your progress, one day at a time.",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(18.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    StreakHeroRing(streak = streak)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (streak.isActive) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmberColors.ElevatedCard,
                            border = BorderStroke(1.dp, EmberColors.Border)
                        ) {
                            Text(
                                text = streak.remainingToNext24hLabel,
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = EmberColors.PrimaryBright,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        EmberPrimaryButton(
                            text = "Begin Streak Now",
                            onClick = onStartStreak,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("today_start_streak_button")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatSubTile(
                        icon = Icons.Outlined.EmojiEvents,
                        iconTint = EmberColors.MilestoneAmber,
                        label = "Best Streak",
                        value = EmberViewModel.formatDurationShort(bestSeconds),
                        modifier = Modifier.weight(1f)
                    )
                    StatSubTile(
                        icon = Icons.Outlined.History,
                        iconTint = EmberColors.SecondaryBlue,
                        label = "Previous Streak",
                        value = EmberViewModel.formatDurationShort(profile.previousStreakSeconds),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (streak.isActive) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(
                            onClick = onRequestResetStreak,
                            modifier = Modifier.testTag("today_reset_streak_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = EmberColors.MutedText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Log Reset",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmberColors.MutedText
                            )
                        }
                    }
                }
            }

            // Weekly Activity Strip
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Weekly Activity",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = "Elapsed & daily habits",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.MutedText
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                WeeklyActivityStrip(
                    last7Days = last7,
                    habitMap = habitMap,
                    streakStartedAtMs = profile.streakStartedAtMs,
                    nowMs = nowMs
                )
            }

            // Primary Action: Prominent Urge Support Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(EmberColors.PrimaryContainer, EmberColors.ElevatedCard)
                        )
                    )
                    .border(1.dp, EmberColors.Primary.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            ) {
                Surface(
                    onClick = onOpenUrgeSupport,
                    color = androidx.compose.ui.graphics.Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("today_urge_support_card")
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(EmberColors.Primary.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Spa,
                                contentDescription = null,
                                tint = EmberColors.PrimaryBright,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Urge Support",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = "Pause. Reset your attention.",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.PrimaryBright
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open Urge Support",
                            tint = EmberColors.PrimaryBright
                        )
                    }
                }
            }

            // Daily Habits
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily Habits",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmberColors.PrimaryText
                    )
                    val doneCount = todayHabit?.completedCount ?: 0
                    Text(
                        text = "$doneCount / 3 completed",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = if (doneCount == 3) EmberColors.SuccessTeal else EmberColors.SecondaryText
                    )
                }

                HabitProgressCard(
                    habitType = HabitType.EXERCISE,
                    isCompleted = todayHabit?.exerciseDone == true,
                    loggedMinutes = todayHabit?.exerciseMinutes ?: 0L,
                    onToggle = { onToggleHabit(HabitType.EXERCISE, todayHabit) }
                )
                HabitProgressCard(
                    habitType = HabitType.LEARNING,
                    isCompleted = todayHabit?.learningDone == true,
                    loggedMinutes = todayHabit?.learningMinutes ?: 0L,
                    onToggle = { onToggleHabit(HabitType.LEARNING, todayHabit) }
                )
                HabitProgressCard(
                    habitType = HabitType.MINDFULNESS,
                    isCompleted = todayHabit?.mindfulnessDone == true,
                    loggedMinutes = todayHabit?.mindfulnessMinutes ?: 0L,
                    onToggle = { onToggleHabit(HabitType.MINDFULNESS, todayHabit) }
                )
            }

            // Secondary Section: Journal Shortcut, Weekly Consistency, Calm Motivational Message
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmberCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("today_journal_shortcut"),
                    onClick = onOpenJournal,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Book,
                        contentDescription = null,
                        tint = EmberColors.Primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Private Journal",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = "${data.journalEntries.size} saved entries",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }

                EmberCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = "$weeklyConsistencyPct%",
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        color = EmberColors.SuccessTeal
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Weekly Consistency",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = "7-day habit average",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
            }

            EmberCard(
                containerColor = EmberColors.SecondaryBackground,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = EmberCatalog.motivationalQuotes[quoteIndex],
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmberColors.SecondaryText
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StatSubTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = EmberColors.SecondaryBackground,
        border = BorderStroke(1.dp, EmberColors.Border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = EmberColors.PrimaryText,
                    maxLines = 1
                )
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF07131F, widthDp = 393)
@Composable
private fun TodayScreenPreview() {
    EmberTheme {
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
