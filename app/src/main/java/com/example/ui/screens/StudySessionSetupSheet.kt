package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StudyDefaults
import com.example.data.study.StudyTimerEngine
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PomodoroSessionSetupSheet(
    focusMinutes: Int,
    initialCycles: Int,
    initialShortBreakMinutes: Int,
    initialAutoStartBreaks: Boolean,
    onDismiss: () -> Unit,
    onApply: (cycles: Int, shortBreakMinutes: Int, autoStartBreaks: Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = if (isDark) Color(0xFF0E1826) else c.surface,
        contentColor = c.label,
        scrimColor = Color.Black.copy(alpha = if (isDark) 0.62f else 0.36f),
        contentWindowInsets = { WindowInsets(0) },
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isDark) Color(0x4D8FB4DC) else c.borderCtrl)
            )
        }
    ) {
        PomodoroSessionSetupContent(
            focusMinutes = focusMinutes,
            initialCycles = initialCycles,
            initialShortBreakMinutes = initialShortBreakMinutes,
            initialAutoStartBreaks = initialAutoStartBreaks,
            onDismiss = onDismiss,
            onApply = onApply
        )
    }
}

/**
 * Reusable inner content for the Pomodoro Session Setup sheet, keeping the
 * footer (live total + Apply Session CTA) pinned above the numeric keypad.
 */
