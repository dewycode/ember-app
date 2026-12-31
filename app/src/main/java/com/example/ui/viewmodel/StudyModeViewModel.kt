package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.StudyChapter
import com.example.data.model.StudyMode
import com.example.data.model.StudyPaper
import com.example.data.model.StudyPreferences
import com.example.data.model.StudyProgressCount
import com.example.data.model.StudySession
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject
import com.example.data.model.SubjectWithSyllabus
import com.example.data.model.SyllabusDetailTarget
import com.example.data.model.SyllabusOverviewItem
import com.example.data.study.StudyClock
import com.example.data.study.StudyOpResult
import com.example.data.study.StudyRepository
import com.example.data.study.StudyTimerEngine
import com.example.data.study.snapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class StudySection(val label: String) {
    TIMER("Timer"),
    SYLLABUS("Syllabus")
}

data class TodayStudySummary(
    val todayDurationMs: Long = 0L,
    val dailyGoalMinutes: Int = 180,
    val syllabusPeriodLabel: String = "",
    val hasActiveSession: Boolean = false
) {
    val compactDuration: String
        get() = StudyTimerEngine.formatCompactDuration(todayDurationMs)

    val subtitleText: String
        get() {
            val syllabusText = syllabusPeriodLabel.trim().takeIf { it.isNotEmpty() }
                ?.let { "$it syllabus" }
                ?: "Syllabus"
            return if (hasActiveSession) {
                "Session active · $compactDuration · $syllabusText"
            } else {
                "Focus timer · $compactDuration · $syllabusText"
            }
        }
}

data class StudyModeUiState(
    val preferences: StudyPreferences = StudyPreferences(),
    val activeSubjects: List<StudySubject> = emptyList(),
    val archivedSubjects: List<StudySubject> = emptyList(),
    val allPapers: List<StudyPaper> = emptyList(),
    val allChapters: List<StudyChapter> = emptyList(),
    val syllabusTree: List<SubjectWithSyllabus> = emptyList(),
    val overviewItems: List<SyllabusOverviewItem> = emptyList(),
    val overallProgress: StudyProgressCount = StudyProgressCount(),
    val activeSession: StudySession? = null,
    val recentSessions: List<StudySession> = emptyList(),
    val todayDateKey: String = "",
    val todayTotalMs: Long = 0L,
    val todaySubjectTotalsMs: Map<String, Long> = emptyMap(),
    val activeElapsedMs: Long = 0L,
    val activeRemainingMs: Long = 0L,
    val activeProgressFraction: Float = 0f,
    val selectedSection: StudySection = StudySection.TIMER,
    val detailTarget: SyllabusDetailTarget? = null,
    val focusedChapterId: String? = null,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val focusMinutesDraft: Int = StudyPreferences().defaultFocusMinutes,
    val modeDraft: StudyMode = StudyPreferences().selectedMode,
    val selectedSubjectIdDraft: String? = null,
    val flipClockDisplayMs: Long = StudyPreferences().defaultFocusMinutes * 60_000L,
    val isLoading: Boolean = true
) {
    val selectedSubject: StudySubject?
        get() = activeSubjects.firstOrNull { it.id == selectedSubjectIdDraft }
            ?: activeSubjects.firstOrNull()

    val todaySummary: TodayStudySummary
        get() = TodayStudySummary(
            todayDurationMs = todayTotalMs,
            dailyGoalMinutes = preferences.dailyGoalMinutes,
            syllabusPeriodLabel = preferences.syllabusPeriodLabel,
            hasActiveSession = activeSession?.status?.isActive == true
        )
}

private data class StudyNavState(
    val selectedSection: StudySection = StudySection.TIMER,
    val detailTarget: SyllabusDetailTarget? = null,
    val focusedChapterId: String? = null,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = ""
)

private data class StudyDraftState(
    val initialized: Boolean = false,
    val focusMinutes: Int = 50,
    val mode: StudyMode = StudyMode.FOCUS,
    val subjectId: String? = null
)

