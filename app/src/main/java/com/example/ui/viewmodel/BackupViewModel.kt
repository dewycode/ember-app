package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupException
import com.example.data.backup.BackupExportResult
import com.example.data.backup.BackupHeader
import com.example.data.backup.BackupMetadataStore
import com.example.data.backup.BackupRestoreResult
import com.example.data.backup.LastBackupInfo
import com.example.data.backup.LocalBackupManager
import com.example.data.backup.ValidatedBackup
import com.example.data.local.GUEST_OWNER_KEY
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupDialogState {
    data object Idle : BackupDialogState
    data object ExportPasswordPrompt : BackupDialogState
    data object Exporting : BackupDialogState
    data class ExportSuccess(
        val result: BackupExportResult,
        val fileName: String
    ) : BackupDialogState

    data object InspectingFile : BackupDialogState
    data class RestorePasswordPrompt(
        val uri: Uri,
        val fileName: String,
        val header: BackupHeader,
        val errorMessage: String? = null
    ) : BackupDialogState

    data object DecryptingBackup : BackupDialogState
    data class RestorePreviewConfirm(
        val fileName: String,
        val validated: ValidatedBackup
    ) : BackupDialogState

    data object Restoring : BackupDialogState
    data class RestoreSuccess(
        val result: BackupRestoreResult,
        val fileName: String
    ) : BackupDialogState

    data class ErrorNotice(
        val title: String,
        val message: String
    ) : BackupDialogState
}

/**
 * Coordinates offline encrypted backup export, two-phase validated restore, and full local wipe.
 * Never persists or logs backup passwords, keys, or decrypted payloads.
 */
