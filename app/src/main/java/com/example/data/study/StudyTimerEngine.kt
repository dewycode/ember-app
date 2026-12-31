package com.example.data.study

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyMode
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Clock abstraction allowing deterministic unit testing of monotonic timing,
 * wall-clock fallback, and device reboot handling.
 */
interface StudyClock {
    fun wallTimeMs(): Long
    fun elapsedRealtimeMs(): Long
    fun bootCount(): Int?
    fun localDateKey(wallMs: Long = wallTimeMs()): String
}

class AndroidStudyClock(context: Context) : StudyClock {
    private val appContext = context.applicationContext

    override fun wallTimeMs(): Long = System.currentTimeMillis()

    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()

    override fun bootCount(): Int? = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
            .takeIf { it >= 0 }
    }.getOrNull()

    override fun localDateKey(wallMs: Long): String = StudyTimerEngine.dateKeyFor(wallMs)
}

data class ClockSnapshot(
    val wallMs: Long,
    val elapsedMs: Long,
    val bootCount: Int?,
    val localDateKey: String = StudyTimerEngine.dateKeyFor(wallMs)
)

fun StudyClock.snapshot(): ClockSnapshot {
    val wall = wallTimeMs()
    return ClockSnapshot(
        wallMs = wall,
        elapsedMs = elapsedRealtimeMs(),
        bootCount = bootCount(),
        localDateKey = localDateKey(wall)
    )
}

/**
 * Pure, deterministic, persistent-state timer engine powering Free Study, Focus, and Pomodoro.
 *
 * Guarantees:
 * - Source of truth is persisted [StudySession] timestamps, never a UI coroutine counter.
 * - Uses monotonic [elapsedRealtimeMs] within the same boot session (`BOOT_COUNT` match).
 * - Falls back safely to wall-clock delta across device reboot or missing `BOOT_COUNT`.
 * - Fixed-duration sessions clamp active time to `plannedDurationMs` so late wakeups never overcount.
 * - All transitions are idempotent.
 * - Pomodoro never auto-starts the next focus or break period; it enters [StudySessionStatus.AWAITING_CONFIRMATION].
 * - Break phases are tracked explicitly with [StudySessionPhase.SHORT_BREAK] / [StudySessionPhase.LONG_BREAK]
 *   and excluded from study totals.
 */
object StudyTimerEngine {

    private const val MILLIS_PER_SECOND = 1_000L
    private const val MILLIS_PER_MINUTE = 60_000L

