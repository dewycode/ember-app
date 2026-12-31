package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyMode
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject
import com.example.data.study.StudyTimerEngine
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.StudyModeUiState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun StudyTimerSection(
    state: StudyModeUiState,
    onSelectMode: (StudyMode) -> Unit,
    onSelectFocusMinutes: (Int) -> Unit,
    onSelectSubject: (String) -> Unit,
    onAddSubjectClick: () -> Unit,
    onRenameSubjectClick: (StudySubject) -> Unit,
    onArchiveSubjectClick: (StudySubject) -> Unit,
    onQuickStartFreeStudy: (String) -> Unit,
    onStartPrimary: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
    onConfirmNextPomodoro: () -> Unit,
    onOpenPomodoroSetup: () -> Unit,
    onToggleFlipClock: (Boolean) -> Unit,
    onOpenFlipClock: () -> Unit,
    bottomInsetPadding: Dp,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark
    val active = state.activeSession
    val hasActive = active?.status?.isActive == true

    val displayedMode = active?.mode ?: state.modeDraft
    val displayedDurationMs = when {
        active == null -> when (displayedMode) {
            StudyMode.FREE_STUDY -> 0L
            StudyMode.FOCUS -> state.focusMinutesDraft * 60_000L
            StudyMode.POMODORO -> state.preferences.pomodoroFocusMinutes * 60_000L
        }
        active.plannedDurationMs > 0L -> state.activeRemainingMs
        else -> state.activeElapsedMs
    }
    val dialProgress = if (hasActive) {
        state.activeProgressFraction
    } else {
        when (displayedMode) {
            StudyMode.FREE_STUDY -> 0f
            StudyMode.FOCUS -> (state.focusMinutesDraft.toFloat() / 120f).coerceIn(0f, 1f)
            StudyMode.POMODORO -> (state.preferences.pomodoroFocusMinutes.toFloat() / 60f).coerceIn(0f, 1f)
        }
    }

    val goalMs = state.preferences.dailyGoalMinutes.coerceAtLeast(1) * 60_000L
    val goalFraction = (state.todayTotalMs.toFloat() / goalMs.toFloat()).coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_timer_card") {
                val cardBrush = if (isDark) {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFF101C2C),
                            0.55f to Color(0xFF0C1420),
                            1.0f to Color(0xFF0A1019)
                        )
                    )
                } else {
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to c.surface,
                            1.0f to c.surfaceReflect
                        )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardBrush)
                        .border(
                            width = 1.dp,
                            color = if (isDark) Color(0x3D6A95C7) else c.separator,
                            shape = RoundedCornerShape(22.dp)
                        )
                        .testTag("study_timer_hero_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Subtle mode header label / status
                        val headerText = when {
                            active?.status == StudySessionStatus.AWAITING_CONFIRMATION -> {
                                when (active.phase) {
                                    StudySessionPhase.STUDY -> "FOCUS COMPLETE"
                                    StudySessionPhase.SHORT_BREAK -> "SHORT BREAK COMPLETE"
                                    StudySessionPhase.LONG_BREAK -> "LONG BREAK COMPLETE"
                                }
                            }
                            active?.status == StudySessionStatus.PAUSED -> "PAUSED · ${active.phase.label.uppercase()}"
                            active?.status == StudySessionStatus.RUNNING -> "${active.phase.label.uppercase()} IN PROGRESS"
                            displayedMode == StudyMode.FREE_STUDY -> "FREE STUDY"
                            displayedMode == StudyMode.POMODORO -> "POMODORO SESSION"
                            else -> "FOCUS SESSION"
                        }
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (active?.status == StudySessionStatus.AWAITING_CONFIRMATION) {
                                c.accentText
                            } else {
                                c.label2
                            }
                        )

                        if (!hasActive) {
                            Spacer(modifier = Modifier.height(8.dp))
                            StudyModeSelectorRow(
                                selectedMode = state.modeDraft,
                                onSelectMode = onSelectMode
                            )
                        } else if (active.subjectNameSnapshot.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = active.subjectNameSnapshot,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.accentText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Scalable Circular Tick-Ring Timer Dial
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val dialSize = min(maxWidth.value * 0.72f, 256f).coerceAtLeast(184f).dp
                            Box(
                                modifier = Modifier
                                    .size(dialSize)
                                    .then(
                                        if (hasActive) {
                                            Modifier
                                                .clip(CircleShape)
                                                .clickable(
                                                    role = Role.Button,
                                                    onClick = onOpenFlipClock
                                                )
                                                .semantics {
                                                    contentDescription = "Open fullscreen Flip Clock for active session"
                                                }
                                                .testTag("study_active_dial_flip_trigger")
                                        } else {
                                            Modifier
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                StudyDialCanvas(
                                    progress = dialProgress,
                                    isRunning = active?.status == StudySessionStatus.RUNNING,
                                    isDark = isDark,
                                    accentColor = c.accentGraphic,
                                    trackColor = if (isDark) Color(0xFF22344B) else c.separator,
                                    modifier = Modifier.size(dialSize)
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 24.dp)
                                ) {
                                    Text(
                                        text = StudyTimerEngine.formatClock(displayedDurationMs),
                                        style = MaterialTheme.typography.displayMedium.copy(
                                            fontSize = if (dialSize < 210.dp) 36.sp else 46.sp,
                                            lineHeight = if (dialSize < 210.dp) 40.sp else 52.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = (-0.5).sp
                                        ).tabular(),
                                        color = c.label,
                                        maxLines = 1,
                                        modifier = Modifier.testTag("study_timer_readout")
                                    )

                                    if (!hasActive && displayedMode == StudyMode.FOCUS) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        FocusInlineRuler(
                                            focusMinutes = state.focusMinutesDraft,
                                            onSelectMinutes = onSelectFocusMinutes,
                                            accentColor = c.accentGraphic,
                                            tickColor = if (isDark) Color(0xFF3E5570) else c.borderCtrl,
                                            labelColor = c.label3
                                        )
                                    } else if (!hasActive && displayedMode == StudyMode.POMODORO) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        val cycleCount = state.preferences.pomodoroCyclesBeforeLongBreak
                                        val cycleLabel = if (cycleCount == 1) "1 cycle" else "$cycleCount cycles"
                                        val summaryText = "${state.preferences.pomodoroFocusMinutes}m / ${state.preferences.pomodoroShortBreakMinutes}m · $cycleLabel"
                                        Surface(
                                            onClick = onOpenPomodoroSetup,
                                            shape = RoundedCornerShape(50),
                                            color = if (isDark) Color(0x331B3554) else c.accentSoft,
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (isDark) Color(0x476A95C7) else c.accentGraphic.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .semantics {
                                                    contentDescription = "Configure Pomodoro cycles and break time: $summaryText"
                                                }
                                                .testTag("study_pomodoro_setup_trigger")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = summaryText,
                                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                                    color = c.accentText,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.Outlined.Tune,
                                                    contentDescription = null,
                                                    tint = c.accentText,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    } else if (!hasActive && displayedMode == StudyMode.FREE_STUDY) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Open-ended elapsed timer",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.label3,
                                            textAlign = TextAlign.Center
                                        )
                                    } else if (active != null && active.mode == StudyMode.POMODORO) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        PomodoroCycleDots(
                                            completed = active.completedCycles,
                                            target = active.targetCycles
                                        )
                                    } else if (active != null && active.status == StudySessionStatus.PAUSED) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "Tap Resume to continue",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.label3
                                        )
                                    }
                                }
                            }
                        }

                        // Quick preset buttons (25 | 50 | 90) — independently accessible >= 48 x 48 dp
                        if (!hasActive && displayedMode == StudyMode.FOCUS) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudyDefaults.FOCUS_PRESET_MINUTES.forEachIndexed { idx, minutes ->
                                    val isSelected = state.focusMinutesDraft == minutes
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .widthIn(min = 56.dp)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(
                                                role = Role.RadioButton,
                                                onClick = { onSelectFocusMinutes(minutes) }
                                            )
                                            .semantics {
                                                selected = isSelected
                                                contentDescription = "$minutes minutes preset"
                                            }
                                            .testTag("study_preset_$minutes"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$minutes",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                            ).tabular(),
                                            color = if (isSelected) c.label else c.label3
                                        )
                                    }
                                    if (idx < StudyDefaults.FOCUS_PRESET_MINUTES.lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(16.dp)
                                                .background(c.separator)
                                        )
                                    }
                                }
                            }
                            Slider(
                                value = state.focusMinutesDraft.toFloat(),
                                onValueChange = { raw ->
                                    val snapped = (raw / 5f).roundToInt() * 5
                                    onSelectFocusMinutes(
                                        snapped.coerceIn(
                                            StudyDefaults.MIN_FOCUS_MINUTES,
                                            StudyDefaults.MAX_FOCUS_MINUTES
                                        )
                                    )
                                },
                                valueRange = StudyDefaults.MIN_FOCUS_MINUTES.toFloat()..120f,
                                colors = SliderDefaults.colors(
                                    thumbColor = c.accentGraphic,
                                    activeTrackColor = c.accentGraphic,
                                    inactiveTrackColor = if (isDark) Color(0xFF22344B) else c.separator
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .testTag("study_focus_slider")
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = if (isDark) Color(0x2E6A95C7) else c.separator
                    )

                    // Today's study total & daily goal bar inside bottom of hero card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Today's study",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.label2
                            )
                            Text(
                                text = "${StudyTimerEngine.formatCompactDuration(state.todayTotalMs)} / ${StudyTimerEngine.formatGoalMinutes(state.preferences.dailyGoalMinutes)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = c.label,
                                modifier = Modifier.testTag("study_today_total_text")
                            )
                        }
                        StudyProgressBar(
                            progress = goalFraction,
                            height = 7.dp,
                            fillColor = c.accentGraphic,
                            trackColor = if (isDark) Color(0xFF1E2D42) else c.surface2
                        )
                    }
                }
            }

            // Subjects Header
            item(key = "subjects_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Subjects",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = c.label
                    )
                    TextButton(
                        onClick = onAddSubjectClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("study_timer_add_subject")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = c.accentText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Add",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.accentText
                        )
                    }
                }
            }

            if (state.activeSubjects.isEmpty()) {
                item(key = "subjects_empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.separator),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No subjects yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = c.label
                            )
                            Text(
                                text = "Add a subject to track study time and syllabus progress, or start a general session below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.label3,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(state.activeSubjects, key = { it.id }) { subject ->
                    val isSelected = state.selectedSubject?.id == subject.id
                    val todayDur = state.todaySubjectTotalsMs[subject.id] ?: 0L
                    SubjectTimerRow(
                        subject = subject,
                        isSelected = isSelected,
                        durationMs = todayDur,
                        hasActiveSession = hasActive,
                        onSelect = { onSelectSubject(subject.id) },
                        onPlay = { onQuickStartFreeStudy(subject.id) },
                        onRename = { onRenameSubjectClick(subject) },
                        onArchive = { onArchiveSubjectClick(subject) }
                    )
                    HorizontalDivider(thickness = 1.dp, color = c.separator.copy(alpha = 0.7f))
                }
            }
        }

        // Sticky Bottom Action Bar
        Surface(
            color = if (isDark) Color(0xF007090C) else c.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 10.dp, bottom = 14.dp + bottomInsetPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    active == null -> {
                        val ctaLabel = when (state.modeDraft) {
                            StudyMode.FREE_STUDY -> "Start Studying"
                            StudyMode.FOCUS -> "Start ${state.focusMinutesDraft}m Focus"
                            StudyMode.POMODORO -> "Start Pomodoro"
                        }
                        Button(
                            onClick = onStartPrimary,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.accentOn
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("study_primary_start_button")
                        ) {
                            Text(
                                text = ctaLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }

                    active.status == StudySessionStatus.AWAITING_CONFIRMATION -> {
                        val nextLabel = active.pendingNextPhase?.label ?: "Next Interval"
                        Button(
                            onClick = onConfirmNextPomodoro,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.accentOn
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("study_confirm_next_phase_button")
                        ) {
                            Text(
                                text = "Start $nextLabel",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        OutlinedButton(
                            onClick = onFinish,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, c.borderCtrl),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("study_finish_session_button")
                        ) {
                            Text("End Session", color = c.label)
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isRunning = active.status == StudySessionStatus.RUNNING
                            Button(
                                onClick = if (isRunning) onPause else onResume,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = c.accent,
                                    contentColor = c.accentOn
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag(if (isRunning) "study_pause_button" else "study_resume_button")
                            ) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isRunning) "Pause" else "Resume",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                            OutlinedButton(
                                onClick = onFinish,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, c.borderCtrl),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("study_finish_session_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Stop,
                                    contentDescription = null,
                                    tint = c.label,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Finish", color = c.label)
                            }
                        }
                        TextButton(
                            onClick = onDiscard,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .heightIn(min = 48.dp)
                                .testTag("study_discard_session_button")
                        ) {
                            Text("Discard session", color = c.dangerText)
                        }
                    }
                }

                // Compact FLIP Clock preference row directly below primary Start button
                HorizontalDivider(
                    thickness = 1.dp,
                    color = if (isDark) Color(0x246A95C7) else c.separator.copy(alpha = 0.7f)
                )
                FlipClockPreferenceRow(
                    enabled = state.preferences.flipClockEnabled,
                    onToggle = onToggleFlipClock
                )
            }
        }
    }
}

