package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupPasswordValidator
import com.example.data.backup.BackupPreviewSummary
import com.example.data.backup.LastBackupInfo
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.BackupDialogState
import java.text.DateFormat
import java.util.Date

@Composable
fun DataAndPrivacyCard(
    lastBackupInfo: LastBackupInfo?,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onRequestDeleteAllData: () -> Unit,
    modifier: Modifier = Modifier
) {
    EmberCard(
        containerColor = EmberColors.ElevatedCard,
        borderColor = EmberColors.Primary.copy(alpha = 0.4f),
        contentPadding = PaddingValues(16.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = EmberColors.PrimaryBright,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Data & Privacy",
                style = MaterialTheme.typography.titleMedium,
                color = EmberColors.PrimaryText
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "All personal records stay exclusively on this device with no account, cloud sync, analytics, or crash reporting. Sensitive journal entries, reflections, and support notes are encrypted with an Android Keystore key.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )

        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = EmberColors.SecondaryBackground,
            border = BorderStroke(1.dp, EmberColors.Border),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_privacy_disclosures")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DisclosureLine(
                    title = "What leaves this device",
                    body = "Nothing leaves automatically. Only if you manually start the optional Local DNS Shield VPN are DNS domain queries forwarded to your chosen upstream DNS resolver. Manual backups go only where you save them via Android's file picker."
                )
                DisclosureLine(
                    title = "Manual encrypted backups",
                    body = "Android cloud backup and device-to-device transfer are disabled. Use Export Backup to create an offline .wgb file encrypted with a separate password (PBKDF2 + AES-256-GCM). Forgotten passwords cannot be recovered."
                )
                DisclosureLine(
                    title = "Excluded from backups",
                    body = "Your 4-digit app PIN, hardware keystore keys, live OS permission states, device-specific disclosures, and legacy sync metadata."
                )
                DisclosureLine(
                    title = "How to restore",
                    body = "Tap Restore Backup, pick a .wgb file, enter its password, review the summary, and confirm to replace local data in one step."
                )
                DisclosureLine(
                    title = "Uninstall & Delete All Local Data",
                    body = "Uninstalling removes all local records and keystore keys unless you exported a backup first. Delete All Local Data stops background checks and the DNS VPN (if running), clears records, PIN, notifications, and backup history, and resets to first-run setup."
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = EmberColors.SecondaryBackground,
            border = BorderStroke(1.dp, EmberColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    text = "LAST ENCRYPTED BACKUP",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.MutedText
                )
                Spacer(modifier = Modifier.height(3.dp))
                if (lastBackupInfo != null) {
                    Text(
                        text = formatBackupTimestamp(lastBackupInfo.createdAtMs),
                        style = MaterialTheme.typography.bodyMedium.tabular(),
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = "${lastBackupInfo.fileName} • ${lastBackupInfo.totalRecords} records • v${lastBackupInfo.formatVersion}",
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = EmberColors.SecondaryText
                    )
                } else {
                    Text(
                        text = "No backup exported yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmberColors.SecondaryText
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        EmberPrimaryButton(
            text = "Export Backup",
            leadingIcon = Icons.Outlined.Backup,
            onClick = onExportBackup,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_export_backup")
        )
        Spacer(modifier = Modifier.height(10.dp))
        EmberSecondaryButton(
            text = "Restore Backup",
            onClick = onRestoreBackup,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_restore_backup")
        )
        Spacer(modifier = Modifier.height(10.dp))
        EmberSecondaryButton(
            text = "Delete All Local Data",
            borderColor = EmberColors.DangerCoral.copy(alpha = 0.55f),
            contentColor = EmberColors.DangerCoral,
            onClick = onRequestDeleteAllData,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_delete_local_data")
        )
    }
}

@Composable
private fun DisclosureLine(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = EmberColors.PrimaryText
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
    }
}

@Composable
fun BackupDialogsHost(
    state: BackupDialogState,
    onDismiss: () -> Unit,
    onExportPasswordConfirmed: (String) -> Unit,
    onUnlockBackup: (BackupDialogState.RestorePasswordPrompt, String) -> Unit,
    onConfirmRestore: (BackupDialogState.RestorePreviewConfirm) -> Unit
) {
    when (state) {
        BackupDialogState.Idle -> Unit

        BackupDialogState.ExportPasswordPrompt -> {
            ExportBackupPasswordDialog(
                onDismiss = onDismiss,
                onConfirm = onExportPasswordConfirmed
            )
        }

        BackupDialogState.Exporting -> {
            BackupProgressDialog(
                title = "Encrypting Backup",
                message = "Deriving key and sealing your local data with AES-256-GCM..."
            )
        }

        is BackupDialogState.ExportSuccess -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = EmberColors.Card,
                titleContentColor = EmberColors.PrimaryText,
                textContentColor = EmberColors.SecondaryText,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = EmberColors.SuccessTeal,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = { Text("Backup Saved") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Your encrypted offline backup was saved successfully.",
                            color = EmberColors.PrimaryText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmberColors.SecondaryBackground,
                            border = BorderStroke(1.dp, EmberColors.Border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                InfoRow("File", state.fileName)
                                InfoRow("Created", formatBackupTimestamp(state.result.createdAtMs))
                                InfoRow("Size", formatBytes(state.result.bytesWritten))
                                InfoRow("Records", "${state.result.totalRecords}")
                                InfoRow("Format", "v${state.result.formatVersion} (Schema v${state.result.dbSchemaVersion})")
                            }
                        }
                        Text(
                            text = "Keep your backup password in a safe place. If it is lost, this backup cannot be decrypted.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.MutedText
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("backup_export_done_button")
                    ) {
                        Text("Done", color = EmberColors.PrimaryBright)
                    }
                }
            )
        }

        BackupDialogState.InspectingFile -> {
            BackupProgressDialog(
                title = "Checking Backup File",
                message = "Verifying format and schema compatibility..."
            )
        }

        is BackupDialogState.RestorePasswordPrompt -> {
            RestoreBackupPasswordDialog(
                state = state,
                onDismiss = onDismiss,
                onUnlock = { password -> onUnlockBackup(state, password) }
            )
        }

        BackupDialogState.DecryptingBackup -> {
            BackupProgressDialog(
                title = "Verifying & Decrypting",
                message = "Checking integrity and validating backup contents before touching local data..."
            )
        }

        is BackupDialogState.RestorePreviewConfirm -> {
            RestorePreviewConfirmDialog(
                fileName = state.fileName,
                summary = state.validated.summary,
                onDismiss = onDismiss,
                onConfirm = { onConfirmRestore(state) }
            )
        }

        BackupDialogState.Restoring -> {
            BackupProgressDialog(
                title = "Restoring Data",
                message = "Applying validated records atomically and re-encrypting private entries on this device..."
            )
        }

        is BackupDialogState.RestoreSuccess -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = EmberColors.Card,
                titleContentColor = EmberColors.PrimaryText,
                textContentColor = EmberColors.SecondaryText,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = EmberColors.SuccessTeal,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = { Text("Restore Complete") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${state.result.restoredRecords} records restored from ${state.fileName}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = EmberColors.PrimaryText
                        )
                        if (state.result.pinExcludedNotice) {
                            Text(
                                text = "For security, your 4-digit app PIN is never included in backups. Set a new PIN in Protect if you want settings lock enabled.",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                        Text(
                            text = "Re-confirm device permissions (Private DNS, VPN, or Accessibility) in Protect if you use those safeguards on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.MutedText
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("backup_restore_done_button")
                    ) {
                        Text("Done", color = EmberColors.PrimaryBright)
                    }
                }
            )
        }

        is BackupDialogState.ErrorNotice -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = EmberColors.Card,
                titleContentColor = EmberColors.PrimaryText,
                textContentColor = EmberColors.SecondaryText,
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = EmberColors.DangerCoral,
                        modifier = Modifier.size(28.dp)
                    )
                },
                title = { Text(state.title) },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = onDismiss) {
                        Text("OK", color = EmberColors.PrimaryBright)
                    }
                }
            )
        }
    }
}

