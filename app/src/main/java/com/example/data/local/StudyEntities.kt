package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyMode
import com.example.data.model.StudyPaper
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject

@Entity(
    tableName = "study_subjects",
    indices = [
        Index(value = ["isArchived", "sortOrder"])
    ]
)
data class StudySubjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val archivedAtMs: Long? = null
)

@Entity(
    tableName = "study_papers",
    foreignKeys = [
        ForeignKey(
            entity = StudySubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["subjectId", "isArchived", "sortOrder"])
    ]
)
data class StudyPaperEntity(
    @PrimaryKey val id: String,
    val subjectId: String,
    val name: String,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    val archivedAtMs: Long? = null
)

@Entity(
    tableName = "study_chapters",
    foreignKeys = [
        ForeignKey(
            entity = StudySubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subjectId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StudyPaperEntity::class,
            parentColumns = ["id"],
            childColumns = ["paperId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["subjectId", "isArchived", "sortOrder"]),
        Index(value = ["paperId", "isArchived", "sortOrder"])
    ]
)
data class StudyChapterEntity(
    @PrimaryKey val id: String,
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

@Entity(
    tableName = "study_checkpoints",
    foreignKeys = [
        ForeignKey(
            entity = StudyChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["chapterId", "sortOrder"])
    ]
)
data class StudyCheckpointEntity(
    @PrimaryKey val id: String,
    val chapterId: String,
    val title: String,
    val isCompleted: Boolean = false,
    val sortOrder: Int = 0,
    val isCustom: Boolean = false,
    val completedAtMs: Long? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

/**
 * Persisted study & break sessions.
 * [activeLockSlot] holds `1` while status is RUNNING, PAUSED, or AWAITING_CONFIRMATION,
 * and `NULL` once COMPLETED or CANCELLED. Paired with the unique index on [activeLockSlot],
 * SQLite guarantees at most one active session at any moment (multiple NULLs are allowed).
 */
@Entity(
    tableName = "study_sessions",
    indices = [
        Index(value = ["localDateKey"]),
        Index(value = ["status"]),
        Index(value = ["subjectId"]),
        Index(value = ["activeLockSlot"], unique = true)
    ]
)
data class StudySessionEntity(
    @PrimaryKey val id: String,
    val subjectId: String? = null,
    val subjectNameSnapshot: String = "",
    val paperId: String? = null,
    val chapterId: String? = null,
    val localDateKey: String,
    val mode: String,
    val phase: String,
    val status: String,
    val activeLockSlot: Int? = null,
    val plannedDurationMs: Long = 0L,
    val accumulatedActiveMs: Long = 0L,
    val segmentStartWallMs: Long? = null,
    val segmentStartElapsedMs: Long? = null,
    val segmentStartBootCount: Int? = null,
    val startedAtMs: Long = 0L,
    val endedAtMs: Long? = null,
    val completedCycles: Int = 0,
    val targetCycles: Int = 4,
    val pomodoroFocusMinutes: Int = 25,
    val pomodoroShortBreakMinutes: Int = 5,
    val pomodoroLongBreakMinutes: Int = 15,
    val pendingNextPhase: String? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)

// --- Domain <-> Entity Mappers ---

fun StudySubjectEntity.toDomain(): StudySubject = StudySubject(
    id = id,
    name = name,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    archivedAtMs = archivedAtMs
)

fun StudySubject.toEntity(): StudySubjectEntity = StudySubjectEntity(
    id = id,
    name = name,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    archivedAtMs = archivedAtMs
)

fun StudyPaperEntity.toDomain(): StudyPaper = StudyPaper(
    id = id,
    subjectId = subjectId,
    name = name,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    archivedAtMs = archivedAtMs
)

fun StudyPaper.toEntity(): StudyPaperEntity = StudyPaperEntity(
    id = id,
    subjectId = subjectId,
    name = name,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    archivedAtMs = archivedAtMs
)

fun StudyChapterEntity.toDomain(): StudyChapter = StudyChapter(
    id = id,
    subjectId = subjectId,
    paperId = paperId,
    name = name,
    chapterNumber = chapterNumber,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    archivedAtMs = archivedAtMs
)

fun StudyChapter.toEntity(): StudyChapterEntity = StudyChapterEntity(
    id = id,
    subjectId = subjectId,
    paperId = paperId,
    name = name,
    chapterNumber = chapterNumber,
    sortOrder = sortOrder,
    isArchived = isArchived,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs,
    archivedAtMs = archivedAtMs
)

fun StudyCheckpointEntity.toDomain(): StudyCheckpoint = StudyCheckpoint(
    id = id,
    chapterId = chapterId,
    title = title,
    isCompleted = isCompleted,
    sortOrder = sortOrder,
    isCustom = isCustom,
    completedAtMs = completedAtMs,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs
)

fun StudyCheckpoint.toEntity(): StudyCheckpointEntity = StudyCheckpointEntity(
    id = id,
    chapterId = chapterId,
    title = title,
    isCompleted = isCompleted,
    sortOrder = sortOrder,
    isCustom = isCustom,
    completedAtMs = completedAtMs,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs
)

fun StudySessionEntity.toDomain(): StudySession = StudySession(
    id = id,
    subjectId = subjectId,
    subjectNameSnapshot = subjectNameSnapshot,
    paperId = paperId,
    chapterId = chapterId,
    localDateKey = localDateKey,
    mode = StudyMode.fromName(mode),
    phase = StudySessionPhase.fromName(phase),
    status = StudySessionStatus.fromName(status),
    plannedDurationMs = plannedDurationMs,
    accumulatedActiveMs = accumulatedActiveMs,
    segmentStartWallMs = segmentStartWallMs,
    segmentStartElapsedMs = segmentStartElapsedMs,
    segmentStartBootCount = segmentStartBootCount,
    startedAtMs = startedAtMs,
    endedAtMs = endedAtMs,
    completedCycles = completedCycles,
    targetCycles = targetCycles,
    pomodoroFocusMinutes = pomodoroFocusMinutes,
    pomodoroShortBreakMinutes = pomodoroShortBreakMinutes,
    pomodoroLongBreakMinutes = pomodoroLongBreakMinutes,
    pendingNextPhase = pendingNextPhase?.let { StudySessionPhase.fromName(it) },
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs
)

fun StudySession.toEntity(): StudySessionEntity = StudySessionEntity(
    id = id,
    subjectId = subjectId,
    subjectNameSnapshot = subjectNameSnapshot,
    paperId = paperId,
    chapterId = chapterId,
    localDateKey = localDateKey,
    mode = mode.name,
    phase = phase.name,
    status = status.name,
    activeLockSlot = if (status.isActive) 1 else null,
    plannedDurationMs = plannedDurationMs,
    accumulatedActiveMs = accumulatedActiveMs,
    segmentStartWallMs = segmentStartWallMs,
    segmentStartElapsedMs = segmentStartElapsedMs,
    segmentStartBootCount = segmentStartBootCount,
    startedAtMs = startedAtMs,
    endedAtMs = endedAtMs,
    completedCycles = completedCycles,
    targetCycles = targetCycles,
    pomodoroFocusMinutes = pomodoroFocusMinutes,
    pomodoroShortBreakMinutes = pomodoroShortBreakMinutes,
    pomodoroLongBreakMinutes = pomodoroLongBreakMinutes,
    pendingNextPhase = pendingNextPhase?.name,
    createdAtMs = createdAtMs,
    updatedAtMs = updatedAtMs
)
