package com.example.data.model

/**
 * Supported Study Mode timer styles.
 * All three modes run on the same persisted timer engine.
 */
enum class StudyMode(val label: String) {
    FREE_STUDY("Free Study"),
    FOCUS("Focus"),
    POMODORO("Pomodoro");

    companion object {
        fun fromName(raw: String?): StudyMode =
            entries.firstOrNull { it.name == raw } ?: FOCUS
    }
}

/**
 * Session phase for study timing. Only [STUDY] counts toward daily and subject totals.
 */
enum class StudySessionPhase(val label: String) {
    STUDY("Focus"),
    SHORT_BREAK("Short Break"),
    LONG_BREAK("Long Break");

    val countsTowardStudyTotal: Boolean
        get() = this == STUDY

    companion object {
        fun fromName(raw: String?): StudySessionPhase =
            entries.firstOrNull { it.name == raw } ?: STUDY
    }
}

/**
 * Persisted lifecycle status of a [StudySession].
 * At most one session can hold RUNNING, PAUSED, or AWAITING_CONFIRMATION at a time.
 */
enum class StudySessionStatus {
    RUNNING,
    PAUSED,
    AWAITING_CONFIRMATION,
    COMPLETED,
    CANCELLED;

    val isActive: Boolean
        get() = this == RUNNING || this == PAUSED || this == AWAITING_CONFIRMATION

    companion object {
        fun fromName(raw: String?): StudySessionStatus =
            entries.firstOrNull { it.name == raw } ?: CANCELLED
    }
}

/**
 * Default editable checkpoint template created as persistent records whenever
 * a new chapter is added with the template enabled.
 */
object StudyDefaults {
    val DEFAULT_CHECKPOINT_TEMPLATE: List<String> = listOf(
        "Knowledge (CQ-A)",
        "Comprehension (CQ-B)",
        "Knowledge Revision",
        "Comprehension Revision",
        "Creative Questions (CQ)",
        "CQ Revision",
        "MCQ Practice",
        "MCQ Revision",
        "Full Revision",
        "Chapter Exam",
        "Final Revision"
    )

    val FOCUS_PRESET_MINUTES: List<Int> = listOf(25, 50, 90)
    val POMODORO_CYCLE_PRESETS: List<Int> = listOf(1, 2, 3, 4)
    val POMODORO_SHORT_BREAK_PRESETS: List<Int> = listOf(5, 10, 15)
    const val MIN_FOCUS_MINUTES = 5
    const val MAX_FOCUS_MINUTES = 180
    const val DEFAULT_FOCUS_MINUTES = 50
    const val DEFAULT_DAILY_GOAL_MINUTES = 180
    const val DEFAULT_POMODORO_FOCUS_MINUTES = 25
    const val DEFAULT_POMODORO_SHORT_BREAK_MINUTES = 5
    const val DEFAULT_POMODORO_LONG_BREAK_MINUTES = 15
    const val DEFAULT_POMODORO_CYCLES = 4
    const val MIN_POMODORO_CYCLES = 1
    const val MAX_POMODORO_CYCLES = 12
    const val MIN_POMODORO_SHORT_BREAK_MINUTES = 1
    const val MAX_POMODORO_SHORT_BREAK_MINUTES = 60
}

data class StudySubject(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val archivedAtMs: Long? = null
)

data class StudyPaper(
    val id: String,
    val subjectId: String,
    val name: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val archivedAtMs: Long? = null
)

data class StudyChapter(
    val id: String,
    val subjectId: String,
    val paperId: String? = null,
    val name: String,
    val chapterNumber: Int = 1,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val archivedAtMs: Long? = null
)

