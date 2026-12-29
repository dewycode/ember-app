package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.accountability.TelegramSearchRuntimeCache
import com.example.data.backup.BackupCrypto
import com.example.data.backup.BackupException
import com.example.data.backup.BackupFormatConstants
import com.example.data.backup.BackupMetadataStore
import com.example.data.backup.BackupPasswordValidator
import com.example.data.backup.LastBackupInfo
import com.example.data.backup.LocalBackupManager
import com.example.data.dns.KeywordShieldRuntimeCache
import com.example.data.local.AccountabilityConfigEntity
import com.example.data.local.CommitmentRecordEntity
import com.example.data.local.DnsCustomRuleEntity
import com.example.data.local.DnsProtectionConfigEntity
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.KeywordRuleEntity
import com.example.data.local.LocalChallengeEntity
import com.example.data.local.LocalHabitDayEntity
import com.example.data.local.LocalJournalEntryEntity
import com.example.data.local.LocalJsonListCodec
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalStreakRunEntity
import com.example.data.local.LocalSupportSessionEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.MigrationStateEntity
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.PermissionInterruptionEntity
import com.example.data.local.PermissionStatusEntity
import com.example.data.local.TimeDelayRequestEntity
import com.example.data.local.toDomain
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.ChallengeStatus
import com.example.data.model.CommitmentStatus
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleType
import com.example.data.model.EmberCatalog
import com.example.data.model.JournalSection
import com.example.data.model.KeywordMatchMode
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.ProtectMode
import com.example.data.model.ProtectedFeature
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.SupportExerciseType
import com.example.data.model.UserProfile
import com.example.data.model.WebsiteProtectionStatus
import com.example.data.security.AppSessionStore
import com.example.data.security.FieldCipher
import com.example.data.security.LocalSecurityStore
import com.example.data.security.SoftwareAesFieldCipher
import com.example.ui.screens.BackupDialogsHost
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.BackupDialogState
import com.example.ui.viewmodel.EmberDashboardData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EncryptedBackupRestoreTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var scope: CoroutineScope
    private val openedDbs = mutableListOf<EmberDatabase>()

    private val sourceKey = ByteArray(32) { i -> (i * 7 + 11).toByte() }
    private val targetKey = ByteArray(32) { i -> (i * 13 + 29).toByte() }

    private val testPassword = "Harbor!Blue-Backup-2026"
    private val wrongPassword = "Wrong!Password-9999"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "backup_test_${UUID.randomUUID()}").apply { mkdirs() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        openedDbs.forEach { runCatching { it.close() } }
        openedDbs.clear()
        scope.cancel()
        tempDir.deleteRecursively()
        KeywordShieldRuntimeCache.enabled = false
        KeywordShieldRuntimeCache.rules = emptyList()
        TelegramSearchRuntimeCache.enabled = false
    }

    private fun newInMemoryDb(): EmberDatabase {
        return Room.inMemoryDatabaseBuilder(context, EmberDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .also { openedDbs.add(it) }
    }

    private fun newBackupEnv(
        db: EmberDatabase = newInMemoryDb(),
        cipher: FieldCipher = SoftwareAesFieldCipher(sourceKey),
        onStopServices: () -> Unit = {}
    ): BackupTestEnv {
        val id = UUID.randomUUID().toString()
        val secStore = LocalSecurityStore(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(tempDir, "sec_$id.preferences_pb")
            }
        )
        val sessStore = AppSessionStore(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(tempDir, "sess_$id.preferences_pb")
            }
        )
        val metaStore = BackupMetadataStore(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(tempDir, "meta_$id.preferences_pb")
            }
        )
        val manager = LocalBackupManager(
            database = db,
            cipher = cipher,
            localSecurityStore = secStore,
            sessionStore = sessStore,
            backupMetadataStore = metaStore,
            clockMs = { 1_766_580_000_000L },
            onStopRuntimeServices = onStopServices
        )
        return BackupTestEnv(db, cipher, secStore, sessStore, metaStore, manager)
    }

    private suspend fun populateAllCategories(db: EmberDatabase, cipher: FieldCipher, secStore: LocalSecurityStore) {
        val now = 1_766_570_000_000L
        val validLesson = EmberCatalog.lessons.first().id
        val validMeditation = EmberCatalog.meditations.first().id
        val validAchievement = EmberCatalog.achievements.first().id

        db.profileDao().upsert(
            LocalProfileEntity(
                ownerKey = GUEST_OWNER_KEY,
                userId = GUEST_OWNER_KEY,
                displayName = "Alex Harbor",
                streakStartedAtMs = now - 86_400_000L * 5,
                bestStreakSeconds = 86_400L * 12,
                previousStreakSeconds = 86_400L * 3,
                protectMode = ProtectMode.STRICT.name,
                inAppSettingsLock = true,
                biometricLockEnabled = true,
                websiteProtectionStatus = WebsiteProtectionStatus.SYSTEM_DNS_READY.name,
                onboardingCompleted = true,
                reducedMotion = true,
                completedLessonIdsJson = LocalJsonListCodec.encode(listOf(validLesson)),
                completedMeditationIdsJson = LocalJsonListCodec.encode(listOf(validMeditation)),
                unlockedAchievementIdsJson = LocalJsonListCodec.encode(listOf(validAchievement)),
                createdAtMs = now - 86_400_000L * 30,
                updatedAtMs = now,
                isGuest = true,
                cloudJournalSyncConsent = false,
                syncStatus = LocalSyncStatus.LOCAL_ONLY.name
            )
        )

        db.habitDayDao().upsertAll(
            listOf(
                LocalHabitDayEntity(
                    ownerKey = GUEST_OWNER_KEY,
                    dateKey = "2026-12-23",
                    exerciseDone = true,
                    learningDone = true,
                    mindfulnessDone = false,
                    exerciseMinutes = 30L,
                    learningMinutes = 25L,
                    mindfulnessMinutes = 0L,
                    trackedClean = true,
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                LocalHabitDayEntity(
                    ownerKey = GUEST_OWNER_KEY,
                    dateKey = "2026-12-24",
                    exerciseDone = true,
                    learningDone = true,
                    mindfulnessDone = true,
                    exerciseMinutes = 40L,
                    learningMinutes = 30L,
                    mindfulnessMinutes = 15L,
                    trackedClean = true,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        )

        db.streakRunDao().upsert(
            LocalStreakRunEntity(
                id = "run_alpha",
                ownerKey = GUEST_OWNER_KEY,
                startedAtMs = now - 86_400_000L * 15,
                endedAtMs = now - 86_400_000L * 12,
                durationSeconds = 86_400L * 3,
                reflectionNote = cipher.encrypt("Sensitive streak reflection SECRET_RUN_NOTE"),
                createdAtMs = now,
                updatedAtMs = now
            )
        )

        db.journalDao().upsertAll(
            listOf(
                LocalJournalEntryEntity(
                    id = "je_journal",
                    ownerKey = GUEST_OWNER_KEY,
                    section = JournalSection.JOURNAL.name,
                    title = cipher.encrypt("Private Morning Reflection"),
                    body = cipher.encrypt("Ultra confidential journal body TOP_SECRET_BODY_42"),
                    mood = cipher.encrypt("Steady"),
                    taskCompleted = false,
                    scheduledDateKey = "",
                    dueTimeLabel = cipher.encrypt(""),
                    reminderMinutesBefore = 0L,
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                LocalJournalEntryEntity(
                    id = "je_note",
                    ownerKey = GUEST_OWNER_KEY,
                    section = JournalSection.NOTE.name,
                    title = cipher.encrypt("Grounding Anchor"),
                    body = cipher.encrypt("Step away from screens for 10 minutes."),
                    mood = cipher.encrypt("Calm"),
                    taskCompleted = false,
                    scheduledDateKey = "",
                    dueTimeLabel = cipher.encrypt(""),
                    reminderMinutesBefore = 0L,
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                LocalJournalEntryEntity(
                    id = "je_task",
                    ownerKey = GUEST_OWNER_KEY,
                    section = JournalSection.TASK.name,
                    title = cipher.encrypt("Evening walk"),
                    body = cipher.encrypt("Leave phone in kitchen"),
                    mood = cipher.encrypt(""),
                    taskCompleted = true,
                    scheduledDateKey = "2026-12-24",
                    dueTimeLabel = cipher.encrypt("19:30"),
                    reminderMinutesBefore = 15L,
                    createdAtMs = now,
                    updatedAtMs = now
                ),
                LocalJournalEntryEntity(
                    id = "je_schedule",
                    ownerKey = GUEST_OWNER_KEY,
                    section = JournalSection.SCHEDULE.name,
                    title = cipher.encrypt("Deep reading block"),
                    body = cipher.encrypt("Chapter 4 notes"),
                    mood = cipher.encrypt(""),
                    taskCompleted = false,
                    scheduledDateKey = "2026-12-25",
                    dueTimeLabel = cipher.encrypt("08:00"),
                    reminderMinutesBefore = 10L,
                    createdAtMs = now,
                    updatedAtMs = now
                )
            )
        )

        db.supportSessionDao().upsert(
            LocalSupportSessionEntity(
                id = "ss_one",
                ownerKey = GUEST_OWNER_KEY,
                exerciseType = SupportExerciseType.PACED_BREATHING.name,
                durationSeconds = 120L,
                score = 95L,
                outcomeNote = cipher.encrypt("Urge dropped fast SECRET_SUPPORT_NOTE"),
                urgeIntensityBefore = 8L,
                urgeIntensityAfter = 2L,
                createdAtMs = now,
                updatedAtMs = now
            )
        )

        db.challengeDao().upsert(
            LocalChallengeEntity(
                id = "ch_one",
                ownerKey = GUEST_OWNER_KEY,
                title = "No-phone mornings",
                description = "First 45 minutes offline",
                targetDays = 14L,
                completedDays = 5L,
                status = ChallengeStatus.ACTIVE.name,
                createdAtMs = now,
                updatedAtMs = now
            )
        )

        db.commitmentRecordDao().upsert(
            CommitmentRecordEntity(
                id = CommitmentRecordEntity.DEVICE_RECORD_ID,
                durationDays = 30,
                status = CommitmentStatus.ACTIVE.name,
                startAtMs = now - 86_400_000L,
                endAtMs = now + 86_400_000L * 29,
                enabledPermissionsCsv = "${ProtectionPermissionType.NOTIFICATIONS.name},${ProtectionPermissionType.ACCESSIBILITY.name}",
                accessibilityDisclosureAcceptedAtMs = now - 5000L,
                completedAtMs = 0L,
                completionAcknowledged = false,
                updatedAtMs = now
            )
        )

        db.dnsProtectionConfigDao().upsert(
            DnsProtectionConfigEntity(
                id = DnsProtectionConfigEntity.DEFAULT_ID,
                method = DnsProtectionMethod.CUSTOM_DNS_PROVIDER.name,
                selectedPresetId = "quad9_family",
                customProviderName = "My Filter",
                customProviderHostname = "family.example.org",
                privateDnsConfirmedAtMs = now,
                customDnsConfirmedAtMs = now,
                vpnConsentAcceptedAtMs = now,
                vpnUpstreamIpv4 = "1.1.1.3",
                vpnUpstreamIpv6 = "2606:4700:4700::1113",
                blockAdultCategory = true,
                blockGamblingCategory = false,
                blockMalwareCategory = true,
                keywordShieldEnabled = true,
                keywordDisclosureAcceptedAtMs = now,
                updatedAtMs = now
            )
        )

        db.dnsCustomRuleDao().upsert(
            DnsCustomRuleEntity(
                id = "dns_1",
                domain = "distracting.example",
                ruleType = DnsRuleType.BLOCK.name,
                note = "Evening trigger",
                enabled = true,
                createdAtMs = now
            )
        )

        db.keywordRuleDao().upsert(
            KeywordRuleEntity(
                id = "kw_1",
                keyword = "doomscroll",
                matchMode = KeywordMatchMode.CONTAINS.name,
                enabled = true,
                createdAtMs = now
            )
        )

        db.accountabilityConfigDao().upsert(
            AccountabilityConfigEntity(
                id = AccountabilityConfigEntity.DEFAULT_ID,
                mode = AccountabilityMode.TIME_DELAY.name,
                protectedFeaturesCsv = ProtectedFeature.toCsv(setOf(ProtectedFeature.DNS_PROTECTION, ProtectedFeature.PROTECT_MODE)),
                myselfChallengeLength = 16,
                myselfTimeLimitSeconds = 120,
                myselfMaxAttempts = 3,
                timeDelayHours = 24,
                activePartnerLinkId = "legacy_link",
                activePartnerUid = "legacy_uid",
                activePartnerDisplayName = "Legacy Partner",
                blockTelegramSearch = true,
                telegramDisclosureAcceptedAtMs = now,
                updatedAtMs = now
            )
        )

        db.timeDelayRequestDao().upsert(
            TimeDelayRequestEntity(
                id = "td_1",
                feature = ProtectedFeature.DNS_PROTECTION.name,
                reason = "Testing delay request persistence",
                requestedAtMs = now,
                unlockAtMs = now + 86_400_000L,
                status = AccountabilityRequestStatus.PENDING.name,
                isEmergencyRecovery = false,
                resolvedAtMs = 0L
            )
        )

        // Legacy/device-only rows that must NOT leak into backups
        db.pendingSyncOpDao().upsert(
            PendingSyncOpEntity("op_1", GUEST_OWNER_KEY, "JOURNAL_ENTRY", "je_journal", "UPSERT", now)
        )
        db.migrationStateDao().upsert(
            MigrationStateEntity("old_uid", GUEST_OWNER_KEY, "KEEP", false, "FAILED")
        )
        db.permissionStatusDao().upsert(
            PermissionStatusEntity(ProtectionPermissionType.NOTIFICATIONS.name, "ACTIVE", "OK", now, now)
        )
        db.permissionInterruptionDao().upsert(
            PermissionInterruptionEntity("int_1", ProtectionPermissionType.ACCESSIBILITY.name, "ACTIVE", "DISABLED", "User toggled", now)
        )

        // Save local 4-digit PIN (MUST be excluded from backup!)
        secStore.savePin(GUEST_OWNER_KEY, "7391")
    }

    @Test
    fun roundTripCrossInstallationAllCategoriesAndReEncryption() = runBlocking {
        val sourceEnv = newBackupEnv(cipher = SoftwareAesFieldCipher(sourceKey))
        populateAllCategories(sourceEnv.db, sourceEnv.cipher, sourceEnv.secStore)

        val exportedBytes = ByteArrayOutputStream().use { out ->
            val res = sourceEnv.manager.exportBackup(
                outputStream = out,
                password = testPassword,
                appVersionName = "1.0"
            )
            assertTrue("Export should succeed: ${res.exceptionOrNull()}", res.isSuccess)
            val info = res.getOrThrow()
            assertEquals(BackupFormatConstants.CURRENT_FORMAT_VERSION, info.formatVersion)
            assertEquals(BackupFormatConstants.CURRENT_DB_SCHEMA_VERSION, info.dbSchemaVersion)
            assertEquals(BackupFormatConstants.KDF_SHA256, info.kdfAlgorithm)
            assertEquals(BackupFormatConstants.DEFAULT_KDF_SHA256_ITERATIONS, info.kdfIterations)
            out.toByteArray()
        }

        // Verify zero plaintext leakage inside exported binary bytes
        val asText = String(exportedBytes, Charsets.ISO_8859_1)
        assertFalse(asText.contains("Alex Harbor"))
        assertFalse(asText.contains("TOP_SECRET_BODY_42"))
        assertFalse(asText.contains("SECRET_RUN_NOTE"))
        assertFalse(asText.contains("SECRET_SUPPORT_NOTE"))
        assertFalse(asText.contains("7391"))
        assertFalse(asText.contains(testPassword))
        assertFalse(asText.contains("distracting.example"))
        assertFalse(asText.contains("doomscroll"))

        // Restore into a completely fresh Room database with a DIFFERENT FieldCipher key (cross-install simulation)
        val targetCipher = SoftwareAesFieldCipher(targetKey)
        val targetEnv = newBackupEnv(cipher = targetCipher)
        val validatedRes = targetEnv.manager.inspectAndValidateBackup(
            ByteArrayInputStream(exportedBytes),
            testPassword
        )
        assertTrue("Decrypt & validate should succeed: ${validatedRes.exceptionOrNull()}", validatedRes.isSuccess)
        val validated = validatedRes.getOrThrow()
        assertEquals("Alex Harbor", validated.summary.displayName)
        assertEquals(2, validated.summary.habitDayCount)
        assertEquals(1, validated.summary.streakRunCount)
        assertEquals(1, validated.summary.journalEntryCount)
        assertEquals(1, validated.summary.noteCount)
        assertEquals(1, validated.summary.taskCount)
        assertEquals(1, validated.summary.scheduleCount)
        assertEquals(1, validated.summary.supportSessionCount)
        assertEquals(1, validated.summary.challengeCount)
        assertEquals(1, validated.summary.dnsRuleCount)
        assertEquals(1, validated.summary.keywordRuleCount)
        assertEquals(1, validated.summary.timeDelayRequestCount)
        assertTrue(validated.summary.pinExcluded)

        val restoreRes = targetEnv.manager.restoreValidatedBackup(validated)
        assertTrue("Restore should succeed: ${restoreRes.exceptionOrNull()}", restoreRes.isSuccess)

        // Verify all categories restored faithfully
        val restoredProfile = targetEnv.db.profileDao().getProfile(GUEST_OWNER_KEY)!!.toDomain()
        assertEquals("Alex Harbor", restoredProfile.displayName)
        assertEquals(ProtectMode.STRICT, restoredProfile.protectModeEnum)
        assertTrue(restoredProfile.onboardingCompleted)
        assertTrue(restoredProfile.reducedMotion)
        assertEquals(listOf(EmberCatalog.lessons.first().id), restoredProfile.completedLessonIds)
        assertEquals(listOf(EmberCatalog.meditations.first().id), restoredProfile.completedMeditationIds)
        assertEquals(listOf(EmberCatalog.achievements.first().id), restoredProfile.unlockedAchievementIds)
        // Device-local lock flags & PIN must be cleared honestly on restore
        assertFalse(restoredProfile.inAppSettingsLock)
        assertFalse(restoredProfile.biometricLockEnabled)
        assertFalse(targetEnv.secStore.hasLocalPin(GUEST_OWNER_KEY))

        // Habits
        val habits = targetEnv.db.habitDayDao().getAllForOwner(GUEST_OWNER_KEY)
        assertEquals(2, habits.size)
        assertTrue(habits.first { it.dateKey == "2026-12-24" }.mindfulnessDone)

        // Sensitive fields must be re-encrypted with targetCipher (NOT stored as plaintext or sourceKey ciphertext!)
        val rawJournal = targetEnv.db.journalDao().getById(GUEST_OWNER_KEY, "je_journal")!!
        assertTrue(rawJournal.body.startsWith(SoftwareAesFieldCipher.PREFIX_SW_V1))
        assertFalse(rawJournal.body.contains("TOP_SECRET_BODY_42"))
        // Decrypting with OLD source key must fail (yield empty string)
        assertEquals("", SoftwareAesFieldCipher(sourceKey).decrypt(rawJournal.body))
        // Decrypting with NEW target key succeeds verbatim!
        val restoredJournal = rawJournal.toDomain(targetCipher)
        assertEquals("Private Morning Reflection", restoredJournal.title)
        assertEquals("Ultra confidential journal body TOP_SECRET_BODY_42", restoredJournal.body)
        assertEquals("Steady", restoredJournal.mood)

        val restoredTask = targetEnv.db.journalDao().getById(GUEST_OWNER_KEY, "je_task")!!.toDomain(targetCipher)
        assertTrue(restoredTask.taskCompleted)
        assertEquals("19:30", restoredTask.dueTimeLabel)

        val restoredRun = targetEnv.db.streakRunDao().getById(GUEST_OWNER_KEY, "run_alpha")!!.toDomain(targetCipher)
        assertEquals("Sensitive streak reflection SECRET_RUN_NOTE", restoredRun.reflectionNote)

        val restoredSupport = targetEnv.db.supportSessionDao().getById(GUEST_OWNER_KEY, "ss_one")!!.toDomain(targetCipher)
        assertEquals("Urge dropped fast SECRET_SUPPORT_NOTE", restoredSupport.outcomeNote)

        // Challenge
        val restoredChallenge = targetEnv.db.challengeDao().getById(GUEST_OWNER_KEY, "ch_one")!!.toDomain()
        assertEquals("No-phone mornings", restoredChallenge.title)
        assertEquals(5L, restoredChallenge.completedDays)

        // Commitment (OS disclosure timestamp reset safely)
        val restoredCommitment = targetEnv.db.commitmentRecordDao().get()!!.toModel()
        assertEquals(30, restoredCommitment.durationDays)
        assertEquals(CommitmentStatus.ACTIVE, restoredCommitment.status)
        assertEquals(0L, restoredCommitment.accessibilityDisclosureAcceptedAtMs)

        // DNS & Keyword Shield (OS confirmations reset safely)
        val restoredDns = targetEnv.db.dnsProtectionConfigDao().getConfig()!!.toDomain()
        assertEquals(DnsProtectionMethod.CUSTOM_DNS_PROVIDER, restoredDns.method)
        assertEquals("family.example.org", restoredDns.customProviderHostname)
        assertEquals(0L, restoredDns.privateDnsConfirmedAtMs)
        assertEquals(0L, restoredDns.vpnConsentAcceptedAtMs)
        assertEquals(0L, restoredDns.keywordDisclosureAcceptedAtMs)
        assertFalse(KeywordShieldRuntimeCache.enabled)
        assertEquals(1, KeywordShieldRuntimeCache.rules.size)

        assertEquals("distracting.example", targetEnv.db.dnsCustomRuleDao().getAll().single().domain)
        assertEquals("doomscroll", targetEnv.db.keywordRuleDao().getAll().single().keyword)

        // Accountability (legacy partner link IDs & OS disclosure cleared safely)
        val restoredAcc = targetEnv.db.accountabilityConfigDao().getConfig()!!.toDomain()
        assertEquals(AccountabilityMode.TIME_DELAY, restoredAcc.mode)
        assertEquals(24, restoredAcc.timeDelayHours)
        assertEquals("", restoredAcc.activePartnerLinkId)
        assertEquals(0L, restoredAcc.telegramDisclosureAcceptedAtMs)
        assertFalse(TelegramSearchRuntimeCache.enabled)
        assertEquals("td_1", targetEnv.db.timeDelayRequestDao().getAll().single().id)

        // Obsolete / device-only tables must NOT be populated
        assertTrue(targetEnv.db.pendingSyncOpDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertNull(targetEnv.db.migrationStateDao().getByTargetUid("old_uid"))
        assertTrue(targetEnv.db.permissionStatusDao().getAll().isEmpty())
    }

    @Test
    fun wrongPasswordFailsWithoutModifyingExistingData() = runBlocking {
        val env = newBackupEnv()
        populateAllCategories(env.db, env.cipher, env.secStore)
        val backupBytes = exportToBytes(env.manager, testPassword)

        // Prepare a target DB with existing user data
        val existingEnv = newBackupEnv()
        existingEnv.db.profileDao().upsert(
            LocalProfileEntity(
                ownerKey = GUEST_OWNER_KEY,
                userId = GUEST_OWNER_KEY,
                displayName = "Keep Me Safe",
                streakStartedAtMs = 100L,
                bestStreakSeconds = 500L,
                previousStreakSeconds = 50L,
                onboardingCompleted = true,
                createdAtMs = 100L,
                updatedAtMs = 100L,
                isGuest = true
            )
        )

        val attempt = existingEnv.manager.inspectAndValidateBackup(
            ByteArrayInputStream(backupBytes),
            wrongPassword
        )
        assertTrue(attempt.isFailure)
        assertTrue(attempt.exceptionOrNull() is BackupException.InvalidPassword)

        // Verify existing record was never modified
        assertEquals(
            "Keep Me Safe",
            existingEnv.db.profileDao().getProfile(GUEST_OWNER_KEY)?.displayName
        )
    }

    @Test
    fun corruptedFileTamperedHeaderAndTamperedCiphertextAllFailSafely() = runBlocking {
        val env = newBackupEnv()
        populateAllCategories(env.db, env.cipher, env.secStore)
        val backupBytes = exportToBytes(env.manager, testPassword)

        // 1. Random garbage bytes
        val garbageResult = env.manager.inspectBackupHeader(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9)))
        assertTrue(garbageResult.exceptionOrNull() is BackupException.CorruptedFile)

        // 2. Truncated file
        val truncated = backupBytes.copyOf(backupBytes.size / 2)
        val truncResult = env.manager.inspectAndValidateBackup(ByteArrayInputStream(truncated), testPassword)
        assertTrue(truncResult.isFailure)

        // 3. Flip a single bit in ciphertext (GCM tag must reject!)
        val tamperedCt = backupBytes.copyOf()
        tamperedCt[tamperedCt.lastIndex - 3] = (tamperedCt[tamperedCt.lastIndex - 3].toInt() xor 0x01).toByte()
        val ctResult = env.manager.inspectAndValidateBackup(ByteArrayInputStream(tamperedCt), testPassword)
        assertTrue(ctResult.exceptionOrNull() is BackupException.InvalidPassword)

        // 4. Tamper with header timestamp without re-encrypting (AAD must reject!)
        val tamperedHeader = tamperHeaderField(backupBytes) { json ->
            json.put("createdAtMs", json.getLong("createdAtMs") + 1000L)
        }
        val aadResult = env.manager.inspectAndValidateBackup(ByteArrayInputStream(tamperedHeader), testPassword)
        assertTrue(aadResult.exceptionOrNull() is BackupException.InvalidPassword)
    }

    @Test
    fun unsupportedFormatVersionAndSchemaVersionFailSafely() = runBlocking {
        val env = newBackupEnv()
        val backupBytes = exportToBytes(env.manager, testPassword)

        val badFormat = tamperHeaderField(backupBytes) { json ->
            json.put("formatVersion", 99)
        }
        val fmtRes = env.manager.inspectBackupHeader(ByteArrayInputStream(badFormat))
        assertTrue(fmtRes.exceptionOrNull() is BackupException.UnsupportedVersion)

        val badSchema = tamperHeaderField(backupBytes) { json ->
            json.put("dbSchemaVersion", 99)
        }
        val schemaRes = env.manager.inspectBackupHeader(ByteArrayInputStream(badSchema))
        assertTrue(schemaRes.exceptionOrNull() is BackupException.UnsupportedVersion)
    }

    @Test
    fun invalidPayloadSchemaPreservesExistingRecords() = runBlocking {
        val env = newBackupEnv()
        env.db.profileDao().upsert(
            LocalProfileEntity(
                ownerKey = GUEST_OWNER_KEY,
                userId = GUEST_OWNER_KEY,
                displayName = "Original User",
                streakStartedAtMs = 1L,
                bestStreakSeconds = 2L,
                previousStreakSeconds = 0L,
                onboardingCompleted = true,
                createdAtMs = 1L,
                updatedAtMs = 1L,
                isGuest = true
            )
        )

        val badPayload = """{"payloadSchema":1,"journalEntries":[{"id":"j1","section":"NOT_A_REAL_SECTION"}]}"""
        val encrypted = ByteArrayOutputStream().use { out ->
            BackupCrypto.encryptToStream(
                plaintextBytes = badPayload.toByteArray(Charsets.UTF_8),
                password = testPassword.toCharArray(),
                outputStream = out,
                options = BackupCrypto.EncryptOptions(
                    appVersionName = "1.0",
                    createdAtMs = 1_766_580_000_000L
                )
            )
            out.toByteArray()
        }

        val res = env.manager.inspectAndValidateBackup(ByteArrayInputStream(encrypted), testPassword)
        assertTrue(res.exceptionOrNull() is BackupException.InvalidPayload)
        assertEquals("Original User", env.db.profileDao().getProfile(GUEST_OWNER_KEY)?.displayName)
    }

    @Test
    fun emptyDatabaseRoundTripSucceeds() = runBlocking {
        val sourceEnv = newBackupEnv()
        val exported = exportToBytes(sourceEnv.manager, testPassword)

        val targetEnv = newBackupEnv(cipher = SoftwareAesFieldCipher(targetKey))
        val validated = targetEnv.manager.inspectAndValidateBackup(
            ByteArrayInputStream(exported),
            testPassword
        ).getOrThrow()
        assertEquals(0, validated.summary.totalRecords)

        val restored = targetEnv.manager.restoreValidatedBackup(validated)
        assertTrue(restored.isSuccess)
        val profile = targetEnv.db.profileDao().getProfile(GUEST_OWNER_KEY)
        assertNotNull(profile)
        assertFalse(profile!!.onboardingCompleted)
    }

    @Test
    fun twoExportsProduceUniqueSaltNonceAndCiphertext() = runBlocking {
        val env = newBackupEnv()
        populateAllCategories(env.db, env.cipher, env.secStore)
        val first = exportToBytes(env.manager, testPassword)
        val second = exportToBytes(env.manager, testPassword)

        assertFalse("Ciphertext outputs must differ due to fresh salt & nonce", first.contentEquals(second))
        val h1 = BackupCrypto.inspectHeader(ByteArrayInputStream(first))
        val h2 = BackupCrypto.inspectHeader(ByteArrayInputStream(second))
        assertNotEquals(h1.kdf.saltBase64, h2.kdf.saltBase64)
        assertNotEquals(h1.cipher.nonceBase64, h2.cipher.nonceBase64)
    }

    @Test
    fun deleteAllLocalDataWipesAllTablesStoresAndCachesCleanly() = runBlocking {
        var servicesStopped = false
        val env = newBackupEnv(onStopServices = { servicesStopped = true })
        populateAllCategories(env.db, env.cipher, env.secStore)
        env.sessStore.setGuestMode(true)
        env.metaStore.recordBackupSuccess(1_766_580_000_000L, "test.wgb", 12, 1)
        KeywordShieldRuntimeCache.enabled = true
        KeywordShieldRuntimeCache.rules = listOf(KeywordRuleRecord("k", "test", KeywordMatchMode.CONTAINS, true, 1L))
        TelegramSearchRuntimeCache.enabled = true

        val res = env.manager.deleteAllLocalData(GUEST_OWNER_KEY)
        assertTrue("Delete all should succeed: ${res.exceptionOrNull()}", res.isSuccess)
        assertTrue(servicesStopped)

        // All records cleared
        assertTrue(env.db.habitDayDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertTrue(env.db.streakRunDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertTrue(env.db.journalDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertTrue(env.db.supportSessionDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertTrue(env.db.challengeDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertTrue(env.db.pendingSyncOpDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
        assertNull(env.db.commitmentRecordDao().get())
        assertTrue(env.db.permissionStatusDao().getAll().isEmpty())
        assertNull(env.db.dnsProtectionConfigDao().getConfig())
        assertTrue(env.db.dnsCustomRuleDao().getAll().isEmpty())
        assertTrue(env.db.keywordRuleDao().getAll().isEmpty())
        assertNull(env.db.accountabilityConfigDao().getConfig())
        assertTrue(env.db.timeDelayRequestDao().getAll().isEmpty())

        // DataStores cleared
        assertFalse(env.secStore.hasLocalPin(GUEST_OWNER_KEY))
        assertNull(env.metaStore.lastBackupInfo.first())

        // Runtime caches cleared
        assertFalse(KeywordShieldRuntimeCache.enabled)
        assertTrue(KeywordShieldRuntimeCache.rules.isEmpty())
        assertFalse(TelegramSearchRuntimeCache.enabled)

        // Clean initial local profile recreated
        val profile = env.db.profileDao().getProfile(GUEST_OWNER_KEY)
        assertNotNull(profile)
        assertEquals("", profile!!.displayName)
        assertFalse(profile.onboardingCompleted)
        assertEquals(0L, profile.streakStartedAtMs)
    }

    @Test
    fun backupPasswordValidatorEnforcesRules() {
        assertNotNull(BackupPasswordValidator.validateForExport("short", "short"))
        assertNotNull(BackupPasswordValidator.validateForExport("        ", "        "))
        assertNotNull(BackupPasswordValidator.validateForExport("StrongPass1!", "Mismatch1!"))
        assertNull(BackupPasswordValidator.validateForExport("StrongPass1!", "StrongPass1!"))
        assertTrue(BackupPasswordValidator.looksLikeFourDigitPin("1234"))
        assertFalse(BackupPasswordValidator.looksLikeFourDigitPin("12345678"))
        assertNotNull(BackupPasswordValidator.validateForRestore(""))
    }

    @Test
    fun settingsDataAndPrivacySectionAndExportDialogWorkInCompose() {
        var exportClicked = false
        var restoreClicked = false
        var deleteConfirmed = false

        val sampleData = EmberDashboardData(
            profile = UserProfile(displayName = "Alex", onboardingCompleted = true),
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList(),
            isGuest = true
        )

        composeRule.setContent {
            EmberTheme(reducedMotion = true) {
                SettingsScreen(
                    data = sampleData,
                    onBack = {},
                    onUpdatePreferences = { _, _ -> },
                    onRequestResetStreak = {},
                    lastBackupInfo = LastBackupInfo(
                        createdAtMs = 1_766_580_000_000L,
                        fileName = "willguard-backup-20261224.wgb",
                        totalRecords = 14,
                        formatVersion = 1
                    ),
                    onExportBackup = { exportClicked = true },
                    onRestoreBackup = { restoreClicked = true },
                    onDeleteLocalData = { deleteConfirmed = true },
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithText("Data & Privacy").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("willguard-backup-20261224.wgb • 14 records • v1")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("settings_export_backup").performScrollTo().performClick()
        assertTrue(exportClicked)

        composeRule.onNodeWithTag("settings_restore_backup").performScrollTo().performClick()
        assertTrue(restoreClicked)

        composeRule.onNodeWithTag("settings_delete_local_data").performScrollTo().performClick()
        composeRule.onNodeWithText("Delete All Local Data?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_all_local_data").performClick()
        assertTrue(deleteConfirmed)
    }

    @Test
    fun exportPasswordDialogValidatesMismatchAndSubmitsValidPassword() {
        var submittedPassword: String? = null
        composeRule.setContent {
            EmberTheme(reducedMotion = true) {
                BackupDialogsHost(
                    state = BackupDialogState.ExportPasswordPrompt,
                    onDismiss = {},
                    onExportPasswordConfirmed = { submittedPassword = it },
                    onUnlockBackup = { _, _ -> },
                    onConfirmRestore = {}
                )
            }
        }

        composeRule.onNodeWithTag("backup_export_password_input").performScrollTo().performTextInput("StrongPass1!")
        composeRule.onNodeWithTag("backup_export_confirm_input").performScrollTo().performTextInput("Different1!")
        composeRule.onNodeWithTag("backup_export_continue_button").performClick()
        composeRule.onNodeWithText("Passwords do not match.").performScrollTo().assertIsDisplayed()
        assertNull(submittedPassword)

        composeRule.onNodeWithTag("backup_export_confirm_input")
            .performScrollTo()
            .performTextReplacement("StrongPass1!")
        composeRule.onNodeWithTag("backup_export_continue_button").performClick()
        assertEquals("StrongPass1!", submittedPassword)
    }

    private suspend fun exportToBytes(manager: LocalBackupManager, password: String): ByteArray =
        ByteArrayOutputStream().use { out ->
            val res = manager.exportBackup(out, password, "1.0")
            assertTrue("Export failed: ${res.exceptionOrNull()}", res.isSuccess)
            out.toByteArray()
        }

    private fun tamperHeaderField(bytes: ByteArray, mutate: (JSONObject) -> Unit): ByteArray {
        val magicLen = BackupFormatConstants.CONTAINER_MAGIC.size
        val headerLen = ByteBuffer.wrap(bytes, magicLen, 4).int
        val headerStart = magicLen + 4
        val headerJson = JSONObject(String(bytes, headerStart, headerLen, Charsets.UTF_8))
        mutate(headerJson)
        val newHeaderBytes = headerJson.toString().toByteArray(Charsets.UTF_8)
        val remainder = bytes.copyOfRange(headerStart + headerLen, bytes.size)

        return ByteArrayOutputStream().use { out ->
            DataOutputStream(out).apply {
                write(BackupFormatConstants.CONTAINER_MAGIC)
                writeInt(newHeaderBytes.size)
                write(newHeaderBytes)
                write(remainder)
                flush()
            }
            out.toByteArray()
        }
    }

    private data class BackupTestEnv(
        val db: EmberDatabase,
        val cipher: FieldCipher,
        val secStore: LocalSecurityStore,
        val sessStore: AppSessionStore,
        val metaStore: BackupMetadataStore,
        val manager: LocalBackupManager
    )
}