    fun dateKeyFor(wallMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(wallMs))
    }

    fun plannedDurationMsForPhase(
        mode: StudyMode,
        phase: StudySessionPhase,
        focusMinutes: Int,
        pomodoroFocusMinutes: Int,
        pomodoroShortBreakMinutes: Int,
        pomodoroLongBreakMinutes: Int
    ): Long = when (mode) {
        StudyMode.FREE_STUDY -> 0L
        StudyMode.FOCUS -> focusMinutes.coerceIn(
            StudyDefaults.MIN_FOCUS_MINUTES,
            StudyDefaults.MAX_FOCUS_MINUTES
        ) * MILLIS_PER_MINUTE
        StudyMode.POMODORO -> when (phase) {
            StudySessionPhase.STUDY -> pomodoroFocusMinutes.coerceIn(1, 180) * MILLIS_PER_MINUTE
            StudySessionPhase.SHORT_BREAK -> pomodoroShortBreakMinutes.coerceIn(1, 60) * MILLIS_PER_MINUTE
            StudySessionPhase.LONG_BREAK -> pomodoroLongBreakMinutes.coerceIn(1, 90) * MILLIS_PER_MINUTE
        }
    }

    fun createRunningSession(
        subjectId: String?,
        subjectNameSnapshot: String,
        paperId: String? = null,
        chapterId: String? = null,
        mode: StudyMode,
        phase: StudySessionPhase = StudySessionPhase.STUDY,
        focusMinutes: Int = StudyDefaults.DEFAULT_FOCUS_MINUTES,
        completedCycles: Int = 0,
        targetCycles: Int = StudyDefaults.DEFAULT_POMODORO_CYCLES,
        pomodoroFocusMinutes: Int = StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES,
        pomodoroShortBreakMinutes: Int = StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES,
        pomodoroLongBreakMinutes: Int = StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES,
        now: ClockSnapshot,
        id: String = UUID.randomUUID().toString()
    ): StudySession {
        val plannedMs = plannedDurationMsForPhase(
            mode = mode,
            phase = phase,
            focusMinutes = focusMinutes,
            pomodoroFocusMinutes = pomodoroFocusMinutes,
            pomodoroShortBreakMinutes = pomodoroShortBreakMinutes,
            pomodoroLongBreakMinutes = pomodoroLongBreakMinutes
        )
        return StudySession(
            id = id,
            subjectId = subjectId,
            subjectNameSnapshot = subjectNameSnapshot.trim(),
            paperId = paperId,
            chapterId = chapterId,
            localDateKey = now.localDateKey,
            mode = mode,
            phase = phase,
            status = StudySessionStatus.RUNNING,
            plannedDurationMs = plannedMs,
            accumulatedActiveMs = 0L,
            segmentStartWallMs = now.wallMs,
            segmentStartElapsedMs = now.elapsedMs,
            segmentStartBootCount = now.bootCount,
            startedAtMs = now.wallMs,
            endedAtMs = null,
            completedCycles = completedCycles.coerceAtLeast(0),
            targetCycles = targetCycles.coerceIn(1, 12),
            pomodoroFocusMinutes = pomodoroFocusMinutes.coerceIn(1, 180),
            pomodoroShortBreakMinutes = pomodoroShortBreakMinutes.coerceIn(1, 60),
            pomodoroLongBreakMinutes = pomodoroLongBreakMinutes.coerceIn(1, 90),
            pendingNextPhase = null,
            createdAtMs = now.wallMs,
            updatedAtMs = now.wallMs
        )
    }

    /**
     * Computes live elapsed active time for a session without mutating it.
     */
    fun computeEffectiveElapsedMs(session: StudySession, now: ClockSnapshot): Long {
        if (session.status != StudySessionStatus.RUNNING) {
            return session.accumulatedActiveMs.coerceAtLeast(0L)
        }
        val canUseMonotonic =
            session.segmentStartBootCount != null &&
                now.bootCount != null &&
                session.segmentStartBootCount == now.bootCount &&
                session.segmentStartElapsedMs != null &&
                now.elapsedMs >= session.segmentStartElapsedMs

        val deltaMs = if (canUseMonotonic) {
            (now.elapsedMs - session.segmentStartElapsedMs!!).coerceAtLeast(0L)
        } else {
            val startWall = session.segmentStartWallMs ?: session.startedAtMs
            (now.wallMs - startWall).coerceAtLeast(0L)
        }

        val rawTotal = session.accumulatedActiveMs.coerceAtLeast(0L) + deltaMs
        return if (session.plannedDurationMs > 0L) {
            rawTotal.coerceAtMost(session.plannedDurationMs)
        } else {
            rawTotal
        }
    }

    fun computeRemainingMs(session: StudySession, now: ClockSnapshot): Long {
        if (session.plannedDurationMs <= 0L) return 0L
        return (session.plannedDurationMs - computeEffectiveElapsedMs(session, now)).coerceAtLeast(0L)
    }

    fun isPlannedDurationReached(session: StudySession, now: ClockSnapshot): Boolean =
        session.status == StudySessionStatus.RUNNING &&
            session.plannedDurationMs > 0L &&
            computeEffectiveElapsedMs(session, now) >= session.plannedDurationMs

    fun computeProgressFraction(session: StudySession, now: ClockSnapshot): Float {
        if (session.plannedDurationMs <= 0L) {
            // Subtle calm 60-minute ambient lap indicator for open-ended Free Study
            val elapsed = computeEffectiveElapsedMs(session, now)
            return ((elapsed % (60L * MILLIS_PER_MINUTE)).toFloat() / (60L * MILLIS_PER_MINUTE).toFloat())
                .coerceIn(0f, 1f)
        }
        return (computeEffectiveElapsedMs(session, now).toFloat() / session.plannedDurationMs.toFloat())
            .coerceIn(0f, 1f)
    }

    fun nextPomodoroPhaseAfter(session: StudySession): Pair<StudySessionPhase, Int> {
        return when (session.phase) {
            StudySessionPhase.STUDY -> {
                val updatedCycles = session.completedCycles + 1
                val target = session.targetCycles.coerceIn(1, 12)
                val next = if (updatedCycles % target == 0) {
                    StudySessionPhase.LONG_BREAK
                } else {
                    StudySessionPhase.SHORT_BREAK
                }
                next to updatedCycles
            }
            StudySessionPhase.SHORT_BREAK,
            StudySessionPhase.LONG_BREAK -> {
                StudySessionPhase.STUDY to session.completedCycles
            }
        }
    }

    /**
     * Idempotently pauses a running session.
     */
    fun pause(session: StudySession, now: ClockSnapshot): StudySession {
        if (session.status != StudySessionStatus.RUNNING) return session
        val elapsed = computeEffectiveElapsedMs(session, now)
        if (session.plannedDurationMs > 0L && elapsed >= session.plannedDurationMs) {
            return completeOrAwaitConfirmation(session, now)
        }
        return session.copy(
            status = StudySessionStatus.PAUSED,
            accumulatedActiveMs = elapsed,
            segmentStartWallMs = null,
            segmentStartElapsedMs = null,
            segmentStartBootCount = null,
            updatedAtMs = now.wallMs
        )
    }

    /**
     * Idempotently resumes a paused session.
     */
    fun resume(session: StudySession, now: ClockSnapshot): StudySession {
        if (session.status != StudySessionStatus.PAUSED) return session
        return session.copy(
            status = StudySessionStatus.RUNNING,
            segmentStartWallMs = now.wallMs,
            segmentStartElapsedMs = now.elapsedMs,
            segmentStartBootCount = now.bootCount,
            updatedAtMs = now.wallMs
        )
    }

    /**
     * Called when a fixed-duration timer expires or when reconciling after app resume/restart.
     * - Focus sessions finish as [StudySessionStatus.COMPLETED].
     * - Pomodoro segments move to [StudySessionStatus.AWAITING_CONFIRMATION] requiring explicit user action.
     */
    fun completeOrAwaitConfirmation(session: StudySession, now: ClockSnapshot): StudySession {
        if (!session.status.isActive) return session
        if (session.status == StudySessionStatus.AWAITING_CONFIRMATION) return session
        val elapsed = computeEffectiveElapsedMs(session, now)
        return if (session.mode == StudyMode.POMODORO) {
            val (nextPhase, updatedCycles) = nextPomodoroPhaseAfter(session)
            session.copy(
                status = StudySessionStatus.AWAITING_CONFIRMATION,
                accumulatedActiveMs = elapsed,
                segmentStartWallMs = null,
                segmentStartElapsedMs = null,
                segmentStartBootCount = null,
                completedCycles = updatedCycles,
                pendingNextPhase = nextPhase,
                updatedAtMs = now.wallMs
            )
        } else {
            session.copy(
                status = StudySessionStatus.COMPLETED,
                accumulatedActiveMs = elapsed,
                segmentStartWallMs = null,
                segmentStartElapsedMs = null,
                segmentStartBootCount = null,
                endedAtMs = now.wallMs,
                pendingNextPhase = null,
                updatedAtMs = now.wallMs
            )
        }
    }

    /**
     * Explicitly finishes and saves the active session as [StudySessionStatus.COMPLETED].
     * Idempotent if already completed or cancelled.
     */
    fun finish(session: StudySession, now: ClockSnapshot): StudySession {
        if (!session.status.isActive) return session
        val elapsed = computeEffectiveElapsedMs(session, now)
        val completedCycles = if (
            session.mode == StudyMode.POMODORO &&
            session.status == StudySessionStatus.RUNNING &&
            session.phase == StudySessionPhase.STUDY &&
            session.plannedDurationMs > 0L &&
            elapsed >= session.plannedDurationMs
        ) {
            session.completedCycles + 1
        } else {
            session.completedCycles
        }
        return session.copy(
            status = StudySessionStatus.COMPLETED,
            accumulatedActiveMs = elapsed,
            segmentStartWallMs = null,
            segmentStartElapsedMs = null,
            segmentStartBootCount = null,
            endedAtMs = now.wallMs,
            completedCycles = completedCycles,
            pendingNextPhase = null,
            updatedAtMs = now.wallMs
        )
    }

    /**
     * Cancels/discards the active session so it is excluded from study totals.
     * Idempotent if already terminal.
     */
    fun discard(session: StudySession, now: ClockSnapshot): StudySession {
        if (!session.status.isActive) return session
        return session.copy(
            status = StudySessionStatus.CANCELLED,
            segmentStartWallMs = null,
            segmentStartElapsedMs = null,
            segmentStartBootCount = null,
            endedAtMs = now.wallMs,
            pendingNextPhase = null,
            updatedAtMs = now.wallMs
        )
    }

    /**
     * Confirms transitioning from an expired Pomodoro segment into the next phase.
     * Returns `(finishedPreviousSession, nextRunningSession)`.
     */
    fun confirmNextPomodoroPhase(
        session: StudySession,
        now: ClockSnapshot,
        nextSessionId: String = UUID.randomUUID().toString()
    ): Pair<StudySession, StudySession>? {
        if (session.mode != StudyMode.POMODORO || session.status != StudySessionStatus.AWAITING_CONFIRMATION) {
            return null
        }
        val nextPhase = session.pendingNextPhase ?: nextPomodoroPhaseAfter(session).first
        val finishedPrev = session.copy(
            status = StudySessionStatus.COMPLETED,
            endedAtMs = now.wallMs,
            pendingNextPhase = null,
            updatedAtMs = now.wallMs
        )
        val nextRunning = createRunningSession(
            id = nextSessionId,
            subjectId = session.subjectId,
            subjectNameSnapshot = session.subjectNameSnapshot,
            paperId = session.paperId,
            chapterId = session.chapterId,
            mode = StudyMode.POMODORO,
            phase = nextPhase,
            completedCycles = session.completedCycles,
            targetCycles = session.targetCycles,
            pomodoroFocusMinutes = session.pomodoroFocusMinutes,
            pomodoroShortBreakMinutes = session.pomodoroShortBreakMinutes,
            pomodoroLongBreakMinutes = session.pomodoroLongBreakMinutes,
            now = now
        )
        return finishedPrev to nextRunning
    }

    /**
     * Reconciles a persisted session against the current clock snapshot.
     * Returns `null` if no persistence update is needed.
     */
    fun reconcileIfExpired(session: StudySession, now: ClockSnapshot): StudySession? {
        if (!isPlannedDurationReached(session, now)) return null
        return completeOrAwaitConfirmation(session, now)
    }

    data class ReconciliationOutcome(
        val updatedCurrent: StudySession,
        val autoStartedBreak: StudySession? = null
    ) {
        val activeResult: StudySession get() = autoStartedBreak ?: updatedCurrent
    }

    /**
     * Reconciles an expired active session and optionally auto-starts the break phase
     * when [autoStartBreaks] is enabled for a completed Pomodoro STUDY block.
     * Break -> STUDY transitions always remain explicit.
     */
    fun reconcileExpiredWithAutoBreak(
        session: StudySession,
        now: ClockSnapshot,
        autoStartBreaks: Boolean,
        nextSessionId: String = UUID.randomUUID().toString()
    ): ReconciliationOutcome? {
        if (!isPlannedDurationReached(session, now)) return null
        val reconciled = completeOrAwaitConfirmation(session, now)
        if (
            autoStartBreaks &&
            session.mode == StudyMode.POMODORO &&
            session.phase == StudySessionPhase.STUDY &&
            reconciled.status == StudySessionStatus.AWAITING_CONFIRMATION
        ) {
            val pair = confirmNextPomodoroPhase(reconciled, now, nextSessionId)
            if (pair != null) {
                return ReconciliationOutcome(
                    updatedCurrent = pair.first,
                    autoStartedBreak = pair.second
                )
            }
        }
        return ReconciliationOutcome(updatedCurrent = reconciled)
    }

    /**
     * Calculates total Pomodoro session duration in minutes:
     * `cycles * focusMinutes + max(cycles - 1, 0) * shortBreakMinutes`.
     */
    fun calculatePomodoroTotalMinutes(
        cycles: Int,
        focusMinutes: Int,
        shortBreakMinutes: Int
    ): Int {
        val safeCycles = cycles.coerceIn(StudyDefaults.MIN_POMODORO_CYCLES, StudyDefaults.MAX_POMODORO_CYCLES)
        val safeFocus = focusMinutes.coerceAtLeast(1)
        val safeBreak = shortBreakMinutes.coerceIn(
            StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
            StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES
        )
        val breakCount = (safeCycles - 1).coerceAtLeast(0)
        return safeCycles * safeFocus + breakCount * safeBreak
    }

    /**
     * Formats the Pomodoro total breakdown label (e.g., "3 × 50m focus + 2 × 12m break").
     */
    fun formatPomodoroFormula(
        cycles: Int,
        focusMinutes: Int,
        shortBreakMinutes: Int
    ): String {
        val safeCycles = cycles.coerceIn(StudyDefaults.MIN_POMODORO_CYCLES, StudyDefaults.MAX_POMODORO_CYCLES)
        val safeFocus = focusMinutes.coerceAtLeast(1)
        val safeBreak = shortBreakMinutes.coerceIn(
            StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
            StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES
        )
        val breakCount = (safeCycles - 1).coerceAtLeast(0)
        return if (breakCount == 0) {
            "$safeCycles × ${safeFocus}m focus"
        } else {
            "$safeCycles × ${safeFocus}m focus + $breakCount × ${safeBreak}m break"
        }
    }

    /**
     * Computes total accumulated STUDY milliseconds for a given [localDateKey].
     * Explicitly excludes CANCELLED sessions and all break phases.
     */
    fun computeDailyStudyTotalMs(
        sessions: List<StudySession>,
        localDateKey: String,
        now: ClockSnapshot
    ): Long {
        return sessions.asSequence()
            .filter { it.localDateKey == localDateKey }
            .filter { it.phase.countsTowardStudyTotal }
            .filter { it.status != StudySessionStatus.CANCELLED }
            .sumOf { computeEffectiveElapsedMs(it, now) }
    }

    /**
     * Computes accumulated STUDY milliseconds per subjectId for a given [localDateKey].
     * Excludes cancelled sessions and breaks.
     */
    fun computeSubjectTotalsMs(
        sessions: List<StudySession>,
        localDateKey: String,
        now: ClockSnapshot
    ): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        sessions.forEach { session ->
            val sid = session.subjectId ?: return@forEach
            if (session.localDateKey != localDateKey) return@forEach
            if (!session.phase.countsTowardStudyTotal) return@forEach
            if (session.status == StudySessionStatus.CANCELLED) return@forEach
            val elapsed = computeEffectiveElapsedMs(session, now)
            result[sid] = (result[sid] ?: 0L) + elapsed
        }
        return result
    }

    /**
     * Structured HH : MM : SS groups for the mechanical Flip Clock display.
     */
    data class FlipClockParts(
        val hours: String,
        val minutes: String,
        val seconds: String
    ) {
        val formatted: String get() = "$hours : $minutes : $seconds"
    }

    /**
     * Formats any non-negative duration consistently as two-digit `HH : MM : SS`.
     * Never displays negative values.
     */
    fun formatFlipClockParts(durationMs: Long): FlipClockParts {
        val totalSec = (durationMs.coerceAtLeast(0L) / MILLIS_PER_SECOND)
        val hours = (totalSec / 3600L).coerceAtMost(99L)
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return FlipClockParts(
            hours = String.format(Locale.US, "%02d", hours),
            minutes = String.format(Locale.US, "%02d", minutes),
            seconds = String.format(Locale.US, "%02d", seconds)
        )
    }

    /**
     * Computes authoritative milliseconds displayed by the Flip Clock:
     * - Fixed-duration Focus / Pomodoro: remaining time (`planned - accumulated`), clamped >= 0.
     * - Free Study: accumulated elapsed time.
     * - Transient pre-emission fallback (when session is null): draft planned duration or 0 for Free Study.
     */
    fun computeFlipClockDisplayMs(
        session: StudySession?,
        modeDraft: StudyMode,
        focusMinutesDraft: Int,
        pomodoroFocusMinutes: Int,
        now: ClockSnapshot
    ): Long {
        if (session == null) {
            return when (modeDraft) {
                StudyMode.FREE_STUDY -> 0L
                StudyMode.FOCUS -> focusMinutesDraft.coerceIn(
                    StudyDefaults.MIN_FOCUS_MINUTES,
                    StudyDefaults.MAX_FOCUS_MINUTES
                ) * MILLIS_PER_MINUTE
                StudyMode.POMODORO -> pomodoroFocusMinutes.coerceIn(1, 180) * MILLIS_PER_MINUTE
            }
        }
        return if (session.plannedDurationMs > 0L) {
            computeRemainingMs(session, now)
        } else {
            computeEffectiveElapsedMs(session, now)
        }
    }

    /**
     * Formats duration for the main timer readout (`50:00`, `1:05:12`).
     */
    fun formatClock(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L) / MILLIS_PER_SECOND)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /**
     * Formats duration for subject rows (`0:45:00`, `1:20:15`).
     */
    fun formatRowDuration(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L) / MILLIS_PER_SECOND)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    }

    /**
     * Formats duration compactly for Today shortcut & goal bars (`0m`, `45m`, `1h 20m`, `3h 00m`).
     */
    fun formatCompactDuration(durationMs: Long): String {
        val totalMinutes = (durationMs.coerceAtLeast(0L) / MILLIS_PER_MINUTE)
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%dh %02dm", hours, minutes)
        } else {
            "${minutes}m"
        }
    }

    fun formatGoalMinutes(minutes: Int): String {
        val clamped = minutes.coerceAtLeast(1)
        val hours = clamped / 60
        val mins = clamped % 60
        return if (hours > 0) {
            String.format(Locale.US, "%dh %02dm", hours, mins)
        } else {
            "${mins}m"
        }
    }
}