class BackupViewModel(
    private val backupManager: LocalBackupManager,
    private val metadataStore: BackupMetadataStore,
    private val ownerKey: String = GUEST_OWNER_KEY
) : ViewModel() {

    val lastBackupInfo: StateFlow<LastBackupInfo?> = metadataStore.lastBackupInfo
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = null
        )

    private val _dialogState = MutableStateFlow<BackupDialogState>(BackupDialogState.Idle)
    val dialogState: StateFlow<BackupDialogState> = _dialogState.asStateFlow()

    // Held only between password confirmation and SAF CreateDocument callback; cleared immediately.
    @Volatile
    private var pendingExportPassword: String? = null

    fun openExportPasswordDialog() {
        pendingExportPassword = null
        _dialogState.value = BackupDialogState.ExportPasswordPrompt
    }

    fun stageExportPassword(password: String) {
        pendingExportPassword = password
        _dialogState.value = BackupDialogState.Idle
    }

    fun clearPendingExportPassword() {
        pendingExportPassword = null
    }

    fun dismissDialog() {
        pendingExportPassword = null
        _dialogState.value = BackupDialogState.Idle
    }

    fun performExportToUri(
        context: Context,
        uri: Uri,
        appVersionName: String
    ) {
        val password = pendingExportPassword
        pendingExportPassword = null
        if (password.isNullOrEmpty()) {
            _dialogState.value = BackupDialogState.ErrorNotice(
                title = "Export Cancelled",
                message = "No backup password was provided. Please try again."
            )
            return
        }

        val appContext = context.applicationContext
        _dialogState.value = BackupDialogState.Exporting
        viewModelScope.launch {
            val fileName = resolveDisplayName(appContext, uri)
                ?: LocalBackupManager.suggestedFileName()
            val exportResult = withContext(Dispatchers.IO) {
                val stream = try {
                    appContext.contentResolver.openOutputStream(uri, "wt")
                } catch (_: Exception) {
                    null
                }
                if (stream == null) {
                    Result.failure(BackupException.CryptoUnavailable("Could not open selected destination file."))
                } else {
                    stream.use { out ->
                        backupManager.exportBackup(
                            outputStream = out,
                            password = password,
                            appVersionName = appVersionName,
                            ownerKey = ownerKey
                        )
                    }
                }
            }

            exportResult.fold(
                onSuccess = { info ->
                    metadataStore.recordBackupSuccess(
                        createdAtMs = info.createdAtMs,
                        fileName = fileName,
                        totalRecords = info.totalRecords,
                        formatVersion = info.formatVersion
                    )
                    _dialogState.value = BackupDialogState.ExportSuccess(
                        result = info,
                        fileName = fileName
                    )
                },
                onFailure = { error ->
                    _dialogState.value = BackupDialogState.ErrorNotice(
                        title = "Backup Export Failed",
                        message = error.localizedMessage ?: "Unable to create encrypted backup file."
                    )
                }
            )
        }
    }

    fun inspectSelectedBackupFile(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        _dialogState.value = BackupDialogState.InspectingFile
        viewModelScope.launch {
            val fileName = resolveDisplayName(appContext, uri) ?: "Selected backup"
            val headerResult = withContext(Dispatchers.IO) {
                val stream = try {
                    appContext.contentResolver.openInputStream(uri)
                } catch (_: Exception) {
                    null
                }
                if (stream == null) {
                    Result.failure(BackupException.CorruptedFile("Could not open the selected file."))
                } else {
                    stream.use { input ->
                        backupManager.inspectBackupHeader(input)
                    }
                }
            }

            headerResult.fold(
                onSuccess = { header ->
                    _dialogState.value = BackupDialogState.RestorePasswordPrompt(
                        uri = uri,
                        fileName = fileName,
                        header = header
                    )
                },
                onFailure = { error ->
                    _dialogState.value = BackupDialogState.ErrorNotice(
                        title = "Invalid Backup File",
                        message = error.localizedMessage
                            ?: "This file is not a supported WILLGUARD encrypted backup. Existing data was not changed."
                    )
                }
            )
        }
    }

    fun unlockAndValidateBackup(
        context: Context,
        uri: Uri,
        fileName: String,
        header: BackupHeader,
        password: String
    ) {
        val appContext = context.applicationContext
        _dialogState.value = BackupDialogState.DecryptingBackup
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val stream = try {
                    appContext.contentResolver.openInputStream(uri)
                } catch (_: Exception) {
                    null
                }
                if (stream == null) {
                    Result.failure(BackupException.CorruptedFile("Could not reopen the selected backup file."))
                } else {
                    stream.use { input ->
                        backupManager.inspectAndValidateBackup(input, password)
                    }
                }
            }

            result.fold(
                onSuccess = { validated ->
                    _dialogState.value = BackupDialogState.RestorePreviewConfirm(
                        fileName = fileName,
                        validated = validated
                    )
                },
                onFailure = { error ->
                    when (error) {
                        is BackupException.InvalidPassword -> {
                            _dialogState.value = BackupDialogState.RestorePasswordPrompt(
                                uri = uri,
                                fileName = fileName,
                                header = header,
                                errorMessage = error.message
                                    ?: "Incorrect password or corrupted file. Existing data was not changed."
                            )
                        }
                        else -> {
                            _dialogState.value = BackupDialogState.ErrorNotice(
                                title = "Restore Validation Failed",
                                message = (error.localizedMessage ?: "Backup could not be validated.") +
                                    " Your existing data was not changed."
                            )
                        }
                    }
                }
            )
        }
    }

    fun confirmAndRestore(
        validated: ValidatedBackup,
        fileName: String,
        onRestored: () -> Unit = {}
    ) {
        _dialogState.value = BackupDialogState.Restoring
        viewModelScope.launch {
            val result = backupManager.restoreValidatedBackup(validated, ownerKey = ownerKey)
            result.fold(
                onSuccess = { restoreResult ->
                    onRestored()
                    _dialogState.value = BackupDialogState.RestoreSuccess(
                        result = restoreResult,
                        fileName = fileName
                    )
                },
                onFailure = { error ->
                    _dialogState.value = BackupDialogState.ErrorNotice(
                        title = "Restore Failed",
                        message = error.localizedMessage
                            ?: "Restore could not be completed. Existing data was preserved."
                    )
                }
            )
        }
    }

    fun deleteAllLocalData(
        onDeleted: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = backupManager.deleteAllLocalData(ownerKey = ownerKey)
            result.fold(
                onSuccess = { onDeleted() },
                onFailure = { error ->
                    onError(error.localizedMessage ?: "Could not delete local data.")
                }
            )
        }
    }

    private suspend fun resolveDisplayName(context: Context, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                        } else null
                    }
            }.getOrNull()
        }
}
