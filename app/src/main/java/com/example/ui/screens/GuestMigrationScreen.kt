package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountDataSummary
import com.example.data.model.MergeStrategy
import com.example.data.model.MigrationPhase
import com.example.data.model.MigrationUiState
import com.example.ui.components.EmberBrandMark
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular

@Composable
fun GuestMigrationScreen(
    state: MigrationUiState,
    onSelectStrategy: (MergeStrategy) -> Unit,
    onToggleIncludeJournal: (Boolean) -> Unit,
    onConfirmMigrate: () -> Unit,
    onCancelStayGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EmberBrandMark(size = 32.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Connect Google Account",
                        style = MaterialTheme.typography.titleLarge,
                        color = EmberColors.PrimaryText
                    )
                    if (state.targetEmail.isNotBlank()) {
                        Text(
                            text = state.targetEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.PrimaryBright
                        )
                    }
                }
            }

            when (state.phase) {
                MigrationPhase.DETECTING -> {
                    EmberCard(contentPadding = PaddingValues(24.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = EmberColors.SecondaryBlue)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = state.statusLabel.ifBlank { "Checking your Google account..." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmberColors.SecondaryText
                            )
                        }
                    }
                }

                MigrationPhase.UPLOADING,
                MigrationPhase.VERIFYING,
                MigrationPhase.FINALIZING -> {
                    val progress = if (state.totalItems > 0) {
                        (state.completedItems.toFloat() / state.totalItems.toFloat()).coerceIn(0f, 1f)
                    } else 0.1f

                    EmberCard(
                        containerColor = EmberColors.ElevatedCard,
                        borderColor = EmberColors.Primary.copy(alpha = 0.5f),
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.CloudUpload,
                                contentDescription = null,
                                tint = EmberColors.PrimaryBright
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = when (state.phase) {
                                    MigrationPhase.VERIFYING -> "Verifying Cloud Backup"
                                    MigrationPhase.FINALIZING -> "Finalizing Sync"
                                    else -> "Migrating Local Data"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.PrimaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            color = EmberColors.SecondaryBlue,
                            trackColor = EmberColors.ElevatedCard,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${state.statusLabel} (${state.completedItems}/${state.totalItems})",
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = EmberColors.SecondaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Local guest records remain untouched until cloud read-back verification completes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.MutedText
                        )
                    }
                }

                MigrationPhase.AWAITING_DECISION,
                MigrationPhase.FAILED -> {
                    if (state.phase == MigrationPhase.FAILED && !state.errorMessage.isNullOrBlank()) {
                        EmberCard(
                            containerColor = EmberColors.CoralContainer,
                            borderColor = EmberColors.DangerCoral.copy(alpha = 0.55f),
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Outlined.ErrorOutline,
                                    contentDescription = null,
                                    tint = EmberColors.DangerCoral
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Sync Interrupted (Guest Data Intact)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = EmberColors.DangerText
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = state.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmberColors.PrimaryText
                                    )
                                }
                            }
                        }
                    }

                    // Summaries side-by-side / stacked
                    EmberCard(contentPadding = PaddingValues(16.dp)) {
                        Text(
                            text = "On This Device (Guest)",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmberColors.PrimaryBright
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        SummaryMetricsText(state.guestSummary)

                        if (state.cloudHasExistingData) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Existing Google Account Data",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.WarnText
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SummaryMetricsText(state.cloudSummary)
                        } else {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "This Google account has no existing WILLGUARD cloud data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SuccessTeal
                            )
                        }
                    }

                    // Strategy selection
                    EmberCard(contentPadding = PaddingValues(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Merge,
                                contentDescription = null,
                                tint = EmberColors.Primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (state.cloudHasExistingData) "Choose How to Combine Data" else "Migration Action",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.PrimaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        if (state.cloudHasExistingData) {
                            StrategyOptionRow(
                                title = "Merge Local & Cloud (Recommended)",
                                subtitle = "Keeps your highest streak, merges daily habits, and uploads unique guest records without duplicates.",
                                selected = state.selectedStrategy == MergeStrategy.MERGE_COMBINE,
                                tag = "migration_strategy_merge",
                                onClick = { onSelectStrategy(MergeStrategy.MERGE_COMBINE) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            StrategyOptionRow(
                                title = "Keep Existing Cloud Data Only",
                                subtitle = "Discards local guest staging after confirming cloud access; keeps your existing cloud profile.",
                                selected = state.selectedStrategy == MergeStrategy.KEEP_CLOUD_ONLY,
                                tag = "migration_strategy_keep_cloud",
                                onClick = { onSelectStrategy(MergeStrategy.KEEP_CLOUD_ONLY) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            StrategyOptionRow(
                                title = "Replace Cloud With Guest Progress",
                                subtitle = "Overwrites matching cloud profile and records using your current device data.",
                                selected = state.selectedStrategy == MergeStrategy.REPLACE_CLOUD_WITH_GUEST,
                                tag = "migration_strategy_replace_cloud",
                                onClick = { onSelectStrategy(MergeStrategy.REPLACE_CLOUD_WITH_GUEST) }
                            )
                        } else {
                            StrategyOptionRow(
                                title = "Upload Guest Data to Google Account",
                                subtitle = "Preserves original timestamps and record IDs and verifies upload before cleaning staging.",
                                selected = state.selectedStrategy == MergeStrategy.UPLOAD_GUEST,
                                tag = "migration_strategy_upload_guest",
                                onClick = { onSelectStrategy(MergeStrategy.UPLOAD_GUEST) }
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            StrategyOptionRow(
                                title = "Start Fresh With Google Account",
                                subtitle = "Leaves guest progress unused and sets up a fresh profile under this Google account.",
                                selected = state.selectedStrategy == MergeStrategy.KEEP_CLOUD_ONLY,
                                tag = "migration_strategy_keep_cloud",
                                onClick = { onSelectStrategy(MergeStrategy.KEEP_CLOUD_ONLY) }
                            )
                        }
                    }

                    // Explicit privacy consent for private journal entries
                    if (state.guestSummary.journalCount > 0 && state.selectedStrategy != MergeStrategy.KEEP_CLOUD_ONLY) {
                        EmberCard(
                            containerColor = EmberColors.ElevatedCard,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = state.includePrivateJournal,
                                    onCheckedChange = onToggleIncludeJournal,
                                    modifier = Modifier.testTag("migration_include_journal_checkbox"),
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = EmberColors.Primary,
                                        uncheckedColor = EmberColors.MutedText
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = EmberColors.PrimaryBright,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Also sync ${state.guestSummary.journalCount} private journal item(s) to cloud",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = EmberColors.PrimaryText
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Leave unchecked to keep your encrypted guest journal entries strictly on this device only.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmberColors.SecondaryText
                                    )
                                }
                            }
                        }
                    }

                    EmberPrimaryButton(
                        text = if (state.phase == MigrationPhase.FAILED) "Retry Migration" else "Confirm & Sync Safely",
                        onClick = onConfirmMigrate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("migration_confirm_button")
                    )
                    EmberSecondaryButton(
                        text = "Cancel & Stay in Guest Mode",
                        onClick = onCancelStayGuest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("migration_cancel_button")
                    )
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun SummaryMetricsText(summary: AccountDataSummary) {
    val details = buildList {
        add("${summary.habitDaysCount} habit day(s)")
        add("${summary.journalCount} journal/note item(s)")
        add("${summary.supportSessionsCount} support session(s)")
        add("${summary.streakRunsCount} streak run(s)")
        if (summary.challengesCount > 0) add("${summary.challengesCount} challenge(s)")
    }.joinToString(" • ")

    Text(
        text = details,
        style = MaterialTheme.typography.bodySmall.tabular(),
        color = EmberColors.SecondaryText
    )
}

@Composable
private fun StrategyOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) EmberColors.PrimaryContainer else EmberColors.SecondaryBackground,
        border = BorderStroke(1.dp, if (selected) EmberColors.PrimaryBright else EmberColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = EmberColors.PrimaryBright,
                    unselectedColor = EmberColors.MutedText
                )
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
        }
    }
}