@Composable
private fun FlipClockPreferenceRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Switch) { onToggle(!enabled) }
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag("study_flip_clock_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = "FLIP Clock",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Start your session in an immersive animated flip clock.",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.5.sp
                ),
                color = c.label2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = c.accentGraphic,
                uncheckedThumbColor = c.label2,
                uncheckedTrackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2,
                uncheckedBorderColor = if (isDark) Color(0x3D6A95C7) else c.borderCtrl
            ),
            modifier = Modifier
                .semantics {
                    contentDescription = "FLIP Clock"
                }
                .testTag("study_flip_clock_toggle")
        )
    }
}

@Composable
private fun StudyModeSelectorRow(
    selectedMode: StudyMode,
    onSelectMode: (StudyMode) -> Unit
) {
    val c = HarborSteelTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        StudyMode.entries.forEach { mode ->
            val isSelected = selectedMode == mode
            Surface(
                onClick = { onSelectMode(mode) },
                shape = RoundedCornerShape(50),
                color = if (isSelected) c.accentSoft else Color.Transparent,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) c.accentGraphic.copy(alpha = 0.7f) else c.separator
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .semantics { selected = isSelected }
                    .testTag("study_mode_${mode.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSelected) c.accentText else c.label2,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyDialCanvas(
    progress: Float,
    isRunning: Boolean,
    isDark: Boolean,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val outerRadius = size.minDimension / 2f - 8.dp.toPx()
        val innerRingRadius = outerRadius - 14.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)

        // Subtle inner filled disc
        drawCircle(
            color = if (isDark) Color(0x2E182B44) else Color(0x14244268),
            radius = innerRingRadius,
            center = center
        )

        // 60 dial tick marks matching Screenshot 1
        val tickCount = 60
        for (i in 0 until tickCount) {
            val angleRad = (i * 6f - 90f) * PI / 180.0
            val isMajor = i % 5 == 0
            val tickLen = if (isMajor) 9.dp.toPx() else 5.dp.toPx()
            val start = Offset(
                x = center.x + cos(angleRad).toFloat() * (outerRadius - tickLen),
                y = center.y + sin(angleRad).toFloat() * (outerRadius - tickLen)
            )
            val end = Offset(
                x = center.x + cos(angleRad).toFloat() * outerRadius,
                y = center.y + sin(angleRad).toFloat() * outerRadius
            )
            val passed = (i.toFloat() / tickCount.toFloat()) <= progress
            drawLine(
                color = when {
                    isRunning && passed -> accentColor.copy(alpha = 0.9f)
                    isMajor -> if (isDark) Color(0xFF476385) else trackColor
                    else -> if (isDark) Color(0xFF283C55) else trackColor.copy(alpha = 0.65f)
                },
                start = start,
                end = end,
                strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Base thin circle ring
        drawCircle(
            color = trackColor,
            radius = innerRingRadius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Progress arc
        if (progress > 0f) {
            val sweep = 360f * progress.coerceIn(0f, 1f)
            drawArc(
                color = accentColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(center.x - innerRingRadius, center.y - innerRingRadius),
                size = Size(innerRingRadius * 2f, innerRingRadius * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Indicator dot at current progress angle
        val markerAngleRad = (progress.coerceIn(0f, 1f) * 360f - 90f) * PI / 180.0
        val markerPos = Offset(
            x = center.x + cos(markerAngleRad).toFloat() * innerRingRadius,
            y = center.y + sin(markerAngleRad).toFloat() * innerRingRadius
        )
        drawCircle(
            color = accentColor.copy(alpha = 0.35f),
            radius = 9.dp.toPx(),
            center = markerPos
        )
        drawCircle(
            color = Color.White,
            radius = 4.dp.toPx(),
            center = markerPos
        )
    }
}

@Composable
private fun FocusInlineRuler(
    focusMinutes: Int,
    onSelectMinutes: (Int) -> Unit,
    accentColor: Color,
    tickColor: Color,
    labelColor: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val count = 16
            val stepX = size.width / count
            val midY = size.height / 2f
            for (i in 0..count) {
                val x = i * stepX
                val isMajor = i == 3 || i == 8 || i == 13
                val halfH = if (isMajor) 9.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = if (i == 8) accentColor else tickColor,
                    start = Offset(x, midY - halfH),
                    end = Offset(x, midY + halfH),
                    strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx()
                )
            }
            drawCircle(
                color = accentColor,
                radius = 4.dp.toPx(),
                center = Offset(size.width / 2f, midY)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            val low = (focusMinutes - 5).coerceAtLeast(StudyDefaults.MIN_FOCUS_MINUTES)
            val high = (focusMinutes + 5).coerceAtMost(StudyDefaults.MAX_FOCUS_MINUTES)
            Text(
                text = "$low",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = labelColor
            )
            Text(
                text = "$focusMinutes",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                color = accentColor
            )
            Text(
                text = "$high",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = labelColor
            )
        }
    }
}

@Composable
private fun PomodoroCycleDots(
    completed: Int,
    target: Int
) {
    val c = HarborSteelTheme.colors
    val safeTarget = target.coerceIn(1, 12)
    val doneInSet = completed % safeTarget
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until safeTarget) {
            val filled = i < doneInSet || (completed > 0 && doneInSet == 0)
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (filled) c.accentGraphic else c.separator)
            )
        }
    }
}