@Composable
internal fun PomodoroSessionSetupContent(
    focusMinutes: Int,
    initialCycles: Int,
    initialShortBreakMinutes: Int,
    initialAutoStartBreaks: Boolean,
    onDismiss: () -> Unit,
    onApply: (cycles: Int, shortBreakMinutes: Int, autoStartBreaks: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark
    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    val clampedInitialCycles = initialCycles.coerceIn(
        StudyDefaults.MIN_POMODORO_CYCLES,
        StudyDefaults.MAX_POMODORO_CYCLES
    )
    val clampedInitialBreak = initialShortBreakMinutes.coerceIn(
        StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
        StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES
    )

    var selectedCyclePreset by remember(clampedInitialCycles) {
        mutableIntStateOf(clampedInitialCycles)
    }
    var cyclesIsCustom by remember(clampedInitialCycles) {
        mutableStateOf(clampedInitialCycles !in StudyDefaults.POMODORO_CYCLE_PRESETS)
    }
    var cyclesText by remember(clampedInitialCycles) {
        mutableStateOf(clampedInitialCycles.toString())
    }

    var selectedBreakPreset by remember(clampedInitialBreak) {
        mutableIntStateOf(clampedInitialBreak)
    }
    var breakIsCustom by remember(clampedInitialBreak) {
        mutableStateOf(clampedInitialBreak !in StudyDefaults.POMODORO_SHORT_BREAK_PRESETS)
    }
    var breakText by remember(clampedInitialBreak) {
        mutableStateOf(clampedInitialBreak.toString())
    }

    var autoStartBreaks by remember(initialAutoStartBreaks) {
        mutableStateOf(initialAutoStartBreaks)
    }

    val cyclesValidation by remember {
        derivedStateOf {
            if (!cyclesIsCustom) {
                selectedCyclePreset to null
            } else {
                validateBoundedInt(
                    raw = cyclesText,
                    min = StudyDefaults.MIN_POMODORO_CYCLES,
                    max = StudyDefaults.MAX_POMODORO_CYCLES,
                    emptyError = "Enter cycles between 1 and 12.",
                    rangeError = "Cycles must be between 1 and 12."
                )
            }
        }
    }

    val breakValidation by remember {
        derivedStateOf {
            if (!breakIsCustom) {
                selectedBreakPreset to null
            } else {
                validateBoundedInt(
                    raw = breakText,
                    min = StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
                    max = StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES,
                    emptyError = "Enter break minutes between 1 and 60.",
                    rangeError = "Short break must be between 1 and 60 minutes."
                )
            }
        }
    }

    val validCycles = cyclesValidation.first
    val cyclesError = cyclesValidation.second
    val validBreak = breakValidation.first
    val breakError = breakValidation.second
    val isFormValid = validCycles != null && validBreak != null

    val dividerColor = if (isDark) Color(0x2E6A95C7) else c.separator
    val safeFocus = focusMinutes.coerceAtLeast(1)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .testTag("session_setup_sheet")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Session Setup",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xFF1D2A3D) else c.surface2)
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .semantics { contentDescription = "Close session setup" }
                    .testTag("session_setup_close"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = c.label2,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Scrollable controls body
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Cycles Row
            SetupSectionHeader(
                title = "Cycles",
                subtitle = "Number of focus blocks"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudyDefaults.POMODORO_CYCLE_PRESETS.forEach { preset ->
                    val isSelected = !cyclesIsCustom && selectedCyclePreset == preset
                    SetupOptionChip(
                        label = preset.toString(),
                        selected = isSelected,
                        onClick = {
                            focusManager.clearFocus()
                            cyclesIsCustom = false
                            selectedCyclePreset = preset
                            cyclesText = preset.toString()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("session_setup_cycles_chip_$preset")
                    )
                }
                SetupOptionChip(
                    label = "Custom",
                    selected = cyclesIsCustom,
                    onClick = {
                        if (!cyclesIsCustom) {
                            cyclesText = selectedCyclePreset.toString()
                            cyclesIsCustom = true
                        }
                    },
                    modifier = Modifier
                        .weight(1.45f)
                        .testTag("session_setup_cycles_chip_custom")
                )
            }

            AnimatedVisibility(
                visible = cyclesIsCustom,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                CustomStepperNumberField(
                    fieldLabel = "Cycles",
                    valueText = cyclesText,
                    errorMessage = cyclesError,
                    min = StudyDefaults.MIN_POMODORO_CYCLES,
                    max = StudyDefaults.MAX_POMODORO_CYCLES,
                    decrementDescription = "Decrease cycles",
                    incrementDescription = "Increase cycles",
                    fieldTestTag = "session_setup_cycles_input",
                    labelTestTag = "session_setup_cycles_label",
                    errorTestTag = "session_setup_cycles_error",
                    decrementTestTag = "session_setup_cycles_decrement",
                    incrementTestTag = "session_setup_cycles_increment",
                    onValueChange = { raw ->
                        cyclesText = sanitizeNumericInput(raw)
                    },
                    onStep = { delta ->
                        cyclesText = stepNumericInput(
                            raw = cyclesText,
                            delta = delta,
                            min = StudyDefaults.MIN_POMODORO_CYCLES,
                            max = StudyDefaults.MAX_POMODORO_CYCLES,
                            fallback = selectedCyclePreset
                        ).toString()
                    },
                    onDone = { focusManager.clearFocus() }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
            Spacer(modifier = Modifier.height(16.dp))

            // Short Break Row
            SetupSectionHeader(
                title = "Short Break",
                subtitle = "Rest between cycles"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudyDefaults.POMODORO_SHORT_BREAK_PRESETS.forEach { preset ->
                    val isSelected = !breakIsCustom && selectedBreakPreset == preset
                    SetupOptionChip(
                        label = "${preset}m",
                        selected = isSelected,
                        onClick = {
                            focusManager.clearFocus()
                            breakIsCustom = false
                            selectedBreakPreset = preset
                            breakText = preset.toString()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("session_setup_break_chip_$preset")
                    )
                }
                SetupOptionChip(
                    label = "Custom",
                    selected = breakIsCustom,
                    onClick = {
                        if (!breakIsCustom) {
                            breakText = selectedBreakPreset.toString()
                            breakIsCustom = true
                        }
                    },
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("session_setup_break_chip_custom")
                )
            }

            AnimatedVisibility(
                visible = breakIsCustom,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                CustomStepperNumberField(
                    fieldLabel = "Minutes",
                    valueText = breakText,
                    errorMessage = breakError,
                    min = StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
                    max = StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES,
                    decrementDescription = "Decrease short break minutes",
                    incrementDescription = "Increase short break minutes",
                    fieldTestTag = "session_setup_break_input",
                    labelTestTag = "session_setup_break_label",
                    errorTestTag = "session_setup_break_error",
                    decrementTestTag = "session_setup_break_decrement",
                    incrementTestTag = "session_setup_break_increment",
                    onValueChange = { raw ->
                        breakText = sanitizeNumericInput(raw)
                    },
                    onStep = { delta ->
                        breakText = stepNumericInput(
                            raw = breakText,
                            delta = delta,
                            min = StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
                            max = StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES,
                            fallback = selectedBreakPreset
                        ).toString()
                    },
                    onDone = { focusManager.clearFocus() }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 1.dp, color = dividerColor)

            // Auto-start breaks row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Switch) { autoStartBreaks = !autoStartBreaks }
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Auto-start breaks",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = c.label,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = autoStartBreaks,
                    onCheckedChange = { autoStartBreaks = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = c.accentGraphic,
                        uncheckedThumbColor = c.label2,
                        uncheckedTrackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2,
                        uncheckedBorderColor = if (isDark) Color(0x3D6A95C7) else c.borderCtrl
                    ),
                    modifier = Modifier.testTag("session_setup_auto_start_switch")
                )
            }
        }

        // Pinned footer: stays visible above the numeric keypad
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total time",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = c.label
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val formulaText = if (validCycles != null && validBreak != null) {
                        StudyTimerEngine.formatPomodoroFormula(
                            cycles = validCycles,
                            focusMinutes = safeFocus,
                            shortBreakMinutes = validBreak
                        )
                    } else {
                        "Fix values above to calculate total"
                    }
                    Text(
                        text = formulaText,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = c.label2,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("session_setup_total_formula")
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                val totalDisplay = if (validCycles != null && validBreak != null) {
                    val minutes = StudyTimerEngine.calculatePomodoroTotalMinutes(
                        cycles = validCycles,
                        focusMinutes = safeFocus,
                        shortBreakMinutes = validBreak
                    )
                    StudyTimerEngine.formatGoalMinutes(minutes)
                } else {
                    "—"
                }
                Text(
                    text = totalDisplay,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    ).tabular(),
                    color = if (isFormValid) c.label else c.label3,
                    maxLines = 1,
                    modifier = Modifier.testTag("session_setup_total_time")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val finalCycles = validCycles ?: return@Button
                    val finalBreak = validBreak ?: return@Button
                    focusManager.clearFocus()
                    onApply(finalCycles, finalBreak, autoStartBreaks)
                },
                enabled = isFormValid,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.accentOn,
                    disabledContainerColor = if (isDark) Color(0xFF1A2636) else c.surface2,
                    disabledContentColor = c.label3
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("session_setup_apply_button")
            ) {
                Text(
                    text = "Apply Session",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@Composable
private fun SetupSectionHeader(
    title: String,
    subtitle: String
) {
    val c = HarborSteelTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = c.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = c.label2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SetupOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = when {
            selected -> c.accent
            isDark -> Color(0xFF132032)
            else -> c.surface2
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                selected -> c.accentGraphic
                isDark -> Color(0x3D6A95C7)
                else -> c.borderCtrl
            }
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 44.dp)
            .semantics {
                this.selected = selected
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ).tabular(),
                color = if (selected) c.accentOn else c.label,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomStepperNumberField(
    fieldLabel: String,
    valueText: String,
    errorMessage: String?,
    min: Int,
    max: Int,
    decrementDescription: String,
    incrementDescription: String,
    fieldTestTag: String,
    labelTestTag: String,
    errorTestTag: String,
    decrementTestTag: String,
    incrementTestTag: String,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    onDone: () -> Unit
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark
    val parsedValue = valueText.toIntOrNull()
    val canDecrement = parsedValue == null || parsedValue > min
    val canIncrement = parsedValue == null || parsedValue < max

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        // Explicit label above the numeric field (never placeholder-as-label)
        Text(
            text = fieldLabel,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Medium
            ),
            color = if (errorMessage != null) c.dangerText else c.label2,
            modifier = Modifier
                .padding(bottom = 6.dp)
                .testTag(labelTestTag)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = valueText,
                onValueChange = onValueChange,
                singleLine = true,
                isError = errorMessage != null,
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ).tabular(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.focusRing,
                    unfocusedBorderColor = if (isDark) Color(0x4D6A95C7) else c.borderCtrl,
                    errorBorderColor = c.dangerText,
                    focusedContainerColor = if (isDark) Color(0xFF0A121D) else c.surface,
                    unfocusedContainerColor = if (isDark) Color(0xFF0A121D) else c.surface,
                    errorContainerColor = if (isDark) Color(0xFF0A121D) else c.surface,
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label,
                    errorTextColor = c.label,
                    cursorColor = c.accentGraphic
                ),
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        if (errorMessage != null) error(errorMessage)
                    }
                    .testTag(fieldTestTag)
            )

            StepperCircleButton(
                icon = Icons.Outlined.Remove,
                contentDescription = decrementDescription,
                enabled = canDecrement,
                onClick = { onStep(-1) },
                modifier = Modifier.testTag(decrementTestTag)
            )

            StepperCircleButton(
                icon = Icons.Outlined.Add,
                contentDescription = incrementDescription,
                enabled = canIncrement,
                onClick = { onStep(1) },
                modifier = Modifier.testTag(incrementTestTag)
            )
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = c.dangerText,
                modifier = Modifier
                    .padding(top = 6.dp, start = 2.dp)
                    .testTag(errorTestTag)
            )
        }
    }
}

