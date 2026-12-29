package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.EventNote
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberEmptyState
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.HarborRadii
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun JournalScreen(
    data: EmberDashboardData,
    onSaveEntry: (
        existingId: String?,
        section: JournalSection,
        title: String,
        body: String,
        mood: String,
        scheduledDateKey: String,
        dueTimeLabel: String,
        reminderMinutesBefore: Long,
        onSaved: () -> Unit
    ) -> Unit,
    onToggleTask: (entryId: String, completed: Boolean) -> Unit,
    onDeleteEntry: (entryId: String) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
    drawStandaloneBackground: Boolean = true,
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(JournalSection.JOURNAL) }
    var searchQuery by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<JournalEntry?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<JournalEntry?>(null) }

    val filteredEntries = remember(data.journalEntries, activeSection, searchQuery) {
        data.journalEntries.filter { entry ->
            entry.sectionEnum == activeSection &&
                (searchQuery.isBlank() ||
                    entry.title.contains(searchQuery, ignoreCase = true) ||
                    entry.body.contains(searchQuery, ignoreCase = true) ||
                    entry.mood.contains(searchQuery, ignoreCase = true))
        }
    }

    if (showEditor) {
        JournalEditorScreen(
            initialSection = editingEntry?.sectionEnum ?: activeSection,
            existingEntry = editingEntry,
            bottomContentPadding = bottomContentPadding,
            onDismiss = {
                showEditor = false
                editingEntry = null
            },
            onSave = { section, title, body, mood, dateKey, timeLabel, reminderMin ->
                onSaveEntry(
                    editingEntry?.id,
                    section,
                    title,
                    body,
                    mood,
                    dateKey,
                    timeLabel,
                    reminderMin
                ) {
                    showEditor = false
                    editingEntry = null
                }
            }
        )
        return
    }

    val c = HarborSteelTheme.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (drawStandaloneBackground) Modifier.background(c.bg) else Modifier),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp)
        ) {
            // 4-Section Selector: Journal, Notes, Tasks, Schedule
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JournalSection.entries.forEach { section ->
                    val selected = section == activeSection
                    Surface(
                        onClick = { activeSection = section },
                        shape = RoundedCornerShape(HarborRadii.Button),
                        color = if (selected) c.accentSoft else c.surface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) c.accentGraphic else c.separator
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("journal_section_${section.name.lowercase()}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = section.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                color = if (selected) c.accentText else c.label2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ${activeSection.label.lowercase()}...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = c.label3
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = c.label3
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(HarborRadii.Input),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceReflect,
                    unfocusedContainerColor = c.surfaceReflect,
                    focusedBorderColor = c.focusRing,
                    unfocusedBorderColor = c.borderCtrl,
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_search_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (filteredEntries.isEmpty()) {
                if (searchQuery.isNotBlank()) {
                    EmberEmptyState(
                        icon = Icons.Outlined.Search,
                        title = "No matching entries",
                        subtitle = "No ${activeSection.label.lowercase()} matched \"$searchQuery\".",
                        actionLabel = "Clear Search",
                        onAction = { searchQuery = "" }
                    )
                } else {
                    val emptyTitle = when (activeSection) {
                        JournalSection.JOURNAL -> "Your private journal is clear"
                        JournalSection.NOTE -> "No quick notes yet"
                        JournalSection.TASK -> "No tasks on your list"
                        JournalSection.SCHEDULE -> "No scheduled anchors yet"
                    }
                    val emptySub = when (activeSection) {
                        JournalSection.JOURNAL -> "Record daily reflections, triggers, or moments of steadiness."
                        JournalSection.NOTE -> "Jot down insights, reading takeaways, or personal reminders."
                        JournalSection.TASK -> "Create actionable daily commitments and check them off."
                        JournalSection.SCHEDULE -> "Plan evening routines, workouts, or calm transition reminders."
                    }
                    EmberEmptyState(
                        icon = Icons.Outlined.Book,
                        title = emptyTitle,
                        subtitle = emptySub,
                        actionLabel = "Create ${activeSection.label.dropLastWhile { it == 's' }}",
                        onAction = {
                            editingEntry = null
                            showEditor = true
                        }
                    )
                }
            } else {
                val dateFmt = remember { SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = bottomContentPadding + 76.dp)
                ) {
                    items(filteredEntries, key = { it.id.ifBlank { it.hashCode().toString() } }) { entry ->
                        val timestampText = entry.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Saved on device"
                        JournalEntryCard(
                            entry = entry,
                            formattedTimestamp = timestampText,
                            onClick = {
                                editingEntry = entry
                                showEditor = true
                            },
                            onToggleTask = { onToggleTask(entry.id, !entry.taskCompleted) },
                            onDelete = { pendingDeleteEntry = entry }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingEntry = null
                showEditor = true
            },
            containerColor = c.accent,
            contentColor = c.accentOn,
            shape = RoundedCornerShape(HarborRadii.Button),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomContentPadding)
                .testTag("journal_fab_create")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "New ${activeSection.label}"
            )
        }
    }

    val entryToDelete = pendingDeleteEntry
    if (entryToDelete != null) {
        val label = entryToDelete.title.ifBlank { entryToDelete.sectionEnum.label }
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            containerColor = c.surface,
            titleContentColor = c.label,
            textContentColor = c.label2,
            title = { Text("Delete entry?") },
            text = {
                Text(
                    text = "\"$label\" will be permanently removed from this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.label2
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = entryToDelete.id
                        pendingDeleteEntry = null
                        onDeleteEntry(id)
                    },
                    modifier = Modifier.testTag("journal_delete_confirm")
                ) {
                    Text("Delete entry", color = c.dangerText)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteEntry = null },
                    modifier = Modifier.testTag("journal_delete_cancel")
                ) {
                    Text("Cancel", color = c.label2)
                }
            }
        )
    }
}