private data class StudyRawData(
    val subjects: List<StudySubject>,
    val papers: List<StudyPaper>,
    val chapters: List<StudyChapter>,
    val checkpoints: List<com.example.data.model.StudyCheckpoint>,
    val sessions: List<StudySession>,
    val prefs: StudyPreferences
)

class StudyModeViewModel(
    private val repository: StudyRepository,
    private val clock: StudyClock
) : ViewModel() {

    private val navState = MutableStateFlow(StudyNavState())
    private val draftState = MutableStateFlow(StudyDraftState())
    private val tickPulse = MutableStateFlow(clock.snapshot())
    private var isStartingSession = false

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val rawDataFlow = combine(
        repository.subjectsFlow,
        repository.papersFlow,
        repository.chaptersFlow,
        repository.checkpointsFlow,
        repository.allSessionsFlow
    ) { subjects, papers, chapters, checkpoints, sessions ->
        Tuple5(subjects, papers, chapters, checkpoints, sessions)
    }.combine(repository.preferencesFlow) { tuple, prefs ->
        StudyRawData(
            subjects = tuple.a,
            papers = tuple.b,
            chapters = tuple.c,
            checkpoints = tuple.d,
            sessions = tuple.e,
            prefs = prefs
        )
    }

    val uiState: StateFlow<StudyModeUiState> = combine(
        rawDataFlow,
        navState,
        draftState,
        tickPulse
    ) { raw, nav, draft, nowSnap ->
        val activeSubjects = raw.subjects.filter { !it.isArchived }
        val archivedSubjects = raw.subjects.filter { it.isArchived }
        val tree = StudyRepository.buildSyllabusTree(
            subjects = raw.subjects,
            papers = raw.papers,
            chapters = raw.chapters,
            checkpoints = raw.checkpoints
        )
        val overallProgress = StudyRepository.computeOverallProgress(tree)
        val overviewItems = StudyRepository.buildOverviewItems(tree)
        val activeSession = raw.sessions.firstOrNull { it.status.isActive }
        val dateKey = nowSnap.localDateKey

        val todayTotalMs = StudyTimerEngine.computeDailyStudyTotalMs(raw.sessions, dateKey, nowSnap)
        val todaySubjectTotals = StudyTimerEngine.computeSubjectTotalsMs(raw.sessions, dateKey, nowSnap)

        val elapsedMs = activeSession?.let { StudyTimerEngine.computeEffectiveElapsedMs(it, nowSnap) } ?: 0L
        val remainingMs = activeSession?.let { StudyTimerEngine.computeRemainingMs(it, nowSnap) } ?: 0L
        val progressFraction = activeSession?.let { StudyTimerEngine.computeProgressFraction(it, nowSnap) } ?: 0f

        val effectiveMode = if (draft.initialized) draft.mode else raw.prefs.selectedMode
        val effectiveFocusMin = if (draft.initialized) draft.focusMinutes else raw.prefs.defaultFocusMinutes
        val effectiveSubjectId = (if (draft.initialized) draft.subjectId else raw.prefs.selectedSubjectId)
            ?.takeIf { id -> activeSubjects.any { it.id == id } }
            ?: activeSubjects.firstOrNull()?.id

        // If the currently viewed detail target was archived or removed, fall back cleanly.
        val validDetailTarget = when (val t = nav.detailTarget) {
            is SyllabusDetailTarget.PaperTarget -> {
                val stillExists = tree.any { s -> s.papers.any { it.paper.id == t.paperId } }
                if (stillExists) t else null
            }
            is SyllabusDetailTarget.SubjectTarget -> {
                val stillExists = tree.any { s -> s.subject.id == t.subjectId }
                if (stillExists) t else null
            }
            null -> null
        }

        val validFocusedChapterId = if (validDetailTarget == null) {
            null
        } else {
            nav.focusedChapterId?.takeIf { cid ->
                raw.chapters.any { it.id == cid && !it.isArchived }
            }
        }

        StudyModeUiState(
            preferences = raw.prefs,
            activeSubjects = activeSubjects,
            archivedSubjects = archivedSubjects,
            allPapers = raw.papers,
            allChapters = raw.chapters,
            syllabusTree = tree,
            overviewItems = overviewItems,
            overallProgress = overallProgress,
            activeSession = activeSession,
            recentSessions = raw.sessions.filter { !it.status.isActive }.take(40),
            todayDateKey = dateKey,
            todayTotalMs = todayTotalMs,
            todaySubjectTotalsMs = todaySubjectTotals,
            activeElapsedMs = elapsedMs,
            activeRemainingMs = remainingMs,
            activeProgressFraction = progressFraction,
            selectedSection = nav.selectedSection,
            detailTarget = validDetailTarget,
            focusedChapterId = validFocusedChapterId,
            isSearchOpen = nav.isSearchOpen,
            searchQuery = nav.searchQuery,
            focusMinutesDraft = effectiveFocusMin,
            modeDraft = effectiveMode,
            selectedSubjectIdDraft = effectiveSubjectId,
            flipClockDisplayMs = StudyTimerEngine.computeFlipClockDisplayMs(
                session = activeSession,
                modeDraft = effectiveMode,
                focusMinutesDraft = effectiveFocusMin,
                pomodoroFocusMinutes = raw.prefs.pomodoroFocusMinutes,
                now = nowSnap
            ),
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StudyModeUiState()
    )

    init {
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                if (!draftState.value.initialized) {
                    draftState.value = StudyDraftState(
                        initialized = true,
                        focusMinutes = prefs.defaultFocusMinutes,
                        mode = prefs.selectedMode,
                        subjectId = prefs.selectedSubjectId
                    )
                }
            }
        }
        // Display-only ticker: recomputes from persisted clock snapshot every second while RUNNING.
        // Never used as the source of truth for elapsed time.
        viewModelScope.launch {
            while (true) {
                val active = uiState.value.activeSession
                val now = clock.snapshot()
                tickPulse.value = now
                if (active != null && active.status == StudySessionStatus.RUNNING &&
                    StudyTimerEngine.isPlannedDurationReached(active, now)
                ) {
                    repository.reconcileActiveSessionNow()
                }
                val delayMs = if (active != null && active.status == StudySessionStatus.RUNNING) {
                    val elapsed = StudyTimerEngine.computeEffectiveElapsedMs(active, now)
                    (1_000L - (elapsed % 1_000L)).coerceIn(100L, 1_000L)
                } else {
                    5_000L
                }
                delay(delayMs)
            }
        }
        viewModelScope.launch {
            repository.reconcileActiveSessionNow()
        }
    }

    fun onResume() {
        tickPulse.value = clock.snapshot()
        viewModelScope.launch {
            repository.reconcileActiveSessionNow()
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    // --- Navigation & Section State ---

    fun selectSection(section: StudySection) {
        navState.value = navState.value.copy(selectedSection = section)
    }

    fun openDetail(target: SyllabusDetailTarget) {
        navState.value = navState.value.copy(
            selectedSection = StudySection.SYLLABUS,
            detailTarget = target,
            focusedChapterId = null
        )
    }

    fun openChapterChecklist(chapterId: String) {
        navState.value = navState.value.copy(focusedChapterId = chapterId)
    }

    /**
     * Handles back navigation inside Study Mode hierarchy.
     * Returns true if an internal level was popped, false if caller should exit Study Mode.
     */
    fun navigateBackInternal(): Boolean {
        val current = navState.value
        if (current.selectedSection == StudySection.SYLLABUS) {
            if (current.focusedChapterId != null) {
                navState.value = current.copy(focusedChapterId = null)
                return true
            }
            if (current.detailTarget != null) {
                navState.value = current.copy(detailTarget = null)
                return true
            }
            if (current.isSearchOpen) {
                navState.value = current.copy(isSearchOpen = false, searchQuery = "")
                return true
            }
        }
        return false
    }

    fun toggleSearch(open: Boolean) {
        navState.value = navState.value.copy(
            isSearchOpen = open,
            searchQuery = if (open) navState.value.searchQuery else ""
        )
    }

    fun updateSearchQuery(query: String) {
        navState.value = navState.value.copy(searchQuery = query)
    }

    // --- Timer Configuration & Actions ---

    fun selectMode(mode: StudyMode) {
        draftState.value = draftState.value.copy(initialized = true, mode = mode)
        viewModelScope.launch { repository.selectMode(mode) }
    }

    fun selectFocusMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            com.example.data.model.StudyDefaults.MIN_FOCUS_MINUTES,
            com.example.data.model.StudyDefaults.MAX_FOCUS_MINUTES
        )
        draftState.value = draftState.value.copy(initialized = true, focusMinutes = clamped)
        viewModelScope.launch { repository.selectFocusMinutes(clamped) }
    }

    fun selectSubject(subjectId: String?) {
        draftState.value = draftState.value.copy(initialized = true, subjectId = subjectId)
        viewModelScope.launch { repository.selectSubject(subjectId) }
    }

    fun setFlipClockEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setFlipClockEnabled(enabled) }
    }

    fun setAmbientSoundVolume(volume: Float) {
        viewModelScope.launch { repository.setAmbientSoundVolume(volume.coerceIn(0f, 1f)) }
    }

    fun startPrimarySession(onStarted: (StudySession) -> Unit = {}) {
        if (isStartingSession) return
        val state = uiState.value
        if (state.activeSession?.status?.isActive == true) {
            onStarted(state.activeSession)
            return
        }
        val mode = state.modeDraft
        val subjectId = state.selectedSubject?.id
        val focusMin = state.focusMinutesDraft
        isStartingSession = true
        viewModelScope.launch {
            try {
                when (val res = repository.startSession(mode = mode, subjectId = subjectId, focusMinutes = focusMin)) {
                    is StudyOpResult.Ok -> {
                        tickPulse.value = clock.snapshot()
                        onStarted(res.value)
                    }
                    is StudyOpResult.Err -> _message.value = res.message
                }
            } finally {
                isStartingSession = false
            }
        }
    }

    fun quickStartFreeStudy(subjectId: String) {
        draftState.value = draftState.value.copy(
            initialized = true,
            mode = StudyMode.FREE_STUDY,
            subjectId = subjectId
        )
        viewModelScope.launch {
            when (val res = repository.startSession(
                mode = StudyMode.FREE_STUDY,
                subjectId = subjectId,
                focusMinutes = uiState.value.focusMinutesDraft
            )) {
                is StudyOpResult.Ok -> tickPulse.value = clock.snapshot()
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun pauseSession() {
        viewModelScope.launch {
            repository.pauseActiveSession()
            tickPulse.value = clock.snapshot()
        }
    }

    fun resumeSession() {
        viewModelScope.launch {
            repository.resumeActiveSession()
            tickPulse.value = clock.snapshot()
        }
    }

    fun finishSession() {
        viewModelScope.launch {
            repository.finishActiveSession()
            tickPulse.value = clock.snapshot()
            _message.value = "Study session saved."
        }
    }

    fun discardSession() {
        viewModelScope.launch {
            repository.discardActiveSession()
            tickPulse.value = clock.snapshot()
            _message.value = "Session discarded."
        }
    }

    fun confirmNextPomodoroPhase() {
        viewModelScope.launch {
            when (val res = repository.confirmNextPomodoroPhase()) {
                is StudyOpResult.Ok -> tickPulse.value = clock.snapshot()
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            tickPulse.value = clock.snapshot()
        }
    }

    fun updateStudySettings(
        dailyGoalMinutes: Int,
        pomodoroFocusMinutes: Int,
        pomodoroShortBreakMinutes: Int,
        pomodoroLongBreakMinutes: Int,
        pomodoroCycles: Int,
        syllabusPeriodLabel: String,
        notificationsEnabled: Boolean
    ) {
        viewModelScope.launch {
            repository.updatePreferences(
                dailyGoalMinutes = dailyGoalMinutes,
                pomodoroFocusMinutes = pomodoroFocusMinutes,
                pomodoroShortBreakMinutes = pomodoroShortBreakMinutes,
                pomodoroLongBreakMinutes = pomodoroLongBreakMinutes,
                pomodoroCycles = pomodoroCycles,
                syllabusPeriodLabel = syllabusPeriodLabel,
                notificationsEnabled = notificationsEnabled
            )
            _message.value = "Study settings saved."
        }
    }

    fun applyPomodoroSession(
        cycles: Int,
        shortBreakMinutes: Int,
        autoStartBreaks: Boolean
    ) {
        viewModelScope.launch {
            repository.updatePomodoroSession(
                cycles = cycles,
                shortBreakMinutes = shortBreakMinutes,
                autoStartBreaks = autoStartBreaks
            )
            _message.value = "Pomodoro session updated."
        }
    }

    // --- Syllabus CRUD ---

    fun createSubject(name: String, onSuccess: (StudySubject) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.createSubject(name)) {
                is StudyOpResult.Ok -> {
                    if (uiState.value.selectedSubjectIdDraft == null) {
                        selectSubject(res.value.id)
                    }
                    onSuccess(res.value)
                }
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun renameSubject(id: String, name: String) {
        viewModelScope.launch {
            when (val res = repository.renameSubject(id, name)) {
                is StudyOpResult.Ok -> Unit
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun setSubjectArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            when (val res = repository.setSubjectArchived(id, archived)) {
                is StudyOpResult.Ok -> {
                    _message.value = if (archived) "Subject archived. History preserved." else "Subject restored."
                }
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun createPaper(subjectId: String, name: String, onSuccess: (StudyPaper) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.createPaper(subjectId, name)) {
                is StudyOpResult.Ok -> onSuccess(res.value)
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun renamePaper(id: String, name: String) {
        viewModelScope.launch {
            when (val res = repository.renamePaper(id, name)) {
                is StudyOpResult.Ok -> Unit
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun setPaperArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            when (val res = repository.setPaperArchived(id, archived)) {
                is StudyOpResult.Ok -> {
                    _message.value = if (archived) "Paper archived." else "Paper restored."
                }
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun createChapter(
        subjectId: String,
        paperId: String?,
        name: String,
        useDefaultTemplate: Boolean = true
    ) {
        viewModelScope.launch {
            when (val res = repository.createChapter(subjectId, paperId, name, useDefaultTemplate)) {
                is StudyOpResult.Ok -> Unit
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun renameChapter(id: String, name: String) {
        viewModelScope.launch {
            when (val res = repository.renameChapter(id, name)) {
                is StudyOpResult.Ok -> Unit
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun setChapterArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            when (val res = repository.setChapterArchived(id, archived)) {
                is StudyOpResult.Ok -> {
                    _message.value = if (archived) "Chapter archived." else "Chapter restored."
                }
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun toggleCheckpoint(id: String, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleCheckpoint(id, completed)
        }
    }

    fun addCustomCheckpoint(chapterId: String, title: String) {
        viewModelScope.launch {
            when (val res = repository.addCustomCheckpoint(chapterId, title)) {
                is StudyOpResult.Ok -> Unit
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun renameCheckpoint(id: String, title: String) {
        viewModelScope.launch {
            when (val res = repository.renameCheckpoint(id, title)) {
                is StudyOpResult.Ok -> Unit
                is StudyOpResult.Err -> _message.value = res.message
            }
        }
    }

    fun deleteCheckpoint(id: String) {
        viewModelScope.launch {
            repository.deleteCheckpoint(id)
        }
    }

    private data class Tuple5<A, B, C, D, E>(
        val a: A,
        val b: B,
        val c: C,
        val d: D,
        val e: E
    )
}
