package com.example.data.journal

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
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.toDomain
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.security.AndroidKeystoreFieldCipher
import com.example.data.security.FieldCipher
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Computes trigger timestamps for local Journal Schedule items and schedules best-effort
 * offline reminders via WorkManager (no exact-alarm permission required or claimed).
 */
interface JournalReminderCoordinator {
    fun syncForEntry(entry: JournalEntry, nowMs: Long = System.currentTimeMillis())
    fun cancelForEntry(entryId: String)
    fun cancelAll()
}

object JournalReminderTimeParser {
    private val DATE_REGEX = Regex("^([0-9]{4})-([0-9]{2})-([0-9]{2})$")
    private val TIME_24H_REGEX = Regex("^([0-1]?[0-9]|2[0-3]):([0-5][0-9])$")
    private val TIME_12H_PATTERNS = listOf("h:mm a", "hh:mm a", "h:mma", "hh:mma", "h a")

    /**
     * Parses [scheduledDateKey] (`YYYY-MM-DD`) and [dueTimeLabel] (`21:30` or `9:30 PM`),
     * subtracting [reminderMinutesBefore] minutes. Returns null if date/time cannot be parsed.
     */
    fun computeTriggerTimeMs(
        scheduledDateKey: String,
        dueTimeLabel: String,
        reminderMinutesBefore: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val dateMatch = DATE_REGEX.matchEntire(scheduledDateKey.trim()) ?: return null
        val year = dateMatch.groupValues[1].toIntOrNull() ?: return null
        val month = dateMatch.groupValues[2].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        val day = dateMatch.groupValues[3].toIntOrNull()?.takeIf { it in 1..31 } ?: return null

        val (hour, minute) = parseHourMinute(dueTimeLabel.trim()) ?: return null

        val cal = Calendar.getInstance(timeZone, Locale.US).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return try {
            val eventTimeMs = cal.timeInMillis
            val leadMs = reminderMinutesBefore.coerceIn(0L, 1440L) * 60_000L
            eventTimeMs - leadMs
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    internal fun parseHourMinute(raw: String): Pair<Int, Int>? {
        if (raw.isEmpty()) return null
        val m24 = TIME_24H_REGEX.matchEntire(raw)
        if (m24 != null) {
            val h = m24.groupValues[1].toIntOrNull() ?: return null
            val min = m24.groupValues[2].toIntOrNull() ?: return null
            return h to min
        }

        val normalized = raw.uppercase(Locale.US).replace('.', ' ').replace(Regex("\\s+"), " ").trim()
        for (pattern in TIME_12H_PATTERNS) {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                isLenient = false
            }
            val parsed = try {
                fmt.parse(normalized)
            } catch (_: ParseException) {
                null
            }
            if (parsed != null) {
                val c = Calendar.getInstance(Locale.US).apply { time = parsed }
                return c.get(Calendar.HOUR_OF_DAY) to c.get(Calendar.MINUTE)
            }
        }
        return null
    }
}

class WorkManagerJournalReminderScheduler internal constructor(
    private val enqueueUnique: (uniqueName: String, delayMs: Long, input: Data, tag: String) -> Unit,
    private val cancelUnique: (uniqueName: String) -> Unit,
    private val cancelByTag: (tag: String) -> Unit
) : JournalReminderCoordinator {
    constructor(context: Context) : this(
        enqueueUnique = { uniqueName, delayMs, input, tag ->
            val request = OneTimeWorkRequestBuilder<JournalReminderWorker>()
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
        cancelUnique = { uniqueName ->
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(uniqueName)
            }
        },
        cancelByTag = { tag ->
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(tag)
            }
        }
    )