@Composable
private fun StepperCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .background(
                when {
                    !enabled && isDark -> Color(0xFF131D2B)
                    !enabled -> c.surface2.copy(alpha = 0.6f)
                    isDark -> Color(0xFF18263A)
                    else -> c.surface2
                }
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    !enabled && isDark -> Color(0x226A95C7)
                    !enabled -> c.separator
                    isDark -> Color(0x476A95C7)
                    else -> c.borderCtrl
                }
            ),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) c.label else c.label3,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

internal fun sanitizeNumericInput(raw: String): String =
    raw.filter { it.isDigit() }.take(3)

internal fun validateBoundedInt(
    raw: String,
    min: Int,
    max: Int,
    emptyError: String,
    rangeError: String
): Pair<Int?, String?> {
    if (raw.isBlank()) return null to emptyError
    val parsed = raw.toIntOrNull() ?: return null to rangeError
    return if (parsed in min..max) parsed to null else null to rangeError
}

internal fun stepNumericInput(
    raw: String,
    delta: Int,
    min: Int,
    max: Int,
    fallback: Int
): Int {
    val parsed = raw.toIntOrNull()
    val next = when {
        parsed == null -> fallback + delta
        parsed < min -> min
        parsed > max -> max
        else -> parsed + delta
    }
    return next.coerceIn(min, max)
}
