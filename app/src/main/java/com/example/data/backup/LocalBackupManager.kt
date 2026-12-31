package com.example.data.backup

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import com.example.data.accountability.AccountabilityNotifier
import com.example.data.accountability.TelegramSearchRuntimeCache
import com.example.data.commitment.ProtectionWorkScheduler
import com.example.data.dns.EmberDnsVpnService
import com.example.data.dns.KeywordShieldRuntimeCache
import com.example.data.journal.WorkManagerJournalReminderScheduler
import com.example.data.local.CommitmentRecordEntity
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.local.toLocalEntity
import com.example.data.model.ProtectMode
import com.example.data.onboarding.OnboardingPreferencesStore
import com.example.data.security.AppSessionStore
import com.example.data.security.FieldCipher
import com.example.data.security.LocalSecurityStore
import com.example.data.study.StudyPreferencesStore
import com.example.data.study.WorkManagerStudyTimerScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Coordinates encrypted offline backup export, two-phase validation & restore,
 * and deliberate full local data wipe across Room ([EmberDatabase] v4) and DataStore.
 *
 * Architectural guarantees:
 * - Zero cloud calls, zero authentication requirements, 100% offline.
 * - Cross-installation portable: sensitive Room columns are decrypted with the source
 *   [FieldCipher] during export and re-encrypted with the destination [FieldCipher] during restore.
 * - Safe failure behavior: [inspectAndValidateBackup] parses and validates the complete payload
 *   in memory before [restoreValidatedBackup] ever starts a Room transaction.
 * - Atomic restore: all table replacements execute inside [EmberDatabase.withTransaction].
 * - Passwords, derived keys, and plaintext contents are never logged or persisted.
 */
