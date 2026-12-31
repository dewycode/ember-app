package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyPreferences
import com.example.data.model.StudySession
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject
import com.example.data.study.StudyTimerEngine
import com.example.ui.theme.EmberColors
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun StudyNameInputDialog(
    title: String,
    label: String,
    confirmLabel: String,
    initialValue: String = "",
    placeholder: String = "",
    helperText: String? = null,
    checkboxLabel: String? = null,
    initialCheckboxValue: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (name: String, checkboxValue: Boolean) -> Unit
) {
    val c = HarborSteelTheme.colors
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    var checked by remember(initialCheckboxValue) { mutableStateOf(initialCheckboxValue) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.label,
        textContentColor = c.label2,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it.take(80)
                        error = null
                    },
                    label = { Text(label) },
                    placeholder = if (placeholder.isNotBlank()) ({ Text(placeholder) }) else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.focusRing,
                        unfocusedBorderColor = c.borderCtrl,
                        focusedTextColor = c.label,
                        unfocusedTextColor = c.label,
                        focusedLabelColor = c.accentText,
                        unfocusedLabelColor = c.label2
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("study_name_input_field")
                )
                if (checkboxLabel != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { checked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = c.accent,
                                checkmarkColor = c.accentOn,
                                uncheckedColor = c.borderCtrl
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                        Text(
                            text = checkboxLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.label2
                        )
                    }
                }
                if (helperText != null) {
                    Text(
                        text = helperText,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.label3
                    )
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.dangerText
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = text.trim()
                    if (trimmed.isEmpty()) {
                        error = "Please enter a name."
                    } else {
                        onConfirm(trimmed, checked)
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("study_name_dialog_confirm")
            ) {
                Text(confirmLabel, color = c.accentText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = c.label2)
            }
        }
    )
}

@Composable
internal fun StudyConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = HarborSteelTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.label,
        textContentColor = c.label2,
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("study_confirm_dialog_ok")
            ) {
                Text(
                    text = confirmLabel,
                    color = if (destructive) c.dangerText else c.accentText
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = c.label2)
            }
        }
    )
}

