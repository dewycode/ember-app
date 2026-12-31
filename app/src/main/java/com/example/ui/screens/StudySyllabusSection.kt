package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChapterWithProgress
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyProgressCount
import com.example.data.model.SyllabusDetailTarget
import com.example.data.model.SyllabusOverviewItem
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.StudyModeUiState

/**
 * Syllabus overview matching Screenshot 2 (`1798651709223_8181d58f.jpg`).
 * All percentages and counts are computed dynamically from active persisted checkpoint records.
 */
@Composable
internal fun SyllabusOverviewSection(
    state: StudyModeUiState,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onOpenTarget: (SyllabusDetailTarget) -> Unit,
    onAddSubjectClick: () -> Unit,
    bottomInsetPadding: Dp,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    val query = state.searchQuery.trim()
    val filteredItems = remember(state.overviewItems, query) {
        if (query.isEmpty()) {
            state.overviewItems
        } else {
            state.overviewItems.filter { item ->
                item.title.contains(query, ignoreCase = true) ||
                    (item is SyllabusOverviewItem.PaperItem && item.subject.name.contains(query, ignoreCase = true))
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (state.isSearchOpen) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search subjects or papers") },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = c.label2)
                },
                trailingIcon = {
                    IconButton(onClick = onCloseSearch) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close search", tint = c.label2)
                    }
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.focusRing,
                    unfocusedBorderColor = c.borderCtrl,
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("syllabus_search_input")
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            item(key = "overall_progress_header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "OVERALL PROGRESS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = c.label2
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${state.overallProgress.percentage}%",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold
                            ).tabular(),
                            color = c.label,
                            modifier = Modifier.testTag("syllabus_overall_percentage")
                        )
                        Text(
                            text = "${state.overallProgress.completed} / ${state.overallProgress.total} topics",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = c.label2,
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .testTag("syllabus_overall_topics")
                        )
                    }
                    StudyProgressBar(
                        progress = state.overallProgress.fraction,
                        height = 8.dp,
                        fillColor = c.accentGraphic,
                        trackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2
                    )
                }
                HorizontalDivider(thickness = 1.dp, color = c.separator)
            }

            if (filteredItems.isEmpty()) {
                item(key = "syllabus_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            tint = c.accentGraphic,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = if (query.isNotEmpty()) "No matching subjects" else "Your syllabus is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.label
                        )
                        Text(
                            text = if (query.isNotEmpty()) {
                                "Try a different search term or clear the filter."
                            } else {
                                "Add a subject to organize papers, chapters, and your editable checkpoint checklist."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.label3,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(filteredItems, key = { it.id }) { item ->
                    val target = when (item) {
                        is SyllabusOverviewItem.PaperItem -> SyllabusDetailTarget.PaperTarget(
                            subjectId = item.subject.id,
                            paperId = item.paperWithProgress.paper.id
                        )
                        is SyllabusOverviewItem.SubjectItem -> SyllabusDetailTarget.SubjectTarget(
                            subjectId = item.subjectWithSyllabus.subject.id
                        )
                    }
                    SyllabusOverviewRow(
                        item = item,
                        onClick = { onOpenTarget(target) }
                    )
                    HorizontalDivider(thickness = 1.dp, color = c.separator.copy(alpha = 0.7f))
                }
            }
        }

        Surface(
            color = if (isDark) Color(0xF007090C) else c.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 10.dp, bottom = 14.dp + bottomInsetPadding)
            ) {
                Button(
                    onClick = onAddSubjectClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.accentOn
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("syllabus_add_subject_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add Custom Subject",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun SyllabusOverviewRow(
    item: SyllabusOverviewItem,
    onClick: () -> Unit
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp)
            .testTag("syllabus_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            StudyProgressBar(
                progress = item.progress.fraction,
                height = 5.dp,
                fillColor = c.accentGraphic,
                trackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = "${item.progress.percentage}%",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium).tabular(),
            color = c.label,
            modifier = Modifier.padding(end = 2.dp)
        )
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open ${item.title}",
                tint = c.label2,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Paper / Subject detail screen matching Screenshot 3 (`1798651715300_21e4c4e6.jpg`).
 */
@Composable
internal fun SyllabusDetailSection(
    title: String,
    progress: StudyProgressCount,
    chapters: List<ChapterWithProgress>,
    onOpenChapter: (String) -> Unit,
    onAddChapterClick: () -> Unit,
    bottomInsetPadding: Dp,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    Column(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "detail_summary_card") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isDark) Color(0xFF0E1826) else c.surface,
                    border = BorderStroke(1.dp, if (isDark) Color(0x3D6A95C7) else c.separator),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = "${progress.completed}",
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontSize = 36.sp,
                                            fontWeight = FontWeight.Bold
                                        ).tabular(),
                                        color = c.label,
                                        modifier = Modifier.testTag("paper_completed_count")
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "/ ${progress.total}",
                                        style = MaterialTheme.typography.titleMedium.tabular(),
                                        color = c.label2,
                                        modifier = Modifier.padding(bottom = 5.dp)
                                    )
                                }
                                Text(
                                    text = "topics completed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.label2
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Overall Progress",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.label2
                                )
                                Text(
                                    text = "${progress.percentage}%",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ).tabular(),
                                    color = c.accentText,
                                    modifier = Modifier.testTag("paper_progress_percentage")
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudyProgressBar(
                                progress = progress.fraction,
                                height = 8.dp,
                                fillColor = c.accentGraphic,
                                trackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                listOf("", "25%", "50%", "75%", "100%").forEach { tick ->
                                    Text(
                                        text = tick,
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = c.label3
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "chapters_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chapters",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = c.label
                    )
                    Text(
                        text = "${chapters.size} ${if (chapters.size == 1) "chapter" else "chapters"}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = c.label2
                    )
                }
            }

            if (chapters.isEmpty()) {
                item(key = "chapters_empty") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.separator),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No chapters in $title yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = c.label
                            )
                            Text(
                                text = "Tap Add Custom Chapter below. Each new chapter can start with the 11-checkpoint study template.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.label3,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(chapters, key = { it.chapter.id }) { item ->
                    ChapterProgressRow(
                        item = item,
                        onClick = { onOpenChapter(item.chapter.id) }
                    )
                    HorizontalDivider(thickness = 1.dp, color = c.separator.copy(alpha = 0.65f))
                }
            }
        }

        Surface(
            color = if (isDark) Color(0xF007090C) else c.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 10.dp, bottom = 14.dp + bottomInsetPadding)
            ) {
                Button(
                    onClick = onAddChapterClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.accent,
                        contentColor = c.accentOn
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("syllabus_add_chapter_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Add Custom Chapter",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChapterProgressRow(
    item: ChapterWithProgress,
    onClick: () -> Unit
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark
    val badgeText = item.chapter.chapterNumber.toString().padStart(2, '0')
    val isComplete = item.progress.total > 0 && item.progress.completed == item.progress.total

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag("syllabus_chapter_row_${item.chapter.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isDark) Color(0xFF132236) else c.accentSoft)
                .border(
                    width = 1.dp,
                    color = if (isDark) Color(0xFF2B4362) else c.separator,
                    shape = RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold).tabular(),
                color = c.accentText
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = item.chapter.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = c.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            StudyProgressBar(
                progress = item.progress.fraction,
                height = 5.dp,
                fillColor = c.accentGraphic,
                trackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "${item.progress.completed} / ${item.progress.total}",
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = c.label2
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = if (isComplete) Icons.Outlined.Check else Icons.Outlined.ChevronRight,
            contentDescription = if (isComplete) "Completed" else "Open ${item.chapter.name}",
            tint = if (isComplete) c.accentText else c.label2,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Expandable chapter checklist screen matching Screenshot 4 (`1798651720909_5d2e0233.jpg`).
 */
@Composable
internal fun ChapterChecklistSection(
    chapters: List<ChapterWithProgress>,
    expandedChapterId: String,
    onSelectChapter: (String) -> Unit,
    onToggleCheckpoint: (String, Boolean) -> Unit,
    onAddCheckpointClick: (StudyChapter) -> Unit,
    onRenameCheckpointClick: (StudyCheckpoint) -> Unit,
    onDeleteCheckpointClick: (StudyCheckpoint) -> Unit,
    onArchiveChapterClick: (StudyChapter) -> Unit,
    bottomInsetPadding: Dp,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    val isDark = HarborSteelTheme.isDark

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 24.dp + bottomInsetPadding
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(chapters, key = { it.chapter.id }) { item ->
            val isExpanded = item.chapter.id == expandedChapterId
            val badgeText = item.chapter.chapterNumber.toString().padStart(2, '0')

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isDark) Color(0xFF0E1826) else c.surface,
                border = BorderStroke(1.dp, if (isDark) Color(0x3D6A95C7) else c.separator),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chapter_card_${item.chapter.id}")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Chapter card header (expand/collapse)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clickable(role = Role.Button, onClick = { onSelectChapter(item.chapter.id) })
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isDark) Color(0xFF17273C) else c.accentSoft)
                                .border(
                                    width = 1.dp,
                                    color = if (isDark) Color(0xFF2D486A) else c.separator,
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = c.accentText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        if (isExpanded) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.chapter.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.label,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.progress.completed}/${item.progress.total}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = c.label2,
                                    modifier = Modifier.testTag("chapter_progress_count_${item.chapter.id}")
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = "Collapse chapter",
                                tint = c.label2
                            )
                        } else {
                            Text(
                                text = item.chapter.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = c.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            StudyProgressBar(
                                progress = item.progress.fraction,
                                height = 5.dp,
                                modifier = Modifier.width(56.dp),
                                fillColor = c.accentGraphic,
                                trackColor = if (isDark) Color(0xFF1D2A3D) else c.surface2
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${item.progress.completed}/${item.progress.total}",
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = c.label2
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Expand chapter",
                                tint = c.label2,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (isExpanded) {
                        HorizontalDivider(thickness = 1.dp, color = c.separator.copy(alpha = 0.7f))

                        if (item.checkpoints.isEmpty()) {
                            Text(
                                text = "No checkpoints yet. Add a custom checkpoint below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.label3,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        } else {
                            item.checkpoints.forEach { cp ->
                                CheckpointChecklistRow(
                                    checkpoint = cp,
                                    onToggle = { onToggleCheckpoint(cp.id, !cp.isCompleted) },
                                    onRename = { onRenameCheckpointClick(cp) },
                                    onDelete = { onDeleteCheckpointClick(cp) }
                                )
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = c.separator.copy(alpha = 0.55f),
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { onAddCheckpointClick(item.chapter) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chapter_add_checkpoint_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = c.accentText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Add custom checkpoint",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.accentText
                                )
                            }
                            TextButton(
                                onClick = { onArchiveChapterClick(item.chapter) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chapter_archive_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Archive,
                                    contentDescription = null,
                                    tint = c.label3,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Archive",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.label3
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckpointChecklistRow(
    checkpoint: StudyCheckpoint,
    onToggle: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val c = HarborSteelTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = if (checkpoint.isCompleted) {
                    "${checkpoint.title}, completed"
                } else {
                    "${checkpoint.title}, not completed"
                }
            }
            .padding(start = 4.dp, end = 2.dp)
            .testTag("checkpoint_row_${checkpoint.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checkpoint.isCompleted,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = c.accentGraphic,
                checkmarkColor = Color.White,
                uncheckedColor = c.borderCtrl
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("checkpoint_checkbox_${checkpoint.id}")
        )
        Text(
            text = checkpoint.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                fontWeight = if (checkpoint.isCompleted) FontWeight.Normal else FontWeight.Medium
            ),
            color = if (checkpoint.isCompleted) c.label2 else c.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
        )
        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.testTag("checkpoint_more_${checkpoint.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = "Manage ${checkpoint.title}",
                    tint = c.label3,
                    modifier = Modifier.size(19.dp)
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
                    text = { Text("Remove") },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}
