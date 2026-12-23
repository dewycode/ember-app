package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.firebase.CloudAccountSnapshot
import com.example.data.firebase.EmberCloudGateway
import com.example.data.firebase.EmberRepository
import com.example.data.firebase.RemoteSnapshotBatch
import com.example.data.local.EmberLocalStore
import com.example.data.local.EmberMigrationEngine
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalChallengeDao
import com.example.data.local.LocalChallengeEntity
import com.example.data.local.LocalHabitDayDao
import com.example.data.local.LocalHabitDayEntity
import com.example.data.local.LocalJournalDao
import com.example.data.local.LocalJournalEntryEntity
import com.example.data.local.LocalProfileDao
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalStreakRunDao
import com.example.data.local.LocalStreakRunEntity
import com.example.data.local.LocalSupportSessionDao
import com.example.data.local.LocalSupportSessionEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.MigrationStateDao
import com.example.data.local.MigrationStateEntity
import com.example.data.local.PendingSyncOpDao
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.StaticConnectivityMonitor
import com.example.data.local.SyncEntityType
import com.example.data.local.toLocalEntity
import com.example.data.model.Challenge
import com.example.data.model.ChallengeStatus
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.model.MergeStrategy
import com.example.data.model.MigrationPhase
import com.example.data.model.ProtectMode
import com.example.data.model.StreakRun
import com.example.data.model.SupportExerciseType
import com.example.data.model.SupportSession
import com.example.data.model.UserProfile
import com.example.data.security.AppSessionStore
import com.example.data.security.LocalSecurityStore
import com.example.data.security.PersistedSessionMode
import com.example.data.security.SoftwareAesFieldCipher
import com.google.firebase.Timestamp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class EmberLocalFirstAndMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class Harness(
        rootDir: File,
        existingDb: InMemoryEmberLocalStore = InMemoryEmberLocalStore(),
        val cloud: FakeEmberCloudGateway = FakeEmberCloudGateway(),
        initialOnline: Boolean = true,
        keySeed: ByteArray = ByteArray(32) { idx -> (idx + 7).toByte() }
    ) {
        val db = existingDb
        val cipher = SoftwareAesFieldCipher(keySeed)
        val connectivity = StaticConnectivityMonitor(initialOnline)
        private val storeScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
        val securityDataStore = PreferenceDataStoreFactory.create(scope = storeScope) {
            File(rootDir, "local_security.preferences_pb")
        }
        val sessionDataStore = PreferenceDataStoreFactory.create(scope = storeScope) {
            File(rootDir, "session.preferences_pb")
        }
        val securityStore = LocalSecurityStore(securityDataStore)
        val sessionStore = AppSessionStore(sessionDataStore)
        val repository = EmberRepository(db, cloud, cipher, securityStore, sessionStore, connectivity)
        val migration = EmberMigrationEngine(db, cloud, cipher, securityStore, sessionStore)

        suspend fun close() {
            repository.stopCloudSync()
            val job = storeScope.coroutineContext[kotlinx.coroutines.Job]
            job?.cancel()
            job?.join()
        }
    }

    @Test
    fun freshGuestInstallationWorksWithoutAuthOrCloudWrites() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = false)
        try {
            h.sessionStore.setGuestMode(true)
            h.repository.initializeSession(GUEST_OWNER_KEY, "")
            h.repository.completeOnboarding(
                ownerKey = GUEST_OWNER_KEY,
                startStreakNow = true,
                displayName = "Alex"
            )

            val snap = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first()
            assertTrue(snap.isGuest)
            assertEquals("Alex", snap.profile.displayName)
            assertTrue(snap.profile.onboardingCompleted)
            assertTrue(snap.profile.streakStartedAtMs > 0L)
            assertEquals(0, h.cloud.totalWriteCount)
            assertEquals(0, h.cloud.totalReadCount)
            assertEquals(PersistedSessionMode.GUEST, h.sessionStore.sessionMode.first())
        } finally {
            h.close()
        }
    }

    @Test
    fun guestDataSurvivesRestartAndWorksCompletelyOfflineWithEncryptedFields() = runBlocking {
        val sharedDb = InMemoryEmberLocalStore()
        val fixedKey = ByteArray(32) { 0x2A }
        val h1 = Harness(tempFolder.root, existingDb = sharedDb, initialOnline = false, keySeed = fixedKey)
        h1.cloud.failAllCalls = true

        h1.sessionStore.setGuestMode(true)
        h1.repository.initializeSession(GUEST_OWNER_KEY, "")
        h1.repository.completeOnboarding(GUEST_OWNER_KEY, startStreakNow = true, displayName = "GuestOne")
        h1.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-16", HabitType.EXERCISE, null, emptyList())
        h1.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-16", HabitType.LEARNING, null, emptyList())
        h1.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-16", HabitType.MINDFULNESS, null, emptyList())
        h1.repository.saveJournalEntry(
            ownerKey = GUEST_OWNER_KEY,
            existingId = null,
            section = JournalSection.JOURNAL,
            title = "Secret Title",
            body = "Private reflection body text",
            mood = "Calm",
            scheduledDateKey = "2026-12-16",
            dueTimeLabel = "21:00",
            reminderMinutesBefore = 15L,
            existingUnlockedIds = emptyList()
        )
        repeat(3) { idx ->
            h1.repository.logSupportSession(
                ownerKey = GUEST_OWNER_KEY,
                exerciseType = SupportExerciseType.PACED_BREATHING,
                durationSeconds = 90L,
                score = 80L + idx,
                urgeBefore = 7,
                urgeAfter = 2,
                outcomeNote = "Stayed grounded #$idx",
                existingUnlockedIds = emptyList()
            )
        }
        h1.repository.createChallenge(GUEST_OWNER_KEY, "7-Day Focus", "No phone late night", 7)
        h1.securityStore.savePin(GUEST_OWNER_KEY, "2580")
        h1.close()

        // Inspect raw stored DB entities before restart to prove AES-256-GCM ciphertext
        val rawJournal = sharedDb.journalDao().getAllForOwner(GUEST_OWNER_KEY).single()
        assertTrue(rawJournal.localOnly)
        assertTrue(rawJournal.title.startsWith("enc:sw1:"))
        assertFalse(rawJournal.title.contains("Secret Title"))
        assertTrue(rawJournal.body.startsWith("enc:sw1:"))
        assertFalse(rawJournal.body.contains("Private reflection"))
        val rawSession = sharedDb.supportSessionDao().getAllForOwner(GUEST_OWNER_KEY).first()
        assertTrue(rawSession.outcomeNote.startsWith("enc:sw1:"))
        assertFalse(rawSession.outcomeNote.contains("Stayed grounded"))

        // Simulated cold restart with new Harness reading the same DB + DataStore files
        val h2 = Harness(tempFolder.root, existingDb = sharedDb, initialOnline = false, keySeed = fixedKey)
        try {
            h2.cloud.failAllCalls = true
            assertEquals(PersistedSessionMode.GUEST, h2.sessionStore.sessionMode.first())
            val snap = h2.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first()
            assertEquals("GuestOne", snap.profile.displayName)
            assertEquals(1, snap.habitDays.size)
            assertTrue(snap.habitDays.single().exerciseDone)
            assertTrue(snap.profile.unlockedAchievementIds.contains(EmberRepository.ACHIEVEMENT_HABIT_TRIFECTA))
            assertTrue(snap.profile.unlockedAchievementIds.contains(EmberRepository.ACHIEVEMENT_URGE_NAVIGATOR))
            assertEquals(1, snap.journalEntries.size)
            assertEquals("Secret Title", snap.journalEntries.single().title)
            assertEquals("Private reflection body text", snap.journalEntries.single().body)
            assertEquals(3, snap.supportSessions.size)
            assertEquals(1, snap.challenges.size)
            assertTrue(h2.securityStore.verifyPin(GUEST_OWNER_KEY, "2580"))
        } finally {
            h2.close()
        }
    }

    @Test
    fun guestMigrationToNewGoogleAccountPreservesTimestampsJournalPrivacyAndLocalPin() = runBlocking {
        val h = Harness(tempFolder.root)
        try {
            val uid = "google_new_uid"
            h.cloud.signedInUid = uid
            h.sessionStore.setGuestMode(true)
            val historicalCreatedMs = 1_700_000_000_000L

            h.db.profileDao().upsert(
                UserProfile(
                    userId = GUEST_OWNER_KEY,
                    displayName = "Morgan",
                    streakStartedAtMs = historicalCreatedMs,
                    bestStreakSeconds = 172_800L,
                    onboardingCompleted = true,
                    protectMode = ProtectMode.STRICT.name
                ).toLocalEntity(
                    ownerKey = GUEST_OWNER_KEY,
                    isGuest = true,
                    cloudJournalSyncConsent = false,
                    syncStatus = LocalSyncStatus.LOCAL_ONLY,
                    nowMs = historicalCreatedMs
                )
            )
            h.db.habitDayDao().upsert(
                HabitDay(
                    id = "2026-12-10",
                    userId = GUEST_OWNER_KEY,
                    dateKey = "2026-12-10",
                    exerciseDone = true,
                    exerciseMinutes = 30L
                ).toLocalEntity(GUEST_OWNER_KEY, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = historicalCreatedMs)
            )
            h.db.journalDao().upsert(
                JournalEntry(
                    id = "je_private_1",
                    userId = GUEST_OWNER_KEY,
                    section = JournalSection.JOURNAL.name,
                    title = "Private Thought",
                    body = "Keep this on device by default"
                ).toLocalEntity(GUEST_OWNER_KEY, h.cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = historicalCreatedMs)
            )
            h.db.streakRunDao().upsert(
                StreakRun(
                    id = "run_guest_1",
                    userId = GUEST_OWNER_KEY,
                    startedAtMs = historicalCreatedMs,
                    endedAtMs = historicalCreatedMs + 86_400_000L,
                    durationSeconds = 86_400L,
                    reflectionNote = "Lesson learned"
                ).toLocalEntity(GUEST_OWNER_KEY, h.cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = historicalCreatedMs)
            )
            h.securityStore.savePin(GUEST_OWNER_KEY, "1357")

            h.migration.beginInspection(uid, "morgan@example.com")
            val state = h.migration.uiState.value
            assertEquals(MigrationPhase.AWAITING_DECISION, state.phase)
            assertFalse(state.cloudHasExistingData)
            assertEquals(MergeStrategy.UPLOAD_GUEST, state.selectedStrategy)
            assertFalse(state.includePrivateJournal)

            // Confirm WITHOUT private journal upload
            val res = h.migration.executeMigration(uid, MergeStrategy.UPLOAD_GUEST, includePrivateJournal = false)
            assertTrue(res.isSuccess)
            assertEquals(MigrationPhase.COMPLETED, h.migration.uiState.value.phase)
            assertTrue(h.cloud.readBackVerifyCalls >= 1)

            // Verify cloud received non-journal records with original IDs & historical createdAt, ZERO journals
            val cloudSnap = h.cloud.fetchCloudSnapshot(uid, fromServer = true)
            assertEquals("Morgan", cloudSnap.profile?.displayName)
            assertEquals(ProtectMode.STRICT.name, cloudSnap.profile?.protectMode)
            assertEquals(historicalCreatedMs, cloudSnap.profile?.createdAt?.toDate()?.time)
            assertEquals(listOf("2026-12-10"), cloudSnap.habitDays.map { it.dateKey })
            assertEquals(listOf("run_guest_1"), cloudSnap.streakRuns.map { it.id })
            assertEquals(historicalCreatedMs, cloudSnap.streakRuns.single().createdAt?.toDate()?.time)
            assertTrue("Private journal must NOT be uploaded without consent", cloudSnap.journalEntries.isEmpty())

            // Verify private journal stayed locally under target uid encrypted & localOnly
            val uidJournals = h.db.journalDao().getAllForOwner(uid)
            assertEquals(1, uidJournals.size)
            assertTrue(uidJournals.single().localOnly)

            // Verify PIN migrated locally to uid and guest staging completely retired
            assertTrue(h.securityStore.verifyPin(uid, "1357"))
            assertFalse(h.securityStore.hasLocalPin(GUEST_OWNER_KEY))
            assertNull(h.db.profileDao().getProfile(GUEST_OWNER_KEY))
            assertTrue(h.db.habitDayDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())
            assertEquals(PersistedSessionMode.NONE, h.sessionStore.sessionMode.first())
        } finally {
            h.close()
        }
    }

    @Test
    fun guestMigrationToExistingCloudAccountSupportsMergeKeepCloudAndReplaceWithoutDuplicates() = runBlocking {
        // Test MERGE_COMBINE
        val h = Harness(tempFolder.root)
        try {
            val uid = "existing_google_uid"
            h.cloud.signedInUid = uid
            val earlierMs = 1_700_000_000_000L
            val laterMs = 1_700_500_000_000L

            h.cloud.seedAccount(
                uid = uid,
                snapshot = CloudAccountSnapshot(
                    profile = UserProfile(
                        id = uid,
                        userId = uid,
                        displayName = "CloudAlex",
                        streakStartedAtMs = earlierMs,
                        bestStreakSeconds = 500L,
                        onboardingCompleted = true,
                        completedLessonIds = listOf("lesson_urge_surfing"),
                        unlockedAchievementIds = listOf("first_24h"),
                        createdAt = Timestamp(Date(earlierMs))
                    ),
                    habitDays = listOf(
                        HabitDay(
                            id = "2026-12-15",
                            userId = uid,
                            dateKey = "2026-12-15",
                            learningDone = true,
                            learningMinutes = 25L,
                            createdAt = Timestamp(Date(earlierMs))
                        )
                    ),
                    streakRuns = listOf(
                        StreakRun(id = "run_cloud_1", userId = uid, startedAtMs = earlierMs, endedAtMs = earlierMs + 500_000L, durationSeconds = 500L)
                    ),
                    journalEntries = listOf(
                        JournalEntry(id = "je_cloud_1", userId = uid, title = "Cloud Note", body = "Already synced")
                    ),
                    challenges = listOf(
                        Challenge(id = "chal_1", userId = uid, title = "7-Day", targetDays = 7L, completedDays = 7L, status = ChallengeStatus.COMPLETED.name)
                    )
                )
            )

            // Seed guest progress with overlapping habit date and unique records
            h.db.profileDao().upsert(
                UserProfile(
                    userId = GUEST_OWNER_KEY,
                    displayName = "",
                    streakStartedAtMs = laterMs,
                    bestStreakSeconds = 2_000L,
                    onboardingCompleted = true,
                    completedLessonIds = listOf("lesson_cue_routine"),
                    unlockedAchievementIds = listOf("seven_days")
                ).toLocalEntity(GUEST_OWNER_KEY, isGuest = true, cloudJournalSyncConsent = false, syncStatus = LocalSyncStatus.LOCAL_ONLY, nowMs = laterMs)
            )
            h.db.habitDayDao().upsert(
                HabitDay(
                    id = "2026-12-15",
                    userId = GUEST_OWNER_KEY,
                    dateKey = "2026-12-15",
                    exerciseDone = true,
                    exerciseMinutes = 30L
                ).toLocalEntity(GUEST_OWNER_KEY, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = laterMs)
            )
            h.db.streakRunDao().upsert(
                StreakRun(id = "run_guest_2", userId = GUEST_OWNER_KEY, startedAtMs = laterMs, endedAtMs = laterMs + 2000_000L, durationSeconds = 2000L)
                    .toLocalEntity(GUEST_OWNER_KEY, h.cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = laterMs)
            )
            // Duplicate completed challenge with lower local count should NOT overwrite completed cloud challenge
            h.db.challengeDao().upsert(
                Challenge(id = "chal_1", userId = GUEST_OWNER_KEY, title = "7-Day", targetDays = 7L, completedDays = 3L, status = ChallengeStatus.ACTIVE.name)
                    .toLocalEntity(GUEST_OWNER_KEY, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = laterMs)
            )
            h.db.journalDao().upsert(
                JournalEntry(id = "je_guest_1", userId = GUEST_OWNER_KEY, title = "Local Guest Note", body = "Stays local")
                    .toLocalEntity(GUEST_OWNER_KEY, h.cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = laterMs)
            )

            h.migration.beginInspection(uid, "alex@example.com")
            assertTrue(h.migration.uiState.value.cloudHasExistingData)
            assertEquals(MergeStrategy.MERGE_COMBINE, h.migration.uiState.value.selectedStrategy)

            val res = h.migration.executeMigration(uid, MergeStrategy.MERGE_COMBINE, includePrivateJournal = false)
            assertTrue(res.isSuccess)

            val mergedCloud = h.cloud.fetchCloudSnapshot(uid, fromServer = true)
            assertEquals("CloudAlex", mergedCloud.profile?.displayName)
            assertEquals(earlierMs, mergedCloud.profile?.streakStartedAtMs)
            assertEquals(2_000L, mergedCloud.profile?.bestStreakSeconds)
            assertEquals(setOf("lesson_urge_surfing", "lesson_cue_routine"), mergedCloud.profile?.completedLessonIds?.toSet())
            assertEquals(setOf("first_24h", "seven_days"), mergedCloud.profile?.unlockedAchievementIds?.toSet())

            val mergedDay = mergedCloud.habitDays.single { it.dateKey == "2026-12-15" }
            assertTrue(mergedDay.learningDone && mergedDay.exerciseDone)
            assertEquals(setOf("run_cloud_1", "run_guest_2"), mergedCloud.streakRuns.map { it.id }.toSet())
            assertEquals(ChallengeStatus.COMPLETED.name, mergedCloud.challenges.single { it.id == "chal_1" }.status)
            assertEquals(listOf("je_cloud_1"), mergedCloud.journalEntries.map { it.id })

            // Guest local-only journal remained on device alongside cloud journal under target UID
            val localSnap = h.repository.observeDashboard(uid).filterNotNull().first()
            assertEquals(setOf("je_cloud_1", "je_guest_1"), localSnap.journalEntries.map { it.id }.toSet())
            assertEquals(setOf("je_guest_1"), localSnap.localOnlyJournalIds)

            // Also verify REPLACE_CLOUD_WITH_GUEST deletes stale cloud journal when consented
            h.db.profileDao().upsert(
                UserProfile(userId = GUEST_OWNER_KEY, displayName = "GuestOverwrite", onboardingCompleted = true)
                    .toLocalEntity(GUEST_OWNER_KEY, isGuest = true, cloudJournalSyncConsent = false, syncStatus = LocalSyncStatus.LOCAL_ONLY, nowMs = laterMs)
            )
            h.db.journalDao().upsert(
                JournalEntry(id = "je_guest_override", userId = GUEST_OWNER_KEY, title = "Override", body = "New body")
                    .toLocalEntity(GUEST_OWNER_KEY, h.cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = laterMs)
            )
            val replaceRes = h.migration.executeMigration(uid, MergeStrategy.REPLACE_CLOUD_WITH_GUEST, includePrivateJournal = true)
            assertTrue(replaceRes.isSuccess)
            val replacedCloud = h.cloud.fetchCloudSnapshot(uid, fromServer = true)
            assertEquals("GuestOverwrite", replacedCloud.profile?.displayName)
            assertEquals(listOf("je_guest_override"), replacedCloud.journalEntries.map { it.id })

            // And KEEP_CLOUD_ONLY preserves cloud and drops guest staging
            h.db.profileDao().upsert(
                UserProfile(userId = GUEST_OWNER_KEY, displayName = "ShouldDiscard", onboardingCompleted = true)
                    .toLocalEntity(GUEST_OWNER_KEY, isGuest = true, cloudJournalSyncConsent = false, syncStatus = LocalSyncStatus.LOCAL_ONLY, nowMs = laterMs)
            )
            val keepRes = h.migration.executeMigration(uid, MergeStrategy.KEEP_CLOUD_ONLY, includePrivateJournal = false)
            assertTrue(keepRes.isSuccess)
            assertEquals("GuestOverwrite", h.cloud.fetchCloudSnapshot(uid, fromServer = true).profile?.displayName)
            assertNull(h.db.profileDao().getProfile(GUEST_OWNER_KEY))
        } finally {
            h.close()
        }
    }

    @Test
    fun interruptedMigrationAndFailedVerificationPreserveGuestDataAndResumeWithoutDuplicates() = runBlocking {
        val h = Harness(tempFolder.root)
        try {
            val uid = "retry_uid"
            h.cloud.signedInUid = uid
            h.sessionStore.setGuestMode(true)
            h.repository.initializeSession(GUEST_OWNER_KEY, "")
            h.repository.completeOnboarding(GUEST_OWNER_KEY, true, "RetryUser")
            h.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-14", HabitType.EXERCISE, null, emptyList())
            h.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-15", HabitType.LEARNING, null, emptyList())
            h.repository.createChallenge(GUEST_OWNER_KEY, "Challenge A", "Desc", 7)

            // Inject failure on 3rd cloud write (mid-upload)
            h.cloud.failOnWriteCallNumber = 3
            val failedRes = h.migration.executeMigration(uid, MergeStrategy.UPLOAD_GUEST, includePrivateJournal = false)
            assertTrue(failedRes.isFailure)
            assertEquals(MigrationPhase.FAILED, h.migration.uiState.value.phase)

            // Guest data must be 100% preserved and resumable checkpoint recorded
            assertNotNull(h.db.profileDao().getProfile(GUEST_OWNER_KEY))
            assertEquals(2, h.db.habitDayDao().getAllForOwner(GUEST_OWNER_KEY).size)
            assertNotNull(h.migration.getResumableMigration(uid))
            val writesBeforeRetry = h.cloud.totalWriteCount

            // Clear write failure, but make read-back verification fail (drop habit on server read)
            h.cloud.failOnWriteCallNumber = null
            h.cloud.omitHabitsOnServerRead = true
            val verifyFailRes = h.migration.executeMigration(uid, MergeStrategy.UPLOAD_GUEST, includePrivateJournal = false)
            assertTrue(verifyFailRes.isFailure)
            assertNotNull("Guest data must remain intact if server verification fails", h.db.profileDao().getProfile(GUEST_OWNER_KEY))

            // Allow verification to succeed and resume migration
            h.cloud.omitHabitsOnServerRead = false
            val writesAfterVerifyFail = h.cloud.totalWriteCount
            val resumeRes = h.migration.executeMigration(uid, MergeStrategy.UPLOAD_GUEST, includePrivateJournal = false)
            assertTrue(resumeRes.isSuccess)
            assertEquals(MigrationPhase.COMPLETED, h.migration.uiState.value.phase)
            // Already checkpointed writes were NOT repeated on retry
            assertEquals(writesAfterVerifyFail, h.cloud.totalWriteCount)
            assertTrue(writesBeforeRetry >= 2)
            assertNull(h.migration.getResumableMigration(uid))
            assertNull(h.db.profileDao().getProfile(GUEST_OWNER_KEY))
        } finally {
            h.close()
        }
    }

    @Test
    fun pendingQueueCoalescesDuplicatesPreventsStaleOverwriteAndFlushesOnReconnect() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = false)
        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val uid = "sync_uid"
            h.cloud.signedInUid = uid
            h.repository.initializeSession(uid, "Sam", syncScope)
            delay(50)

            // Repeated edits while offline must coalesce into 1 op per entity
            h.repository.completeOnboarding(uid, startStreakNow = true, displayName = "Sam", syncScope = syncScope)
            h.repository.updatePreferences(uid, displayName = "Sam Updated", syncScope = syncScope)
            h.repository.toggleHabit(uid, "2026-12-16", HabitType.EXERCISE, null, emptyList(), syncScope)
            h.repository.toggleHabit(uid, "2026-12-16", HabitType.LEARNING, null, emptyList(), syncScope)

            val pendingOps = h.db.pendingSyncOpDao().getAllForOwner(uid)
            assertEquals(2, pendingOps.size)
            assertEquals(0, h.cloud.totalWriteCount)

            // Remote stale snapshot arrives before reconnect flush — must NOT overwrite local pending changes
            h.cloud.emitProfile(uid, RemoteSnapshotBatch(listOf(UserProfile(id = uid, userId = uid, displayName = "OldCloudName")), hasPendingWrites = false, isFromCache = false))
            delay(50)
            assertEquals("Sam Updated", h.db.profileDao().getProfile(uid)?.displayName)

            // Snapshots with hasPendingWrites = true must be ignored
            h.cloud.emitHabitDays(uid, RemoteSnapshotBatch(listOf(HabitDay(id = "2026-12-16", userId = uid, dateKey = "2026-12-16", exerciseDone = false)), hasPendingWrites = true, isFromCache = true))
            delay(50)
            assertTrue(h.db.habitDayDao().getByDateKey(uid, "2026-12-16")?.exerciseDone == true)

            // Bring network back online -> auto-flush executes cleanly
            h.connectivity.setOnline(true)
            delay(150)

            assertTrue(h.db.pendingSyncOpDao().getAllForOwner(uid).isEmpty())
            val cloudSnap = h.cloud.fetchCloudSnapshot(uid, fromServer = true)
            assertEquals("Sam Updated", cloudSnap.profile?.displayName)
            assertTrue(cloudSnap.habitDays.single().exerciseDone && cloudSnap.habitDays.single().learningDone)

            // Multi-device update: Device B adds a synced journal + modifies habit, and later deletes synced journal
            val localPrivateId = "je_device_local"
            h.repository.saveJournalEntry(
                ownerKey = uid,
                existingId = localPrivateId,
                section = JournalSection.JOURNAL,
                title = "Local Private",
                body = "Never synced",
                mood = "",
                scheduledDateKey = "",
                dueTimeLabel = "",
                reminderMinutesBefore = 0L,
                existingUnlockedIds = emptyList(),
                syncScope = syncScope
            )
            // Keep consent false so localPrivateId stays localOnly = true, while remote synced journal arrives from Device B
            val remoteSyncedJournal = JournalEntry(id = "je_remote_b", userId = uid, title = "From Device B", body = "Shared")
            h.cloud.emitJournalEntries(uid, RemoteSnapshotBatch(listOf(remoteSyncedJournal), hasPendingWrites = false, isFromCache = false))
            delay(80)
            assertNotNull(h.db.journalDao().getById(uid, "je_remote_b"))
            assertNotNull(h.db.journalDao().getById(uid, localPrivateId))

            // Device B deletes je_remote_b -> local synced copy disappears, but localPrivateId stays untouched!
            h.cloud.emitJournalEntries(uid, RemoteSnapshotBatch(emptyList(), hasPendingWrites = false, isFromCache = false))
            delay(80)
            assertNull(h.db.journalDao().getById(uid, "je_remote_b"))
            assertNotNull(h.db.journalDao().getById(uid, localPrivateId))
            // Confirm no sync loop re-queued pending ops from remote hydration
            assertTrue(h.db.pendingSyncOpDao().getAllForOwner(uid).isEmpty())
        } finally {
            h.close()
            syncScope.cancel()
        }
    }

    @Test
    fun accountIsolationDeletionAndExistingAuthenticatedUpgradeHydrationWork() = runBlocking {
        val h = Harness(tempFolder.root)
        val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val uidUpgrade = "existing_upgrade_uid"
            h.cloud.signedInUid = uidUpgrade
            h.cloud.seedAccount(
                uid = uidUpgrade,
                snapshot = CloudAccountSnapshot(
                    profile = UserProfile(id = uidUpgrade, userId = uidUpgrade, displayName = "UpgradedUser", onboardingCompleted = true, bestStreakSeconds = 999L),
                    habitDays = listOf(HabitDay(id = "2026-12-11", userId = uidUpgrade, dateKey = "2026-12-11", mindfulnessDone = true)),
                    journalEntries = listOf(JournalEntry(id = "je_existing", userId = uidUpgrade, title = "Existing Cloud Note", body = "Body"))
                )
            )
            h.repository.initializeSession(uidUpgrade, "", syncScope)
            delay(100)

            val upgradedSnap = h.repository.observeDashboard(uidUpgrade)
                .filterNotNull()
                .first { it.journalEntries.isNotEmpty() && it.habitDays.isNotEmpty() }
            assertEquals("UpgradedUser", upgradedSnap.profile.displayName)
            assertTrue("Existing cloud journals must enable journal sync consent on upgrade", upgradedSnap.cloudJournalSyncConsent)
            assertEquals(1, upgradedSnap.habitDays.size)
            assertEquals(1, upgradedSnap.journalEntries.size)

            // Separate account B remains isolated
            val uidB = "second_uid"
            h.cloud.signedInUid = uidB
            h.repository.initializeSession(uidB, "Second", syncScope)
            h.repository.completeOnboarding(uidB, false, "SecondUser", syncScope = syncScope)
            delay(80)

            // Deleting local data for uidUpgrade removes only local Room data and keeps cloud intact
            h.repository.deleteLocalData(uidUpgrade)
            assertNull(h.db.profileDao().getProfile(uidUpgrade))
            assertNotNull(h.db.profileDao().getProfile(uidB))
            assertNotNull(h.cloud.fetchCloudSnapshot(uidUpgrade, fromServer = true).profile)

            // Deleting account + local data for uidB removes both cloud and local
            h.repository.deleteAccountAndLocalData(uidB)
            assertNull(h.db.profileDao().getProfile(uidB))
            assertNull(h.cloud.fetchCloudSnapshot(uidB, fromServer = true).profile)
        } finally {
            h.close()
            syncScope.cancel()
        }
    }

    @Test
    fun offlineSignedInColdStartCreatesLocalProfileInsteadOfHanging() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = false)
        val syncScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        try {
            val uid = "offline_signed_in_uid"
            h.cloud.signedInUid = uid
            val res = h.repository.initializeSession(uid, "OfflineUser", syncScope)
            assertTrue(res.isSuccess)
            val profile = h.db.profileDao().getProfile(uid)
            assertNotNull("Offline cold start must create a local profile", profile)
            assertEquals("OfflineUser", profile?.displayName)
            assertFalse(profile?.isGuest ?: true)
        } finally {
            h.close()
            syncScope.cancel()
        }
    }

    @Test
    fun failingSnapshotListenerReportsErrorWithoutStoppingOtherListeners() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = true)
        val syncScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        try {
            val uid = "listener_error_uid"
            h.cloud.signedInUid = uid
            h.cloud.throwOnProfileObserve = true
            h.cloud.seedAccount(
                uid = uid,
                snapshot = CloudAccountSnapshot(
                    profile = UserProfile(id = uid, userId = uid, displayName = "LocalSafe", onboardingCompleted = true),
                    habitDays = listOf(HabitDay(id = "2026-12-20", userId = uid, dateKey = "2026-12-20", exerciseDone = true))
                )
            )
            h.db.profileDao().upsert(
                UserProfile(id = uid, userId = uid, displayName = "LocalSafe", onboardingCompleted = true)
                    .toLocalEntity(uid, isGuest = false, cloudJournalSyncConsent = false, syncStatus = LocalSyncStatus.SYNCED, lastSyncedAtMs = 1L, nowMs = 1L)
            )

            h.repository.startCloudSync(uid, "LocalSafe", syncScope)
            delay(80)

            val snap = h.repository.observeDashboard(uid).filterNotNull().first { it.habitDays.isNotEmpty() }
            assertEquals(1, snap.habitDays.size)
            assertNotNull("Profile listener error should surface in syncSummary.lastError", snap.syncSummary.lastError)
            assertEquals("LocalSafe", snap.profile.displayName)
        } finally {
            h.close()
            syncScope.cancel()
        }
    }

    @Test
    fun remoteJournalBatchDoesNotOverrideExplicitLocalOnlyOptOut() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = true)
        val syncScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
        try {
            val uid = "consent_opt_out_uid"
            h.cloud.signedInUid = uid
            h.db.profileDao().upsert(
                UserProfile(id = uid, userId = uid, displayName = "OptOutUser", onboardingCompleted = true)
                    .toLocalEntity(
                        ownerKey = uid,
                        isGuest = false,
                        cloudJournalSyncConsent = false,
                        syncStatus = LocalSyncStatus.SYNCED,
                        lastSyncedAtMs = 5000L,
                        nowMs = 5000L
                    )
            )
            h.db.journalDao().upsert(
                JournalEntry(id = "local_private_1", userId = uid, title = "Private Only", body = "Stay on device")
                    .toLocalEntity(uid, h.cipher, LocalSyncStatus.LOCAL_ONLY, localOnly = true, nowMs = 5000L)
            )
            h.cloud.seedAccount(
                uid = uid,
                snapshot = CloudAccountSnapshot(
                    profile = UserProfile(id = uid, userId = uid, displayName = "OptOutUser", onboardingCompleted = true),
                    journalEntries = listOf(JournalEntry(id = "remote_1", userId = uid, title = "Old Cloud Entry", body = "Cloud"))
                )
            )

            h.repository.startCloudSync(uid, "OptOutUser", syncScope)
            delay(80)

            val profile = h.db.profileDao().getProfile(uid)
            assertFalse("Explicit local-only opt-out must not be overridden", profile?.cloudJournalSyncConsent ?: true)
            val journals = h.db.journalDao().getAllForOwner(uid)
            assertTrue(journals.any { it.id == "local_private_1" && it.localOnly })
        } finally {
            h.close()
            syncScope.cancel()
        }
    }

    // -------------------------------------------------------------------------
    // Pure-JVM in-memory implementations of Room DAO interfaces & Cloud Gateway
    // -------------------------------------------------------------------------

    private class InMemoryEmberLocalStore : EmberLocalStore {
        private val profileDaoImpl = FakeProfileDao()
        private val habitDaoImpl = FakeHabitDayDao()
        private val runDaoImpl = FakeStreakRunDao()
        private val journalDaoImpl = FakeJournalDao()
        private val sessionDaoImpl = FakeSupportSessionDao()
        private val challengeDaoImpl = FakeChallengeDao()
        private val opDaoImpl = FakePendingSyncOpDao()
        private val migrationDaoImpl = FakeMigrationStateDao()

        override fun profileDao(): LocalProfileDao = profileDaoImpl
        override fun habitDayDao(): LocalHabitDayDao = habitDaoImpl
        override fun streakRunDao(): LocalStreakRunDao = runDaoImpl
        override fun journalDao(): LocalJournalDao = journalDaoImpl
        override fun supportSessionDao(): LocalSupportSessionDao = sessionDaoImpl
        override fun challengeDao(): LocalChallengeDao = challengeDaoImpl
        override fun pendingSyncOpDao(): PendingSyncOpDao = opDaoImpl
        override fun migrationStateDao(): MigrationStateDao = migrationDaoImpl
    }

    private class FakeProfileDao : LocalProfileDao {
        private val state = MutableStateFlow<Map<String, LocalProfileEntity>>(emptyMap())
        override fun observeProfile(ownerKey: String): Flow<LocalProfileEntity?> = state.map { it[ownerKey] }
        override suspend fun getProfile(ownerKey: String): LocalProfileEntity? = state.value[ownerKey]
        override suspend fun upsert(profile: LocalProfileEntity) {
            state.value = state.value + (profile.ownerKey to profile)
        }
        override suspend fun deleteByOwner(ownerKey: String) {
            state.value = state.value - ownerKey
        }
    }

    private class FakeHabitDayDao : LocalHabitDayDao {
        private val state = MutableStateFlow<Map<Pair<String, String>, LocalHabitDayEntity>>(emptyMap())
        override fun observeHabitDays(ownerKey: String): Flow<List<LocalHabitDayEntity>> = state.map { map ->
            map.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.dateKey }.take(180)
        }
        override suspend fun getAllForOwner(ownerKey: String): List<LocalHabitDayEntity> =
            state.value.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.dateKey }
        override suspend fun getByDateKey(ownerKey: String, dateKey: String): LocalHabitDayEntity? =
            state.value[ownerKey to dateKey]
        override suspend fun upsert(day: LocalHabitDayEntity) {
            state.value = state.value + ((day.ownerKey to day.dateKey) to day)
        }
        override suspend fun upsertAll(days: List<LocalHabitDayEntity>) {
            val next = state.value.toMutableMap()
            days.forEach { next[it.ownerKey to it.dateKey] = it }
            state.value = next
        }
        override suspend fun deleteAllForOwner(ownerKey: String) {
            state.value = state.value.filterKeys { it.first != ownerKey }
        }
    }

    private class FakeStreakRunDao : LocalStreakRunDao {
        private val state = MutableStateFlow<Map<String, LocalStreakRunEntity>>(emptyMap())
        override fun observeStreakRuns(ownerKey: String): Flow<List<LocalStreakRunEntity>> = state.map { map ->
            map.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.endedAtMs }.take(50)
        }
        override suspend fun getAllForOwner(ownerKey: String): List<LocalStreakRunEntity> =
            state.value.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.endedAtMs }
        override suspend fun getById(ownerKey: String, id: String): LocalStreakRunEntity? =
            state.value[id]?.takeIf { it.ownerKey == ownerKey }
        override suspend fun upsert(run: LocalStreakRunEntity) {
            state.value = state.value + (run.id to run)
        }
        override suspend fun upsertAll(runs: List<LocalStreakRunEntity>) {
            val next = state.value.toMutableMap()
            runs.forEach { next[it.id] = it }
            state.value = next
        }
        override suspend fun deleteAllForOwner(ownerKey: String) {
            state.value = state.value.filterValues { it.ownerKey != ownerKey }
        }
    }

    private class FakeJournalDao : LocalJournalDao {
        private val state = MutableStateFlow<Map<String, LocalJournalEntryEntity>>(emptyMap())
        override fun observeEntries(ownerKey: String): Flow<List<LocalJournalEntryEntity>> = state.map { map ->
            map.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.createdAtMs }
        }
        override suspend fun getAllForOwner(ownerKey: String): List<LocalJournalEntryEntity> =
            state.value.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.createdAtMs }
        override suspend fun countActiveForOwner(ownerKey: String): Int = getAllForOwner(ownerKey).size
        override suspend fun getById(ownerKey: String, id: String): LocalJournalEntryEntity? =
            state.value[id]?.takeIf { it.ownerKey == ownerKey }
        override suspend fun upsert(entry: LocalJournalEntryEntity) {
            state.value = state.value + (entry.id to entry)
        }
        override suspend fun upsertAll(entries: List<LocalJournalEntryEntity>) {
            val next = state.value.toMutableMap()
            entries.forEach { next[it.id] = it }
            state.value = next
        }
        override suspend fun deleteById(ownerKey: String, id: String) {
            val existing = state.value[id]
            if (existing?.ownerKey == ownerKey) state.value = state.value - id
        }
        override suspend fun deleteSyncedAbsentFromRemote(ownerKey: String, remoteIds: List<String>) {
            val keep = remoteIds.toSet()
            state.value = state.value.filterValues {
                !(it.ownerKey == ownerKey && !it.localOnly && it.syncStatus == LocalSyncStatus.SYNCED.name && it.id !in keep)
            }
        }
        override suspend fun deleteAllSyncedNonLocalOnly(ownerKey: String) {
            state.value = state.value.filterValues {
                !(it.ownerKey == ownerKey && !it.localOnly && it.syncStatus == LocalSyncStatus.SYNCED.name)
            }
        }
        override suspend fun deleteAllForOwner(ownerKey: String) {
            state.value = state.value.filterValues { it.ownerKey != ownerKey }
        }
    }

    private class FakeSupportSessionDao : LocalSupportSessionDao {
        private val state = MutableStateFlow<Map<String, LocalSupportSessionEntity>>(emptyMap())
        override fun observeSessions(ownerKey: String): Flow<List<LocalSupportSessionEntity>> = state.map { map ->
            map.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.createdAtMs }
        }
        override suspend fun getAllForOwner(ownerKey: String): List<LocalSupportSessionEntity> =
            state.value.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.createdAtMs }
        override suspend fun countActiveForOwner(ownerKey: String): Int = getAllForOwner(ownerKey).size
        override suspend fun getById(ownerKey: String, id: String): LocalSupportSessionEntity? =
            state.value[id]?.takeIf { it.ownerKey == ownerKey }
        override suspend fun upsert(session: LocalSupportSessionEntity) {
            state.value = state.value + (session.id to session)
        }
        override suspend fun upsertAll(sessions: List<LocalSupportSessionEntity>) {
            val next = state.value.toMutableMap()
            sessions.forEach { next[it.id] = it }
            state.value = next
        }
        override suspend fun deleteSyncedAbsentFromRemote(ownerKey: String, remoteIds: List<String>) {
            val keep = remoteIds.toSet()
            state.value = state.value.filterValues {
                !(it.ownerKey == ownerKey && !it.localOnly && it.syncStatus == LocalSyncStatus.SYNCED.name && it.id !in keep)
            }
        }
        override suspend fun deleteAllSyncedNonLocalOnly(ownerKey: String) {
            state.value = state.value.filterValues {
                !(it.ownerKey == ownerKey && !it.localOnly && it.syncStatus == LocalSyncStatus.SYNCED.name)
            }
        }
        override suspend fun deleteAllForOwner(ownerKey: String) {
            state.value = state.value.filterValues { it.ownerKey != ownerKey }
        }
    }

    private class FakeChallengeDao : LocalChallengeDao {
        private val state = MutableStateFlow<Map<String, LocalChallengeEntity>>(emptyMap())
        override fun observeChallenges(ownerKey: String): Flow<List<LocalChallengeEntity>> = state.map { map ->
            map.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.createdAtMs }
        }
        override suspend fun getAllForOwner(ownerKey: String): List<LocalChallengeEntity> =
            state.value.values.filter { it.ownerKey == ownerKey && it.syncStatus != LocalSyncStatus.PENDING_DELETE.name }
                .sortedByDescending { it.createdAtMs }
        override suspend fun getById(ownerKey: String, id: String): LocalChallengeEntity? =
            state.value[id]?.takeIf { it.ownerKey == ownerKey }
        override suspend fun upsert(challenge: LocalChallengeEntity) {
            state.value = state.value + (challenge.id to challenge)
        }
        override suspend fun upsertAll(challenges: List<LocalChallengeEntity>) {
            val next = state.value.toMutableMap()
            challenges.forEach { next[it.id] = it }
            state.value = next
        }
        override suspend fun deleteSyncedAbsentFromRemote(ownerKey: String, remoteIds: List<String>) {
            val keep = remoteIds.toSet()
            state.value = state.value.filterValues {
                !(it.ownerKey == ownerKey && !it.localOnly && it.syncStatus == LocalSyncStatus.SYNCED.name && it.id !in keep)
            }
        }
        override suspend fun deleteAllSyncedNonLocalOnly(ownerKey: String) {
            state.value = state.value.filterValues {
                !(it.ownerKey == ownerKey && !it.localOnly && it.syncStatus == LocalSyncStatus.SYNCED.name)
            }
        }
        override suspend fun deleteAllForOwner(ownerKey: String) {
            state.value = state.value.filterValues { it.ownerKey != ownerKey }
        }
    }

    private class FakePendingSyncOpDao : PendingSyncOpDao {
        private val state = MutableStateFlow<Map<String, PendingSyncOpEntity>>(emptyMap())
        override fun observeForOwner(ownerKey: String): Flow<List<PendingSyncOpEntity>> = state.map { map ->
            map.values.filter { it.ownerKey == ownerKey }.sortedBy { it.queuedAtMs }
        }
        override suspend fun getAllForOwner(ownerKey: String): List<PendingSyncOpEntity> =
            state.value.values.filter { it.ownerKey == ownerKey }.sortedBy { it.queuedAtMs }
        override suspend fun getByOpKey(opKey: String): PendingSyncOpEntity? = state.value[opKey]
        override fun observeCountForOwner(ownerKey: String): Flow<Int> = state.map { map ->
            map.values.count { it.ownerKey == ownerKey }
        }
        override suspend fun upsert(op: PendingSyncOpEntity) {
            state.value = state.value + (op.opKey to op)
        }
        override suspend fun deleteByOpKey(opKey: String) {
            state.value = state.value - opKey
        }
        override suspend fun deleteAllForOwner(ownerKey: String) {
            state.value = state.value.filterValues { it.ownerKey != ownerKey }
        }
    }

    private class FakeMigrationStateDao : MigrationStateDao {
        private val state = MutableStateFlow<Map<String, MigrationStateEntity>>(emptyMap())
        override suspend fun getByTargetUid(targetUid: String): MigrationStateEntity? = state.value[targetUid]
        override suspend fun getLatestResumable(): MigrationStateEntity? = state.value.values.maxByOrNull { it.updatedAtMs }
        override suspend fun upsert(state: MigrationStateEntity) {
            this.state.value = this.state.value + (state.targetUid to state)
        }
        override suspend fun deleteByTargetUid(targetUid: String) {
            state.value = state.value - targetUid
        }
        override suspend fun clearAll() {
            state.value = emptyMap()
        }
    }

    private class FakeEmberCloudGateway : EmberCloudGateway {
        var signedInUid: String? = null
        var failAllCalls: Boolean = false
        var throwOnProfileObserve: Boolean = false
        var failOnWriteCallNumber: Int? = null
        var omitHabitsOnServerRead: Boolean = false
        var totalWriteCount: Int = 0
            private set
        var totalReadCount: Int = 0
            private set
        var readBackVerifyCalls: Int = 0
            private set

        private val accounts = mutableMapOf<String, CloudAccountSnapshot>()
        private val profileFlows = mutableMapOf<String, MutableStateFlow<RemoteSnapshotBatch<UserProfile>>>()
        private val habitFlows = mutableMapOf<String, MutableStateFlow<RemoteSnapshotBatch<HabitDay>>>()
        private val runFlows = mutableMapOf<String, MutableStateFlow<RemoteSnapshotBatch<StreakRun>>>()
        private val journalFlows = mutableMapOf<String, MutableStateFlow<RemoteSnapshotBatch<JournalEntry>>>()
        private val sessionFlows = mutableMapOf<String, MutableStateFlow<RemoteSnapshotBatch<SupportSession>>>()
        private val challengeFlows = mutableMapOf<String, MutableStateFlow<RemoteSnapshotBatch<Challenge>>>()

        private fun checkAccess() {
            if (failAllCalls) error("Offline: cloud gateway unavailable")
        }

        private fun recordWrite() {
            checkAccess()
            totalWriteCount += 1
            if (failOnWriteCallNumber != null && totalWriteCount == failOnWriteCallNumber) {
                error("Simulated transient upload failure on write #$totalWriteCount")
            }
        }

        fun seedAccount(uid: String, snapshot: CloudAccountSnapshot) {
            accounts[uid] = snapshot
            profileFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(emptyList(), false, false)) }.value =
                RemoteSnapshotBatch(listOfNotNull(snapshot.profile), false, false)
            habitFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(emptyList(), false, false)) }.value =
                RemoteSnapshotBatch(snapshot.habitDays, false, false)
            runFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(emptyList(), false, false)) }.value =
                RemoteSnapshotBatch(snapshot.streakRuns, false, false)
            journalFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(emptyList(), false, false)) }.value =
                RemoteSnapshotBatch(snapshot.journalEntries, false, false)
            sessionFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(emptyList(), false, false)) }.value =
                RemoteSnapshotBatch(snapshot.supportSessions, false, false)
            challengeFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(emptyList(), false, false)) }.value =
                RemoteSnapshotBatch(snapshot.challenges, false, false)
        }

        fun emitProfile(uid: String, batch: RemoteSnapshotBatch<UserProfile>) {
            profileFlows.getOrPut(uid) { MutableStateFlow(batch) }.value = batch
        }

        fun emitHabitDays(uid: String, batch: RemoteSnapshotBatch<HabitDay>) {
            habitFlows.getOrPut(uid) { MutableStateFlow(batch) }.value = batch
        }

        fun emitJournalEntries(uid: String, batch: RemoteSnapshotBatch<JournalEntry>) {
            journalFlows.getOrPut(uid) { MutableStateFlow(batch) }.value = batch
        }

        override fun currentUserId(): String? = signedInUid

        override fun observeProfile(uid: String): Flow<RemoteSnapshotBatch<UserProfile>> =
            if (throwOnProfileObserve) {
                kotlinx.coroutines.flow.flow { throw IllegalStateException("Simulated profile listener error") }
            } else {
                profileFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(listOfNotNull(accounts[uid]?.profile), false, false)) }
            }

        override fun observeHabitDays(uid: String): Flow<RemoteSnapshotBatch<HabitDay>> =
            habitFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(accounts[uid]?.habitDays.orEmpty(), false, false)) }

        override fun observeStreakRuns(uid: String): Flow<RemoteSnapshotBatch<StreakRun>> =
            runFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(accounts[uid]?.streakRuns.orEmpty(), false, false)) }

        override fun observeJournalEntries(uid: String): Flow<RemoteSnapshotBatch<JournalEntry>> =
            journalFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(accounts[uid]?.journalEntries.orEmpty(), false, false)) }

        override fun observeSupportSessions(uid: String): Flow<RemoteSnapshotBatch<SupportSession>> =
            sessionFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(accounts[uid]?.supportSessions.orEmpty(), false, false)) }

        override fun observeChallenges(uid: String): Flow<RemoteSnapshotBatch<Challenge>> =
            challengeFlows.getOrPut(uid) { MutableStateFlow(RemoteSnapshotBatch(accounts[uid]?.challenges.orEmpty(), false, false)) }

        override suspend fun fetchCloudSnapshot(uid: String, fromServer: Boolean): CloudAccountSnapshot {
            checkAccess()
            totalReadCount += 1
            if (fromServer) readBackVerifyCalls += 1
            val snap = accounts[uid] ?: CloudAccountSnapshot()
            return if (fromServer && omitHabitsOnServerRead) snap.copy(habitDays = emptyList()) else snap
        }

        override suspend fun ensureProfileCleanAndCheckLegacyPin(uid: String, defaultDisplayName: String): Boolean {
            checkAccess()
            return false
        }

        override suspend fun upsertProfile(uid: String, profile: UserProfile, createdAtMs: Long) {
            recordWrite()
            val cur = accounts[uid] ?: CloudAccountSnapshot()
            val ts = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
            val saved = profile.copy(userId = uid, id = uid, createdAt = cur.profile?.createdAt ?: ts)
            accounts[uid] = cur.copy(profile = saved)
        }

        override suspend fun upsertHabitDay(uid: String, day: HabitDay, createdAtMs: Long) {
            recordWrite()
            val cur = accounts[uid] ?: CloudAccountSnapshot()
            val ts = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
            val saved = day.copy(userId = uid, id = day.dateKey, createdAt = day.createdAt ?: ts)
            accounts[uid] = cur.copy(habitDays = cur.habitDays.filterNot { it.dateKey == day.dateKey } + saved)
        }

        override suspend fun upsertStreakRun(uid: String, run: StreakRun, createdAtMs: Long) {
            recordWrite()
            val cur = accounts[uid] ?: CloudAccountSnapshot()
            val ts = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
            val saved = run.copy(userId = uid, createdAt = run.createdAt ?: ts)
            accounts[uid] = cur.copy(streakRuns = cur.streakRuns.filterNot { it.id == run.id } + saved)
        }

        override suspend fun upsertJournalEntry(uid: String, entry: JournalEntry, createdAtMs: Long) {
            recordWrite()
            val cur = accounts[uid] ?: CloudAccountSnapshot()
            val ts = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
            val saved = entry.copy(userId = uid, createdAt = entry.createdAt ?: ts)
            accounts[uid] = cur.copy(journalEntries = cur.journalEntries.filterNot { it.id == entry.id } + saved)
        }

        override suspend fun deleteJournalEntry(uid: String, entryId: String) {
            recordWrite()
            val cur = accounts[uid] ?: return
            accounts[uid] = cur.copy(journalEntries = cur.journalEntries.filterNot { it.id == entryId })
        }

        override suspend fun upsertSupportSession(uid: String, session: SupportSession, createdAtMs: Long) {
            recordWrite()
            val cur = accounts[uid] ?: CloudAccountSnapshot()
            val ts = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
            val saved = session.copy(userId = uid, createdAt = session.createdAt ?: ts)
            accounts[uid] = cur.copy(supportSessions = cur.supportSessions.filterNot { it.id == session.id } + saved)
        }

        override suspend fun upsertChallenge(uid: String, challenge: Challenge, createdAtMs: Long) {
            recordWrite()
            val cur = accounts[uid] ?: CloudAccountSnapshot()
            val ts = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
            val saved = challenge.copy(userId = uid, createdAt = challenge.createdAt ?: ts)
            accounts[uid] = cur.copy(challenges = cur.challenges.filterNot { it.id == challenge.id } + saved)
        }

        override suspend fun deleteAllCloudUserData(uid: String) {
            checkAccess()
            accounts.remove(uid)
        }
    }
}
