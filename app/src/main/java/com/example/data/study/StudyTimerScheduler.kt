package com.example.data.study

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.commitment.AndroidProtectionNotifier
import com.example.data.local.EmberDatabase
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.StudyMode
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import java.util.concurrent.TimeUnit

/**
 * Schedules best-effort completion notifications for fixed-duration Focus and Pomodoro sessions
 * using WorkManager (no foreground service or exact-alarm permission required).
 */
interface StudyTimerCoordinator {
    fun scheduleForSession(session: StudySession, now: ClockSnapshot, notificationsEnabled: Boolean = true)
    fun cancelAll()
}

class WorkManagerStudyTimerScheduler internal constructor(
    private val enqueueUnique: (uniqueName: String, delayMs: Long, input: Data, tag: String) -> Unit,
    private val cancelByTag: (tag: String) -> Unit
) : StudyTimerCoordinator {

    constructor(context: Context) : this(
        enqueueUnique = { uniqueName, delayMs, input, tag ->
            val request = OneTimeWorkRequestBuilder<StudyTimerCompletionWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .addTag(tag)
                .setInputData(input)
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    uniqueName,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        },
        cancelByTag = { tag ->
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(tag)
            }
        }
    )

    override fun scheduleForSession(
        session: StudySession,
        now: ClockSnapshot,
        notificationsEnabled: Boolean
    ) {
        if (!notificationsEnabled ||
            session.status != StudySessionStatus.RUNNING ||
            session.plannedDurationMs <= 0L
        ) {
            cancelAll()
            return
        }
        val remainingMs = StudyTimerEngine.computeRemainingMs(session, now)
        if (remainingMs <= 0L) {
            cancelAll()
            return
        }
        val input = Data.Builder()
            .putString(StudyTimerCompletionWorker.KEY_SESSION_ID, session.id)
            .putLong(StudyTimerCompletionWorker.KEY_EXPECTED_UPDATED_AT_MS, session.updatedAtMs)
            .build()
        enqueueUnique(UNIQUE_WORK_NAME, remainingMs, input, TAG_STUDY_TIMER)
    }

    override fun cancelAll() {
        cancelByTag(TAG_STUDY_TIMER)
    }

    companion object {
        const val TAG_STUDY_TIMER = "study_timer_completion"
        const val UNIQUE_WORK_NAME = "willguard_study_timer_completion"

        fun cancelAll(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelAllWorkByTag(TAG_STUDY_TIMER)
            }
        }

        /**
         * Reconciles any active persisted study session on reboot or periodic worker wakeup,
         * and re-schedules completion notification if still running.
         */
        suspend fun resyncActiveTimer(context: Context) {
            val appContext = context.applicationContext
            val db = EmberDatabase.getInstance(appContext)
            val clock = AndroidStudyClock(appContext)
            val now = clock.snapshot()
            val prefs = runCatching { StudyPreferencesStore(appContext).getSnapshot() }.getOrNull()
            val active = db.studySessionDao().getActiveSession()?.toDomain() ?: run {
                cancelAll(appContext)
                return
            }
            val scheduler = WorkManagerStudyTimerScheduler(appContext)
            val outcome = db.withTransaction {
                val current = db.studySessionDao().getActiveSession()?.toDomain() ?: return@withTransaction null
                val res = StudyTimerEngine.reconcileExpiredWithAutoBreak(
                    session = current,
                    now = now,
                    autoStartBreaks = prefs?.autoStartBreaks ?: false
                ) ?: return@withTransaction null
                db.studySessionDao().upsert(res.updatedCurrent.toEntity())
                res.autoStartedBreak?.let { db.studySessionDao().insertStrict(it.toEntity()) }
                res
            }
            if (outcome != null) {
                val autoBreak = outcome.autoStartedBreak
                if (autoBreak != null) {
                    scheduler.scheduleForSession(autoBreak, now, prefs?.notificationsEnabled ?: true)
                    if (prefs?.notificationsEnabled != false) {
                        StudyTimerNotifier.notifySessionReady(appContext, autoBreak)
                    }
                } else {
                    scheduler.cancelAll()
                    if (prefs?.notificationsEnabled != false) {
                        StudyTimerNotifier.notifySessionReady(appContext, outcome.updatedCurrent)
                    }
                }
            } else {
                scheduler.scheduleForSession(active, now, prefs?.notificationsEnabled ?: true)
            }
        }
    }
}

class StudyTimerCompletionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val sessionId = inputData.getString(KEY_SESSION_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.success()
        val expectedUpdatedAt = inputData.getLong(KEY_EXPECTED_UPDATED_AT_MS, -1L)

        val db = EmberDatabase.getInstance(applicationContext)
        val active = db.studySessionDao().getById(sessionId)?.toDomain() ?: return Result.success()

        // Ignore stale work requests after pause/resume/cancel/finish.
        if (active.status != StudySessionStatus.RUNNING) return Result.success()
        if (expectedUpdatedAt > 0L && active.updatedAtMs != expectedUpdatedAt) return Result.success()

        val prefs = runCatching { StudyPreferencesStore(applicationContext).getSnapshot() }.getOrNull()
        val now = AndroidStudyClock(applicationContext).snapshot()
        val outcome = db.withTransaction {
            val fresh = db.studySessionDao().getById(sessionId)?.toDomain() ?: return@withTransaction null
            if (fresh.status != StudySessionStatus.RUNNING) return@withTransaction null
            if (expectedUpdatedAt > 0L && fresh.updatedAtMs != expectedUpdatedAt) return@withTransaction null
            val res = StudyTimerEngine.reconcileExpiredWithAutoBreak(
                session = fresh,
                now = now,
                autoStartBreaks = prefs?.autoStartBreaks ?: false
            ) ?: return@withTransaction null
            db.studySessionDao().upsert(res.updatedCurrent.toEntity())
            res.autoStartedBreak?.let { db.studySessionDao().insertStrict(it.toEntity()) }
            res
        }

        val scheduler = WorkManagerStudyTimerScheduler(applicationContext)
        if (outcome != null) {
            val autoBreak = outcome.autoStartedBreak
            if (autoBreak != null) {
                scheduler.scheduleForSession(autoBreak, now, prefs?.notificationsEnabled ?: true)
                if (prefs?.notificationsEnabled != false) {
                    StudyTimerNotifier.notifySessionReady(applicationContext, autoBreak)
                }
            } else {
                if (prefs?.notificationsEnabled != false) {
                    StudyTimerNotifier.notifySessionReady(applicationContext, outcome.updatedCurrent)
                }
            }
        } else {
            val remainingMs = StudyTimerEngine.computeRemainingMs(active, now)
            if (remainingMs > 1_000L) {
                scheduler.scheduleForSession(active, now, prefs?.notificationsEnabled ?: true)
            }
        }
        return Result.success()
    }

    companion object {
        const val KEY_SESSION_ID = "session_id"
        const val KEY_EXPECTED_UPDATED_AT_MS = "expected_updated_at_ms"
    }
}

object StudyTimerNotifier {
    const val CHANNEL_ID = "willguard_study_timer"
    const val ROUTE_STUDY = "study"
    const val ROUTE_STUDY_FLIP_CLOCK = "study_flip_clock"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Study timer alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Best-effort alerts when a Focus or Pomodoro study session ends."
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notifySessionReady(context: Context, session: StudySession): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        ensureChannel(context)
        val notificationId = 4800 + (session.id.hashCode() and 0x03FF)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE, ROUTE_STUDY)
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val subjectPart = session.subjectNameSnapshot.takeIf { it.isNotBlank() }
        val (title, body) = when {
            session.mode == StudyMode.POMODORO &&
                session.status == StudySessionStatus.RUNNING &&
                session.phase != StudySessionPhase.STUDY -> {
                "Focus complete · ${session.phase.label} started" to "Rest until your next focus session."
            }
            session.mode == StudyMode.POMODORO && session.status == StudySessionStatus.AWAITING_CONFIRMATION -> {
                val nextLabel = session.pendingNextPhase?.label ?: "next interval"
                val phaseDone = when (session.phase) {
                    StudySessionPhase.STUDY -> "Focus session complete"
                    StudySessionPhase.SHORT_BREAK -> "Short break finished"
                    StudySessionPhase.LONG_BREAK -> "Long break finished"
                }
                phaseDone to "Open Study Mode when ready to start $nextLabel."
            }
            else -> {
                val titleText = if (subjectPart != null) "$subjectPart focus complete" else "Study session complete"
                titleText to "Saved to today's study progress."
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_willguard)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: RuntimeException) {
            false
        }
    }
}