@Composable
private fun ExportBackupPasswordDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val pinLikeWarning = BackupPasswordValidator.looksLikeFourDigitPin(password)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Backup,
                contentDescription = null,
                tint = EmberColors.PrimaryBright,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Create Encrypted Backup") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Includes: profile, streaks, habit history, milestones, journal/notes/tasks/schedule, study mode subjects/syllabus/sessions, urge support sessions, challenges, voluntary commitment, DNS/keyword rules, and accountability settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Text(
                    text = "Excluded for security: your 4-digit app PIN, OS permissions, and hardware keystore keys.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmberColors.DangerCoral.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, EmberColors.DangerCoral.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = EmberColors.DangerCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Use a strong password separate from your app PIN. If you forget it, this backup cannot be recovered.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.PrimaryText
                        )
                    }
                }

                Text(
                    text = "Backup password (8+ characters)",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.SecondaryText
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        error = null
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = EmberColors.SecondaryText
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_export_password_input")
                )

                Text(
                    text = "Confirm backup password",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.SecondaryText
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = it
                        error = null
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_export_confirm_input")
                )

                if (pinLikeWarning) {
                    Text(
                        text = "Do not use a 4-digit PIN as your backup password.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerCoral
                    )
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerText
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val validation = BackupPasswordValidator.validateForExport(password, confirm)
                    if (validation != null) {
                        error = validation
                    } else {
                        val chosen = password
                        password = ""
                        confirm = ""
                        onConfirm(chosen)
                    }
                },
                modifier = Modifier.testTag("backup_export_continue_button")
            ) {
                Text("Choose Location", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
private fun RestoreBackupPasswordDialog(
    state: BackupDialogState.RestorePasswordPrompt,
    onDismiss: () -> Unit,
    onUnlock: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var localError by remember(state.errorMessage) { mutableStateOf(state.errorMessage) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Restore,
                contentDescription = null,
                tint = EmberColors.PrimaryBright,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Decrypt Backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InfoRow("File", state.fileName)
                        InfoRow("Created", formatBackupTimestamp(state.header.createdAtMs))
                        InfoRow("Format", "v${state.header.formatVersion} • Schema v${state.header.dbSchemaVersion}")
                    }
                }
                Text(
                    text = "Backup password",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.SecondaryText
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localError = null
                    },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = EmberColors.SecondaryText
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_restore_password_input")
                )
                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerText
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = BackupPasswordValidator.validateForRestore(password)
                    if (err != null) {
                        localError = err
                    } else {
                        val candidate = password
                        password = ""
                        onUnlock(candidate)
                    }
                },
                modifier = Modifier.testTag("backup_restore_unlock_button")
            ) {
                Text("Unlock & Preview", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
private fun RestorePreviewConfirmDialog(
    fileName: String,
    summary: BackupPreviewSummary,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Confirm Restore") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Backup verified successfully. Review its contents before replacing local data on this device:",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InfoRow("File", fileName)
                        InfoRow("Created", formatBackupTimestamp(summary.createdAtMs))
                        if (summary.displayName.isNotBlank()) {
                            InfoRow("Profile", summary.displayName)
                        }
                        InfoRow("Habit days", "${summary.habitDayCount}")
                        InfoRow("Streak history", "${summary.streakRunCount}")
                        InfoRow(
                            "Journal / Notes / Tasks",
                            "${summary.journalEntryCount} / ${summary.noteCount} / ${summary.taskCount + summary.scheduleCount}"
                        )
                        InfoRow("Support sessions", "${summary.supportSessionCount}")
                        InfoRow("Challenges", "${summary.challengeCount}")
                        InfoRow("DNS / Keyword rules", "${summary.dnsRuleCount} / ${summary.keywordRuleCount}")
                        InfoRow("Time-delay requests", "${summary.timeDelayRequestCount}")
                        InfoRow(
                            "Study subjects / chapters",
                            "${summary.studySubjectCount} / ${summary.studyChapterCount}"
                        )
                        InfoRow("Study sessions", "${summary.studySessionCount}")
                        InfoRow("Total records", "${summary.totalRecords}")
                    }
                }
                if (summary.pinExcluded) {
                    Text(
                        text = "Your 4-digit app PIN is excluded from backups. You will need to set a new PIN in Protect after restoring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
                Text(
                    text = "Restoring replaces current local WILLGUARD records on this device inside one atomic transaction.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.DangerCoral
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.testTag("backup_restore_confirm_button")
            ) {
                Text("Restore & Replace", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun DeleteAllLocalDataDialog(
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DeleteForever,
                contentDescription = null,
                tint = EmberColors.DangerCoral,
                modifier = Modifier.size(28.dp)
            )
        },
        title = { Text("Delete All Local Data?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This permanently removes all WILLGUARD data stored on this device and returns the app to its clean initial state:",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "• Profile, streaks, milestones, and habit history\n• Journal entries, notes, tasks, and schedule items\n• Study Mode subjects, papers, chapters, checkpoints, sessions, and goals\n• Urge support sessions and personal challenges\n• Voluntary commitment, DNS/keyword rules, and accountability settings\n• Local app PIN and backup history metadata",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Text(
                    text = "Active background checks and the local DNS VPN (if running) will be stopped. This cannot be undone unless you have an encrypted backup file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.DangerCoral
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDelete,
                modifier = Modifier.testTag("confirm_delete_all_local_data")
            ) {
                Text("Delete Everything", color = EmberColors.DangerText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
private fun BackupProgressDialog(
    title: String,
    message: String
) {
    AlertDialog(
        onDismissRequest = {},
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text(title) },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    color = EmberColors.PrimaryBright,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.MutedText
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = EmberColors.PrimaryText
        )
    }
}

private fun formatBackupTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown date"
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMs))
    }.getOrDefault("Saved")
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}
