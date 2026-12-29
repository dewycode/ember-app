package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.firebase.EmberRepository
import com.example.data.local.EmberLocalStore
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
import com.example.data.model.ChallengeStatus
import com.example.data.model.HabitType
import com.example.data.model.JournalSection
import com.example.data.model.ProtectMode
import com.example.data.model.SupportExerciseType
import com.example.data.security.AppSessionStore
import com.example.data.security.LocalSecurityStore
import com.example.data.security.SoftwareAesFieldCipher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class EmberLocalFirstAndMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class Harness(
        rootDir: File,
        existingDb: InMemoryEmberLocalStore = InMemoryEmberLocalStore(),
        initialOnline: Boolean = false,
        keySeed: ByteArray = ByteArray(32) { idx -> (idx + 7).toByte() }
    ) {
        val db = existingDb
        val cipher = SoftwareAesFieldCipher(keySeed)
        val connectivity = StaticConnectivityMonitor(initialOnline)
        private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val securityDataStore = PreferenceDataStoreFactory.create(scope = storeScope) {
            File(rootDir, "local_security.preferences_pb")
        }
        val sessionDataStore = PreferenceDataStoreFactory.create(scope = storeScope) {
            File(rootDir, "session.preferences_pb")
        }
        val securityStore = LocalSecurityStore(securityDataStore)
        val sessionStore = AppSessionStore(sessionDataStore)
        val repository = EmberRepository(db, cipher, securityStore, sessionStore, connectivity)

        fun close() {
            storeScope.cancel()
        }
    }

    @Test
    fun freshLocalInstallationWorksCompletelyOfflineWithoutAuthOrSyncQueue() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = false)
        try {
            h.repository.initializeSession(GUEST_OWNER_KEY, "")
            h.repository.completeOnboarding(
                ownerKey = GUEST_OWNER_KEY,
                startStreakNow = true,
                displayName = "Alex"
            )
            h.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-24", HabitType.EXERCISE, null, emptyList())
            h.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-24", HabitType.LEARNING, null, emptyList())
            h.repository.toggleHabit(GUEST_OWNER_KEY, "2026-12-24", HabitType.MINDFULNESS, null, emptyList())

            h.repository.saveJournalEntry(
                ownerKey = GUEST_OWNER_KEY,
                existingId = null,
                section = JournalSection.JOURNAL,
                title = "Quiet evening",
                body = "Private reflection kept encrypted on device.",
                mood = "Steady",
                scheduledDateKey = "",
                dueTimeLabel = "",
                reminderMinutesBefore = 0L,
                existingUnlockedIds = emptyList()
            )
            h.repository.logSupportSession(
                ownerKey = GUEST_OWNER_KEY,
                exerciseType = SupportExerciseType.PACED_BREATHING,
                durationSeconds = 90L,
                score = 100L,
                urgeBefore = 7,
                urgeAfter = 3,
                outcomeNote = "Calmed down after 4-7-8 breathing",
                existingUnlockedIds = emptyList()
            )
            h.repository.createChallenge(GUEST_OWNER_KEY, "7-Day Focus", "No scrolling after 10pm", 7)

            val snap = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first()
            assertTrue(snap.isGuest)
            assertEquals("Alex", snap.profile.displayName)
            assertTrue(snap.profile.onboardingCompleted)
            assertTrue(snap.profile.streakStartedAtMs > 0L)
            assertTrue("habit_trifecta" in snap.profile.unlockedAchievementIds)
            assertEquals(1, snap.habitDays.size)
            assertEquals(3, snap.habitDays.first().completedCount)
            assertEquals(1, snap.journalEntries.size)
            assertEquals("Quiet evening", snap.journalEntries.first().title)
            assertEquals("Private reflection kept encrypted on device.", snap.journalEntries.first().body)
            assertEquals(1, snap.supportSessions.size)
            assertEquals(1, snap.challenges.size)
            assertEquals(0, snap.syncSummary.pendingCount)
            assertTrue(h.db.pendingSyncOpDao().getAllForOwner(GUEST_OWNER_KEY).isEmpty())

            // Verify sensitive journal content is encrypted at rest inside the DAO.
            val rawJournal = h.db.journalDao().getAllForOwner(GUEST_OWNER_KEY).first()
            assertFalse(rawJournal.title.contains("Quiet evening"))
            assertFalse(rawJournal.body.contains("Private reflection"))
            assertEquals(LocalSyncStatus.LOCAL_ONLY.name, rawJournal.syncStatus)
            assertTrue(rawJournal.localOnly)
        } finally {
            h.close()
        }
    }

    @Test
    fun resetStreakLogsEncryptedRunAndUpdatesBestAndPrevious() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = false)
        try {
            val startedMs = System.currentTimeMillis() - 120_000L
            h.repository.initializeSession(GUEST_OWNER_KEY, "Taylor")
            h.db.profileDao().upsert(
                h.db.profileDao().getProfile(GUEST_OWNER_KEY)!!.copy(
                    streakStartedAtMs = startedMs,
                    onboardingCompleted = true
                )
            )
            h.repository.resetStreak(
                ownerKey = GUEST_OWNER_KEY,
                reflectionNote = "Late night fatigue",
                restartImmediately = true
            )

            val snap = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first()
            assertTrue(snap.profile.streakStartedAtMs > startedMs)
            assertTrue(snap.profile.bestStreakSeconds >= 100L)
            assertTrue(snap.profile.previousStreakSeconds >= 100L)
            assertEquals(1, snap.streakRuns.size)
            assertEquals("Late night fatigue", snap.streakRuns.first().reflectionNote)

            val rawRun = h.db.streakRunDao().getAllForOwner(GUEST_OWNER_KEY).first()
            assertFalse(rawRun.reflectionNote.contains("Late night fatigue"))
        } finally {
            h.close()
        }
    }

    @Test
    fun challengeProgressAndProtectSettingsPersistAndDeleteLocalDataResetsCleanly() = runBlocking {
        val h = Harness(tempFolder.root, initialOnline = false)
        try {
            h.repository.initializeSession(GUEST_OWNER_KEY, "Sam")
            h.repository.updateProtectSettings(
                ownerKey = GUEST_OWNER_KEY,
                protectMode = ProtectMode.STRICT,
                inAppSettingsLock = true
            )
            h.repository.createChallenge(GUEST_OWNER_KEY, "Two-Day Reset", "Stay intentional", 2)
            val created = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first().challenges.first()
            h.repository.incrementChallengeDay(GUEST_OWNER_KEY, created)
            val afterOne = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first().challenges.first()
            assertEquals(1L, afterOne.completedDays)
            assertEquals(ChallengeStatus.ACTIVE, afterOne.statusEnum)

            h.repository.incrementChallengeDay(GUEST_OWNER_KEY, afterOne)
            val afterTwo = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first().challenges.first()
            assertEquals(2L, afterTwo.completedDays)
            assertEquals(ChallengeStatus.COMPLETED, afterTwo.statusEnum)

            h.securityStore.savePin(GUEST_OWNER_KEY, "2468")
            assertTrue(h.securityStore.hasLocalPin(GUEST_OWNER_KEY))

            h.repository.deleteLocalData(GUEST_OWNER_KEY)
            val afterDelete = h.repository.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first()
            assertEquals("", afterDelete.profile.displayName)
            assertFalse(afterDelete.profile.onboardingCompleted)
            assertTrue(afterDelete.challenges.isEmpty())
            assertFalse(h.securityStore.hasLocalPin(GUEST_OWNER_KEY))
        } finally {
            h.close()
        }
    }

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
}
