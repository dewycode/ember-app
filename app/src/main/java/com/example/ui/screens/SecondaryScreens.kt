package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ChallengeStatus
import com.example.data.model.EmberCatalog
import com.example.data.model.MeditationGuide
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberEmptyState
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun MeditationScreen(
    data: EmberDashboardData,
    onBack: () -> Unit,
    onCompleteMeditation: (meditationId: String, durationSeconds: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var activeGuide by remember { mutableStateOf<MeditationGuide?>(null) }
    var remainingSec by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running, activeGuide) {
        while (running && remainingSec > 0) {
            delay(1000L)
            remainingSec -= 1
            if (remainingSec == 0) {
                running = false
                activeGuide?.let { guide ->
                    onCompleteMeditation(guide.id, guide.durationMinutes * 60L)
                }
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val currentGuide = activeGuide
            if (currentGuide != null) {
                EmberCard(
                    containerColor = EmberColors.ElevatedCard,
                    borderColor = EmberColors.Primary.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Text(
                        text = currentGuide.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = EmberColors.PrimaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = currentGuide.cadenceDescription,
                        style = MaterialTheme.typography.labelMedium,
                        color = EmberColors.PrimaryBright
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", remainingSec / 60, remainingSec % 60),
                        style = MaterialTheme.typography.displayLarge.tabular(),
                        color = EmberColors.PrimaryText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = currentGuide.prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmberColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EmberPrimaryButton(
                            text = if (running) "Pause" else "Resume",
                            onClick = { running = !running },
                            modifier = Modifier.weight(1f)
                        )
                        EmberSecondaryButton(
                            text = "Complete Early",
                            onClick = {
                                val elapsed = (currentGuide.durationMinutes * 60 - remainingSec).coerceAtLeast(15)
                                running = false
                                onCompleteMeditation(currentGuide.id, elapsed.toLong())
                                activeGuide = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            EmberCatalog.meditations.forEach { guide ->
                val done = data.profile.completedMeditationIds.contains(guide.id)
                EmberCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.SelfImprovement,
                                contentDescription = null,
                                tint = if (done) EmberColors.SuccessTeal else EmberColors.Primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = guide.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = EmberColors.PrimaryText
                                )
                                Text(
                                    text = "${guide.durationMinutes} min • ${guide.focus}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmberColors.SecondaryText
                                )
                            }
                        }
                        if (done) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Completed",
                                tint = EmberColors.SuccessTeal
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = guide.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.MutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    EmberSecondaryButton(
                        text = "Begin ${guide.durationMinutes}-Min Session",
                        onClick = {
                            activeGuide = guide
                            remainingSec = guide.durationMinutes * 60
                            running = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun LessonsScreen(
    data: EmberDashboardData,
    onBack: () -> Unit,
    onCompleteLesson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var expandedId by remember { mutableStateOf<String?>(EmberCatalog.lessons.firstOrNull()?.id) }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${data.profile.completedLessonIds.size} of ${EmberCatalog.lessons.size} lessons completed",
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = EmberColors.PrimaryBright
            )

            EmberCatalog.lessons.forEach { lesson ->
                val isExpanded = expandedId == lesson.id
                val isCompleted = data.profile.completedLessonIds.contains(lesson.id)

                EmberCard(
                    onClick = { expandedId = if (isExpanded) null else lesson.id },
                    borderColor = if (isCompleted) EmberColors.SuccessTeal.copy(alpha = 0.5f) else EmberColors.Border,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${lesson.category.uppercase()} • ${lesson.readMinutes} MIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCompleted) EmberColors.SuccessTeal else EmberColors.Primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = lesson.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.PrimaryText
                            )
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            tint = EmberColors.SecondaryText
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = lesson.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )

                    if (isExpanded) {
                        Spacer(modifier = Modifier.height(14.dp))
                        lesson.paragraphs.forEach { p ->
                            Text(
                                text = p,
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmberColors.PrimaryText,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmberColors.ElevatedCard,
                            border = BorderStroke(1.dp, EmberColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Takeaway: ${lesson.keyTakeaway}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.PrimaryBright,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        if (isCompleted) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmberColors.TealContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Lesson Completed",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmberColors.SuccessTeal,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            EmberPrimaryButton(
                                text = "Mark Lesson Complete",
                                onClick = { onCompleteLesson(lesson.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChallengesScreen(
    data: EmberDashboardData,
    onBack: () -> Unit,
    onCreateChallenge: (title: String, description: String, targetDays: Int, onSaved: () -> Unit) -> Unit,
    onIncrementDay: (com.example.data.model.Challenge) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var showCreateDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (data.challenges.isEmpty()) {
                EmberEmptyState(
                    icon = Icons.Outlined.Flag,
                    title = "No personal challenges yet",
                    subtitle = "Design focused multi-day sprints such as device-free mornings or 7-day cold-shower discipline.",
                    actionLabel = "Create Challenge",
                    onAction = { showCreateDialog = true }
                )
            } else {
                data.challenges.forEach { challenge ->
                    val completed = challenge.statusEnum == ChallengeStatus.COMPLETED
                    val progress = (challenge.completedDays.toFloat() / challenge.targetDays.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    EmberCard(
                        containerColor = if (completed) EmberColors.TealContainer else EmberColors.Card,
                        borderColor = if (completed) EmberColors.SuccessTeal.copy(alpha = 0.55f) else EmberColors.Border,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = challenge.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = "${challenge.completedDays}/${challenge.targetDays}d",
                                style = MaterialTheme.typography.labelLarge.tabular(),
                                color = if (completed) EmberColors.SuccessTeal else EmberColors.PrimaryBright
                            )
                        }
                        if (challenge.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = challenge.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (completed) EmberColors.SuccessTeal else EmberColors.Primary,
                            trackColor = EmberColors.ElevatedCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        if (!completed) {
                            Spacer(modifier = Modifier.height(12.dp))
                            EmberSecondaryButton(
                                text = "Log Day Complete (+1)",
                                onClick = { onIncrementDay(challenge) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(72.dp))
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = EmberColors.Primary,
            contentColor = EmberColors.OnPrimaryDark,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            Icon(imageVector = Icons.Filled.Add, contentDescription = "Create Challenge")
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var days by remember { mutableIntStateOf(7) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = EmberColors.Card,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("New Personal Challenge") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { if (it.length <= 120) title = it },
                        label = { Text("Challenge title") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmberColors.FocusRing,
                            unfocusedBorderColor = EmberColors.ControlBorder,
                            focusedTextColor = EmberColors.PrimaryText,
                            unfocusedTextColor = EmberColors.PrimaryText
                        )
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { if (it.length <= 500) desc = it },
                        label = { Text("Rules or focus (optional)") },
                        minLines = 2,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmberColors.FocusRing,
                            unfocusedBorderColor = EmberColors.ControlBorder,
                            focusedTextColor = EmberColors.PrimaryText,
                            unfocusedTextColor = EmberColors.PrimaryText
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 7, 14, 30).forEach { target ->
                            Surface(
                                onClick = { days = target },
                                shape = RoundedCornerShape(8.dp),
                                color = if (days == target) EmberColors.PrimaryContainer else EmberColors.SecondaryBackground,
                                border = BorderStroke(1.dp, if (days == target) EmberColors.PrimaryBright else EmberColors.Border),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${target}d",
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = if (days == target) EmberColors.PrimaryBright else EmberColors.SecondaryText
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreateChallenge(title, desc, days) {
                            showCreateDialog = false
                        }
                    },
                    enabled = title.isNotBlank()
                ) {
                    Text("Create", color = EmberColors.PrimaryBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = EmberColors.SecondaryText)
                }
            }
        )
    }
}

@Composable
fun SettingsScreen(
    data: EmberDashboardData,
    onBack: () -> Unit,
    onUpdatePreferences: (displayName: String?, reducedMotion: Boolean?) -> Unit,
    onRequestResetStreak: () -> Unit,
    onConnectGoogle: () -> Unit = {},
    onExitGuestToWelcome: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onToggleJournalCloudSync: (Boolean) -> Unit = {},
    onDeleteLocalData: () -> Unit = {},
    onDeleteAccountAndCloudData: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var nameField by remember(data.profile.displayName) { mutableStateOf(data.profile.displayName) }
    var showDeleteLocalDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showSignOutPendingDialog by remember { mutableStateOf(false) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Profile & Display",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = nameField,
                    onValueChange = { if (it.length <= 40) nameField = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                EmberPrimaryButton(
                    text = "Save Display Name",
                    onClick = { onUpdatePreferences(nameField, null) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reduced Motion",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmberColors.PrimaryText
                        )
                        Text(
                            text = "Disables pulsing breathing scale and animated ring sweeps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                    Switch(
                        checked = data.profile.reducedMotion,
                        onCheckedChange = { onUpdatePreferences(null, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = EmberColors.OnPrimaryDark,
                            checkedTrackColor = EmberColors.SecondaryBlue,
                            uncheckedThumbColor = EmberColors.SecondaryText,
                            uncheckedTrackColor = EmberColors.ElevatedCard
                        )
                    )
                }
            }

            // Account & Cloud Sync Card
            EmberCard(
                containerColor = EmberColors.ElevatedCard,
                borderColor = if (data.isGuest) EmberColors.MilestoneAmber.copy(alpha = 0.45f) else EmberColors.Primary.copy(alpha = 0.45f),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = if (data.isGuest) "Guest Mode (Device-Only)" else "Google Sync & Privacy",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (data.isGuest) {
                    Text(
                        text = "Your streak, habits, and encrypted journal are stored only on this Android device and are NOT backed up to the cloud.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    EmberPrimaryButton(
                        text = "Connect Google Account & Sync",
                        onClick = onConnectGoogle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_connect_google")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EmberSecondaryButton(
                        text = "Return to Welcome Screen",
                        onClick = onExitGuestToWelcome,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val syncText = when {
                        data.syncSummary.isSyncing -> "Synchronizing changes..."
                        !data.syncSummary.isOnline && data.syncSummary.pendingCount > 0 ->
                            "Offline • ${data.syncSummary.pendingCount} change(s) queued for reconnect"
                        data.syncSummary.pendingCount > 0 ->
                            "${data.syncSummary.pendingCount} pending change(s) waiting to sync"
                        !data.syncSummary.isOnline -> "Offline • All local changes cached safely"
                        else -> "Synced with your Google account"
                    }
                    Text(
                        text = syncText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (data.syncSummary.pendingCount > 0) EmberColors.MilestoneAmber else EmberColors.SuccessTeal
                    )
                    if (!data.syncSummary.lastError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = data.syncSummary.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.DangerText
                        )
                    }
                    if (data.syncSummary.pendingCount > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        EmberSecondaryButton(
                            text = if (data.syncSummary.isSyncing) "Syncing..." else "Sync Pending Changes Now",
                            enabled = !data.syncSummary.isSyncing,
                            onClick = onSyncNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sync_now")
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync Private Journal to Cloud",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = if (data.cloudJournalSyncConsent) {
                                    "Enabled: journal entries sync to your private Firestore space."
                                } else {
                                    "Off (Local only): private journal entries stay encrypted solely on this device."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = data.cloudJournalSyncConsent,
                            onCheckedChange = onToggleJournalCloudSync,
                            modifier = Modifier.testTag("settings_journal_sync_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EmberColors.OnPrimaryDark,
                                checkedTrackColor = EmberColors.SecondaryBlue,
                                uncheckedThumbColor = EmberColors.SecondaryText,
                                uncheckedTrackColor = EmberColors.Card
                            )
                        )
                    }
                }
            }

            EmberCard(
                borderColor = EmberColors.DangerCoral.copy(alpha = 0.45f),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Streak, Data & Account",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                EmberSecondaryButton(
                    text = "Reset Current Streak",
                    borderColor = EmberColors.DangerCoral.copy(alpha = 0.6f),
                    contentColor = EmberColors.DangerCoral,
                    onClick = onRequestResetStreak,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_reset_streak")
                )
                Spacer(modifier = Modifier.height(10.dp))
                EmberSecondaryButton(
                    text = if (data.isGuest) "Delete Local Guest Data" else "Delete Local Data on This Device",
                    borderColor = EmberColors.DangerCoral.copy(alpha = 0.5f),
                    contentColor = EmberColors.DangerCoral,
                    onClick = { showDeleteLocalDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_delete_local_data")
                )
                if (!data.isGuest) {
                    Spacer(modifier = Modifier.height(10.dp))
                    EmberSecondaryButton(
                        text = "Delete Cloud & Local Data",
                        borderColor = EmberColors.DangerCoral.copy(alpha = 0.7f),
                        contentColor = EmberColors.DangerCoral,
                        onClick = { showDeleteAccountDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_delete_account_data")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EmberSecondaryButton(
                        text = "Sign Out",
                        onClick = {
                            if (data.syncSummary.pendingCount > 0) {
                                showSignOutPendingDialog = true
                            } else {
                                onSignOut()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_sign_out")
                    )
                }
            }

            // Official Brand Signature & Version Info
            EmberCard(contentPadding = PaddingValues(18.dp)) {
                val context = androidx.compose.ui.platform.LocalContext.current
                val versionLabel = remember(context) {
                    runCatching {
                        val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                        pInfo.versionName ?: "1.0"
                    }.getOrDefault("1.0")
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    com.example.ui.components.WillguardLockup(
                        symbolHeight = 17.dp,
                        wordmarkSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp),
                        darkVariant = !com.example.ui.theme.HarborSteelTheme.isDark
                    )
                    Text(
                        text = "${com.example.ui.theme.WillguardDesignTokens.BRAND_ESSENCE} ${com.example.ui.theme.WillguardDesignTokens.BRAND_TAGLINE}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    Text(
                        text = "Version $versionLabel",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = EmberColors.MutedText
                    )
                }
            }
        }
    }

    if (showDeleteLocalDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteLocalDialog = false },
            containerColor = EmberColors.Card,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text(if (data.isGuest) "Delete Guest Data?" else "Delete Local Device Data?") },
            text = {
                Text(
                    if (data.isGuest) {
                        "This permanently erases all local streaks, habits, journal entries, and PIN settings on this device. Because Guest Mode has no cloud backup, this cannot be undone."
                    } else {
                        "This deletes WILLGUARD's local cache, local PIN, and any unsynced offline edits on this device. Your already-synced Google cloud data will remain untouched."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteLocalDialog = false
                        onDeleteLocalData()
                    }
                ) {
                    Text("Delete Local Data", color = EmberColors.DangerText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteLocalDialog = false }) {
                    Text("Cancel", color = EmberColors.SecondaryText)
                }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            containerColor = EmberColors.Card,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("Delete Cloud & Local Data?") },
            text = {
                Text("This permanently deletes all of your WILLGUARD records stored in Firebase Firestore as well as local data on this device, then signs you out. Your Google account itself is not affected.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccountAndCloudData()
                    }
                ) {
                    Text("Delete Permanently", color = EmberColors.DangerText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) {
                    Text("Cancel", color = EmberColors.SecondaryText)
                }
            }
        )
    }

    if (showSignOutPendingDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutPendingDialog = false },
            containerColor = EmberColors.Card,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("Unsynced Changes Remaining") },
            text = {
                Text("You have ${data.syncSummary.pendingCount} local change(s) queued to sync. You can keep them safely stored locally until you sign back into this Google account, or sync now before signing out.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutPendingDialog = false
                        onSignOut()
                    }
                ) {
                    Text("Sign Out", color = EmberColors.PrimaryBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutPendingDialog = false }) {
                    Text("Cancel", color = EmberColors.SecondaryText)
                }
            }
        )
    }
}

@Composable
fun UnavailableModuleScreen(
    isAiMentor: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        EmberCard(
            modifier = Modifier.widthIn(max = 480.dp),
            contentPadding = PaddingValues(24.dp)
        ) {
            Icon(
                imageVector = if (isAiMentor) Icons.Outlined.SmartToy else Icons.Outlined.Groups,
                contentDescription = null,
                tint = EmberColors.MutedText,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = if (isAiMentor) "AI Mentor (Unavailable)" else "Community (Not Yet Live)",
                style = MaterialTheme.typography.titleLarge,
                color = EmberColors.PrimaryText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (isAiMentor) {
                    "Guided AI mentoring is not enabled in this build. Use Lessons, Urge Support, and your Private Journal for structured self-control practice."
                } else {
                    "Community circles are not yet available. WILLGUARD intentionally displays no simulated posts or placeholder members."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = EmberColors.SecondaryText
            )
            Spacer(modifier = Modifier.height(20.dp))
            EmberSecondaryButton(
                text = "Return to Dashboard",
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