    override fun syncForEntry(entry: JournalEntry, nowMs: Long) {
        if (entry.id.isBlank()) return
        val shouldSchedule = entry.sectionEnum == JournalSection.SCHEDULE &&
            !entry.taskCompleted &&
            entry.scheduledDateKey.isNotBlank() &&
            entry.dueTimeLabel.isNotBlank() &&
            entry.reminderMinutesBefore >= 0L

        if (!shouldSchedule) {
            cancelForEntry(entry.id)
            return
        }

        val triggerAtMs = JournalReminderTimeParser.computeTriggerTimeMs(
            scheduledDateKey = entry.scheduledDateKey,
            dueTimeLabel = entry.dueTimeLabel,
            reminderMinutesBefore = entry.reminderMinutesBefore
        )

        if (triggerAtMs == null || triggerAtMs <= nowMs) {
            cancelForEntry(entry.id)
            return
        }

        val delayMs = (triggerAtMs - nowMs).coerceAtLeast(0L)
        val input = Data.Builder()
            .putString(JournalReminderWorker.KEY_ENTRY_ID, entry.id)
            .putString(JournalReminderWorker.KEY_OWNER_KEY, entry.userId.ifBlank { GUEST_OWNER_KEY })
            .putLong(JournalReminderWorker.KEY_EXPECTED_UPDATED_AT_MS, entry.updatedAt?.toDate()?.time ?: 0L)
            .build()

        enqueueUnique(uniqueWorkName(entry.id), delayMs, input, TAG_JOURNAL_REMINDERS)
    }

    override fun cancelForEntry(entryId: String) {
        if (entryId.isBlank()) return
        cancelUnique(uniqueWorkName(entryId))
    }

    override fun cancelAll() {
        cancelByTag(TAG_JOURNAL_REMINDERS)
    }

    companion object {
        const val TAG_JOURNAL_REMINDERS = "journal_reminders"

        fun uniqueWorkName(entryId: String): String = "journal_reminder_$entryId"

        fun cancelAll(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelAllWorkByTag(TAG_JOURNAL_REMINDERS)
            }
        }

        /**
         * Re-verifies all saved future Schedule entries after reboot or app update.
         */
        suspend fun resyncUpcomingReminders(
            context: Context,
            ownerKey: String = GUEST_OWNER_KEY,
            cipher: FieldCipher = AndroidKeystoreFieldCipher(),
            nowMs: Long = System.currentTimeMillis()
        ) {
            val db = EmberDatabase.getInstance(context.applicationContext)
            val scheduler = WorkManagerJournalReminderScheduler(context.applicationContext)
            val entries = db.journalDao().getAllForOwner(ownerKey).map { it.toDomain(cipher) }
            entries.forEach { entry ->
                if (entry.sectionEnum == JournalSection.SCHEDULE) {
                    scheduler.syncForEntry(entry, nowMs)
                }
            }
        }
    }
}

class JournalReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entryId = inputData.getString(KEY_ENTRY_ID)?.takeIf { it.isNotBlank() } ?: return Result.success()
        val ownerKey = inputData.getString(KEY_OWNER_KEY)?.takeIf { it.isNotBlank() } ?: GUEST_OWNER_KEY

        val db = EmberDatabase.getInstance(applicationContext)
        val entity = db.journalDao().getById(ownerKey, entryId) ?: return Result.success()
        val entry = entity.toDomain(AndroidKeystoreFieldCipher())

        // Skip cancelled, completed, changed-section, or undecryptable entries safely.
        if (entry.sectionEnum != JournalSection.SCHEDULE || entry.taskCompleted || entry.isDecryptionError) {
            return Result.success()
        }

        val title = entry.title.ifBlank { "Scheduled reminder" }
        val timeText = buildString {
            if (entry.dueTimeLabel.isNotBlank()) append(entry.dueTimeLabel)
            if (entry.reminderMinutesBefore > 0L) {
                if (isNotEmpty()) append(" • ")
                append("${entry.reminderMinutesBefore}m prior")
            }
        }.ifBlank { "Check your Journal schedule." }

        JournalReminderNotifier.notifyReminder(
            context = applicationContext,
            entryId = entry.id,
            title = title,
            body = timeText
        )
        return Result.success()
    }

    companion object {
        const val KEY_ENTRY_ID = "entry_id"
        const val KEY_OWNER_KEY = "owner_key"
        const val KEY_EXPECTED_UPDATED_AT_MS = "expected_updated_at_ms"
    }
}

object JournalReminderNotifier {
    const val CHANNEL_ID = "willguard_journal_reminders"
    const val ROUTE_JOURNAL = "journal"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Schedule reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Best-effort local reminders for items added to your Journal schedule."
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notifyReminder(context: Context, entryId: String, title: String, body: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        ensureChannel(context)
        val notificationId = 4600 + (entryId.hashCode() and 0x0FFF)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE, ROUTE_JOURNAL)
        }
        val pending = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