@Composable
private fun SubjectTimerRow(
    subject: StudySubject,
    isSelected: Boolean,
    durationMs: Long,
    hasActiveSession: Boolean,
    onSelect: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onArchive: () -> Unit
) {
    val c = HarborSteelTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) c.accentSoft.copy(alpha = 0.55f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onSelect)
            .semantics { selected = isSelected }
            .padding(start = 10.dp, end = 2.dp)
            .testTag("study_subject_row_${subject.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected subject",
                tint = c.accentText,
                modifier = Modifier
                    .size(18.dp)
                    .padding(end = 2.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = subject.name,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onPlay,
            enabled = !hasActiveSession,
            modifier = Modifier.testTag("study_subject_play_${subject.id}")
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = "Start Free Study for ${subject.name}",
                tint = if (hasActiveSession) c.label3 else c.label2,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = StudyTimerEngine.formatRowDuration(durationMs),
            style = MaterialTheme.typography.bodyMedium.tabular(),
            color = c.label2,
            modifier = Modifier.padding(end = 2.dp)
        )
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("study_subject_more_${subject.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = "Manage ${subject.name}",
                    tint = c.label2
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Archive") },
                    leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onArchive()
                    }
                )
            }
        }
    }
}

@Composable
internal fun StudyProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    fillColor: Color = HarborSteelTheme.colors.accentGraphic,
    trackColor: Color = HarborSteelTheme.colors.surface2
) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(50))
                    .background(fillColor)
            )
        }
    }
}