class LocalBackupManager(
    private val database: EmberDatabase,
    private val cipher: FieldCipher,
    private val localSecurityStore: LocalSecurityStore,
    private val sessionStore: AppSessionStore,
    private val backupMetadataStore: BackupMetadataStore,
    private val onboardingStore: OnboardingPreferencesStore? = null,
    private val studyPreferencesStore: StudyPreferencesStore? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onStopRuntimeServices: () -> Unit = {}
) {
    /**
     * Reads all user-owned Room records (decrypting [FieldCipher]-protected columns),
     * serializes them into a versioned payload, encrypts with AES-256-GCM using a key derived
     * from [password], and writes the authenticated container to [outputStream].
     */
    suspend fun exportBackup(
        outputStream: OutputStream,
        password: String,
        appVersionName: String,
        ownerKey: String = GUEST_OWNER_KEY,
        kdfIterationsOverride: Int? = null
    ): Result<BackupExportResult> = withContext(Dispatchers.IO) {
        val passwordChars = password.toCharArray()
        var plaintextBytes: ByteArray? = null
        try {
            val payload = readPayloadFromDatabase(ownerKey)
            val createdAtMs = clockMs()
            plaintextBytes = BackupSerializer.encode(payload)

            val writeResult = BackupCrypto.encryptToStream(
                plaintextBytes = plaintextBytes,
                password = passwordChars,
                outputStream = outputStream,
                options = BackupCrypto.EncryptOptions(
                    appVersionName = appVersionName,
                    createdAtMs = createdAtMs,
                    dbSchemaVersion = BackupFormatConstants.CURRENT_DB_SCHEMA_VERSION,
                    kdfIterationsOverride = kdfIterationsOverride
                )
            )

            Result.success(
                BackupExportResult(
                    createdAtMs = createdAtMs,
                    bytesWritten = writeResult.bytesWritten,
                    totalRecords = payload.totalRecordCount,
                    kdfAlgorithm = writeResult.header.kdf.algorithm,
                    kdfIterations = writeResult.header.kdf.iterations,
                    formatVersion = writeResult.header.formatVersion,
                    dbSchemaVersion = writeResult.header.dbSchemaVersion
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(BackupException.CryptoUnavailable("Unable to write encrypted backup file.", e))
        } finally {
            passwordChars.fill('\u0000')
            plaintextBytes?.fill(0)
        }
    }

    /**
     * Lightweight header-only inspection to reject non-backup files or unsupported versions
     * before asking the user to enter a password.
     */
    suspend fun inspectBackupHeader(inputStream: InputStream): Result<BackupHeader> =
        withContext(Dispatchers.IO) {
            try {
                Result.success(BackupCrypto.inspectHeader(inputStream))
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(BackupException.CorruptedFile("Could not read selected backup file."))
            }
        }

    /**
     * Phase 1 of restore: authenticates, decrypts, and validates the complete backup payload
     * into an immutable in-memory [ValidatedBackup] without touching any existing database record.
     */
    suspend fun inspectAndValidateBackup(
        inputStream: InputStream,
        password: String
    ): Result<ValidatedBackup> = withContext(Dispatchers.IO) {
        val passwordChars = password.toCharArray()
        var decryptedBytes: ByteArray? = null
        try {
            val envelope = BackupCrypto.decryptFromStream(inputStream, passwordChars)
            decryptedBytes = envelope.plaintextBytes
            val payload = BackupSerializer.decodeAndValidate(decryptedBytes)
            val summary = BackupSerializer.buildSummary(envelope.header, payload)
            Result.success(ValidatedBackup(header = envelope.header, payload = payload, summary = summary))
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackupException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(BackupException.InvalidPayload("Backup content could not be validated."))
        } finally {
            passwordChars.fill('\u0000')
            decryptedBytes?.fill(0)
        }
    }

    /**
     * Phase 2 of restore (called strictly after explicit user confirmation):
     * atomically replaces existing local records inside a single Room transaction, re-encrypting
     * sensitive fields with this installation's [FieldCipher].
     */
    suspend fun restoreValidatedBackup(
        validated: ValidatedBackup,
        ownerKey: String = GUEST_OWNER_KEY
    ): Result<BackupRestoreResult> = withContext(Dispatchers.IO) {
        try {
            val nowMs = clockMs()
            val payload = validated.payload

            // Stop active background protection/VPN workers so stale runtime state cannot collide.
            runCatching { onStopRuntimeServices() }

            // Re-encrypt sensitive fields outside the transaction? Keep inside or just before so
            // any cipher error aborts before clearing a single table!
            val profileEntity = payload.profile?.toLocalEntity(
                ownerKey = ownerKey,
                isGuest = true,
                cloudJournalSyncConsent = false,
                syncStatus = LocalSyncStatus.LOCAL_ONLY,
                lastSyncedAtMs = 0L,
                nowMs = nowMs
            ) ?: LocalProfileEntity(
                ownerKey = ownerKey,
                userId = ownerKey,
                displayName = "",
                streakStartedAtMs = 0L,
                bestStreakSeconds = 0L,
                previousStreakSeconds = 0L,
                protectMode = ProtectMode.ON.name,
                inAppSettingsLock = false,
                biometricLockEnabled = false,
                onboardingCompleted = false,
                createdAtMs = nowMs,
                updatedAtMs = nowMs,
                isGuest = true,
                cloudJournalSyncConsent = false,
                syncStatus = LocalSyncStatus.LOCAL_ONLY.name
            )

            val habitEntities = payload.habitDays.map {
                it.toLocalEntity(ownerKey, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = nowMs)
            }
            val streakRunEntities = payload.streakRuns.map {
                it.toLocalEntity(ownerKey, cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = nowMs)
            }
            val journalEntities = payload.journalEntries.map {
                it.toLocalEntity(ownerKey, cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = nowMs)
            }
            val supportEntities = payload.supportSessions.map {
                it.toLocalEntity(ownerKey, cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = nowMs)
            }
            val challengeEntities = payload.challenges.map {
                it.toLocalEntity(ownerKey, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = nowMs)
            }
            val commitmentEntity = payload.commitmentConfig?.let { CommitmentRecordEntity.fromModel(it) }
            val dnsConfigEntity = payload.dnsProtectionConfig?.toEntity()
            val dnsRuleEntities = payload.dnsCustomRules.map { it.toEntity() }
            val keywordRuleEntities = payload.keywordRules.map { it.toEntity() }
            val accountabilityEntity = payload.accountabilityConfig?.toEntity()
            val timeDelayEntities = payload.timeDelayRequests.map { it.toEntity() }
            val studySubjectEntities = payload.studySubjects.map { it.toEntity() }
            val studyPaperEntities = payload.studyPapers.map { it.toEntity() }
            val studyChapterEntities = payload.studyChapters.map { it.toEntity() }
            val studyCheckpointEntities = payload.studyCheckpoints.map { it.toEntity() }
            val studySessionEntities = payload.studySessions.map { it.toEntity() }

            database.withTransaction {
                // Clear user and stale device-probe tables atomically before inserting validated records.
                database.profileDao().deleteByOwner(ownerKey)
                database.habitDayDao().deleteAllForOwner(ownerKey)
                database.streakRunDao().deleteAllForOwner(ownerKey)
                database.journalDao().deleteAllForOwner(ownerKey)
                database.supportSessionDao().deleteAllForOwner(ownerKey)
                database.challengeDao().deleteAllForOwner(ownerKey)
                database.pendingSyncOpDao().deleteAllForOwner(ownerKey)
                database.migrationStateDao().clearAll()

                database.commitmentRecordDao().deleteAll()
                database.permissionStatusDao().deleteAll()
                database.permissionInterruptionDao().deleteAll()

                database.dnsProtectionConfigDao().deleteAll()
                database.dnsCustomRuleDao().deleteAll()
                database.keywordRuleDao().deleteAll()

                database.accountabilityConfigDao().deleteAll()
                database.timeDelayRequestDao().deleteAll()

                // Children before parents to respect foreign-key constraints.
                database.studyCheckpointDao().deleteAll()
                database.studyChapterDao().deleteAll()
                database.studyPaperDao().deleteAll()
                database.studySubjectDao().deleteAll()
                database.studySessionDao().deleteAll()

                database.profileDao().upsert(profileEntity)
                if (habitEntities.isNotEmpty()) database.habitDayDao().upsertAll(habitEntities)
                if (streakRunEntities.isNotEmpty()) database.streakRunDao().upsertAll(streakRunEntities)
                if (journalEntities.isNotEmpty()) database.journalDao().upsertAll(journalEntities)
                if (supportEntities.isNotEmpty()) database.supportSessionDao().upsertAll(supportEntities)
                if (challengeEntities.isNotEmpty()) database.challengeDao().upsertAll(challengeEntities)

                if (commitmentEntity != null) database.commitmentRecordDao().upsert(commitmentEntity)
                if (dnsConfigEntity != null) database.dnsProtectionConfigDao().upsert(dnsConfigEntity)
                if (dnsRuleEntities.isNotEmpty()) database.dnsCustomRuleDao().upsertAll(dnsRuleEntities)
                if (keywordRuleEntities.isNotEmpty()) database.keywordRuleDao().upsertAll(keywordRuleEntities)
                if (accountabilityEntity != null) database.accountabilityConfigDao().upsert(accountabilityEntity)
                if (timeDelayEntities.isNotEmpty()) database.timeDelayRequestDao().upsertAll(timeDelayEntities)

                // Parents before children to respect foreign-key constraints.
                if (studySubjectEntities.isNotEmpty()) database.studySubjectDao().upsertAll(studySubjectEntities)
                if (studyPaperEntities.isNotEmpty()) database.studyPaperDao().upsertAll(studyPaperEntities)
                if (studyChapterEntities.isNotEmpty()) database.studyChapterDao().upsertAll(studyChapterEntities)
                if (studyCheckpointEntities.isNotEmpty()) database.studyCheckpointDao().upsertAll(studyCheckpointEntities)
                if (studySessionEntities.isNotEmpty()) database.studySessionDao().upsertAll(studySessionEntities)
            }

            if (payload.studyPreferences != null) {
                studyPreferencesStore?.updateAll(payload.studyPreferences)
            }

            // Clear destination PIN store since backup never contains PIN hashes and lock flags were reset.
            localSecurityStore.clearPin(ownerKey)

            // Sync runtime Accessibility caches safely to restored configuration.
            // Because OS disclosure timestamps were reset to 0L on restore, shields stay safely off
            // until the user re-accepts Accessibility disclosure on this installation.
            KeywordShieldRuntimeCache.enabled = false
            KeywordShieldRuntimeCache.rules = payload.keywordRules
            TelegramSearchRuntimeCache.enabled = false
            TelegramSearchRuntimeCache.clearWhenLeftSearch()

            Result.success(
                BackupRestoreResult(
                    restoredRecords = payload.totalRecordCount,
                    restoredAtMs = nowMs,
                    pinExcludedNotice = payload.pinExcluded
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                BackupException.InvalidPayload(
                    "Restore failed safely and existing data was preserved."
                )
            )
        }
    }

    /**
     * Deliberately wipes all local user records, settings, PIN credentials, backup metadata,
     * and cancels active background services/timers, then seeds a clean initial local profile
     * so WILLGUARD launches directly into its clean first-run state with no account gate.
     */
    suspend fun deleteAllLocalData(ownerKey: String = GUEST_OWNER_KEY): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                // Stop active background protection/VPN workers first.
                runCatching { onStopRuntimeServices() }

                val nowMs = clockMs()
                database.withTransaction {
                    database.profileDao().deleteByOwner(ownerKey)
                    database.habitDayDao().deleteAllForOwner(ownerKey)
                    database.streakRunDao().deleteAllForOwner(ownerKey)
                    database.journalDao().deleteAllForOwner(ownerKey)
                    database.supportSessionDao().deleteAllForOwner(ownerKey)
                    database.challengeDao().deleteAllForOwner(ownerKey)
                    database.pendingSyncOpDao().deleteAllForOwner(ownerKey)
                    database.migrationStateDao().clearAll()

                    database.commitmentRecordDao().deleteAll()
                    database.permissionStatusDao().deleteAll()
                    database.permissionInterruptionDao().deleteAll()

                    database.dnsProtectionConfigDao().deleteAll()
                    database.dnsCustomRuleDao().deleteAll()
                    database.keywordRuleDao().deleteAll()

                    database.accountabilityConfigDao().deleteAll()
                    database.timeDelayRequestDao().deleteAll()

                    database.studyCheckpointDao().deleteAll()
                    database.studyChapterDao().deleteAll()
                    database.studyPaperDao().deleteAll()
                    database.studySubjectDao().deleteAll()
                    database.studySessionDao().deleteAll()

                    // Recreate clean initial local profile (onboardingCompleted = false).
                    database.profileDao().upsert(
                        LocalProfileEntity(
                            ownerKey = ownerKey,
                            userId = ownerKey,
                            displayName = "",
                            streakStartedAtMs = 0L,
                            bestStreakSeconds = 0L,
                            previousStreakSeconds = 0L,
                            protectMode = ProtectMode.ON.name,
                            inAppSettingsLock = false,
                            biometricLockEnabled = false,
                            onboardingCompleted = false,
                            reducedMotion = false,
                            createdAtMs = nowMs,
                            updatedAtMs = nowMs,
                            isGuest = true,
                            cloudJournalSyncConsent = false,
                            syncStatus = LocalSyncStatus.LOCAL_ONLY.name
                        )
                    )
                }

                // Clear local DataStore preferences.
                localSecurityStore.clearAll()
                sessionStore.clear()
                backupMetadataStore.clear()
                onboardingStore?.clear()
                studyPreferencesStore?.clear()

                // Clear in-memory runtime caches.
                KeywordShieldRuntimeCache.enabled = false
                KeywordShieldRuntimeCache.rules = emptyList()
                TelegramSearchRuntimeCache.enabled = false
                TelegramSearchRuntimeCache.lastBlockedAtMs = 0L
                TelegramSearchRuntimeCache.lastBlockedPackage = ""

                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private suspend fun readPayloadFromDatabase(ownerKey: String): BackupPayload {
        val profile = database.profileDao().getProfile(ownerKey)?.toDomain()
        val habitDays = database.habitDayDao().getAllForOwner(ownerKey).map { it.toDomain() }
        val streakRuns = database.streakRunDao().getAllForOwner(ownerKey).map { it.toDomain(cipher) }
        val journalEntries = database.journalDao().getAllForOwner(ownerKey).map { it.toDomain(cipher) }
        val supportSessions = database.supportSessionDao().getAllForOwner(ownerKey).map { it.toDomain(cipher) }
        val unreadableCount =
            streakRuns.count { it.isDecryptionError } +
                journalEntries.count { it.isDecryptionError } +
                supportSessions.count { it.isDecryptionError }
        if (unreadableCount > 0) {
            throw BackupException.CryptoUnavailable(
                "$unreadableCount encrypted record(s) could not be unlocked on this device. Export stopped to avoid saving incomplete data."
            )
        }
        val challenges = database.challengeDao().getAllForOwner(ownerKey).map { it.toDomain() }
        val commitment = database.commitmentRecordDao().get()?.toModel()
        val dnsConfig = database.dnsProtectionConfigDao().getConfig()?.toDomain()
        val dnsRules = database.dnsCustomRuleDao().getAll().map { it.toDomain() }
        val keywordRules = database.keywordRuleDao().getAll().map { it.toDomain() }
        val accountability = database.accountabilityConfigDao().getConfig()?.toDomain()
        val timeDelays = database.timeDelayRequestDao().getAll().map { it.toDomain() }
        val studySubjects = database.studySubjectDao().getAll().map { it.toDomain() }
        val studyPapers = database.studyPaperDao().getAll().map { it.toDomain() }
        val studyChapters = database.studyChapterDao().getAll().map { it.toDomain() }
        val studyCheckpoints = database.studyCheckpointDao().getAll().map { it.toDomain() }
        val studySessions = database.studySessionDao().getAll().map { it.toDomain() }
        val studyPrefs = studyPreferencesStore?.getSnapshot()

        return BackupPayload(
            profile = profile,
            habitDays = habitDays,
            streakRuns = streakRuns,
            journalEntries = journalEntries,
            supportSessions = supportSessions,
            challenges = challenges,
            commitmentConfig = commitment,
            dnsProtectionConfig = dnsConfig,
            dnsCustomRules = dnsRules,
            keywordRules = keywordRules,
            accountabilityConfig = accountability,
            timeDelayRequests = timeDelays,
            studySubjects = studySubjects,
            studyPapers = studyPapers,
            studyChapters = studyChapters,
            studyCheckpoints = studyCheckpoints,
            studySessions = studySessions,
            studyPreferences = studyPrefs,
            pinExcluded = true
        )
    }

    companion object {
        fun suggestedFileName(nowMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
            return "willguard-backup-${fmt.format(Date(nowMs))}.${BackupFormatConstants.FILE_EXTENSION}"
        }

        fun stopAndroidRuntimeServices(context: Context) {
            val appContext = context.applicationContext
            WorkManagerJournalReminderScheduler.cancelAll(appContext)
            WorkManagerStudyTimerScheduler.cancelAll(appContext)
            ProtectionWorkScheduler.cancelAll(appContext)
            AccountabilityNotifier.resetDedupState()
            if (EmberDnsVpnService.isRunning) {
                runCatching {
                    val intent = Intent(appContext, EmberDnsVpnService::class.java).apply {
                        action = EmberDnsVpnService.ACTION_STOP
                    }
                    appContext.startService(intent)
                }
            }
            runCatching {
                NotificationManagerCompat.from(appContext).cancelAll()
            }
            clearTempBackupCacheFiles(appContext)
        }

        /**
         * Defense-in-depth cleanup for any stale temporary backup files inside app-private cache.
         * Normal SAF export/restore streams directly to/from the user-selected URI without temp files.
         */
        internal fun clearTempBackupCacheFiles(context: Context) {
            runCatching {
                val cache = context.cacheDir ?: return
                cache.listFiles()?.forEach { file ->
                    val name = file.name.lowercase(Locale.US)
                    if (file.isFile && (name.endsWith(".${BackupFormatConstants.FILE_EXTENSION}") || name.contains("backup"))) {
                        file.delete()
                    }
                }
            }
        }
    }
}
