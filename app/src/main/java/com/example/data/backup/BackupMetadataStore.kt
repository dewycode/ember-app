package com.example.data.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.backupMetadataDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ember_backup_metadata"
)

/**
 * Local-only DataStore persisting metadata about the most recent successful backup export.
 * Never stores passwords, encryption keys, or backup contents.
 */
class BackupMetadataStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.backupMetadataDataStore)

    private val lastBackupAtMsKey = longPreferencesKey("last_backup_at_ms")
    private val lastBackupFileNameKey = stringPreferencesKey("last_backup_file_name")
    private val lastBackupRecordsKey = intPreferencesKey("last_backup_records")
    private val lastBackupFormatVersionKey = intPreferencesKey("last_backup_format_version")

    val lastBackupInfo: Flow<LastBackupInfo?> = dataStore.data.map { prefs ->
        val ts = prefs[lastBackupAtMsKey] ?: 0L
        if (ts <= 0L) {
            null
        } else {
            LastBackupInfo(
                createdAtMs = ts,
                fileName = prefs[lastBackupFileNameKey].orEmpty().ifBlank { "willguard-backup.wgb" },
                totalRecords = prefs[lastBackupRecordsKey] ?: 0,
                formatVersion = prefs[lastBackupFormatVersionKey] ?: BackupFormatConstants.CURRENT_FORMAT_VERSION
            )
        }
    }

    suspend fun recordBackupSuccess(
        createdAtMs: Long,
        fileName: String,
        totalRecords: Int,
        formatVersion: Int
    ) {
        dataStore.edit { prefs ->
            prefs[lastBackupAtMsKey] = createdAtMs
            prefs[lastBackupFileNameKey] = fileName.take(120)
            prefs[lastBackupRecordsKey] = totalRecords.coerceAtLeast(0)
            prefs[lastBackupFormatVersionKey] = formatVersion
        }
    }

    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
