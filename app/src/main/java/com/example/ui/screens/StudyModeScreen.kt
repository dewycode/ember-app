package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyMode
import com.example.data.model.StudyPaper
import com.example.data.model.StudySubject
import com.example.data.model.SyllabusDetailTarget
import com.example.ui.components.WillguardLockup
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.viewmodel.StudyModeUiState
import com.example.ui.viewmodel.StudySection

private sealed class StudyDialogState {
    data object AddSubject : StudyDialogState()
    data class RenameSubject(val subject: StudySubject) : StudyDialogState()
    data class ArchiveSubject(val subject: StudySubject) : StudyDialogState()
    data class AddPaper(val subjectId: String, val subjectName: String) : StudyDialogState()
    data class RenamePaper(val paper: StudyPaper) : StudyDialogState()
    data class ArchivePaper(val paper: StudyPaper) : StudyDialogState()
    data class AddChapter(val subjectId: String, val paperId: String?) : StudyDialogState()
    data class RenameChapter(val chapter: StudyChapter) : StudyDialogState()
    data class ArchiveChapter(val chapter: StudyChapter) : StudyDialogState()
    data class AddCheckpoint(val chapter: StudyChapter) : StudyDialogState()
    data class RenameCheckpoint(val checkpoint: StudyCheckpoint) : StudyDialogState()
    data class DeleteCheckpoint(val checkpoint: StudyCheckpoint) : StudyDialogState()
    data object Settings : StudyDialogState()
    data object History : StudyDialogState()
    data object DiscardSession : StudyDialogState()
    data object PomodoroSetup : StudyDialogState()
}

