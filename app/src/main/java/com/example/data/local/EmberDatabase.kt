package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

interface EmberLocalStore {
    fun profileDao(): LocalProfileDao
    fun habitDayDao(): LocalHabitDayDao
    fun streakRunDao(): LocalStreakRunDao
    fun journalDao(): LocalJournalDao
    fun supportSessionDao(): LocalSupportSessionDao
    fun challengeDao(): LocalChallengeDao
    fun pendingSyncOpDao(): PendingSyncOpDao
    fun migrationStateDao(): MigrationStateDao
}

@Database(
    entities = [
        LocalProfileEntity::class,
        LocalHabitDayEntity::class,
        LocalStreakRunEntity::class,
        LocalJournalEntryEntity::class,
        LocalSupportSessionEntity::class,
        LocalChallengeEntity::class,
        PendingSyncOpEntity::class,
        MigrationStateEntity::class,
        CommitmentRecordEntity::class,
        PermissionStatusEntity::class,
        PermissionInterruptionEntity::class,
        DnsProtectionConfigEntity::class,
        DnsCustomRuleEntity::class,
        KeywordRuleEntity::class,
        AccountabilityConfigEntity::class,
        TimeDelayRequestEntity::class,
        StudySubjectEntity::class,
        StudyPaperEntity::class,
        StudyChapterEntity::class,
        StudyCheckpointEntity::class,
        StudySessionEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class EmberDatabase : RoomDatabase(), EmberLocalStore, CommitmentLocalStore, DnsProtectionLocalStore, AccountabilityLocalStore, StudyLocalStore {
    abstract override fun profileDao(): LocalProfileDao
    abstract override fun habitDayDao(): LocalHabitDayDao
    abstract override fun streakRunDao(): LocalStreakRunDao
    abstract override fun journalDao(): LocalJournalDao
    abstract override fun supportSessionDao(): LocalSupportSessionDao
    abstract override fun challengeDao(): LocalChallengeDao
    abstract override fun pendingSyncOpDao(): PendingSyncOpDao
    abstract override fun migrationStateDao(): MigrationStateDao

    abstract override fun commitmentRecordDao(): CommitmentRecordDao
    abstract override fun permissionStatusDao(): PermissionStatusDao
    abstract override fun permissionInterruptionDao(): PermissionInterruptionDao

    abstract override fun dnsProtectionConfigDao(): DnsProtectionConfigDao
    abstract override fun dnsCustomRuleDao(): DnsCustomRuleDao
    abstract override fun keywordRuleDao(): KeywordRuleDao

    abstract override fun accountabilityConfigDao(): AccountabilityConfigDao
    abstract override fun timeDelayRequestDao(): TimeDelayRequestDao

    abstract override fun studySubjectDao(): StudySubjectDao
    abstract override fun studyPaperDao(): StudyPaperDao
    abstract override fun studyChapterDao(): StudyChapterDao
    abstract override fun studyCheckpointDao(): StudyCheckpointDao
    abstract override fun studySessionDao(): StudySessionDao

    companion object {
        const val DATABASE_NAME = "ember_local.db"

        /**
         * Explicit non-destructive migration preserving all existing Guest and Google user data.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `commitment_records` (
                        `id` TEXT NOT NULL,
                        `durationDays` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `startAtMs` INTEGER NOT NULL,
                        `endAtMs` INTEGER NOT NULL,
                        `enabledPermissionsCsv` TEXT NOT NULL,
                        `accessibilityDisclosureAcceptedAtMs` INTEGER NOT NULL,
                        `completedAtMs` INTEGER NOT NULL,
                        `completionAcknowledged` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `permission_statuses` (
                        `permissionType` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `detail` TEXT NOT NULL,
                        `lastCheckedAtMs` INTEGER NOT NULL,
                        `lastChangedAtMs` INTEGER NOT NULL,
                        `lastAlertSentAtMs` INTEGER NOT NULL,
                        `isDeviceOwnerSupported` INTEGER NOT NULL,
                        PRIMARY KEY(`permissionType`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `permission_interruptions` (
                        `id` TEXT NOT NULL,
                        `permissionType` TEXT NOT NULL,
                        `previousState` TEXT NOT NULL,
                        `detectedState` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `detectedAtMs` INTEGER NOT NULL,
                        `restoredAtMs` INTEGER,
                        `source` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_permission_interruptions_detectedAtMs` ON `permission_interruptions` (`detectedAtMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_permission_interruptions_permissionType_restoredAtMs` ON `permission_interruptions` (`permissionType`, `restoredAtMs`)"
                )
            }
        }

        /**
         * Explicit non-destructive migration adding local-only DNS protection & Keyword Shield tables.
         * Never stores browsing history or page content.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dns_protection_config` (
                        `id` TEXT NOT NULL,
                        `method` TEXT NOT NULL,
                        `selectedPresetId` TEXT NOT NULL,
                        `customProviderName` TEXT NOT NULL,
                        `customProviderHostname` TEXT NOT NULL,
                        `privateDnsConfirmedAtMs` INTEGER NOT NULL,
                        `customDnsConfirmedAtMs` INTEGER NOT NULL,
                        `vpnConsentAcceptedAtMs` INTEGER NOT NULL,
                        `vpnUpstreamIpv4` TEXT NOT NULL,
                        `vpnUpstreamIpv6` TEXT NOT NULL,
                        `blockAdultCategory` INTEGER NOT NULL,
                        `blockGamblingCategory` INTEGER NOT NULL,
                        `blockMalwareCategory` INTEGER NOT NULL,
                        `keywordShieldEnabled` INTEGER NOT NULL,
                        `keywordDisclosureAcceptedAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `dns_custom_rules` (
                        `id` TEXT NOT NULL,
                        `domain` TEXT NOT NULL,
                        `ruleType` TEXT NOT NULL,
                        `note` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_dns_custom_rules_domain_ruleType` ON `dns_custom_rules` (`domain`, `ruleType`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `keyword_rules` (
                        `id` TEXT NOT NULL,
                        `keyword` TEXT NOT NULL,
                        `matchMode` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_keyword_rules_keyword` ON `keyword_rules` (`keyword`)"
                )
            }
        }

        /**
         * Explicit non-destructive migration adding local-only Accountability Partner settings,
         * Telegram Search Blocking flag, and persisted Time Delay / Emergency Recovery requests.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `accountability_config` (
                        `id` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `protectedFeaturesCsv` TEXT NOT NULL,
                        `myselfChallengeLength` INTEGER NOT NULL,
                        `myselfTimeLimitSeconds` INTEGER NOT NULL,
                        `myselfMaxAttempts` INTEGER NOT NULL,
                        `timeDelayHours` INTEGER NOT NULL,
                        `activePartnerLinkId` TEXT NOT NULL,
                        `activePartnerUid` TEXT NOT NULL,
                        `activePartnerDisplayName` TEXT NOT NULL,
                        `blockTelegramSearch` INTEGER NOT NULL,
                        `telegramDisclosureAcceptedAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `time_delay_requests` (
                        `id` TEXT NOT NULL,
                        `feature` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `requestedAtMs` INTEGER NOT NULL,
                        `unlockAtMs` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `isEmergencyRecovery` INTEGER NOT NULL,
                        `resolvedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_time_delay_requests_status_unlockAtMs` ON `time_delay_requests` (`status`, `unlockAtMs`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_time_delay_requests_feature` ON `time_delay_requests` (`feature`)"
                )
            }
        }

        /**
         * Explicit non-destructive migration adding local-only Study Mode tables:
         * subjects, optional papers, chapters, editable checkpoints, and persisted sessions
         * with a unique active-session slot index preventing duplicate concurrent sessions.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_subjects` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `archivedAtMs` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_subjects_isArchived_sortOrder` ON `study_subjects` (`isArchived`, `sortOrder`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_papers` (
                        `id` TEXT NOT NULL,
                        `subjectId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `archivedAtMs` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`subjectId`) REFERENCES `study_subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_papers_subjectId_isArchived_sortOrder` ON `study_papers` (`subjectId`, `isArchived`, `sortOrder`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_chapters` (
                        `id` TEXT NOT NULL,
                        `subjectId` TEXT NOT NULL,
                        `paperId` TEXT,
                        `name` TEXT NOT NULL,
                        `chapterNumber` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isArchived` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        `archivedAtMs` INTEGER,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`subjectId`) REFERENCES `study_subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`paperId`) REFERENCES `study_papers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_chapters_subjectId_isArchived_sortOrder` ON `study_chapters` (`subjectId`, `isArchived`, `sortOrder`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_chapters_paperId_isArchived_sortOrder` ON `study_chapters` (`paperId`, `isArchived`, `sortOrder`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_checkpoints` (
                        `id` TEXT NOT NULL,
                        `chapterId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `isCustom` INTEGER NOT NULL,
                        `completedAtMs` INTEGER,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`chapterId`) REFERENCES `study_chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_checkpoints_chapterId_sortOrder` ON `study_checkpoints` (`chapterId`, `sortOrder`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_sessions` (
                        `id` TEXT NOT NULL,
                        `subjectId` TEXT,
                        `subjectNameSnapshot` TEXT NOT NULL,
                        `paperId` TEXT,
                        `chapterId` TEXT,
                        `localDateKey` TEXT NOT NULL,
                        `mode` TEXT NOT NULL,
                        `phase` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `activeLockSlot` INTEGER,
                        `plannedDurationMs` INTEGER NOT NULL,
                        `accumulatedActiveMs` INTEGER NOT NULL,
                        `segmentStartWallMs` INTEGER,
                        `segmentStartElapsedMs` INTEGER,
                        `segmentStartBootCount` INTEGER,
                        `startedAtMs` INTEGER NOT NULL,
                        `endedAtMs` INTEGER,
                        `completedCycles` INTEGER NOT NULL,
                        `targetCycles` INTEGER NOT NULL,
                        `pomodoroFocusMinutes` INTEGER NOT NULL,
                        `pomodoroShortBreakMinutes` INTEGER NOT NULL,
                        `pomodoroLongBreakMinutes` INTEGER NOT NULL,
                        `pendingNextPhase` TEXT,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_sessions_localDateKey` ON `study_sessions` (`localDateKey`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_sessions_status` ON `study_sessions` (`status`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_study_sessions_subjectId` ON `study_sessions` (`subjectId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_study_sessions_activeLockSlot` ON `study_sessions` (`activeLockSlot`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: EmberDatabase? = null

        fun getInstance(context: Context): EmberDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EmberDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
