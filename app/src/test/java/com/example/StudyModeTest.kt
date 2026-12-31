package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupCrypto
import com.example.data.backup.BackupFormatConstants
import com.example.data.backup.BackupMetadataStore
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupSerializer
import com.example.data.backup.LocalBackupManager
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.ChapterWithProgress
import com.example.data.model.PaperWithProgress
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyMode
import com.example.data.model.StudyPaper
import com.example.data.model.StudyPreferences
import com.example.data.model.StudyProgressCount
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject
import com.example.data.model.SubjectWithSyllabus
import com.example.data.model.SyllabusDetailTarget
import com.example.data.model.SyllabusOverviewItem
import com.example.data.model.UserProfile
import com.example.data.security.AppSessionStore
import com.example.data.security.LocalSecurityStore
import com.example.data.security.SoftwareAesFieldCipher
import com.example.data.study.ClockSnapshot
import com.example.data.study.StudyClock
import com.example.data.study.StudyOpResult
import com.example.data.study.StudyPreferencesStore
import com.example.data.study.StudyRepository
import com.example.data.study.StudyTimerCoordinator
import com.example.data.study.StudyTimerEngine
import com.example.ui.screens.PomodoroSessionSetupContent
import com.example.ui.screens.StudyModeScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.StudyModeUiState
import com.example.ui.viewmodel.StudySection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StudyModeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var scope: CoroutineScope
    private val openedDbs = mutableListOf<EmberDatabase>()

    private class FakeClock(
        var wallMs: Long = 1_766_580_000_000L, // fixed deterministic timestamp
        var elapsedMs: Long = 100_000L,
        var bootCount: Int? = 7,
        var dateKey: String = "2026-12-24"
    ) : StudyClock {
        override fun wallTimeMs(): Long = wallMs
        override fun elapsedRealtimeMs(): Long = elapsedMs
        override fun bootCount(): Int? = bootCount
        override fun localDateKey(wallMs: Long): String = dateKey
        fun snap(): ClockSnapshot = ClockSnapshot(wallMs, elapsedMs, bootCount, dateKey)
        fun advanceBoth(ms: Long) {
            wallMs += ms
            elapsedMs += ms
        }
    }

    private class RecordingScheduler : StudyTimerCoordinator {
        var scheduledCount = 0
        var cancelledCount = 0
        var lastScheduledSessionId: String? = null

        override fun scheduleForSession(
            session: StudySession,
            now: ClockSnapshot,
            notificationsEnabled: Boolean
        ) {
            if (notificationsEnabled && session.status == StudySessionStatus.RUNNING && session.plannedDurationMs > 0L) {
                scheduledCount++
                lastScheduledSessionId = session.id
            } else {
                cancelledCount++
            }
        }

        override fun cancelAll() {
            cancelledCount++
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "study_test_${UUID.randomUUID()}").apply { mkdirs() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        openedDbs.forEach { runCatching { it.close() } }
        openedDbs.clear()
        scope.cancel()
        tempDir.deleteRecursively()
    }

    private fun newInMemoryDb(): EmberDatabase =
        Room.inMemoryDatabaseBuilder(context, EmberDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .also { openedDbs.add(it) }

    private fun newPrefsStore(tag: String = UUID.randomUUID().toString()): StudyPreferencesStore =
        StudyPreferencesStore(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(tempDir, "study_prefs_$tag.preferences_pb")
            }
        )

    private fun newRepo(
        db: EmberDatabase = newInMemoryDb(),
        prefs: StudyPreferencesStore = newPrefsStore(),
        clock: FakeClock = FakeClock(),
        scheduler: RecordingScheduler = RecordingScheduler()
    ): StudyRepository = StudyRepository(db, prefs, clock, scheduler)

    // --- 1. Syllabus CRUD, Direct Chapters, Duplicate Guard, Archive ---

    @Test
    fun subjectPaperCrudDuplicateGuardAndDirectChapters() = runBlocking {
        val db = newInMemoryDb()
        val repo = newRepo(db = db)

        val physicsRes = repo.createSubject("Physics")
        assertTrue(physicsRes is StudyOpResult.Ok)
        val physics = (physicsRes as StudyOpResult.Ok).value

        // Case-insensitive duplicate guard
        val dupRes = repo.createSubject("  physics  ")
        assertTrue(dupRes is StudyOpResult.Err)

        // Blank guard
        assertTrue(repo.createSubject("   ") is StudyOpResult.Err)

        // Optional paper
        val paper1 = (repo.createPaper(physics.id, "Physics 1st Paper") as StudyOpResult.Ok).value
        assertTrue(repo.createPaper(physics.id, "physics 1st paper") is StudyOpResult.Err)

        // Chapter under paper uses 11-checkpoint template as editable DB rows
        val ch1 = (repo.createChapter(physics.id, paper1.id, "Vector", useDefaultTemplate = true) as StudyOpResult.Ok).value
        val ch1Checkpoints = db.studyCheckpointDao().getForChapter(ch1.id)
        assertEquals(StudyDefaults.DEFAULT_CHECKPOINT_TEMPLATE.size, ch1Checkpoints.size)
        assertEquals(11, ch1Checkpoints.size)

        // Subject without papers can hold direct chapters
        val ict = (repo.createSubject("ICT") as StudyOpResult.Ok).value
        val ictCh = (repo.createChapter(ict.id, null, "Number Systems", useDefaultTemplate = false) as StudyOpResult.Ok).value
        assertEquals(0, db.studyCheckpointDao().getForChapter(ictCh.id).size)

        // Custom checkpoint add/rename/toggle/delete
        val customCp = (repo.addCustomCheckpoint(ictCh.id, "Binary Lab") as StudyOpResult.Ok).value
        assertTrue(repo.renameCheckpoint(customCp.id, "Binary Conversion Lab") is StudyOpResult.Ok)
        assertTrue(repo.toggleCheckpoint(customCp.id, true) is StudyOpResult.Ok)
        assertEquals(true, db.studyCheckpointDao().getById(customCp.id)?.isCompleted)
        assertEquals("Binary Conversion Lab", db.studyCheckpointDao().getById(customCp.id)?.title)
        assertTrue(repo.deleteCheckpoint(customCp.id) is StudyOpResult.Ok)
        assertNull(db.studyCheckpointDao().getById(customCp.id))
    }

    @Test
    fun progressAggregationUsesTopicSumsNeverAveragedPercentagesAndHandlesArchive() = runBlocking {
        val db = newInMemoryDb()
        val repo = newRepo(db = db)

        // Empty syllabus must yield 0/0 = 0% without divide-by-zero
        val emptyTree = StudyRepository.buildSyllabusTree(emptyList(), emptyList(), emptyList(), emptyList())
        val emptyOverall = StudyRepository.computeOverallProgress(emptyTree)
        assertEquals(0, emptyOverall.completed)
        assertEquals(0, emptyOverall.total)
        assertEquals(0, emptyOverall.percentage)

        // Subject A / Paper 1: Chapter 1 has 10 checkpoints (10 done -> 100%)
        val subjA = (repo.createSubject("Physics") as StudyOpResult.Ok).value
        val paper1 = (repo.createPaper(subjA.id, "Physics 1st Paper") as StudyOpResult.Ok).value
        val ch1 = (repo.createChapter(subjA.id, paper1.id, "Mechanics", useDefaultTemplate = false) as StudyOpResult.Ok).value
        repeat(10) { idx ->
            val cp = (repo.addCustomCheckpoint(ch1.id, "Topic $idx") as StudyOpResult.Ok).value
            repo.toggleCheckpoint(cp.id, true)
        }

        // Subject B direct chapter: 100 checkpoints (0 done -> 0%)
        // Averaged percentages would wrongly give 50%; true ratio is 10 / 110 = 9%.
        val subjB = (repo.createSubject("Chemistry") as StudyOpResult.Ok).value
        val ch2 = (repo.createChapter(subjB.id, null, "Organic", useDefaultTemplate = false) as StudyOpResult.Ok).value
        repeat(100) { idx ->
            repo.addCustomCheckpoint(ch2.id, "Chem $idx")
        }

        suspend fun currentTree() = StudyRepository.buildSyllabusTree(
            db.studySubjectDao().getAll().map { it.toDomain() },
            db.studyPaperDao().getAll().map { it.toDomain() },
            db.studyChapterDao().getAll().map { it.toDomain() },
            db.studyCheckpointDao().getAll().map { it.toDomain() }
        )

        val beforeArchive = StudyRepository.computeOverallProgress(currentTree())
        assertEquals(10, beforeArchive.completed)
        assertEquals(110, beforeArchive.total)
        assertEquals(9, beforeArchive.percentage) // floor/round(10/110*100) == 9, NOT 50

        // Overview items flatten papers and direct-chapter subjects
        val overviewItems = StudyRepository.buildOverviewItems(currentTree())
        assertEquals(2, overviewItems.size)
        assertEquals("Physics 1st Paper", overviewItems.first().title)
        assertEquals("Chemistry", overviewItems.last().title)

        // Archive Chemistry -> excluded from active totals, history still persisted
        assertTrue(repo.setSubjectArchived(subjB.id, true) is StudyOpResult.Ok)
        val afterArchive = StudyRepository.computeOverallProgress(currentTree())
        assertEquals(10, afterArchive.completed)
        assertEquals(10, afterArchive.total)
        assertEquals(100, afterArchive.percentage)
        assertEquals(1, db.studySubjectDao().getAll().count { it.isArchived })

        // Restore Chemistry -> active totals include it again
        assertTrue(repo.setSubjectArchived(subjB.id, false) is StudyOpResult.Ok)
        val afterRestore = StudyRepository.computeOverallProgress(currentTree())
        assertEquals(110, afterRestore.total)
        assertEquals(9, afterRestore.percentage)
    }

    // --- 2. Pure Timer Engine Unit Tests ---

    @Test
    fun timerEngineFreeStudyFocusPomodoroRebootAndClamping() {
        val clock = FakeClock(wallMs = 1_000_000L, elapsedMs = 50_000L, bootCount = 3, dateKey = "2026-12-24")

        // Free study: pause, resume, finish idempotency
        var free = StudyTimerEngine.createRunningSession(
            subjectId = "s1",
            subjectNameSnapshot = "Physics",
            mode = StudyMode.FREE_STUDY,
            now = clock.snap()
        )
        clock.advanceBoth(120_000L) // 2m
        free = StudyTimerEngine.pause(free, clock.snap())
        assertEquals(StudySessionStatus.PAUSED, free.status)
        assertEquals(120_000L, free.accumulatedActiveMs)
        // Pausing twice is idempotent
        assertEquals(free, StudyTimerEngine.pause(free, clock.snap()))

        // Advance while paused -> must NOT accumulate
        clock.advanceBoth(300_000L)
        assertEquals(120_000L, StudyTimerEngine.computeEffectiveElapsedMs(free, clock.snap()))

        free = StudyTimerEngine.resume(free, clock.snap())
        assertEquals(StudySessionStatus.RUNNING, free.status)
        clock.advanceBoth(60_000L) // +1m => 3m total
        val finishedFree = StudyTimerEngine.finish(free, clock.snap())
        assertEquals(StudySessionStatus.COMPLETED, finishedFree.status)
        assertEquals(180_000L, finishedFree.accumulatedActiveMs)
        // Finishing twice is idempotent
        assertEquals(finishedFree, StudyTimerEngine.finish(finishedFree, clock.snap()))

        // Fixed-duration Focus clamping: late wakeup after 80m on a 50m session clamps to 50m
        val focusStart = clock.snap()
        val focus = StudyTimerEngine.createRunningSession(
            subjectId = "s1",
            subjectNameSnapshot = "Physics",
            mode = StudyMode.FOCUS,
            focusMinutes = 50,
            now = focusStart
        )
        clock.advanceBoth(80L * 60_000L)
        assertEquals(50L * 60_000L, StudyTimerEngine.computeEffectiveElapsedMs(focus, clock.snap()))
        val expiredFocus = StudyTimerEngine.reconcileIfExpired(focus, clock.snap())!!
        assertEquals(StudySessionStatus.COMPLETED, expiredFocus.status)
        assertEquals(50L * 60_000L, expiredFocus.accumulatedActiveMs)

        // Reboot fallback: BOOT_COUNT changes and elapsedRealtime resets to smaller number -> wall clock fallback
        val preReboot = FakeClock(wallMs = 10_000_000L, elapsedMs = 5_000_000L, bootCount = 10, dateKey = "2026-12-24")
        val runningReboot = StudyTimerEngine.createRunningSession(
            subjectId = "s1",
            subjectNameSnapshot = "Math",
            mode = StudyMode.FREE_STUDY,
            now = preReboot.snap()
        )
        val postReboot = FakeClock(wallMs = 10_000_000L + 600_000L, elapsedMs = 12_000L, bootCount = 11, dateKey = "2026-12-24")
        assertEquals(600_000L, StudyTimerEngine.computeEffectiveElapsedMs(runningReboot, postReboot.snap()))

        // Pomodoro explicit confirmation + break exclusion from daily/subject totals
        val pomoClock = FakeClock(wallMs = 20_000_000L, elapsedMs = 1_000L, bootCount = 5, dateKey = "2026-12-24")
        val pomoFocus = StudyTimerEngine.createRunningSession(
            subjectId = "s1",
            subjectNameSnapshot = "Math",
            mode = StudyMode.POMODORO,
            phase = StudySessionPhase.STUDY,
            targetCycles = 2,
            pomodoroFocusMinutes = 25,
            pomodoroShortBreakMinutes = 5,
            pomodoroLongBreakMinutes = 15,
            now = pomoClock.snap(),
            id = "p1"
        )
        pomoClock.advanceBoth(25L * 60_000L)
        val awaitingBreak = StudyTimerEngine.reconcileIfExpired(pomoFocus, pomoClock.snap())!!
        assertEquals(StudySessionStatus.AWAITING_CONFIRMATION, awaitingBreak.status)
        assertEquals(StudySessionPhase.SHORT_BREAK, awaitingBreak.pendingNextPhase)
        assertEquals(1, awaitingBreak.completedCycles)

        val (doneFocus, runningBreak) = StudyTimerEngine.confirmNextPomodoroPhase(awaitingBreak, pomoClock.snap(), "b1")!!
        assertEquals(StudySessionStatus.COMPLETED, doneFocus.status)
        assertEquals(StudySessionPhase.SHORT_BREAK, runningBreak.phase)
        assertEquals(StudySessionStatus.RUNNING, runningBreak.status)
        pomoClock.advanceBoth(5L * 60_000L)
        val awaitingCycle2 = StudyTimerEngine.reconcileIfExpired(runningBreak, pomoClock.snap())!!
        assertEquals(StudySessionPhase.STUDY, awaitingCycle2.pendingNextPhase)
        val (doneBreak, runningCycle2) = StudyTimerEngine.confirmNextPomodoroPhase(awaitingCycle2, pomoClock.snap(), "p2")!!
        pomoClock.advanceBoth(25L * 60_000L)
        val awaitingLongBreak = StudyTimerEngine.reconcileIfExpired(runningCycle2, pomoClock.snap())!!
        assertEquals(StudySessionPhase.LONG_BREAK, awaitingLongBreak.pendingNextPhase)
        assertEquals(2, awaitingLongBreak.completedCycles)

        // Cancelled session excluded too
        val cancelled = StudyTimerEngine.discard(
            StudyTimerEngine.createRunningSession(
                subjectId = "s1",
                subjectNameSnapshot = "Math",
                mode = StudyMode.FREE_STUDY,
                now = pomoClock.snap(),
                id = "c1"
            ).copy(accumulatedActiveMs = 999_000L),
            pomoClock.snap()
        )
        assertEquals(StudySessionStatus.CANCELLED, cancelled.status)
        assertEquals(cancelled, StudyTimerEngine.discard(cancelled, pomoClock.snap()))

        val allSessions = listOf(doneFocus, doneBreak, awaitingLongBreak, cancelled)
        // Only the two 25m STUDY segments count (50m total); 5m SHORT_BREAK and CANCELLED are excluded.
        assertEquals(50L * 60_000L, StudyTimerEngine.computeDailyStudyTotalMs(allSessions, "2026-12-24", pomoClock.snap()))
        assertEquals(50L * 60_000L, StudyTimerEngine.computeSubjectTotalsMs(allSessions, "2026-12-24", pomoClock.snap())["s1"])
        // Different local date returns 0
        assertEquals(0L, StudyTimerEngine.computeDailyStudyTotalMs(allSessions, "2026-12-25", pomoClock.snap()))
    }

    // --- 3. Duplicate Active Session Prevention (DB UNIQUE index + Repository guard) ---

    @Test
    fun duplicateActiveSessionPreventedByDbConstraintAndRepository() = runBlocking {
        val db = newInMemoryDb()
        val clock = FakeClock()
        val scheduler = RecordingScheduler()
        val repo = newRepo(db = db, clock = clock, scheduler = scheduler)

        val subj = (repo.createSubject("Biology") as StudyOpResult.Ok).value
        val first = repo.startSession(StudyMode.FOCUS, subj.id, focusMinutes = 25)
        assertTrue(first is StudyOpResult.Ok)
        assertEquals(1, scheduler.scheduledCount)

        // Repository blocks a second active session
        val second = repo.startSession(StudyMode.FREE_STUDY, subj.id, focusMinutes = 25)
        assertTrue(second is StudyOpResult.Err)

        // Direct DB insert with activeLockSlot = 1 also throws SQLiteConstraintException
        val duplicateEntity = StudyTimerEngine.createRunningSession(
            subjectId = subj.id,
            subjectNameSnapshot = subj.name,
            mode = StudyMode.FREE_STUDY,
            now = clock.snap(),
            id = "dup-direct"
        ).toEntity()
        try {
            db.studySessionDao().insertStrict(duplicateEntity)
            fail("Expected SQLiteConstraintException for duplicate activeLockSlot = 1")
        } catch (_: SQLiteConstraintException) {
            // Expected
        }
    }

    // --- 4. Real SQLite Room MIGRATION_4_5 Verification ---

    @Test
    fun roomMigration4To5PreservesExistingDataAndCreatesStudyTables() {
        val dbFile = File(tempDir, "migration_v4_to_v5.db")
        // Create v4 database manually with existing profile row
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_profiles` (
                `ownerKey` TEXT NOT NULL, `userId` TEXT NOT NULL, `displayName` TEXT NOT NULL,
                `streakStartedAtMs` INTEGER NOT NULL, `bestStreakSeconds` INTEGER NOT NULL,
                `previousStreakSeconds` INTEGER NOT NULL, `protectMode` TEXT NOT NULL,
                `inAppSettingsLock` INTEGER NOT NULL, `biometricLockEnabled` INTEGER NOT NULL,
                `websiteProtectionStatus` TEXT NOT NULL, `onboardingCompleted` INTEGER NOT NULL,
                `reducedMotion` INTEGER NOT NULL, `completedLessonIdsJson` TEXT NOT NULL,
                `completedMeditationIdsJson` TEXT NOT NULL, `unlockedAchievementIdsJson` TEXT NOT NULL,
                `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                `isGuest` INTEGER NOT NULL, `cloudJournalSyncConsent` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL, `lastSyncedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`ownerKey`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_habit_days` (
                `ownerKey` TEXT NOT NULL, `dateKey` TEXT NOT NULL, `exerciseDone` INTEGER NOT NULL,
                `learningDone` INTEGER NOT NULL, `mindfulnessDone` INTEGER NOT NULL,
                `exerciseMinutes` INTEGER NOT NULL, `learningMinutes` INTEGER NOT NULL,
                `mindfulnessMinutes` INTEGER NOT NULL, `trackedClean` INTEGER NOT NULL,
                `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL, `localOnly` INTEGER NOT NULL,
                PRIMARY KEY(`ownerKey`, `dateKey`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_streak_runs` (
                `id` TEXT NOT NULL, `ownerKey` TEXT NOT NULL, `startedAtMs` INTEGER NOT NULL,
                `endedAtMs` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL,
                `reflectionNote` TEXT NOT NULL, `createdAtMs` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `localOnly` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_local_streak_runs_ownerKey` ON `local_streak_runs` (`ownerKey`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_journal_entries` (
                `id` TEXT NOT NULL, `ownerKey` TEXT NOT NULL, `section` TEXT NOT NULL,
                `title` TEXT NOT NULL, `body` TEXT NOT NULL, `mood` TEXT NOT NULL,
                `taskCompleted` INTEGER NOT NULL, `scheduledDateKey` TEXT NOT NULL,
                `dueTimeLabel` TEXT NOT NULL, `reminderMinutesBefore` INTEGER NOT NULL,
                `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL, `localOnly` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_local_journal_entries_ownerKey` ON `local_journal_entries` (`ownerKey`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_support_sessions` (
                `id` TEXT NOT NULL, `ownerKey` TEXT NOT NULL, `exerciseType` TEXT NOT NULL,
                `durationSeconds` INTEGER NOT NULL, `score` INTEGER NOT NULL,
                `outcomeNote` TEXT NOT NULL, `urgeIntensityBefore` INTEGER NOT NULL,
                `urgeIntensityAfter` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `localOnly` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_local_support_sessions_ownerKey` ON `local_support_sessions` (`ownerKey`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `local_challenges` (
                `id` TEXT NOT NULL, `ownerKey` TEXT NOT NULL, `title` TEXT NOT NULL,
                `description` TEXT NOT NULL, `targetDays` INTEGER NOT NULL,
                `completedDays` INTEGER NOT NULL, `status` TEXT NOT NULL,
                `createdAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                `syncStatus` TEXT NOT NULL, `localOnly` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_local_challenges_ownerKey` ON `local_challenges` (`ownerKey`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `pending_sync_ops` (
                `opKey` TEXT NOT NULL, `ownerKey` TEXT NOT NULL, `entityType` TEXT NOT NULL,
                `entityId` TEXT NOT NULL, `operation` TEXT NOT NULL, `queuedAtMs` INTEGER NOT NULL,
                `attemptCount` INTEGER NOT NULL, `lastAttemptAtMs` INTEGER NOT NULL, `lastError` TEXT,
                PRIMARY KEY(`opKey`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_sync_ops_ownerKey` ON `pending_sync_ops` (`ownerKey`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `migration_states` (
                `targetUid` TEXT NOT NULL, `sourceGuestKey` TEXT NOT NULL, `mergeStrategy` TEXT NOT NULL,
                `includePrivateJournal` INTEGER NOT NULL, `phase` TEXT NOT NULL,
                `totalItems` INTEGER NOT NULL, `completedItems` INTEGER NOT NULL,
                `uploadedIdsJson` TEXT NOT NULL, `verified` INTEGER NOT NULL,
                `errorMessage` TEXT, `updatedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`targetUid`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `commitment_records` (
                `id` TEXT NOT NULL, `durationDays` INTEGER NOT NULL, `status` TEXT NOT NULL,
                `startAtMs` INTEGER NOT NULL, `endAtMs` INTEGER NOT NULL,
                `enabledPermissionsCsv` TEXT NOT NULL, `accessibilityDisclosureAcceptedAtMs` INTEGER NOT NULL,
                `completedAtMs` INTEGER NOT NULL, `completionAcknowledged` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `permission_statuses` (
                `permissionType` TEXT NOT NULL, `state` TEXT NOT NULL, `detail` TEXT NOT NULL,
                `lastCheckedAtMs` INTEGER NOT NULL, `lastChangedAtMs` INTEGER NOT NULL,
                `lastAlertSentAtMs` INTEGER NOT NULL, `isDeviceOwnerSupported` INTEGER NOT NULL,
                PRIMARY KEY(`permissionType`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `permission_interruptions` (
                `id` TEXT NOT NULL, `permissionType` TEXT NOT NULL, `previousState` TEXT NOT NULL,
                `detectedState` TEXT NOT NULL, `reason` TEXT NOT NULL, `detectedAtMs` INTEGER NOT NULL,
                `restoredAtMs` INTEGER, `source` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_permission_interruptions_detectedAtMs` ON `permission_interruptions` (`detectedAtMs`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_permission_interruptions_permissionType_restoredAtMs` ON `permission_interruptions` (`permissionType`, `restoredAtMs`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `dns_protection_config` (
                `id` TEXT NOT NULL, `method` TEXT NOT NULL, `selectedPresetId` TEXT NOT NULL,
                `customProviderName` TEXT NOT NULL, `customProviderHostname` TEXT NOT NULL,
                `privateDnsConfirmedAtMs` INTEGER NOT NULL, `customDnsConfirmedAtMs` INTEGER NOT NULL,
                `vpnConsentAcceptedAtMs` INTEGER NOT NULL, `vpnUpstreamIpv4` TEXT NOT NULL,
                `vpnUpstreamIpv6` TEXT NOT NULL, `blockAdultCategory` INTEGER NOT NULL,
                `blockGamblingCategory` INTEGER NOT NULL, `blockMalwareCategory` INTEGER NOT NULL,
                `keywordShieldEnabled` INTEGER NOT NULL, `keywordDisclosureAcceptedAtMs` INTEGER NOT NULL,
                `updatedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `dns_custom_rules` (
                `id` TEXT NOT NULL, `domain` TEXT NOT NULL, `ruleType` TEXT NOT NULL,
                `note` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_dns_custom_rules_domain_ruleType` ON `dns_custom_rules` (`domain`, `ruleType`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `keyword_rules` (
                `id` TEXT NOT NULL, `keyword` TEXT NOT NULL, `matchMode` TEXT NOT NULL,
                `enabled` INTEGER NOT NULL, `createdAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_keyword_rules_keyword` ON `keyword_rules` (`keyword`)")
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `accountability_config` (
                `id` TEXT NOT NULL, `mode` TEXT NOT NULL, `protectedFeaturesCsv` TEXT NOT NULL,
                `myselfChallengeLength` INTEGER NOT NULL, `myselfTimeLimitSeconds` INTEGER NOT NULL,
                `myselfMaxAttempts` INTEGER NOT NULL, `timeDelayHours` INTEGER NOT NULL,
                `activePartnerLinkId` TEXT NOT NULL, `activePartnerUid` TEXT NOT NULL,
                `activePartnerDisplayName` TEXT NOT NULL, `blockTelegramSearch` INTEGER NOT NULL,
                `telegramDisclosureAcceptedAtMs` INTEGER NOT NULL, `updatedAtMs` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `time_delay_requests` (
                `id` TEXT NOT NULL, `feature` TEXT NOT NULL, `reason` TEXT NOT NULL,
                `requestedAtMs` INTEGER NOT NULL, `unlockAtMs` INTEGER NOT NULL,
                `status` TEXT NOT NULL, `isEmergencyRecovery` INTEGER NOT NULL,
                `resolvedAtMs` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_time_delay_requests_status_unlockAtMs` ON `time_delay_requests` (`status`, `unlockAtMs`)")
        rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_time_delay_requests_feature` ON `time_delay_requests` (`feature`)")

        rawDb.execSQL(
            """
            INSERT INTO `local_profiles` VALUES (
                '$GUEST_OWNER_KEY', '$GUEST_OWNER_KEY', 'Migrated User',
                1000, 5000, 2000, 'ON', 0, 0, 'NONE', 1, 0, '[]', '[]', '[]',
                1000, 1000, 1, 0, 'LOCAL_ONLY', 0
            )
            """.trimIndent()
        )
        rawDb.version = 4
        rawDb.close()

        // Open through Room with MIGRATION_4_5 (Room validates every table, column, FK, and index!)
        val migratedDb = Room.databaseBuilder(context, EmberDatabase::class.java, dbFile.absolutePath)
            .addMigrations(EmberDatabase.MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
            .also { openedDbs.add(it) }

        runBlocking {
            val profile = migratedDb.profileDao().getProfile(GUEST_OWNER_KEY)
            assertNotNull(profile)
            assertEquals("Migrated User", profile?.displayName)
            assertEquals(5000L, profile?.bestStreakSeconds)

            // Confirm all 5 Study Mode tables are live & usable after migration
            val repo = newRepo(db = migratedDb)
            val subj = (repo.createSubject("Physics") as StudyOpResult.Ok).value
            val paper = (repo.createPaper(subj.id, "Physics 1st Paper") as StudyOpResult.Ok).value
            val chapter = (repo.createChapter(subj.id, paper.id, "Dynamics") as StudyOpResult.Ok).value
            assertEquals(11, migratedDb.studyCheckpointDao().getForChapter(chapter.id).size)
            assertTrue(repo.startSession(StudyMode.FOCUS, subj.id, 50) is StudyOpResult.Ok)
            assertNotNull(migratedDb.studySessionDao().getActiveSession())
        }
    }

    // --- 5. Encrypted Backup v2 Round-Trip, v1 Backward Compatibility & Delete All ---

    @Test
    fun backupV2RoundTripPreservesStudyDataConvertsRunningToPausedAndSupportsV1() = runBlocking {
        val keyBytes = ByteArray(32) { (it * 3 + 5).toByte() }
        val password = "Study!Backup-Password-2026"

        val srcDb = newInMemoryDb()
        val srcStudyPrefs = newPrefsStore("src")
        val srcClock = FakeClock()
        val srcRepo = newRepo(db = srcDb, prefs = srcStudyPrefs, clock = srcClock)

        val subj = (srcRepo.createSubject("Higher Math") as StudyOpResult.Ok).value
        val paper = (srcRepo.createPaper(subj.id, "Higher Math 1st Paper") as StudyOpResult.Ok).value
        val ch = (srcRepo.createChapter(subj.id, paper.id, "Matrices") as StudyOpResult.Ok).value
        val firstCp = srcDb.studyCheckpointDao().getForChapter(ch.id).first()
        srcRepo.toggleCheckpoint(firstCp.id, true)
        srcRepo.updatePreferences(
            dailyGoalMinutes = 240,
            pomodoroFocusMinutes = 30,
            pomodoroShortBreakMinutes = 6,
            pomodoroLongBreakMinutes = 20,
            pomodoroCycles = 3,
            syllabusPeriodLabel = "Spring",
            notificationsEnabled = false
        )
        // Leave a RUNNING session to verify safe RUNNING -> PAUSED conversion on restore
        srcRepo.startSession(StudyMode.FOCUS, subj.id, focusMinutes = 50)

        val srcManager = LocalBackupManager(
            database = srcDb,
            cipher = SoftwareAesFieldCipher(keyBytes),
            localSecurityStore = LocalSecurityStore(PreferenceDataStoreFactory.create(scope = scope) { File(tempDir, "s_sec.preferences_pb") }),
            sessionStore = AppSessionStore(PreferenceDataStoreFactory.create(scope = scope) { File(tempDir, "s_sess.preferences_pb") }),
            backupMetadataStore = BackupMetadataStore(PreferenceDataStoreFactory.create(scope = scope) { File(tempDir, "s_meta.preferences_pb") }),
            studyPreferencesStore = srcStudyPrefs,
            clockMs = { 1_766_580_000_000L }
        )

        val v2Bytes = ByteArrayOutputStream().use { out ->
            val res = srcManager.exportBackup(out, password, "1.0")
            assertTrue(res.isSuccess)
            out.toByteArray()
        }

        // Restore into clean target DB
        val dstDb = newInMemoryDb()
        val dstStudyPrefs = newPrefsStore("dst")
        val dstManager = LocalBackupManager(
            database = dstDb,
            cipher = SoftwareAesFieldCipher(keyBytes),
            localSecurityStore = LocalSecurityStore(PreferenceDataStoreFactory.create(scope = scope) { File(tempDir, "d_sec.preferences_pb") }),
            sessionStore = AppSessionStore(PreferenceDataStoreFactory.create(scope = scope) { File(tempDir, "d_sess.preferences_pb") }),
            backupMetadataStore = BackupMetadataStore(PreferenceDataStoreFactory.create(scope = scope) { File(tempDir, "d_meta.preferences_pb") }),
            studyPreferencesStore = dstStudyPrefs,
            clockMs = { 1_766_580_000_000L }
        )

        val validated = dstManager.inspectAndValidateBackup(ByteArrayInputStream(v2Bytes), password).getOrThrow()
        assertEquals(BackupFormatConstants.CURRENT_APP_BACKUP_VERSION, validated.header.appBackupVersion)
        assertEquals(1, validated.summary.studySubjectCount)
        assertEquals(1, validated.summary.studyPaperCount)
        assertEquals(1, validated.summary.studyChapterCount)
        assertEquals(11, validated.summary.studyCheckpointCount)
        assertEquals(1, validated.summary.studySessionCount)

        assertTrue(dstManager.restoreValidatedBackup(validated).isSuccess)
        assertEquals("Higher Math", dstDb.studySubjectDao().getAll().single().name)
        assertEquals("Higher Math 1st Paper", dstDb.studyPaperDao().getAll().single().name)
        assertEquals(1, dstDb.studyCheckpointDao().getForChapter(ch.id).count { it.isCompleted })
        // Restored running session must be safely converted to PAUSED
        val restoredSession = dstDb.studySessionDao().getAll().single().toDomain()
        assertEquals(StudySessionStatus.PAUSED, restoredSession.status)
        val restoredPrefs = dstStudyPrefs.getSnapshot()
        assertEquals(240, restoredPrefs.dailyGoalMinutes)
        assertEquals("Spring", restoredPrefs.syllabusPeriodLabel)
        assertFalse(restoredPrefs.notificationsEnabled)

        // Delete All clears all 5 study tables & StudyPreferencesStore
        assertTrue(dstManager.deleteAllLocalData(GUEST_OWNER_KEY).isSuccess)
        assertTrue(dstDb.studySubjectDao().getAll().isEmpty())
        assertTrue(dstDb.studyPaperDao().getAll().isEmpty())
        assertTrue(dstDb.studyChapterDao().getAll().isEmpty())
        assertTrue(dstDb.studyCheckpointDao().getAll().isEmpty())
        assertTrue(dstDb.studySessionDao().getAll().isEmpty())
        assertEquals(StudyDefaults.DEFAULT_DAILY_GOAL_MINUTES, dstStudyPrefs.getSnapshot().dailyGoalMinutes)
        assertEquals("", dstStudyPrefs.getSnapshot().syllabusPeriodLabel)

        // Backward compatibility: restore a v1 payload with NO study keys
        val legacyV1Json = """
            {
              "payloadSchema": 1,
              "profile": {
                "userId": "$GUEST_OWNER_KEY",
                "displayName": "Legacy V1",
                "onboardingCompleted": true
              },
              "habitDays": [],
              "streakRuns": [],
              "journalEntries": [],
              "supportSessions": [],
              "challenges": [],
              "pinExcluded": true
            }
        """.trimIndent()
        val v1Bytes = ByteArrayOutputStream().use { out ->
            BackupCrypto.encryptToStream(
                plaintextBytes = legacyV1Json.toByteArray(Charsets.UTF_8),
                password = password.toCharArray(),
                outputStream = out,
                options = BackupCrypto.EncryptOptions(
                    appVersionName = "0.9",
                    createdAtMs = 1_700_000_000_000L,
                    dbSchemaVersion = 4
                )
            )
            out.toByteArray()
        }
        val v1Validated = dstManager.inspectAndValidateBackup(ByteArrayInputStream(v1Bytes), password).getOrThrow()
        assertEquals(0, v1Validated.summary.studySubjectCount)
        assertTrue(dstManager.restoreValidatedBackup(v1Validated).isSuccess)
        assertEquals("Legacy V1", dstDb.profileDao().getProfile(GUEST_OWNER_KEY)?.displayName)
        assertTrue(dstDb.studySubjectDao().getAll().isEmpty())
    }

    // --- 6. Compose UI, Segmented Control, Accessibility >= 48dp, Themes, Today Shortcut ---

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun studyModeScreenSegmentedControlPresetsEmptyStateAndTouchTargetsDarkAndLight() {
        val sampleSubject = StudySubject("s1", "Physics", 0, false, 1L, 1L)
        val samplePaper = StudyPaper("p1", "s1", "Physics 1st Paper", 0, false, 1L, 1L)
        val sampleChapter = StudyChapter("c1", "s1", "p1", "Vector", 1, 0, false, 1L, 1L)
        val sampleCp = StudyCheckpoint("cp1", "c1", "Knowledge (CQ-A)", false, 0, true, null, 1L, 1L)
        val cpProgress = StudyProgressCount(0, 1)
        val chapterModel = ChapterWithProgress(sampleChapter, listOf(sampleCp), cpProgress)
        val paperModel = PaperWithProgress(samplePaper, listOf(chapterModel), cpProgress)
        val subjectModel = SubjectWithSyllabus(sampleSubject, listOf(paperModel), emptyList(), cpProgress)

        var section = StudySection.TIMER
        var focusMinutes = 50
        val baseState = StudyModeUiState(
            preferences = StudyPreferences(dailyGoalMinutes = 180, defaultFocusMinutes = 50),
            activeSubjects = listOf(sampleSubject),
            syllabusTree = listOf(subjectModel),
            overviewItems = listOf(
                SyllabusOverviewItem.PaperItem(
                    subject = sampleSubject,
                    paperWithProgress = paperModel
                )
            ),
            overallProgress = cpProgress,
            todayDateKey = "2026-12-24",
            todayTotalMs = 0L,
            todaySubjectTotalsMs = mapOf("s1" to 0L),
            selectedSection = StudySection.TIMER,
            focusMinutesDraft = 50,
            modeDraft = StudyMode.FOCUS,
            selectedSubjectIdDraft = "s1",
            isLoading = false
        )

        val stateHolder = androidx.compose.runtime.mutableStateOf(baseState)
        val darkHolder = androidx.compose.runtime.mutableStateOf(true)

        composeRule.setContent {
            EmberTheme(darkTheme = darkHolder.value, reducedMotion = true) {
                StudyModeScreen(
                    state = stateHolder.value,
                    onBack = {},
                    onSelectSection = {
                        section = it
                        stateHolder.value = stateHolder.value.copy(selectedSection = it)
                    },
                    onSelectMode = { stateHolder.value = stateHolder.value.copy(modeDraft = it) },
                    onSelectFocusMinutes = {
                        focusMinutes = it
                        stateHolder.value = stateHolder.value.copy(focusMinutesDraft = it)
                    },
                    onSelectSubject = {},
                    onQuickStartFreeStudy = {},
                    onStartPrimary = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                    onDiscard = {},
                    onConfirmNextPomodoro = {},
                    onDeleteSession = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onOpenDetail = { target ->
                        stateHolder.value = stateHolder.value.copy(detailTarget = target)
                    },
                    onOpenChapter = { cid ->
                        stateHolder.value = stateHolder.value.copy(focusedChapterId = cid)
                    },
                    onNavigateBackInternal = { false },
                    onCreateSubject = {},
                    onRenameSubject = { _, _ -> },
                    onSetSubjectArchived = { _, _ -> },
                    onCreatePaper = { _, _ -> },
                    onRenamePaper = { _, _ -> },
                    onSetPaperArchived = { _, _ -> },
                    onCreateChapter = { _, _, _, _ -> },
                    onRenameChapter = { _, _ -> },
                    onSetChapterArchived = { _, _ -> },
                    onToggleCheckpoint = { _, _ -> },
                    onAddCustomCheckpoint = { _, _ -> },
                    onRenameCheckpoint = { _, _ -> },
                    onDeleteCheckpoint = { _ -> },
                    onSaveSettings = { _, _, _, _, _, _, _ -> },
                    onApplyPomodoroSession = { _, _, _ -> },
                    onToggleFlipClock = {},
                    onOpenFlipClock = {}
                )
            }
        }

        // Verify Timer readout and >= 48dp touch targets
        composeRule.onNodeWithTag("study_timer_readout").assertIsDisplayed()
        composeRule.onNodeWithText("50:00").assertIsDisplayed()

        listOf(
            "study_back_button",
            "study_history_button",
            "study_settings_button",
            "study_segment_timer",
            "study_segment_syllabus",
            "study_preset_25",
            "study_preset_50",
            "study_preset_90",
            "study_timer_add_subject",
            "study_subject_play_s1",
            "study_subject_more_s1",
            "study_primary_start_button"
        ).forEach { tag ->
            val node = composeRule.onNodeWithTag(tag)
            runCatching { node.performScrollTo() }
            val touch = node.fetchSemanticsNode().touchBoundsInRoot
            val widthDp = with(composeRule.density) { touch.width.toDp() }
            val heightDp = with(composeRule.density) { touch.height.toDp() }
            assertTrue("Expected $tag touch width >= 48dp, got $widthDp", widthDp >= 47.9.dp)
            assertTrue("Expected $tag touch height >= 48dp, got $heightDp", heightDp >= 47.9.dp)
        }

        // Tap preset 25 -> updates readout
        composeRule.onNodeWithTag("study_preset_25").performScrollTo().performClick()
        assertEquals(25, focusMinutes)
        composeRule.onNodeWithText("25:00").performScrollTo().assertIsDisplayed()

        // Switch to Syllabus -> switches content & preserves focusMinutes = 25
        composeRule.onNodeWithTag("study_segment_syllabus").performClick()
        assertEquals(StudySection.SYLLABUS, section)
        composeRule.onNodeWithText("OVERALL PROGRESS").assertIsDisplayed()
        composeRule.onNodeWithTag("syllabus_row_paper_p1").assertIsDisplayed()
        val addSubjectNode = composeRule.onNodeWithTag("syllabus_add_subject_button")
        runCatching { addSubjectNode.performScrollTo() }
        val addSubjectTouch = addSubjectNode.fetchSemanticsNode().touchBoundsInRoot
        assertTrue(with(composeRule.density) { addSubjectTouch.height.toDp() } >= 47.9.dp)

        // Open Paper detail -> Chapter checklist
        composeRule.onNodeWithTag("syllabus_row_paper_p1").performClick()
        composeRule.onNodeWithTag("syllabus_chapter_row_c1").assertIsDisplayed().performClick()
        val cbNode = composeRule.onNodeWithTag("checkpoint_checkbox_cp1")
        runCatching { cbNode.performScrollTo() }
        val cbTouch = cbNode.fetchSemanticsNode().touchBoundsInRoot
        assertTrue(with(composeRule.density) { cbTouch.width.toDp() } >= 47.9.dp)
        assertTrue(with(composeRule.density) { cbTouch.height.toDp() } >= 47.9.dp)

        // Switch back to Timer -> focusMinutesDraft preserved at 25:00 in Light theme
        darkHolder.value = false
        composeRule.runOnIdle {
            stateHolder.value = stateHolder.value.copy(
                selectedSection = StudySection.TIMER,
                detailTarget = null,
                focusedChapterId = null
            )
        }
        composeRule.onNodeWithText("25:00").assertIsDisplayed()

        // Empty syllabus state renders cleanly (0% / 0 / 0 topics)
        composeRule.runOnIdle {
            stateHolder.value = StudyModeUiState(
                selectedSection = StudySection.SYLLABUS,
                overallProgress = StudyProgressCount(0, 0),
                isLoading = false
            )
        }
        composeRule.onNodeWithText("0%").assertIsDisplayed()
        composeRule.onNodeWithText("0 / 0 topics").assertIsDisplayed()
    }

    @Test
    fun todayScreenPlacesCompactStudyShortcutDirectlyBelowUrgeSupport() {
        var clicked = false
        val data = EmberDashboardData(
            profile = UserProfile(displayName = "", onboardingCompleted = true),
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList(),
            isGuest = true
        )

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                TodayScreen(
                    data = data,
                    nowMs = 1_766_580_000_000L,
                    onStartStreak = {},
                    onRequestResetStreak = {},
                    onOpenUrgeSupport = {},
                    onToggleHabit = { _, _ -> },
                    onOpenJournal = {},
                    onOpenProtect = {},
                    studySummaryText = "Focus timer · 0m · Syllabus",
                    onOpenStudyMode = { clicked = true }
                )
            }
        }

        val studyShortcut = composeRule.onNodeWithTag("today_study_mode_shortcut").performScrollTo()
        val urgeBounds = composeRule.onNodeWithTag("today_urge_support_card").getUnclippedBoundsInRoot()
        val studyBounds = studyShortcut.getUnclippedBoundsInRoot()
        val weeklyBounds = composeRule.onNodeWithTag("today_weekly_activity_card").getUnclippedBoundsInRoot()

        assertTrue("Study shortcut should be BELOW Urge Support (study.top=${studyBounds.top}, urge.bottom=${urgeBounds.bottom})", studyBounds.top >= urgeBounds.bottom)
        assertTrue("Study shortcut should be ABOVE Weekly Activity (study.bottom=${studyBounds.bottom}, weekly.top=${weeklyBounds.top})", studyBounds.bottom <= weeklyBounds.top)
        assertTrue("Study shortcut height >= 48dp", (studyBounds.bottom - studyBounds.top) >= 47.9.dp)

        composeRule.onNodeWithText("Focus timer · 0m · Syllabus").assertIsDisplayed()
        studyShortcut.performClick()
        assertTrue(clicked)
    }

    // --- 7. Pomodoro Session Setup Sheet & Auto-start Breaks ---

    @Test
    fun pomodoroTotalCalculationAndFormulaFormatting() {
        assertEquals(
            174,
            StudyTimerEngine.calculatePomodoroTotalMinutes(
                cycles = 3,
                focusMinutes = 50,
                shortBreakMinutes = 12
            )
        )
        assertEquals(
            "2h 54m",
            StudyTimerEngine.formatGoalMinutes(
                StudyTimerEngine.calculatePomodoroTotalMinutes(3, 50, 12)
            )
        )
        assertEquals(
            "3 × 50m focus + 2 × 12m break",
            StudyTimerEngine.formatPomodoroFormula(3, 50, 12)
        )

        // Single cycle has zero breaks
        assertEquals(25, StudyTimerEngine.calculatePomodoroTotalMinutes(1, 25, 5))
        assertEquals("25m", StudyTimerEngine.formatGoalMinutes(25))
        assertEquals("1 × 25m focus", StudyTimerEngine.formatPomodoroFormula(1, 25, 5))

        // Two cycles has exactly 1 break
        assertEquals(60, StudyTimerEngine.calculatePomodoroTotalMinutes(2, 25, 10))
        assertEquals("2 × 25m focus + 1 × 10m break", StudyTimerEngine.formatPomodoroFormula(2, 25, 10))

        // Clamps out-of-range inputs cleanly
        assertEquals(
            StudyTimerEngine.calculatePomodoroTotalMinutes(12, 50, 60),
            StudyTimerEngine.calculatePomodoroTotalMinutes(99, 50, 999)
        )
    }

    @Test
    fun pomodoroAutoStartBreaksTransitionsStudyToRunningBreakAndKeepsDefaultManual() {
        val start = ClockSnapshot(wallMs = 1_766_580_000_000L, elapsedMs = 10_000L, bootCount = 1)
        val after25m = ClockSnapshot(wallMs = 1_766_580_000_000L + 25 * 60_000L, elapsedMs = 10_000L + 25 * 60_000L, bootCount = 1)
        val session = StudyTimerEngine.createRunningSession(
            subjectId = "s1",
            subjectNameSnapshot = "Physics",
            mode = StudyMode.POMODORO,
            phase = StudySessionPhase.STUDY,
            completedCycles = 0,
            targetCycles = 2,
            pomodoroFocusMinutes = 25,
            pomodoroShortBreakMinutes = 12,
            pomodoroLongBreakMinutes = 15,
            now = start,
            id = "pomo_1"
        )

        // Default autoStartBreaks = false preserves explicit AWAITING_CONFIRMATION
        val manualOutcome = StudyTimerEngine.reconcileExpiredWithAutoBreak(
            session = session,
            now = after25m,
            autoStartBreaks = false,
            nextSessionId = "break_manual"
        )
        assertNotNull(manualOutcome)
        assertEquals(StudySessionStatus.AWAITING_CONFIRMATION, manualOutcome!!.updatedCurrent.status)
        assertNull(manualOutcome.autoStartedBreak)

        // autoStartBreaks = true completes study session and auto-starts SHORT_BREAK
        val autoOutcome = StudyTimerEngine.reconcileExpiredWithAutoBreak(
            session = session,
            now = after25m,
            autoStartBreaks = true,
            nextSessionId = "break_1"
        )
        assertNotNull(autoOutcome)
        assertEquals(StudySessionStatus.COMPLETED, autoOutcome!!.updatedCurrent.status)
        val runningBreak = autoOutcome.autoStartedBreak
        assertNotNull(runningBreak)
        assertEquals(StudySessionPhase.SHORT_BREAK, runningBreak!!.phase)
        assertEquals(StudySessionStatus.RUNNING, runningBreak.status)
        assertEquals(12 * 60_000L, runningBreak.plannedDurationMs)
        assertEquals(1, runningBreak.completedCycles)

        // Break expiry always requires manual confirmation before starting next STUDY phase
        val afterBreak = ClockSnapshot(
            wallMs = after25m.wallMs + 12 * 60_000L,
            elapsedMs = after25m.elapsedMs + 12 * 60_000L,
            bootCount = 1
        )
        val breakExpired = StudyTimerEngine.reconcileExpiredWithAutoBreak(
            session = runningBreak,
            now = afterBreak,
            autoStartBreaks = true,
            nextSessionId = "study_2"
        )
        assertNotNull(breakExpired)
        assertEquals(StudySessionStatus.AWAITING_CONFIRMATION, breakExpired!!.updatedCurrent.status)
        assertNull(breakExpired.autoStartedBreak)
        assertEquals(StudySessionPhase.STUDY, breakExpired.updatedCurrent.pendingNextPhase)

        // Target cycle completed -> auto-starts LONG_BREAK
        val finalStudy = session.copy(id = "pomo_2", completedCycles = 1)
        val longBreakOutcome = StudyTimerEngine.reconcileExpiredWithAutoBreak(
            session = finalStudy,
            now = after25m,
            autoStartBreaks = true,
            nextSessionId = "long_break_1"
        )
        assertEquals(StudySessionPhase.LONG_BREAK, longBreakOutcome?.autoStartedBreak?.phase)
        assertEquals(StudySessionStatus.RUNNING, longBreakOutcome?.autoStartedBreak?.status)
    }

    @Test
    fun studyPreferencesAndBackupPersistAutoStartBreaksAndDefaultFalseForLegacy() = runBlocking {
        val db = newInMemoryDb()
        val prefsStore = newPrefsStore("auto_break")
        val clock = FakeClock()
        val repository = newRepo(db = db, prefs = prefsStore, clock = clock)

        // Default & clamping in StudyPreferencesStore
        prefsStore.updatePomodoroSession(cycles = 3, shortBreakMinutes = 12, autoStartBreaks = true)
        val saved = prefsStore.getSnapshot()
        assertEquals(3, saved.pomodoroCyclesBeforeLongBreak)
        assertEquals(12, saved.pomodoroShortBreakMinutes)
        assertTrue(saved.autoStartBreaks)

        prefsStore.updatePomodoroSession(cycles = 99, shortBreakMinutes = 0, autoStartBreaks = false)
        val clamped = prefsStore.getSnapshot()
        assertEquals(12, clamped.pomodoroCyclesBeforeLongBreak)
        assertEquals(1, clamped.pomodoroShortBreakMinutes)
        assertFalse(clamped.autoStartBreaks)

        // Repository auto-start break reconciliation end-to-end
        prefsStore.updateAll(
            saved.copy(
                pomodoroFocusMinutes = 25,
                pomodoroShortBreakMinutes = 12,
                pomodoroCyclesBeforeLongBreak = 3,
                autoStartBreaks = true
            )
        )
        val started = (repository.startSession(StudyMode.POMODORO, null, 25) as StudyOpResult.Ok).value
        clock.advanceBoth(25 * 60_000L)
        val reconciled = repository.reconcileActiveSessionNow()
        assertNotNull(reconciled)
        assertEquals(StudySessionPhase.SHORT_BREAK, reconciled!!.phase)
        assertEquals(StudySessionStatus.RUNNING, reconciled.status)
        val originalPersisted = db.studySessionDao().getById(started.id)?.toDomain()
        assertEquals(StudySessionStatus.COMPLETED, originalPersisted?.status)

        // Backup round-trip with autoStartBreaks = true
        val payload = BackupPayload(
            profile = null,
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList(),
            commitmentConfig = null,
            dnsProtectionConfig = null,
            dnsCustomRules = emptyList(),
            keywordRules = emptyList(),
            accountabilityConfig = null,
            timeDelayRequests = emptyList(),
            studyPreferences = saved
        )
        val encoded = BackupSerializer.encode(payload)
        val decoded = BackupSerializer.decodeAndValidate(encoded)
        assertEquals(true, decoded.studyPreferences?.autoStartBreaks)
        assertEquals(3, decoded.studyPreferences?.pomodoroCyclesBeforeLongBreak)
        assertEquals(12, decoded.studyPreferences?.pomodoroShortBreakMinutes)

        // Legacy JSON missing autoStartBreaks defaults safely to false
        val legacyJson = org.json.JSONObject(String(encoded, Charsets.UTF_8))
        legacyJson.getJSONObject("studyPreferences").remove("autoStartBreaks")
        val decodedLegacy = BackupSerializer.decodeAndValidate(legacyJson.toString().toByteArray(Charsets.UTF_8))
        assertEquals(false, decodedLegacy.studyPreferences?.autoStartBreaks)
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun pomodoroSessionSetupSheetLiveTotalCustomSteppersValidationAndBounds() {
        var appliedResult: Triple<Int, Int, Boolean>? = null
        var dismissed = false

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                PomodoroSessionSetupContent(
                    focusMinutes = 50,
                    initialCycles = 3,
                    initialShortBreakMinutes = 12,
                    initialAutoStartBreaks = false,
                    onDismiss = { dismissed = true },
                    onApply = { cycles, shortBreak, autoStart ->
                        appliedResult = Triple(cycles, shortBreak, autoStart)
                    }
                )
            }
        }

        // Pre-populates non-preset short break (12m) directly in Custom expanded mode
        composeRule.onNodeWithTag("session_setup_break_input").assertIsDisplayed()
        composeRule.onNodeWithTag("session_setup_total_formula")
            .assertTextEquals("3 × 50m focus + 2 × 12m break")
        composeRule.onNodeWithTag("session_setup_total_time").assertTextEquals("2h 54m")

        // Explicit label "Minutes" must appear ABOVE the text field
        val breakLabelBounds = composeRule.onNodeWithTag("session_setup_break_label").getUnclippedBoundsInRoot()
        val breakInputBounds = composeRule.onNodeWithTag("session_setup_break_input").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Minutes label above field (label.bottom=${breakLabelBounds.bottom}, input.top=${breakInputBounds.top})",
            breakLabelBounds.bottom <= breakInputBounds.top
        )

        // Stepper controls reserve >= 44dp visual and >= 48dp touch target
        listOf("session_setup_break_decrement", "session_setup_break_increment").forEach { tag ->
            val node = composeRule.onNodeWithTag(tag)
            val touch = node.fetchSemanticsNode().touchBoundsInRoot
            val visual = node.getUnclippedBoundsInRoot()
            assertTrue("$tag visual width >= 44dp", (visual.right - visual.left) >= 43.9.dp)
            assertTrue("$tag visual height >= 44dp", (visual.bottom - visual.top) >= 43.9.dp)
            assertTrue("$tag touch width >= 48dp", with(composeRule.density) { touch.width.toDp() } >= 47.9.dp)
            assertTrue("$tag touch height >= 48dp", with(composeRule.density) { touch.height.toDp() } >= 47.9.dp)
        }

        // Invalid short break (empty, 0, 61) shows inline error BELOW field and disables Apply Session
        composeRule.onNodeWithTag("session_setup_break_input").performTextClearance()
        composeRule.onNodeWithTag("session_setup_break_error").assertIsDisplayed()
        composeRule.onNodeWithTag("session_setup_apply_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("session_setup_break_input").performTextInput("0")
        val breakErrorBounds = composeRule.onNodeWithTag("session_setup_break_error").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected break error below field (error.top=${breakErrorBounds.top}, input.bottom=${breakInputBounds.bottom})",
            breakErrorBounds.top >= breakInputBounds.bottom
        )
        composeRule.onNodeWithTag("session_setup_apply_button").assertIsNotEnabled()

        // Stepper + recovers from invalid 0 -> 1 cleanly
        composeRule.onNodeWithTag("session_setup_break_increment").performClick()
        composeRule.onNodeWithTag("session_setup_break_error").assertDoesNotExist()
        composeRule.onNodeWithTag("session_setup_apply_button").assertIsEnabled()

        // Out-of-range 61 shows error; stepper - recovers to 60 cleanly
        composeRule.onNodeWithTag("session_setup_break_input").performTextClearance()
        composeRule.onNodeWithTag("session_setup_break_input").performTextInput("61")
        composeRule.onNodeWithTag("session_setup_break_error").assertIsDisplayed()
        composeRule.onNodeWithTag("session_setup_apply_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("session_setup_break_decrement").performClick()
        composeRule.onNodeWithTag("session_setup_break_error").assertDoesNotExist()
        composeRule.onNodeWithTag("session_setup_apply_button").assertIsEnabled()

        // Expand Cycles -> Custom: verify explicit "Cycles" label above field & inline bounds validation (1..12)
        composeRule.onNodeWithTag("session_setup_cycles_chip_custom").performScrollTo().performClick()
        composeRule.onNodeWithTag("session_setup_cycles_label").performScrollTo().assertIsDisplayed()
        val cyclesLabelBounds = composeRule.onNodeWithTag("session_setup_cycles_label").getUnclippedBoundsInRoot()
        val cyclesInputBounds = composeRule.onNodeWithTag("session_setup_cycles_input").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Cycles label above field (label.bottom=${cyclesLabelBounds.bottom}, input.top=${cyclesInputBounds.top})",
            cyclesLabelBounds.bottom <= cyclesInputBounds.top
        )

        composeRule.onNodeWithTag("session_setup_cycles_input").performTextClearance()
        composeRule.onNodeWithTag("session_setup_cycles_input").performTextInput("13")
        val cyclesErrorBounds = composeRule.onNodeWithTag("session_setup_cycles_error").performScrollTo().getUnclippedBoundsInRoot()
        assertTrue(
            "Expected cycles error below field",
            cyclesErrorBounds.top >= cyclesInputBounds.bottom
        )
        composeRule.onNodeWithTag("session_setup_apply_button").assertIsNotEnabled()

        // Switching back to preset 1 clears error, collapses Custom, updates total to 1 × 50m focus = 50m
        composeRule.onNodeWithTag("session_setup_cycles_chip_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("session_setup_cycles_error").assertDoesNotExist()
        composeRule.onNodeWithTag("session_setup_total_formula").assertTextEquals("1 × 50m focus")
        composeRule.onNodeWithTag("session_setup_total_time").assertTextEquals("50m")

        // Set Cycles = 3, Short Break = 12, toggle Auto-start breaks ON -> apply
        composeRule.onNodeWithTag("session_setup_cycles_chip_3").performScrollTo().performClick()
        composeRule.onNodeWithTag("session_setup_break_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("session_setup_break_input").performTextInput("12")
        composeRule.onNodeWithTag("session_setup_total_time").assertTextEquals("2h 54m")

        composeRule.onNodeWithTag("session_setup_auto_start_switch").performScrollTo().assertIsOff().performClick()
        composeRule.onNodeWithTag("session_setup_auto_start_switch").assertIsOn()

        composeRule.onNodeWithTag("session_setup_apply_button").performClick()
        assertEquals(Triple(3, 12, true), appliedResult)
        assertFalse(dismissed)
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun pomodoroSummaryTriggerOpensSessionSetupSheetOnNarrowLightScreen() {
        val state = StudyModeUiState(
            preferences = StudyPreferences(
                pomodoroFocusMinutes = 25,
                pomodoroShortBreakMinutes = 5,
                pomodoroCyclesBeforeLongBreak = 4,
                selectedMode = StudyMode.POMODORO
            ),
            modeDraft = StudyMode.POMODORO,
            selectedSection = StudySection.TIMER,
            isLoading = false
        )

        composeRule.setContent {
            EmberTheme(darkTheme = false, reducedMotion = true) {
                StudyModeScreen(
                    state = state,
                    onBack = {},
                    onSelectSection = {},
                    onSelectMode = {},
                    onSelectFocusMinutes = {},
                    onSelectSubject = {},
                    onQuickStartFreeStudy = {},
                    onStartPrimary = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                    onDiscard = {},
                    onConfirmNextPomodoro = {},
                    onDeleteSession = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onOpenDetail = {},
                    onOpenChapter = {},
                    onNavigateBackInternal = { false },
                    onCreateSubject = {},
                    onRenameSubject = { _, _ -> },
                    onSetSubjectArchived = { _, _ -> },
                    onCreatePaper = { _, _ -> },
                    onRenamePaper = { _, _ -> },
                    onSetPaperArchived = { _, _ -> },
                    onCreateChapter = { _, _, _, _ -> },
                    onRenameChapter = { _, _ -> },
                    onSetChapterArchived = { _, _ -> },
                    onToggleCheckpoint = { _, _ -> },
                    onAddCustomCheckpoint = { _, _ -> },
                    onRenameCheckpoint = { _, _ -> },
                    onDeleteCheckpoint = { _ -> },
                    onSaveSettings = { _, _, _, _, _, _, _ -> },
                    onApplyPomodoroSession = { _, _, _ -> },
                    onToggleFlipClock = {},
                    onOpenFlipClock = {}
                )
            }
        }

        val trigger = composeRule.onNodeWithTag("study_pomodoro_setup_trigger")
        trigger.assertIsDisplayed()
        val touch = trigger.fetchSemanticsNode().touchBoundsInRoot
        assertTrue(
            "Trigger touch height >= 48dp, got ${with(composeRule.density) { touch.height.toDp() }}",
            with(composeRule.density) { touch.height.toDp() } >= 47.9.dp
        )

        // Tap summary text under 25:00 -> opens Session Setup bottom sheet
        trigger.performClick()
        composeRule.onNodeWithTag("session_setup_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Session Setup").assertIsDisplayed()
        composeRule.onNodeWithTag("session_setup_total_formula").assertTextEquals("4 × 25m focus + 3 × 5m break")
        composeRule.onNodeWithTag("session_setup_total_time").assertTextEquals("1h 55m")
    }
}
