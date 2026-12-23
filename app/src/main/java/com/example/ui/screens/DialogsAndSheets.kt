package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AchievementSpec
import com.example.data.model.SupportExerciseType
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular

object SupportTriggerCatalog {
    val triggers: List<String> = listOf(
        "Stress",
        "Boredom",
        "Late Night",
        "Loneliness",
        "Fatigue",
        "Social Cue",
        "Habit Loop"
    )

    fun formatOutcomeNote(selectedTriggers: Collection<String>, rawNote: String, maxLength: Int = 500): String {
        val cleanNote = rawNote.trim()
        val ordered = triggers.filter { it in selectedTriggers }
        val combined = when {
            ordered.isEmpty() -> cleanNote
            cleanNote.isEmpty() -> "Triggers: ${ordered.joinToString(", ")}"
            else -> "Triggers: ${ordered.joinToString(", ")} | $cleanNote"
        }
        return combined.take(maxLength)
    }
}

@Composable
fun ResetConfirmationDialog(
    onDismiss: () -> Unit,
    onConfirmReset: (reflectionNote: String, restartImmediately: Boolean) -> Unit
) {
    var note by remember { mutableStateOf("") }
    var restartNow by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Log Streak Reset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your current duration will be saved to Journey history so nothing is lost. Note any trigger calmly before restarting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 500) note = it },
                    label = { Text("Trigger or reflection note (optional)") },
                    minLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    )
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = restartNow,
                        onCheckedChange = { restartNow = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = EmberColors.Primary,
                            uncheckedColor = EmberColors.MutedText
                        )
                    )
                    Text(
                        text = "Restart streak timer immediately",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.PrimaryText
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirmReset(note, restartNow) },
                modifier = Modifier.testTag("confirm_reset_button")
            ) {
                Text("Confirm Reset", color = EmberColors.DangerText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep Going", color = EmberColors.PrimaryBright)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportCompletionDialog(
    exerciseType: SupportExerciseType,
    durationSeconds: Long,
    score: Long,
    onDismiss: () -> Unit,
    onSave: (urgeBefore: Int, urgeAfter: Int, note: String) -> Unit
) {
    var urgeBefore by remember { mutableFloatStateOf(7f) }
    var urgeAfter by remember { mutableFloatStateOf(3f) }
    var selectedTriggers by remember { mutableStateOf(emptySet<String>()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Session Complete") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.TealContainer,
                    border = BorderStroke(1.dp, EmberColors.SuccessTeal.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = exerciseType.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = EmberColors.SuccessTeal
                        )
                        Text(
                            text = "${durationSeconds}s • Score $score",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = EmberColors.PrimaryText
                        )
                    }
                }

                Text(
                    text = "Urge intensity before: ${urgeBefore.toInt()}/10",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = EmberColors.PrimaryText
                )
                Slider(
                    value = urgeBefore,
                    onValueChange = { urgeBefore = it },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = EmberColors.PrimaryBright,
                        activeTrackColor = EmberColors.Primary
                    )
                )

                Text(
                    text = "Urge intensity now: ${urgeAfter.toInt()}/10",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = EmberColors.SuccessTeal
                )
                Slider(
                    value = urgeAfter,
                    onValueChange = { urgeAfter = it },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(
                        thumbColor = EmberColors.SuccessTeal,
                        activeTrackColor = EmberColors.SuccessTeal
                    )
                )

                Text(
                    text = "What triggered this urge? (optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmberColors.SecondaryText
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SupportTriggerCatalog.triggers.forEach { trigger ->
                        val selected = trigger in selectedTriggers
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedTriggers = if (selected) {
                                    selectedTriggers - trigger
                                } else {
                                    selectedTriggers + trigger
                                }
                            },
                            label = { Text(trigger) },
                            modifier = Modifier.testTag("support_trigger_${trigger.lowercase().replace(" ", "_")}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmberColors.PrimaryContainer,
                                selectedLabelColor = EmberColors.PrimaryBright,
                                containerColor = EmberColors.SecondaryBackground,
                                labelColor = EmberColors.SecondaryText
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 400) note = it },
                    label = { Text("Quick note (optional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val formatted = SupportTriggerCatalog.formatOutcomeNote(selectedTriggers, note)
                    onSave(urgeBefore.toInt(), urgeAfter.toInt(), formatted)
                },
                modifier = Modifier.testTag("support_completion_save")
            ) {
                Text("Save to Insights", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Discard", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun AchievementDetailDialog(
    spec: AchievementSpec,
    isUnlocked: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text(spec.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isUnlocked) EmberColors.AmberContainer else EmberColors.SecondaryBackground,
                    border = BorderStroke(
                        1.dp,
                        if (isUnlocked) EmberColors.MilestoneAmber.copy(alpha = 0.6f) else EmberColors.Border
                    )
                ) {
                    Text(
                        text = if (isUnlocked) "${spec.category} • Unlocked" else "${spec.category} • In Progress",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUnlocked) EmberColors.MilestoneAmber else EmberColors.SecondaryText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = spec.criteriaDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = spec.guidance,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = EmberColors.PrimaryBright)
            }
        }
    )
}