data class StudyCheckpoint(
    val id: String,
    val chapterId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0,
    val isCustom: Boolean = false,
    val completedAtMs: Long? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

data class StudySession(
    val id: String,
    val subjectId: String? = null,
    val subjectNameSnapshot: String = "",
    val paperId: String? = null,
    val chapterId: String? = null,
    val localDateKey: String,
    val mode: StudyMode = StudyMode.FOCUS,
    val phase: StudySessionPhase = StudySessionPhase.STUDY,
    val status: StudySessionStatus = StudySessionStatus.PAUSED,
    val plannedDurationMs: Long = 0L,
    val accumulatedActiveMs: Long = 0L,
    val segmentStartWallMs: Long? = null,
    val segmentStartElapsedMs: Long? = null,
    val segmentStartBootCount: Int? = null,
    val startedAtMs: Long = 0L,
    val endedAtMs: Long? = null,
    val completedCycles: Int = 0,
    val targetCycles: Int = StudyDefaults.DEFAULT_POMODORO_CYCLES,
    val pomodoroFocusMinutes: Int = StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES,
    val pomodoroShortBreakMinutes: Int = StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES,
    val pomodoroLongBreakMinutes: Int = StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES,
    val pendingNextPhase: StudySessionPhase? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

data class StudyPreferences(
    val dailyGoalMinutes: Int = StudyDefaults.DEFAULT_DAILY_GOAL_MINUTES,
    val defaultFocusMinutes: Int = StudyDefaults.DEFAULT_FOCUS_MINUTES,
    val selectedMode: StudyMode = StudyMode.FOCUS,
    val selectedSubjectId: String? = null,
    val pomodoroFocusMinutes: Int = StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES,
    val pomodoroShortBreakMinutes: Int = StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES,
    val pomodoroLongBreakMinutes: Int = StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES,
    val pomodoroCyclesBeforeLongBreak: Int = StudyDefaults.DEFAULT_POMODORO_CYCLES,
    val syllabusPeriodLabel: String = "",
    val notificationsEnabled: Boolean = true,
    val autoStartBreaks: Boolean = false,
    val flipClockEnabled: Boolean = false,
    val ambientSoundVolume: Float = 0.6f
)

/**
 * Pure computed checkpoint progress. Never stored as an authoritative column.
 */
data class StudyProgressCount(
    val completed: Int = 0,
    val total: Int = 0
) {
    val percentage: Int
        get() {
            if (total <= 0) return 0
            val clampedCompleted = completed.coerceIn(0, total)
            return ((clampedCompleted * 100L + total / 2L) / total.toLong())
                .toInt()
                .coerceIn(0, 100)
        }

    val fraction: Float
        get() = if (total <= 0) 0f else (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    operator fun plus(other: StudyProgressCount): StudyProgressCount =
        StudyProgressCount(completed = completed + other.completed, total = total + other.total)
}

data class ChapterWithProgress(
    val chapter: StudyChapter,
    val checkpoints: List<StudyCheckpoint>,
    val progress: StudyProgressCount
)

data class PaperWithProgress(
    val paper: StudyPaper,
    val chapters: List<ChapterWithProgress>,
    val progress: StudyProgressCount
)

data class SubjectWithSyllabus(
    val subject: StudySubject,
    val papers: List<PaperWithProgress>,
    val directChapters: List<ChapterWithProgress>,
    val progress: StudyProgressCount
)

/**
 * Row model for the Syllabus Overview screen.
 * Subjects with papers display their active papers directly for fast drill-down
 * (matching the approved reference hierarchy), while subjects without papers
 * appear as direct Subject rows supporting chapters directly.
 */
sealed class SyllabusOverviewItem {
    abstract val id: String
    abstract val title: String
    abstract val progress: StudyProgressCount
    abstract val chapterCount: Int

    data class PaperItem(
        val subject: StudySubject,
        val paperWithProgress: PaperWithProgress
    ) : SyllabusOverviewItem() {
        override val id: String = "paper_${paperWithProgress.paper.id}"
        override val title: String = paperWithProgress.paper.name
        override val progress: StudyProgressCount = paperWithProgress.progress
        override val chapterCount: Int = paperWithProgress.chapters.size
    }

    data class SubjectItem(
        val subjectWithSyllabus: SubjectWithSyllabus
    ) : SyllabusOverviewItem() {
        override val id: String = "subject_${subjectWithSyllabus.subject.id}"
        override val title: String = subjectWithSyllabus.subject.name
        override val progress: StudyProgressCount = subjectWithSyllabus.progress
        override val chapterCount: Int = subjectWithSyllabus.directChapters.size
    }
}

/**
 * Selection target for the Syllabus detail screen (either a Paper or a Subject directly).
 */
sealed class SyllabusDetailTarget {
    data class SubjectTarget(val subjectId: String) : SyllabusDetailTarget()
    data class PaperTarget(val subjectId: String, val paperId: String) : SyllabusDetailTarget()
}
