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
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberEmptyState
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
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
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // 4-Section Selector: Journal, Notes, Tasks, Schedule
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                JournalSection.entries.forEach { section ->
                    val selected = section == activeSection
                    Surface(
                        onClick = { activeSection = section },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) EmberColors.PrimaryContainer else EmberColors.Card,
                        border = BorderStroke(
                            1.dp,
                            if (selected) EmberColors.PrimaryBright else EmberColors.Border
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("journal_section_${section.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = section.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) EmberColors.PrimaryBright else EmberColors.SecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ${activeSection.label.lowercase()}...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = EmberColors.MutedText
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = EmberColors.MutedText
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = EmberColors.Card,
                    unfocusedContainerColor = EmberColors.Card,
                    focusedBorderColor = EmberColors.Primary,
                    unfocusedBorderColor = EmberColors.Border,
                    focusedTextColor = EmberColors.PrimaryText,
                    unfocusedTextColor = EmberColors.PrimaryText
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
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filteredEntries, key = { it.id.ifBlank { it.hashCode().toString() } }) { entry ->
                        val timestampText = entry.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Saved on device"
                        JournalEntryCard(
                            entry = entry,
                            isLocalOnly = data.isGuest || entry.id in data.localOnlyJournalIds,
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
            containerColor = EmberColors.Primary,
            contentColor = EmberColors.OnPrimaryDark,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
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
            containerColor = EmberColors.Card,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("Delete entry?") },
            text = {
                Text(
                    text = "\"$label\" will be removed from this device${if (data.isGuest || entryToDelete.id in data.localOnlyJournalIds) "." else " and synced cloud storage."}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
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
                    Text("Delete", color = EmberColors.DangerCoral)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteEntry = null },
                    modifier = Modifier.testTag("journal_delete_cancel")
                ) {
                    Text("Cancel", color = EmberColors.SecondaryText)
                }
            }
        )
    }
}

@Composable
private fun JournalEntryCard(
    entry: JournalEntry,
    isLocalOnly: Boolean,
    formattedTimestamp: String,
    onClick: () -> Unit,
    onToggleTask: () -> Unit,
    onDelete: () -> Unit
) {
    EmberCard(
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.testTag("journal_card_${entry.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            if (entry.sectionEnum == JournalSection.TASK) {
                IconButton(
                    onClick = onToggleTask,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (entry.taskCompleted) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                        contentDescription = if (entry.taskCompleted) "Task completed" else "Complete task",
                        tint = if (entry.taskCompleted) EmberColors.SuccessTeal else EmberColors.Primary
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
                        text = if (isLocalOnly) "$formattedTimestamp • Device only" else formattedTimestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.MutedText
                    )
                    if (entry.mood.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = EmberColors.ElevatedCard,
                            border = BorderStroke(1.dp, EmberColors.Border)
                        ) {
                            Text(
                                text = entry.mood,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmberColors.PrimaryBright,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (entry.title.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (entry.sectionEnum == JournalSection.TASK && entry.taskCompleted) {
                                TextDecoration.LineThrough
                            } else TextDecoration.None
                        ),
                        color = if (entry.sectionEnum == JournalSection.TASK && entry.taskCompleted) {
                            EmberColors.MutedText
                        } else EmberColors.PrimaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (entry.body.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmberColors.SecondaryText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            tint = EmberColors.Primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = listOf(entry.scheduledDateKey, entry.dueTimeLabel)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.PrimaryBright
                        )
                        if (entry.reminderMinutesBefore > 0L) {
                            Icon(
                                imageVector = Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = EmberColors.MilestoneAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "${entry.reminderMinutesBefore}m prior",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmberColors.MilestoneAmber
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete entry",
                    tint = EmberColors.MutedText,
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
    ) -> Unit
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

    val moods = listOf("Steady", "Calm", "Focused", "Restless", "Tired", "Grateful")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existingEntry == null) "New ${section.label}" else "Edit ${section.label}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = EmberColors.PrimaryText
                )
                IconButton(onClick = requestClose, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close editor",
                        tint = EmberColors.SecondaryText
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                JournalSection.entries.forEach { s ->
                    FilterChip(
                        selected = s == section,
                        onClick = { section = s },
                        label = { Text(s.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmberColors.PrimaryContainer,
                            selectedLabelColor = EmberColors.PrimaryBright,
                            containerColor = EmberColors.Card,
                            labelColor = EmberColors.SecondaryText
                        )
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 140) title = it },
                label = { Text("Title") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmberColors.Primary,
                    unfocusedBorderColor = EmberColors.Border,
                    focusedTextColor = EmberColors.PrimaryText,
                    unfocusedTextColor = EmberColors.PrimaryText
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
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = EmberColors.Primary,
                    unfocusedBorderColor = EmberColors.Border,
                    focusedTextColor = EmberColors.PrimaryText,
                    unfocusedTextColor = EmberColors.PrimaryText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_editor_body")
            )

            if (section == JournalSection.JOURNAL || section == JournalSection.NOTE) {
                Text(
                    text = "Mood Indicator (Optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmberColors.SecondaryText
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    moods.forEach { m ->
                        val selected = mood == m
                        FilterChip(
                            selected = selected,
                            onClick = { mood = if (selected) "" else m },
                            label = { Text(m) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmberColors.TealContainer,
                                selectedLabelColor = EmberColors.SuccessTeal,
                                containerColor = EmberColors.Card,
                                labelColor = EmberColors.SecondaryText
                            )
                        )
                    }
                }
            }

            if (section == JournalSection.SCHEDULE || section == JournalSection.TASK) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = scheduledDateKey,
                        onValueChange = { if (it.length <= 16) scheduledDateKey = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmberColors.Primary,
                            unfocusedBorderColor = EmberColors.Border,
                            focusedTextColor = EmberColors.PrimaryText,
                            unfocusedTextColor = EmberColors.PrimaryText
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueTimeLabel,
                        onValueChange = { if (it.length <= 64) dueTimeLabel = it },
                        label = { Text("Time (e.g. 21:30)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmberColors.Primary,
                            unfocusedBorderColor = EmberColors.Border,
                            focusedTextColor = EmberColors.PrimaryText,
                            unfocusedTextColor = EmberColors.PrimaryText
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (section == JournalSection.SCHEDULE) {
                    Text(
                        text = "Reminder Lead Time",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmberColors.SecondaryText
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0L to "At time", 15L to "15m before", 30L to "30m before").forEach { (mins, label) ->
                            FilterChip(
                                selected = reminderMinutes == mins,
                                onClick = { reminderMinutes = mins },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmberColors.AmberContainer,
                                    selectedLabelColor = EmberColors.MilestoneAmber,
                                    containerColor = EmberColors.Card,
                                    labelColor = EmberColors.SecondaryText
                                )
                            )
                        }
                    }
                }
            }

            if (title.isBlank() && body.isBlank()) {
                Text(
                    text = "Add a title or note before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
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
                    text = "Save",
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
            containerColor = EmberColors.Card,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("Discard unsaved changes?") },
            text = {
                Text(
                    text = "Your edits have not been saved yet. Keep editing or discard them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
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
                    Text("Discard", color = EmberColors.DangerCoral)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscardDialog = false },
                    modifier = Modifier.testTag("journal_discard_cancel")
                ) {
                    Text("Keep Editing", color = EmberColors.PrimaryBright)
                }
            }
        )
    }
}