@Composable
internal fun StudySettingsDialog(
    preferences: StudyPreferences,
    archivedSubjects: List<StudySubject>,
    onRestoreSubject: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        dailyGoalMinutes: Int,
        pomodoroFocus: Int,
        pomodoroShortBreak: Int,
        pomodoroLongBreak: Int,
        pomodoroCycles: Int,
        syllabusPeriodLabel: String,
        notificationsEnabled: Boolean
    ) -> Unit
) {
    val c = HarborSteelTheme.colors
    var dailyGoalText by remember(preferences) { mutableStateOf(preferences.dailyGoalMinutes.toString()) }
    var pomoFocusText by remember(preferences) { mutableStateOf(preferences.pomodoroFocusMinutes.toString()) }
    var pomoShortText by remember(preferences) { mutableStateOf(preferences.pomodoroShortBreakMinutes.toString()) }
    var pomoLongText by remember(preferences) { mutableStateOf(preferences.pomodoroLongBreakMinutes.toString()) }
    var pomoCyclesText by remember(preferences) { mutableStateOf(preferences.pomodoroCyclesBeforeLongBreak.toString()) }
    var periodLabel by remember(preferences) { mutableStateOf(preferences.syllabusPeriodLabel) }
    var notifications by remember(preferences) { mutableStateOf(preferences.notificationsEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.label,
        textContentColor = c.label2,
        title = { Text("Study Settings", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = dailyGoalText,
                    onValueChange = { dailyGoalText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Daily goal (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.focusRing,
                        unfocusedBorderColor = c.borderCtrl,
                        focusedTextColor = c.label,
                        unfocusedTextColor = c.label
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("study_settings_daily_goal")
                )

                OutlinedTextField(
                    value = periodLabel,
                    onValueChange = { periodLabel = it.take(32) },
                    label = { Text("Syllabus period label (optional)") },
                    placeholder = { Text("e.g., January or Term 1") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.focusRing,
                        unfocusedBorderColor = c.borderCtrl,
                        focusedTextColor = c.label,
                        unfocusedTextColor = c.label
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("study_settings_period_label")
                )

                Text(
                    text = "POMODORO INTERVALS",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.label3
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumericMiniField(
                        value = pomoFocusText,
                        onValueChange = { pomoFocusText = it },
                        label = "Focus",
                        modifier = Modifier.weight(1f)
                    )
                    NumericMiniField(
                        value = pomoShortText,
                        onValueChange = { pomoShortText = it },
                        label = "Short",
                        modifier = Modifier.weight(1f)
                    )
                    NumericMiniField(
                        value = pomoLongText,
                        onValueChange = { pomoLongText = it },
                        label = "Long",
                        modifier = Modifier.weight(1f)
                    )
                }
                NumericMiniField(
                    value = pomoCyclesText,
                    onValueChange = { pomoCyclesText = it },
                    label = "Focus cycles before long break (1–12)",
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Completion alerts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.label
                        )
                        Text(
                            text = "Best-effort local notifications when a timer ends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.label3
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = notifications,
                        onCheckedChange = { notifications = it },
                        modifier = Modifier.testTag("study_settings_notifications_toggle")
                    )
                }

                if (archivedSubjects.isNotEmpty()) {
                    HorizontalDivider(color = c.separator)
                    Text(
                        text = "ARCHIVED SUBJECTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.label3
                    )
                    archivedSubjects.forEach { subj ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = subj.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.label2,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onRestoreSubject(subj.id) },
                                modifier = Modifier.testTag("study_restore_subject_${subj.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RestoreFromTrash,
                                    contentDescription = "Restore ${subj.name}",
                                    tint = c.accentText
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
                    val goal = dailyGoalText.toIntOrNull() ?: StudyDefaults.DEFAULT_DAILY_GOAL_MINUTES
                    val pFocus = pomoFocusText.toIntOrNull() ?: StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES
                    val pShort = pomoShortText.toIntOrNull() ?: StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES
                    val pLong = pomoLongText.toIntOrNull() ?: StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES
                    val pCycles = pomoCyclesText.toIntOrNull() ?: StudyDefaults.DEFAULT_POMODORO_CYCLES
                    onSave(goal, pFocus, pShort, pLong, pCycles, periodLabel, notifications)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("study_settings_save")
            ) {
                Text("Save", color = c.accentText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = c.label2)
            }
        }
    )
}

@Composable
private fun NumericMiniField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() }.take(3)) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.focusRing,
            unfocusedBorderColor = c.borderCtrl,
            focusedTextColor = c.label,
            unfocusedTextColor = c.label
        ),
        modifier = modifier
    )
}

@Composable
internal fun StudyHistoryDialog(
    sessions: List<StudySession>,
    onDeleteSession: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = HarborSteelTheme.colors
    val timeFmt = remember { SimpleDateFormat("MMM d · h:mm a", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.label,
        textContentColor = c.label2,
        icon = {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = c.accentText
            )
        },
        title = { Text("Recent Study Sessions", style = MaterialTheme.typography.titleMedium) },
        text = {
            if (sessions.isEmpty()) {
                Text(
                    text = "No completed sessions yet. Start a Free Study, Focus, or Pomodoro session to build your history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.label2
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sessions.forEach { session ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface2,
                            border = BorderStroke(1.dp, c.separator),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.subjectNameSnapshot.ifBlank { "General Study" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = c.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val phaseLabel = if (!session.phase.countsTowardStudyTotal) {
                                        " · ${session.phase.label} (excluded)"
                                    } else {
                                        ""
                                    }
                                    val statusLabel = if (session.status == StudySessionStatus.CANCELLED) {
                                        " · Discarded"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${session.mode.label}$phaseLabel$statusLabel · ${timeFmt.format(Date(session.startedAtMs))}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.label3,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = StudyTimerEngine.formatRowDuration(session.accumulatedActiveMs),
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    color = if (session.status == StudySessionStatus.CANCELLED || !session.phase.countsTowardStudyTotal) {
                                        c.label3
                                    } else {
                                        c.accentText
                                    }
                                )
                                IconButton(
                                    onClick = { onDeleteSession(session.id) },
                                    modifier = Modifier.testTag("study_delete_session_${session.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete session",
                                        tint = c.label3,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Close", color = EmberColors.PrimaryBright)
            }
        }
    )
}