@Composable
fun StudyModeScreen(
    state: StudyModeUiState,
    onBack: () -> Unit,
    onSelectSection: (StudySection) -> Unit,
    onSelectMode: (StudyMode) -> Unit,
    onSelectFocusMinutes: (Int) -> Unit,
    onSelectSubject: (String) -> Unit,
    onQuickStartFreeStudy: (String) -> Unit,
    onStartPrimary: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onDiscard: () -> Unit,
    onConfirmNextPomodoro: () -> Unit,
    onDeleteSession: (String) -> Unit,
    onToggleSearch: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onOpenDetail: (SyllabusDetailTarget) -> Unit,
    onOpenChapter: (String) -> Unit,
    onNavigateBackInternal: () -> Boolean,
    onCreateSubject: (String) -> Unit,
    onRenameSubject: (String, String) -> Unit,
    onSetSubjectArchived: (String, Boolean) -> Unit,
    onCreatePaper: (String, String) -> Unit,
    onRenamePaper: (String, String) -> Unit,
    onSetPaperArchived: (String, Boolean) -> Unit,
    onCreateChapter: (String, String?, String, Boolean) -> Unit,
    onRenameChapter: (String, String) -> Unit,
    onSetChapterArchived: (String, Boolean) -> Unit,
    onToggleCheckpoint: (String, Boolean) -> Unit,
    onAddCustomCheckpoint: (String, String) -> Unit,
    onRenameCheckpoint: (String, String) -> Unit,
    onDeleteCheckpoint: (String) -> Unit,
    onSaveSettings: (
        dailyGoalMinutes: Int,
        pomodoroFocus: Int,
        pomodoroShortBreak: Int,
        pomodoroLongBreak: Int,
        pomodoroCycles: Int,
        syllabusPeriodLabel: String,
        notificationsEnabled: Boolean
    ) -> Unit,
    onApplyPomodoroSession: (
        cycles: Int,
        shortBreakMinutes: Int,
        autoStartBreaks: Boolean
    ) -> Unit,
    onToggleFlipClock: (Boolean) -> Unit,
    onOpenFlipClock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var activeDialog by remember { mutableStateOf<StudyDialogState?>(null) }
    var detailOverflowExpanded by remember { mutableStateOf(false) }

    val handleBack = {
        if (!onNavigateBackInternal()) {
            onBack()
        }
    }

    BackHandler(enabled = true) { handleBack() }

    // Resolve currently viewed syllabus detail (if any)
    val selectedPaperModel = (state.detailTarget as? SyllabusDetailTarget.PaperTarget)?.let { t ->
        state.syllabusTree.firstOrNull { it.subject.id == t.subjectId }
            ?.papers?.firstOrNull { it.paper.id == t.paperId }
    }
    val selectedSubjectModel = (state.detailTarget as? SyllabusDetailTarget.SubjectTarget)?.let { t ->
        state.syllabusTree.firstOrNull { it.subject.id == t.subjectId }
    }

    val isInsideSyllabusDetail =
        state.selectedSection == StudySection.SYLLABUS &&
            (selectedPaperModel != null || selectedSubjectModel != null)

    val detailChapters = when {
        selectedPaperModel != null -> selectedPaperModel.chapters
        selectedSubjectModel != null -> selectedSubjectModel.directChapters
        else -> emptyList()
    }
    val detailTitle = when {
        selectedPaperModel != null -> selectedPaperModel.paper.name
        selectedSubjectModel != null -> selectedSubjectModel.subject.name
        else -> "Study Mode"
    }
    val detailProgress = when {
        selectedPaperModel != null -> selectedPaperModel.progress
        selectedSubjectModel != null -> selectedSubjectModel.progress
        else -> state.overallProgress
    }
    val focusedChapterModel = if (isInsideSyllabusDetail && state.focusedChapterId != null) {
        detailChapters.firstOrNull { it.chapter.id == state.focusedChapterId }
    } else {
        null
    }

    val screenBackground = if (isDark) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color(0xFF0E1D31),
                0.28f to Color(0xFF090F18),
                1.0f to Color(0xFF07090C)
            )
        )
    } else {
        Brush.verticalGradient(listOf(c.bg, c.bg))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
        ) {
            // Shared Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.testTag("study_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = c.label
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        WillguardLockup(
                            symbolHeight = 13.dp,
                            wordmarkSize = 11.5.sp,
                            darkVariant = !isDark
                        )
                        Text(
                            text = if (isInsideSyllabusDetail) detailTitle else "Study Mode",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = c.label,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Contextual secondary action(s)
                    when {
                        focusedChapterModel != null -> {
                            IconButton(
                                onClick = {
                                    activeDialog = StudyDialogState.RenameChapter(focusedChapterModel.chapter)
                                },
                                modifier = Modifier.testTag("study_edit_chapter_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Rename chapter",
                                    tint = c.label2
                                )
                            }
                        }

                        isInsideSyllabusDetail -> {
                            Box {
                                IconButton(
                                    onClick = { detailOverflowExpanded = true },
                                    modifier = Modifier.testTag("study_detail_more_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.MoreVert,
                                        contentDescription = "More options",
                                        tint = c.label2
                                    )
                                }
                                DropdownMenu(
                                    expanded = detailOverflowExpanded,
                                    onDismissRequest = { detailOverflowExpanded = false }
                                ) {
                                    if (selectedPaperModel != null) {
                                        DropdownMenuItem(
                                            text = { Text("Rename paper") },
                                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                            onClick = {
                                                detailOverflowExpanded = false
                                                activeDialog = StudyDialogState.RenamePaper(selectedPaperModel.paper)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Archive paper") },
                                            leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
                                            onClick = {
                                                detailOverflowExpanded = false
                                                activeDialog = StudyDialogState.ArchivePaper(selectedPaperModel.paper)
                                            }
                                        )
                                    } else if (selectedSubjectModel != null) {
                                        DropdownMenuItem(
                                            text = { Text("Add paper") },
                                            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                            onClick = {
                                                detailOverflowExpanded = false
                                                activeDialog = StudyDialogState.AddPaper(
                                                    subjectId = selectedSubjectModel.subject.id,
                                                    subjectName = selectedSubjectModel.subject.name
                                                )
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Rename subject") },
                                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                            onClick = {
                                                detailOverflowExpanded = false
                                                activeDialog = StudyDialogState.RenameSubject(selectedSubjectModel.subject)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Archive subject") },
                                            leadingIcon = { Icon(Icons.Outlined.Archive, contentDescription = null) },
                                            onClick = {
                                                detailOverflowExpanded = false
                                                activeDialog = StudyDialogState.ArchiveSubject(selectedSubjectModel.subject)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        state.selectedSection == StudySection.SYLLABUS -> {
                            IconButton(
                                onClick = { onToggleSearch(!state.isSearchOpen) },
                                modifier = Modifier.testTag("syllabus_search_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = "Search syllabus",
                                    tint = c.label2
                                )
                            }
                        }

                        else -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { activeDialog = StudyDialogState.History },
                                    modifier = Modifier.testTag("study_history_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = "Study history",
                                        tint = c.label2
                                    )
                                }
                                IconButton(
                                    onClick = { activeDialog = StudyDialogState.Settings },
                                    modifier = Modifier.testTag("study_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Study settings",
                                        tint = c.label2
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = c.separator.copy(alpha = 0.6f))
            }

            // Two-option segmented control: Timer | Syllabus (shown on root Study Mode views)
            if (!isInsideSyllabusDetail) {
                StudySegmentedControl(
                    selectedSection = state.selectedSection,
                    onSelectSection = onSelectSection,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            // Active content preserving state across Timer | Syllabus switches
            when {
                state.selectedSection == StudySection.TIMER -> {
                    StudyTimerSection(
                        state = state,
                        onSelectMode = onSelectMode,
                        onSelectFocusMinutes = onSelectFocusMinutes,
                        onSelectSubject = onSelectSubject,
                        onAddSubjectClick = { activeDialog = StudyDialogState.AddSubject },
                        onRenameSubjectClick = { activeDialog = StudyDialogState.RenameSubject(it) },
                        onArchiveSubjectClick = { activeDialog = StudyDialogState.ArchiveSubject(it) },
                        onQuickStartFreeStudy = onQuickStartFreeStudy,
                        onStartPrimary = onStartPrimary,
                        onPause = onPause,
                        onResume = onResume,
                        onFinish = onFinish,
                        onDiscard = { activeDialog = StudyDialogState.DiscardSession },
                        onConfirmNextPomodoro = onConfirmNextPomodoro,
                        onOpenPomodoroSetup = { activeDialog = StudyDialogState.PomodoroSetup },
                        onToggleFlipClock = onToggleFlipClock,
                        onOpenFlipClock = onOpenFlipClock,
                        bottomInsetPadding = navBarBottom,
                        modifier = Modifier.weight(1f)
                    )
                }

                focusedChapterModel != null -> {
                    ChapterChecklistSection(
                        chapters = detailChapters,
                        expandedChapterId = focusedChapterModel.chapter.id,
                        onSelectChapter = onOpenChapter,
                        onToggleCheckpoint = onToggleCheckpoint,
                        onAddCheckpointClick = { activeDialog = StudyDialogState.AddCheckpoint(it) },
                        onRenameCheckpointClick = { activeDialog = StudyDialogState.RenameCheckpoint(it) },
                        onDeleteCheckpointClick = { activeDialog = StudyDialogState.DeleteCheckpoint(it) },
                        onArchiveChapterClick = { activeDialog = StudyDialogState.ArchiveChapter(it) },
                        bottomInsetPadding = navBarBottom,
                        modifier = Modifier.weight(1f)
                    )
                }

                isInsideSyllabusDetail -> {
                    val parentSubjectId = selectedPaperModel?.paper?.subjectId
                        ?: selectedSubjectModel?.subject?.id
                        ?: ""
                    val parentPaperId = selectedPaperModel?.paper?.id
                    SyllabusDetailSection(
                        title = detailTitle,
                        progress = detailProgress,
                        chapters = detailChapters,
                        onOpenChapter = onOpenChapter,
                        onAddChapterClick = {
                            activeDialog = StudyDialogState.AddChapter(
                                subjectId = parentSubjectId,
                                paperId = parentPaperId
                            )
                        },
                        bottomInsetPadding = navBarBottom,
                        modifier = Modifier.weight(1f)
                    )
                }

                else -> {
                    SyllabusOverviewSection(
                        state = state,
                        onSearchQueryChange = onSearchQueryChange,
                        onCloseSearch = { onToggleSearch(false) },
                        onOpenTarget = onOpenDetail,
                        onAddSubjectClick = { activeDialog = StudyDialogState.AddSubject },
                        bottomInsetPadding = navBarBottom,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // --- Dialogs ---
    when (val dlg = activeDialog) {
        StudyDialogState.AddSubject -> {
            StudyNameInputDialog(
                title = "Add Subject",
                label = "Subject name",
                placeholder = "e.g., Physics, Mathematics",
                confirmLabel = "Add",
                onDismiss = { activeDialog = null },
                onConfirm = { name, _ ->
                    activeDialog = null
                    onCreateSubject(name)
                }
            )
        }

        is StudyDialogState.RenameSubject -> {
            StudyNameInputDialog(
                title = "Rename Subject",
                label = "Subject name",
                initialValue = dlg.subject.name,
                confirmLabel = "Save",
                onDismiss = { activeDialog = null },
                onConfirm = { name, _ ->
                    activeDialog = null
                    onRenameSubject(dlg.subject.id, name)
                }
            )
        }

        is StudyDialogState.ArchiveSubject -> {
            StudyConfirmDialog(
                title = "Archive \"${dlg.subject.name}\"?",
                message = "This removes the subject from active study lists and syllabus progress totals while preserving past session history. You can restore it anytime from Study Settings.",
                confirmLabel = "Archive",
                destructive = true,
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onSetSubjectArchived(dlg.subject.id, true)
                }
            )
        }

        is StudyDialogState.AddPaper -> {
            StudyNameInputDialog(
                title = "Add Paper",
                label = "Paper name",
                placeholder = "e.g., ${dlg.subjectName} 1st Paper",
                helperText = "Papers are optional. You can also add chapters directly under a subject.",
                confirmLabel = "Add",
                onDismiss = { activeDialog = null },
                onConfirm = { name, _ ->
                    activeDialog = null
                    onCreatePaper(dlg.subjectId, name)
                }
            )
        }

        is StudyDialogState.RenamePaper -> {
            StudyNameInputDialog(
                title = "Rename Paper",
                label = "Paper name",
                initialValue = dlg.paper.name,
                confirmLabel = "Save",
                onDismiss = { activeDialog = null },
                onConfirm = { name, _ ->
                    activeDialog = null
                    onRenamePaper(dlg.paper.id, name)
                }
            )
        }

        is StudyDialogState.ArchivePaper -> {
            StudyConfirmDialog(
                title = "Archive \"${dlg.paper.name}\"?",
                message = "This paper and its chapters will be excluded from active syllabus progress totals while keeping historical records intact.",
                confirmLabel = "Archive",
                destructive = true,
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onSetPaperArchived(dlg.paper.id, true)
                }
            )
        }

        is StudyDialogState.AddChapter -> {
            StudyNameInputDialog(
                title = "Add Custom Chapter",
                label = "Chapter name",
                placeholder = "e.g., Physical World & Measurement",
                checkboxLabel = "Start with 11 default study checkpoints",
                initialCheckboxValue = true,
                confirmLabel = "Add Chapter",
                onDismiss = { activeDialog = null },
                onConfirm = { name, useTemplate ->
                    activeDialog = null
                    onCreateChapter(dlg.subjectId, dlg.paperId, name, useTemplate)
                }
            )
        }

        is StudyDialogState.RenameChapter -> {
            StudyNameInputDialog(
                title = "Rename Chapter",
                label = "Chapter name",
                initialValue = dlg.chapter.name,
                confirmLabel = "Save",
                onDismiss = { activeDialog = null },
                onConfirm = { name, _ ->
                    activeDialog = null
                    onRenameChapter(dlg.chapter.id, name)
                }
            )
        }

        is StudyDialogState.ArchiveChapter -> {
            StudyConfirmDialog(
                title = "Archive \"${dlg.chapter.name}\"?",
                message = "Archived chapters are excluded from active progress totals while keeping checkpoint history saved.",
                confirmLabel = "Archive",
                destructive = true,
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onSetChapterArchived(dlg.chapter.id, true)
                }
            )
        }

        is StudyDialogState.AddCheckpoint -> {
            StudyNameInputDialog(
                title = "Add Checkpoint",
                label = "Checkpoint title",
                placeholder = "e.g., Past Paper Questions",
                confirmLabel = "Add",
                onDismiss = { activeDialog = null },
                onConfirm = { title, _ ->
                    activeDialog = null
                    onAddCustomCheckpoint(dlg.chapter.id, title)
                }
            )
        }

        is StudyDialogState.RenameCheckpoint -> {
            StudyNameInputDialog(
                title = "Rename Checkpoint",
                label = "Checkpoint title",
                initialValue = dlg.checkpoint.title,
                confirmLabel = "Save",
                onDismiss = { activeDialog = null },
                onConfirm = { title, _ ->
                    activeDialog = null
                    onRenameCheckpoint(dlg.checkpoint.id, title)
                }
            )
        }

        is StudyDialogState.DeleteCheckpoint -> {
            StudyConfirmDialog(
                title = "Remove checkpoint?",
                message = "Remove \"${dlg.checkpoint.title}\" from this chapter? Parent progress totals will update immediately.",
                confirmLabel = "Remove",
                destructive = true,
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onDeleteCheckpoint(dlg.checkpoint.id)
                }
            )
        }

        StudyDialogState.Settings -> {
            StudySettingsDialog(
                preferences = state.preferences,
                archivedSubjects = state.archivedSubjects,
                onRestoreSubject = { id -> onSetSubjectArchived(id, false) },
                onDismiss = { activeDialog = null },
                onSave = { goal, pFocus, pShort, pLong, pCycles, label, notif ->
                    activeDialog = null
                    onSaveSettings(goal, pFocus, pShort, pLong, pCycles, label, notif)
                }
            )
        }

        StudyDialogState.History -> {
            StudyHistoryDialog(
                sessions = state.recentSessions,
                onDeleteSession = onDeleteSession,
                onDismiss = { activeDialog = null }
            )
        }

        StudyDialogState.DiscardSession -> {
            StudyConfirmDialog(
                title = "Discard active session?",
                message = "Elapsed time from this session will not be added to today's study total.",
                confirmLabel = "Discard",
                destructive = true,
                onDismiss = { activeDialog = null },
                onConfirm = {
                    activeDialog = null
                    onDiscard()
                }
            )
        }

        StudyDialogState.PomodoroSetup -> {
            PomodoroSessionSetupSheet(
                focusMinutes = state.preferences.pomodoroFocusMinutes,
                initialCycles = state.preferences.pomodoroCyclesBeforeLongBreak,
                initialShortBreakMinutes = state.preferences.pomodoroShortBreakMinutes,
                initialAutoStartBreaks = state.preferences.autoStartBreaks,
                onDismiss = { activeDialog = null },
                onApply = { cycles, shortBreakMinutes, autoStartBreaks ->
                    activeDialog = null
                    onApplyPomodoroSession(cycles, shortBreakMinutes, autoStartBreaks)
                }
            )
        }

        null -> Unit
    }
}

@Composable
private fun StudySegmentedControl(
    selectedSection: StudySection,
    onSelectSection: (StudySection) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    Surface(
        shape = RoundedCornerShape(50),
        color = if (isDark) Color(0xFF0E1826) else c.surface2,
        border = BorderStroke(1.dp, if (isDark) Color(0x3D6A95C7) else c.separator),
        modifier = modifier
            .fillMaxWidth()
            .testTag("study_segmented_control")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            StudySection.entries.forEach { section ->
                val isSelected = selectedSection == section
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) {
                                c.accent
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelectSection(section) }
                        )
                        .semantics { selected = isSelected }
                        .testTag("study_segment_${section.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = section.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (isSelected) c.accentOn else c.label2
                    )
                }
            }
        }
    }
}
