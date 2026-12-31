package com.example.data.study

import androidx.room.withTransaction
import com.example.data.local.EmberDatabase
import com.example.data.local.StudyChapterEntity
import com.example.data.local.StudyCheckpointEntity
import com.example.data.local.StudyPaperEntity
import com.example.data.local.StudySubjectEntity
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.ChapterWithProgress
import com.example.data.model.PaperWithProgress
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyMode
import com.example.data.model.StudyPaper
import com.example.data.model.StudyProgressCount
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject
import com.example.data.model.SubjectWithSyllabus
import com.example.data.model.SyllabusOverviewItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Result wrapper for study mutations carrying clear, user-facing validation errors.
 */
sealed class StudyOpResult<out T> {
    data class Ok<T>(val value: T) : StudyOpResult<T>()
    data class Err(val message: String) : StudyOpResult<Nothing>()
}

/**
 * Single local-first repository coordinating Study Mode timer state, syllabus hierarchy CRUD,
 * dynamic progress aggregation, and WorkManager completion alerts.
 */
class StudyRepository(
    private val database: EmberDatabase,
    private val preferencesStore: StudyPreferencesStore,
    private val clock: StudyClock,
    private val timerScheduler: StudyTimerCoordinator? = null
) {
    val subjectsFlow: Flow<List<StudySubject>> =
        database.studySubjectDao().observeAll().map { list -> list.map { it.toDomain() } }

    val papersFlow: Flow<List<StudyPaper>> =
        database.studyPaperDao().observeAll().map { list -> list.map { it.toDomain() } }

    val chaptersFlow: Flow<List<StudyChapter>> =
        database.studyChapterDao().observeAll().map { list -> list.map { it.toDomain() } }

    val checkpointsFlow: Flow<List<StudyCheckpoint>> =
        database.studyCheckpointDao().observeAll().map { list -> list.map { it.toDomain() } }

    val activeSessionFlow: Flow<StudySession?> =
        database.studySessionDao().observeActiveSession().map { it?.toDomain() }

    val allSessionsFlow: Flow<List<StudySession>> =
        database.studySessionDao().observeAll().map { list -> list.map { it.toDomain() } }

    val preferencesFlow = preferencesStore.preferences

    // --- Subjects ---

    suspend fun createSubject(name: String): StudyOpResult<StudySubject> {
        val clean = name.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Enter a subject name.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val existing = database.studySubjectDao().getAll()
            val duplicate = existing.any { !it.isArchived && it.name.equals(clean, ignoreCase = true) }
            if (duplicate) {
                return@withTransaction StudyOpResult.Err("A subject named \"$clean\" already exists.")
            }
            val nextOrder = (database.studySubjectDao().getMaxSortOrder() ?: -1) + 1
            val entity = StudySubjectEntity(
                id = UUID.randomUUID().toString(),
                name = clean,
                sortOrder = nextOrder,
                isArchived = false,
                createdAtMs = now,
                updatedAtMs = now
            )
            database.studySubjectDao().upsert(entity)
            StudyOpResult.Ok(entity.toDomain())
        }
    }

    suspend fun renameSubject(id: String, newName: String): StudyOpResult<Unit> {
        val clean = newName.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Subject name cannot be empty.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studySubjectDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Subject not found.")
            val duplicate = database.studySubjectDao().getAll().any {
                !it.isArchived && it.id != id && it.name.equals(clean, ignoreCase = true)
            }
            if (duplicate) {
                return@withTransaction StudyOpResult.Err("A subject named \"$clean\" already exists.")
            }
            database.studySubjectDao().upsert(target.copy(name = clean, updatedAtMs = now))
            StudyOpResult.Ok(Unit)
        }
    }

    suspend fun setSubjectArchived(id: String, archived: Boolean): StudyOpResult<Unit> {
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studySubjectDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Subject not found.")
            database.studySubjectDao().upsert(
                target.copy(
                    isArchived = archived,
                    archivedAtMs = if (archived) now else null,
                    updatedAtMs = now
                )
            )
            StudyOpResult.Ok(Unit)
        }
    }

    // --- Papers (Optional layer under Subject) ---

    suspend fun createPaper(subjectId: String, name: String): StudyOpResult<StudyPaper> {
        val clean = name.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Enter a paper name.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val subject = database.studySubjectDao().getById(subjectId)
                ?: return@withTransaction StudyOpResult.Err("Parent subject not found.")
            val duplicate = database.studyPaperDao().getAll().any {
                it.subjectId == subject.id && !it.isArchived && it.name.equals(clean, ignoreCase = true)
            }
            if (duplicate) {
                return@withTransaction StudyOpResult.Err("A paper named \"$clean\" already exists.")
            }
            val nextOrder = (database.studyPaperDao().getMaxSortOrderForSubject(subject.id) ?: -1) + 1
            val entity = StudyPaperEntity(
                id = UUID.randomUUID().toString(),
                subjectId = subject.id,
                name = clean,
                sortOrder = nextOrder,
                isArchived = false,
                createdAtMs = now,
                updatedAtMs = now
            )
            database.studyPaperDao().upsert(entity)
            StudyOpResult.Ok(entity.toDomain())
        }
    }

    suspend fun renamePaper(id: String, newName: String): StudyOpResult<Unit> {
        val clean = newName.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Paper name cannot be empty.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studyPaperDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Paper not found.")
            val duplicate = database.studyPaperDao().getAll().any {
                it.subjectId == target.subjectId && !it.isArchived && it.id != id &&
                    it.name.equals(clean, ignoreCase = true)
            }
            if (duplicate) {
                return@withTransaction StudyOpResult.Err("A paper named \"$clean\" already exists.")
            }
            database.studyPaperDao().upsert(target.copy(name = clean, updatedAtMs = now))
            StudyOpResult.Ok(Unit)
        }
    }

    suspend fun setPaperArchived(id: String, archived: Boolean): StudyOpResult<Unit> {
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studyPaperDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Paper not found.")
            database.studyPaperDao().upsert(
                target.copy(
                    isArchived = archived,
                    archivedAtMs = if (archived) now else null,
                    updatedAtMs = now
                )
            )
            StudyOpResult.Ok(Unit)
        }
    }

    // --- Chapters ---

    suspend fun createChapter(
        subjectId: String,
        paperId: String?,
        name: String,
        useDefaultTemplate: Boolean = true
    ): StudyOpResult<StudyChapter> {
        val clean = name.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Enter a chapter name.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val subject = database.studySubjectDao().getById(subjectId)
                ?: return@withTransaction StudyOpResult.Err("Parent subject not found.")
            if (paperId != null) {
                val paper = database.studyPaperDao().getById(paperId)
                    ?: return@withTransaction StudyOpResult.Err("Parent paper not found.")
                if (paper.subjectId != subject.id) {
                    return@withTransaction StudyOpResult.Err("Paper does not belong to this subject.")
                }
            }
            val nextNumber = (database.studyChapterDao().getMaxChapterNumber(subject.id, paperId) ?: 0) + 1
            val nextOrder = (database.studyChapterDao().getMaxSortOrder(subject.id, paperId) ?: -1) + 1
            val chapterEntity = StudyChapterEntity(
                id = UUID.randomUUID().toString(),
                subjectId = subject.id,
                paperId = paperId,
                name = clean,
                chapterNumber = nextNumber,
                sortOrder = nextOrder,
                isArchived = false,
                createdAtMs = now,
                updatedAtMs = now
            )
            database.studyChapterDao().upsert(chapterEntity)
            if (useDefaultTemplate) {
                val defaults = StudyDefaults.DEFAULT_CHECKPOINT_TEMPLATE.mapIndexed { idx, title ->
                    StudyCheckpointEntity(
                        id = UUID.randomUUID().toString(),
                        chapterId = chapterEntity.id,
                        title = title,
                        isCompleted = false,
                        sortOrder = idx,
                        isCustom = false,
                        completedAtMs = null,
                        createdAtMs = now,
                        updatedAtMs = now
                    )
                }
                database.studyCheckpointDao().upsertAll(defaults)
            }
            StudyOpResult.Ok(chapterEntity.toDomain())
        }
    }

    suspend fun renameChapter(id: String, newName: String): StudyOpResult<Unit> {
        val clean = newName.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Chapter name cannot be empty.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studyChapterDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Chapter not found.")
            database.studyChapterDao().upsert(target.copy(name = clean, updatedAtMs = now))
            StudyOpResult.Ok(Unit)
        }
    }

    suspend fun setChapterArchived(id: String, archived: Boolean): StudyOpResult<Unit> {
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studyChapterDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Chapter not found.")
            database.studyChapterDao().upsert(
                target.copy(
                    isArchived = archived,
                    archivedAtMs = if (archived) now else null,
                    updatedAtMs = now
                )
            )
            StudyOpResult.Ok(Unit)
        }
    }

    // --- Checkpoints ---

    suspend fun toggleCheckpoint(id: String, completed: Boolean): StudyOpResult<Unit> {
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studyCheckpointDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Checkpoint not found.")
            if (target.isCompleted == completed) return@withTransaction StudyOpResult.Ok(Unit)
            database.studyCheckpointDao().upsert(
                target.copy(
                    isCompleted = completed,
                    completedAtMs = if (completed) now else null,
                    updatedAtMs = now
                )
            )
            StudyOpResult.Ok(Unit)
        }
    }

    suspend fun addCustomCheckpoint(chapterId: String, title: String): StudyOpResult<StudyCheckpoint> {
        val clean = title.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Enter a checkpoint title.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val chapter = database.studyChapterDao().getById(chapterId)
                ?: return@withTransaction StudyOpResult.Err("Chapter not found.")
            val nextOrder = (database.studyCheckpointDao().getMaxSortOrderForChapter(chapter.id) ?: -1) + 1
            val entity = StudyCheckpointEntity(
                id = UUID.randomUUID().toString(),
                chapterId = chapter.id,
                title = clean,
                isCompleted = false,
                sortOrder = nextOrder,
                isCustom = true,
                completedAtMs = null,
                createdAtMs = now,
                updatedAtMs = now
            )
            database.studyCheckpointDao().upsert(entity)
            StudyOpResult.Ok(entity.toDomain())
        }
    }

    suspend fun renameCheckpoint(id: String, newTitle: String): StudyOpResult<Unit> {
        val clean = newTitle.trim().take(MAX_NAME_LENGTH)
        if (clean.isEmpty()) return StudyOpResult.Err("Checkpoint title cannot be empty.")
        val now = clock.wallTimeMs()
        return database.withTransaction {
            val target = database.studyCheckpointDao().getById(id)
                ?: return@withTransaction StudyOpResult.Err("Checkpoint not found.")
            database.studyCheckpointDao().upsert(target.copy(title = clean, updatedAtMs = now))
            StudyOpResult.Ok(Unit)
        }
    }

    suspend fun deleteCheckpoint(id: String): StudyOpResult<Unit> {
        return database.withTransaction {
            database.studyCheckpointDao().deleteById(id)
            StudyOpResult.Ok(Unit)
        }
    }

    // --- Timer / Session Engine Operations ---

    suspend fun startSession(
        mode: StudyMode,
        subjectId: String?,
        focusMinutes: Int,
        paperId: String? = null,
        chapterId: String? = null
    ): StudyOpResult<StudySession> {
        val now = clock.snapshot()
        val prefs = preferencesStore.getSnapshot()

        val result = database.withTransaction {
            val existing = database.studySessionDao().getActiveSession()?.toDomain()
            if (existing != null) {
                val outcome = StudyTimerEngine.reconcileExpiredWithAutoBreak(
                    session = existing,
                    now = now,
                    autoStartBreaks = prefs.autoStartBreaks
                )
                if (outcome != null) {
                    database.studySessionDao().upsert(outcome.updatedCurrent.toEntity())
                    val autoBreak = outcome.autoStartedBreak
                    if (autoBreak != null) {
                        database.studySessionDao().insertStrict(autoBreak.toEntity())
                        return@withTransaction StudyOpResult.Err(
                            "A break session just started automatically. Pause or finish it first."
                        )
                    }
                    if (outcome.updatedCurrent.status.isActive) {
                        return@withTransaction StudyOpResult.Err(
                            "A session is waiting for your confirmation. Continue or end it first."
                        )
                    }
                } else {
                    return@withTransaction StudyOpResult.Err(
                        "A study session is already active. Pause or finish it before starting another."
                    )
                }
            }

            val subjectName = if (!subjectId.isNullOrBlank()) {
                database.studySubjectDao().getById(subjectId)?.name ?: "General Study"
            } else {
                "General Study"
            }

            val newSession = StudyTimerEngine.createRunningSession(
                subjectId = subjectId,
                subjectNameSnapshot = subjectName,
                paperId = paperId,
                chapterId = chapterId,
                mode = mode,
                phase = StudySessionPhase.STUDY,
                focusMinutes = focusMinutes,
                targetCycles = prefs.pomodoroCyclesBeforeLongBreak,
                pomodoroFocusMinutes = prefs.pomodoroFocusMinutes,
                pomodoroShortBreakMinutes = prefs.pomodoroShortBreakMinutes,
                pomodoroLongBreakMinutes = prefs.pomodoroLongBreakMinutes,
                now = now
            )
            database.studySessionDao().insertStrict(newSession.toEntity())
            StudyOpResult.Ok(newSession)
        }

        if (result is StudyOpResult.Ok) {
            preferencesStore.setSelectedMode(mode)
            if (mode == StudyMode.FOCUS) {
                preferencesStore.setDefaultFocusMinutes(focusMinutes)
            }
            if (subjectId != null) {
                preferencesStore.setSelectedSubjectId(subjectId)
            }
            timerScheduler?.scheduleForSession(result.value, now, prefs.notificationsEnabled)
        }
        return result
    }

    suspend fun pauseActiveSession(): StudyOpResult<StudySession?> {
        val now = clock.snapshot()
        val updated = database.withTransaction {
            val active = database.studySessionDao().getActiveSession()?.toDomain()
                ?: return@withTransaction null
            val paused = StudyTimerEngine.pause(active, now)
            if (paused != active) {
                database.studySessionDao().upsert(paused.toEntity())
            }
            paused
        }
        timerScheduler?.cancelAll()
        return StudyOpResult.Ok(updated)
    }

    suspend fun resumeActiveSession(): StudyOpResult<StudySession?> {
        val now = clock.snapshot()
        val prefs = preferencesStore.getSnapshot()
        val updated = database.withTransaction {
            val active = database.studySessionDao().getActiveSession()?.toDomain()
                ?: return@withTransaction null
            val resumed = StudyTimerEngine.resume(active, now)
            if (resumed != active) {
                database.studySessionDao().upsert(resumed.toEntity())
            }
            resumed
        }
        if (updated != null && updated.status == StudySessionStatus.RUNNING) {
            timerScheduler?.scheduleForSession(updated, now, prefs.notificationsEnabled)
        }
        return StudyOpResult.Ok(updated)
    }

    suspend fun finishActiveSession(): StudyOpResult<StudySession?> {
        val now = clock.snapshot()
        val finished = database.withTransaction {
            val active = database.studySessionDao().getActiveSession()?.toDomain()
                ?: return@withTransaction null
            val completed = StudyTimerEngine.finish(active, now)
            if (completed != active) {
                database.studySessionDao().upsert(completed.toEntity())
            }
            completed
        }
        timerScheduler?.cancelAll()
        return StudyOpResult.Ok(finished)
    }

    suspend fun discardActiveSession(): StudyOpResult<Unit> {
        val now = clock.snapshot()
        database.withTransaction {
            val active = database.studySessionDao().getActiveSession()?.toDomain()
                ?: return@withTransaction
            val discarded = StudyTimerEngine.discard(active, now)
            database.studySessionDao().upsert(discarded.toEntity())
        }
        timerScheduler?.cancelAll()
        return StudyOpResult.Ok(Unit)
    }

    suspend fun confirmNextPomodoroPhase(): StudyOpResult<StudySession?> {
        val now = clock.snapshot()
        val prefs = preferencesStore.getSnapshot()
        val nextSession = database.withTransaction {
            val active = database.studySessionDao().getActiveSession()?.toDomain()
                ?: return@withTransaction null
            val pair = StudyTimerEngine.confirmNextPomodoroPhase(active, now)
                ?: return@withTransaction null
            val (finishedPrev, nextRunning) = pair
            database.studySessionDao().upsert(finishedPrev.toEntity())
            database.studySessionDao().insertStrict(nextRunning.toEntity())
            nextRunning
        }
        if (nextSession != null) {
            timerScheduler?.scheduleForSession(nextSession, now, prefs.notificationsEnabled)
        }
        return StudyOpResult.Ok(nextSession)
    }

    suspend fun deleteSession(sessionId: String) {
        database.withTransaction {
            val active = database.studySessionDao().getActiveSession()
            database.studySessionDao().deleteById(sessionId)
            if (active?.id == sessionId) {
                timerScheduler?.cancelAll()
            }
        }
    }

    /**
     * Checks persisted active session against current clock and persists completion/awaiting state
     * if fixed duration elapsed while backgrounded or after process death/reboot.
     */
    suspend fun reconcileActiveSessionNow(): StudySession? {
        val now = clock.snapshot()
        val prefs = preferencesStore.getSnapshot()
        val reconciled = database.withTransaction {
            val active = database.studySessionDao().getActiveSession()?.toDomain()
                ?: return@withTransaction null
            val outcome = StudyTimerEngine.reconcileExpiredWithAutoBreak(
                session = active,
                now = now,
                autoStartBreaks = prefs.autoStartBreaks
            ) ?: return@withTransaction active
            database.studySessionDao().upsert(outcome.updatedCurrent.toEntity())
            val autoBreak = outcome.autoStartedBreak
            if (autoBreak != null) {
                database.studySessionDao().insertStrict(autoBreak.toEntity())
                autoBreak
            } else {
                outcome.updatedCurrent
            }
        }
        if (reconciled == null || reconciled.status != StudySessionStatus.RUNNING) {
            timerScheduler?.cancelAll()
        } else {
            timerScheduler?.scheduleForSession(reconciled, now, prefs.notificationsEnabled)
        }
        return reconciled
    }

    suspend fun updatePreferences(
        dailyGoalMinutes: Int,
        pomodoroFocusMinutes: Int,
        pomodoroShortBreakMinutes: Int,
        pomodoroLongBreakMinutes: Int,
        pomodoroCycles: Int,
        syllabusPeriodLabel: String,
        notificationsEnabled: Boolean
    ) {
        preferencesStore.updateSettings(
            dailyGoalMinutes = dailyGoalMinutes,
            pomodoroFocusMinutes = pomodoroFocusMinutes,
            pomodoroShortBreakMinutes = pomodoroShortBreakMinutes,
            pomodoroLongBreakMinutes = pomodoroLongBreakMinutes,
            pomodoroCycles = pomodoroCycles,
            syllabusPeriodLabel = syllabusPeriodLabel,
            notificationsEnabled = notificationsEnabled
        )
        val active = database.studySessionDao().getActiveSession()?.toDomain()
        if (active != null && active.status == StudySessionStatus.RUNNING) {
            timerScheduler?.scheduleForSession(active, clock.snapshot(), notificationsEnabled)
        } else if (!notificationsEnabled) {
            timerScheduler?.cancelAll()
        }
    }

    suspend fun updatePomodoroSession(
        cycles: Int,
        shortBreakMinutes: Int,
        autoStartBreaks: Boolean
    ) {
        preferencesStore.updatePomodoroSession(
            cycles = cycles,
            shortBreakMinutes = shortBreakMinutes,
            autoStartBreaks = autoStartBreaks
        )
    }

    suspend fun selectMode(mode: StudyMode) = preferencesStore.setSelectedMode(mode)

    suspend fun selectFocusMinutes(minutes: Int) = preferencesStore.setDefaultFocusMinutes(minutes)

    suspend fun selectSubject(subjectId: String?) = preferencesStore.setSelectedSubjectId(subjectId)

    suspend fun setFlipClockEnabled(enabled: Boolean) = preferencesStore.setFlipClockEnabled(enabled)

    suspend fun setAmbientSoundVolume(volume: Float) = preferencesStore.setAmbientSoundVolume(volume)

    companion object {
        const val MAX_NAME_LENGTH = 80

        /**
         * Pure hierarchy builder excluding archived subjects/papers/chapters from active totals
         * while computing exact checkpoint counts strictly from persisted records (never averaging percentages).
         */
        fun buildSyllabusTree(
            subjects: List<StudySubject>,
            papers: List<StudyPaper>,
            chapters: List<StudyChapter>,
            checkpoints: List<StudyCheckpoint>
        ): List<SubjectWithSyllabus> {
            val checkpointsByChapter = checkpoints.groupBy { it.chapterId }
            val activeChapters = chapters.filter { !it.isArchived }
            val activePapersBySubject = papers.filter { !it.isArchived }.groupBy { it.subjectId }
            val activeDirectChaptersBySubject = activeChapters
                .filter { it.paperId == null }
                .groupBy { it.subjectId }
            val activeChaptersByPaper = activeChapters
                .filter { it.paperId != null }
                .groupBy { it.paperId!! }

            return subjects
                .filter { !it.isArchived }
                .sortedWith(compareBy({ it.sortOrder }, { it.createdAtMs }))
                .map { subject ->
                    val paperModels = activePapersBySubject[subject.id]
                        .orEmpty()
                        .sortedWith(compareBy({ it.sortOrder }, { it.createdAtMs }))
                        .map { paper ->
                            val paperChapters = activeChaptersByPaper[paper.id]
                                .orEmpty()
                                .sortedWith(compareBy({ it.sortOrder }, { it.chapterNumber }, { it.createdAtMs }))
                                .map { ch ->
                                    val list = checkpointsByChapter[ch.id]
                                        .orEmpty()
                                        .sortedWith(compareBy({ it.sortOrder }, { it.createdAtMs }))
                                    ChapterWithProgress(
                                        chapter = ch,
                                        checkpoints = list,
                                        progress = StudyProgressCount(
                                            completed = list.count { it.isCompleted },
                                            total = list.size
                                        )
                                    )
                                }
                            val paperProgress = paperChapters.fold(StudyProgressCount()) { acc, ch ->
                                acc + ch.progress
                            }
                            PaperWithProgress(
                                paper = paper,
                                chapters = paperChapters,
                                progress = paperProgress
                            )
                        }

                    val directChapterModels = activeDirectChaptersBySubject[subject.id]
                        .orEmpty()
                        .sortedWith(compareBy({ it.sortOrder }, { it.chapterNumber }, { it.createdAtMs }))
                        .map { ch ->
                            val list = checkpointsByChapter[ch.id]
                                .orEmpty()
                                .sortedWith(compareBy({ it.sortOrder }, { it.createdAtMs }))
                            ChapterWithProgress(
                                chapter = ch,
                                checkpoints = list,
                                progress = StudyProgressCount(
                                    completed = list.count { it.isCompleted },
                                    total = list.size
                                )
                            )
                        }

                    val subjectProgress = paperModels.fold(StudyProgressCount()) { acc, p -> acc + p.progress } +
                        directChapterModels.fold(StudyProgressCount()) { acc, c -> acc + c.progress }

                    SubjectWithSyllabus(
                        subject = subject,
                        papers = paperModels,
                        directChapters = directChapterModels,
                        progress = subjectProgress
                    )
                }
        }

        /**
         * Computes overall active syllabus progress strictly as sum(completed) / sum(total).
         */
        fun computeOverallProgress(tree: List<SubjectWithSyllabus>): StudyProgressCount =
            tree.fold(StudyProgressCount()) { acc, subj -> acc + subj.progress }

        /**
         * Builds flat overview rows matching the Syllabus screenshot:
         * - Subjects with active papers show one row per active paper.
         * - Subjects without active papers show a direct subject row (supporting direct chapters).
         */
        fun buildOverviewItems(tree: List<SubjectWithSyllabus>): List<SyllabusOverviewItem> {
            val rows = mutableListOf<SyllabusOverviewItem>()
            tree.forEach { subj ->
                if (subj.papers.isNotEmpty()) {
                    subj.papers.forEach { paper ->
                        rows.add(SyllabusOverviewItem.PaperItem(subj.subject, paper))
                    }
                    // If a subject also has direct chapters alongside papers, include it safely too.
                    if (subj.directChapters.isNotEmpty()) {
                        rows.add(SyllabusOverviewItem.SubjectItem(subj))
                    }
                } else {
                    rows.add(SyllabusOverviewItem.SubjectItem(subj))
                }
            }
            return rows
        }
    }
}