@Composable
private fun JournalEntryCard(
    entry: JournalEntry,
    formattedTimestamp: String,
    onClick: () -> Unit,
    onToggleTask: () -> Unit,
    onDelete: () -> Unit
) {
    val c = HarborSteelTheme.colors
    EmberCard(
        containerColor = c.surfaceReflect,
        borderColor = c.separator,
        cornerRadius = HarborRadii.Surface,
        onClick = onClick,
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("journal_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            if (entry.sectionEnum == JournalSection.TASK) {
                IconButton(onClick = onToggleTask) {
                    Icon(
                        imageVector = if (entry.taskCompleted) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        contentDescription = if (entry.taskCompleted) "Task completed" else "Complete task",
                        tint = if (entry.taskCompleted) c.accentGraphic else c.borderCtrl
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formattedTimestamp,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = c.label3
                    )
                    if (entry.mood.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(HarborRadii.Chip),
                            color = c.accentSoft,
                            border = BorderStroke(1.dp, c.separator)
                        ) {
                            Text(
                                text = entry.mood,
                                style = MaterialTheme.typography.labelSmall,
                                color = c.accentText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (entry.isDecryptionError) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Encrypted record could not be unlocked on this device. Original data has been preserved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.warnText
                    )
                } else {
                    if (entry.title.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDecoration = if (entry.sectionEnum == JournalSection.TASK && entry.taskCompleted) {
                                    TextDecoration.LineThrough
                                } else TextDecoration.None
                            ),
                            color = if (entry.sectionEnum == JournalSection.TASK && entry.taskCompleted) {
                                c.label3
                            } else c.label,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (entry.body.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.label2,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (entry.sectionEnum == JournalSection.SCHEDULE &&
                    (entry.scheduledDateKey.isNotBlank() || entry.dueTimeLabel.isNotBlank())
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.EventNote,
                            contentDescription = null,
                            tint = c.accentGraphic,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = listOf(entry.scheduledDateKey, entry.dueTimeLabel)
                                .filter { it.isNotBlank() }
                                .joinToString(", "),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = c.accentText
                        )
                        if (entry.dueTimeLabel.isNotBlank() && entry.reminderMinutesBefore >= 0L) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = c.warn,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (entry.reminderMinutesBefore == 0L) "At time" else "${entry.reminderMinutesBefore}m prior",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = c.warnText
                            )
                        }
                    }
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete entry",
                    tint = c.label3,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalEditorScreen(
    initialSection: JournalSection,
    existingEntry: JournalEntry?,
    onDismiss: () -> Unit,
    onSave: (
        section: JournalSection,
        title: String,
        body: String,
        mood: String,
        scheduledDateKey: String,
        dueTimeLabel: String,
        reminderMinutesBefore: Long
    ) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp
) {
    val initialTitle = remember(existingEntry?.id) { existingEntry?.title.orEmpty() }
    val initialBody = remember(existingEntry?.id) { existingEntry?.body.orEmpty() }
    val initialMood = remember(existingEntry?.id) { existingEntry?.mood.orEmpty() }
    val initialDateKey = remember(existingEntry?.id) {
        existingEntry?.scheduledDateKey?.ifBlank { EmberViewModel.todayDateKey() } ?: EmberViewModel.todayDateKey()
    }
    val initialTimeLabel = remember(existingEntry?.id) { existingEntry?.dueTimeLabel.orEmpty() }
    val initialReminderMinutes = remember(existingEntry?.id) { existingEntry?.reminderMinutesBefore ?: 15L }

    var section by remember { mutableStateOf(initialSection) }
    var title by remember { mutableStateOf(initialTitle) }
    var body by remember { mutableStateOf(initialBody) }
    var mood by remember { mutableStateOf(initialMood) }
    var scheduledDateKey by remember { mutableStateOf(initialDateKey) }
    var dueTimeLabel by remember { mutableStateOf(initialTimeLabel) }
    var reminderMinutes by remember { mutableLongStateOf(initialReminderMinutes) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val hasUnsavedChanges = section != initialSection ||
        title != initialTitle ||
        body != initialBody ||
        mood != initialMood ||
        scheduledDateKey != initialDateKey ||
        dueTimeLabel != initialTimeLabel ||
        reminderMinutes != initialReminderMinutes

    val requestClose = {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    BackHandler { requestClose() }

    val c = HarborSteelTheme.colors
    val moods = listOf("Steady", "Calm", "Focused", "Restless", "Tired", "Grateful")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = bottomContentPadding + 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingEntry == null) "New ${section.label}" else "Edit ${section.label}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.label
                )
                IconButton(onClick = requestClose) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close editor",
                        tint = c.label2
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JournalSection.entries.forEach { s ->
                    FilterChip(
                        selected = s == section,
                        onClick = { section = s },
                        shape = RoundedCornerShape(HarborRadii.Chip),
                        label = { Text(s.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.accentSoft,
                            selectedLabelColor = c.accentText,
                            containerColor = c.surface,
                            labelColor = c.label2
                        )
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 140) title = it },
                label = { Text("Title") },
                singleLine = true,
                shape = RoundedCornerShape(HarborRadii.Input),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceReflect,
                    unfocusedContainerColor = c.surfaceReflect,
                    focusedBorderColor = c.focusRing,
                    unfocusedBorderColor = c.borderCtrl,
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_editor_title")
            )

            OutlinedTextField(
                value = body,
                onValueChange = { if (it.length <= 4000) body = it },
                label = { Text(if (section == JournalSection.TASK) "Details or steps" else "Write privately...") },
                minLines = 5,
                shape = RoundedCornerShape(HarborRadii.Input),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = c.surfaceReflect,
                    unfocusedContainerColor = c.surfaceReflect,
                    focusedBorderColor = c.focusRing,
                    unfocusedBorderColor = c.borderCtrl,
                    focusedTextColor = c.label,
                    unfocusedTextColor = c.label
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_editor_body")
            )

            if (section == JournalSection.JOURNAL || section == JournalSection.NOTE) {
                Text(
                    text = "Mood Indicator (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.label2
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    moods.forEach { m ->
                        val selected = mood == m
                        FilterChip(
                            selected = selected,
                            onClick = { mood = if (selected) "" else m },
                            shape = RoundedCornerShape(HarborRadii.Chip),
                            label = { Text(m) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accentText,
                                containerColor = c.surface,
                                labelColor = c.label2
                            )
                        )
                    }
                }
            }

            if (section == JournalSection.SCHEDULE || section == JournalSection.TASK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = scheduledDateKey,
                        onValueChange = { if (it.length <= 16) scheduledDateKey = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(HarborRadii.Input),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = c.surfaceReflect,
                            unfocusedContainerColor = c.surfaceReflect,
                            focusedBorderColor = c.focusRing,
                            unfocusedBorderColor = c.borderCtrl,
                            focusedTextColor = c.label,
                            unfocusedTextColor = c.label
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueTimeLabel,
                        onValueChange = { if (it.length <= 64) dueTimeLabel = it },
                        label = { Text("Time (e.g. 21:30)") },
                        singleLine = true,
                        shape = RoundedCornerShape(HarborRadii.Input),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = c.surfaceReflect,
                            unfocusedContainerColor = c.surfaceReflect,
                            focusedBorderColor = c.focusRing,
                            unfocusedBorderColor = c.borderCtrl,
                            focusedTextColor = c.label,
                            unfocusedTextColor = c.label
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (section == JournalSection.SCHEDULE) {
                    Text(
                        text = "Reminder Lead Time",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.label2
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0L to "At time", 15L to "15m before", 30L to "30m before").forEach { (mins, label) ->
                            FilterChip(
                                selected = reminderMinutes == mins,
                                onClick = { reminderMinutes = mins },
                                shape = RoundedCornerShape(HarborRadii.Chip),
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = c.warnSoft,
                                    selectedLabelColor = c.warnText,
                                    containerColor = c.surface,
                                    labelColor = c.label2
                                )
                            )
                        }
                    }
                    Text(
                        text = "Best-effort local notification (may be delayed by battery saver or Doze). Enter a future date and time such as 21:30.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.label3
                    )
                }
            }

            if (title.isBlank() && body.isBlank()) {
                Text(
                    text = "Add a title or note before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.label3
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmberSecondaryButton(
                    text = "Cancel",
                    onClick = requestClose,
                    modifier = Modifier.weight(1f)
                )
                EmberPrimaryButton(
                    text = "Save entry",
                    enabled = title.isNotBlank() || body.isNotBlank(),
                    onClick = {
                        onSave(section, title, body, mood, scheduledDateKey, dueTimeLabel, reminderMinutes)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("journal_editor_save")
                )
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = c.surface,
            titleContentColor = c.label,
            textContentColor = c.label2,
            title = { Text("Discard unsaved changes?") },
            text = {
                Text(
                    text = "Your edits have not been saved yet. Keep editing or discard them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.label2
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    modifier = Modifier.testTag("journal_discard_confirm")
                ) {
                    Text("Discard changes", color = c.dangerText)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.testTag("journal_discard_cancel")
                ) {
                    Text("Keep editing", color = c.accentText)
                }
            }
        )
    }
}
