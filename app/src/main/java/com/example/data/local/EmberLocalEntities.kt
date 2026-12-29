package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.Challenge
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.JournalEntry
import com.example.data.model.ProtectMode
import com.example.data.model.StreakRun
import com.example.data.model.SupportSession
import com.example.data.model.UserProfile
import com.example.data.model.WebsiteProtectionStatus
import com.example.data.model.LocalTimestamp
import com.example.data.security.FieldCipher
import java.util.Date

const val GUEST_OWNER_KEY = "local_guest"

enum class LocalSyncStatus {
    SYNCED,
    PENDING_UPSERT,
    PENDING_DELETE,
    LOCAL_ONLY
}

enum class SyncEntityType {
    PROFILE,
    HABIT_DAY,
    STREAK_RUN,
    JOURNAL_ENTRY,
    SUPPORT_SESSION,
    CHALLENGE
}

enum class SyncOperationType {
    UPSERT,
    DELETE
}

@Entity(tableName = "local_profiles")
data class LocalProfileEntity(
    @PrimaryKey val ownerKey: String,
    val userId: String,
    val displayName: String,
    val streakStartedAtMs: Long,
    val bestStreakSeconds: Long,
    val previousStreakSeconds: Long,
    val protectMode: String = ProtectMode.ON.name,
    val inAppSettingsLock: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val websiteProtectionStatus: String = WebsiteProtectionStatus.NOT_CONFIGURED.name,
    val onboardingCompleted: Boolean = false,
    val reducedMotion: Boolean = false,
    val completedLessonIdsJson: String = "[]",
    val completedMeditationIdsJson: String = "[]",
    val unlockedAchievementIdsJson: String = "[]",
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val isGuest: Boolean,
    val cloudJournalSyncConsent: Boolean = false,
    val syncStatus: String = LocalSyncStatus.LOCAL_ONLY.name,
    val lastSyncedAtMs: Long = 0L
)

@Entity(
    tableName = "local_habit_days",
    primaryKeys = ["ownerKey", "dateKey"]
)
data class LocalHabitDayEntity(
    val ownerKey: String,
    val dateKey: String,
    val exerciseDone: Boolean = false,
    val learningDone: Boolean = false,
    val mindfulnessDone: Boolean = false,
    val exerciseMinutes: Long = 0L,
    val learningMinutes: Long = 0L,
    val mindfulnessMinutes: Long = 0L,
    val trackedClean: Boolean = true,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val syncStatus: String = LocalSyncStatus.LOCAL_ONLY.name,
    val localOnly: Boolean = true
)

@Entity(
    tableName = "local_streak_runs",
    indices = [Index("ownerKey")]
)
data class LocalStreakRunEntity(
    @PrimaryKey val id: String,
    val ownerKey: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationSeconds: Long,
    val reflectionNote: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val syncStatus: String = LocalSyncStatus.LOCAL_ONLY.name,
    val localOnly: Boolean = true
)

@Entity(
    tableName = "local_journal_entries",
    indices = [Index("ownerKey")]
)
data class LocalJournalEntryEntity(
    @PrimaryKey val id: String,
    val ownerKey: String,
    val section: String,
    val title: String,
    val body: String,
    val mood: String,
    val taskCompleted: Boolean,
    val scheduledDateKey: String,
    val dueTimeLabel: String,
    val reminderMinutesBefore: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val syncStatus: String = LocalSyncStatus.LOCAL_ONLY.name,
    val localOnly: Boolean = true
)

@Entity(
    tableName = "local_support_sessions",
    indices = [Index("ownerKey")]
)
data class LocalSupportSessionEntity(
    @PrimaryKey val id: String,
    val ownerKey: String,
    val exerciseType: String,
    val durationSeconds: Long,
    val score: Long,
    val outcomeNote: String,
    val urgeIntensityBefore: Long,
    val urgeIntensityAfter: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val syncStatus: String = LocalSyncStatus.LOCAL_ONLY.name,
    val localOnly: Boolean = true
)

@Entity(
    tableName = "local_challenges",
    indices = [Index("ownerKey")]
)
data class LocalChallengeEntity(
    @PrimaryKey val id: String,
    val ownerKey: String,
    val title: String,
    val description: String,
    val targetDays: Long,
    val completedDays: Long,
    val status: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val syncStatus: String = LocalSyncStatus.LOCAL_ONLY.name,
    val localOnly: Boolean = true
)

@Entity(
    tableName = "pending_sync_ops",
    indices = [Index("ownerKey")]
)
data class PendingSyncOpEntity(
    @PrimaryKey val opKey: String,
    val ownerKey: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val queuedAtMs: Long,
    val attemptCount: Int = 0,
    val lastAttemptAtMs: Long = 0L,
    val lastError: String? = null
)

@Entity(tableName = "migration_states")
data class MigrationStateEntity(
    @PrimaryKey val targetUid: String,
    val sourceGuestKey: String = GUEST_OWNER_KEY,
    val mergeStrategy: String,
    val includePrivateJournal: Boolean,
    val phase: String,
    val totalItems: Int = 0,
    val completedItems: Int = 0,
    val uploadedIdsJson: String = "[]",
    val verified: Boolean = false,
    val errorMessage: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

object LocalJsonListCodec {
    fun encode(values: List<String>): String {
        val cleaned = values.asSequence().filter { it.isNotBlank() }.distinct().toList()
        if (cleaned.isEmpty()) return "[]"
        return cleaned.joinToString(prefix = "[", postfix = "]", separator = ",") { item ->
            buildString(item.length + 2) {
                append('"')
                for (ch in item) {
                    when (ch) {
                        '\\' -> append("\\\\")
                        '"' -> append("\\\"")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> append(ch)
                    }
                }
                append('"')
            }
        }
    }

    fun decode(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        val trimmed = json.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]") || trimmed == "[]") {
            return emptyList()
        }
        val result = mutableListOf<String>()
        var i = 1
        val end = trimmed.length - 1
        while (i < end) {
            while (i < end && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= end) break
            if (trimmed[i] != '"') return emptyList()
            i++
            val sb = StringBuilder()
            var closed = false
            while (i < end) {
                val ch = trimmed[i++]
                when {
                    ch == '\\' && i < end -> {
                        val esc = trimmed[i++]
                        when (esc) {
                            '\\', '"' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            else -> sb.append(esc)
                        }
                    }
                    ch == '"' -> {
                        closed = true
                        break
                    }
                    else -> sb.append(ch)
                }
            }
            if (!closed) return emptyList()
            val token = sb.toString()
            if (token.isNotBlank()) result.add(token)
        }
        return result
    }
}

fun Long.toLocalTimestampOrNull(): LocalTimestamp? =
    if (this > 0L) LocalTimestamp(Date(this)) else null

fun LocalTimestamp?.toEpochMs(fallback: Long = System.currentTimeMillis()): Long =
    this?.toDate()?.time ?: fallback

fun LocalProfileEntity.toDomain(): UserProfile = UserProfile(
    id = ownerKey,
    userId = userId,
    displayName = displayName,
    streakStartedAtMs = streakStartedAtMs,
    bestStreakSeconds = bestStreakSeconds,
    previousStreakSeconds = previousStreakSeconds,
    protectMode = protectMode,
    inAppSettingsLock = inAppSettingsLock,
    biometricLockEnabled = biometricLockEnabled,
    websiteProtectionStatus = websiteProtectionStatus,
    onboardingCompleted = onboardingCompleted,
    reducedMotion = reducedMotion,
    completedLessonIds = LocalJsonListCodec.decode(completedLessonIdsJson).filter { it in EmberCatalog.lessonIdSet },
    completedMeditationIds = LocalJsonListCodec.decode(completedMeditationIdsJson).filter { it in EmberCatalog.meditationIdSet },
    unlockedAchievementIds = LocalJsonListCodec.decode(unlockedAchievementIdsJson).filter { it in EmberCatalog.achievementIdSet },
    createdAt = createdAtMs.toLocalTimestampOrNull(),
    updatedAt = updatedAtMs.toLocalTimestampOrNull()
)

fun UserProfile.toLocalEntity(
    ownerKey: String,
    isGuest: Boolean,
    cloudJournalSyncConsent: Boolean,
    syncStatus: LocalSyncStatus,
    lastSyncedAtMs: Long = 0L,
    nowMs: Long = System.currentTimeMillis()
): LocalProfileEntity = LocalProfileEntity(
    ownerKey = ownerKey,
    userId = userId.ifBlank { ownerKey },
    displayName = displayName.take(80),
    streakStartedAtMs = streakStartedAtMs.coerceAtLeast(0L),
    bestStreakSeconds = bestStreakSeconds.coerceAtLeast(0L),
    previousStreakSeconds = previousStreakSeconds.coerceAtLeast(0L),
    protectMode = protectModeEnum.name,
    inAppSettingsLock = inAppSettingsLock,
    biometricLockEnabled = biometricLockEnabled,
    websiteProtectionStatus = websiteStatusEnum.name,
    onboardingCompleted = onboardingCompleted,
    reducedMotion = reducedMotion,
    completedLessonIdsJson = LocalJsonListCodec.encode(completedLessonIds.filter { it in EmberCatalog.lessonIdSet }.take(40)),
    completedMeditationIdsJson = LocalJsonListCodec.encode(completedMeditationIds.filter { it in EmberCatalog.meditationIdSet }.take(40)),
    unlockedAchievementIdsJson = LocalJsonListCodec.encode(unlockedAchievementIds.filter { it in EmberCatalog.achievementIdSet }.take(60)),
    createdAtMs = createdAt.toEpochMs(nowMs),
    updatedAtMs = updatedAt.toEpochMs(nowMs),
    isGuest = isGuest,
    cloudJournalSyncConsent = cloudJournalSyncConsent,
    syncStatus = syncStatus.name,
    lastSyncedAtMs = lastSyncedAtMs
)

fun LocalHabitDayEntity.toDomain(): HabitDay = HabitDay(
    id = dateKey,
    userId = ownerKey,
    dateKey = dateKey,
    exerciseDone = exerciseDone,
    learningDone = learningDone,
    mindfulnessDone = mindfulnessDone,
    exerciseMinutes = exerciseMinutes,
    learningMinutes = learningMinutes,
    mindfulnessMinutes = mindfulnessMinutes,
    trackedClean = trackedClean,
    createdAt = createdAtMs.toLocalTimestampOrNull(),
    updatedAt = updatedAtMs.toLocalTimestampOrNull()
)

fun HabitDay.toLocalEntity(
    ownerKey: String,
    syncStatus: LocalSyncStatus,
    localOnly: Boolean,
    nowMs: Long = System.currentTimeMillis()
): LocalHabitDayEntity = LocalHabitDayEntity(
    ownerKey = ownerKey,
    dateKey = dateKey,
    exerciseDone = exerciseDone,
    learningDone = learningDone,
    mindfulnessDone = mindfulnessDone,
    exerciseMinutes = exerciseMinutes.coerceIn(0L, 600L),
    learningMinutes = learningMinutes.coerceIn(0L, 600L),
    mindfulnessMinutes = mindfulnessMinutes.coerceIn(0L, 600L),
    trackedClean = trackedClean,
    createdAtMs = createdAt.toEpochMs(nowMs),
    updatedAtMs = updatedAt.toEpochMs(nowMs),
    syncStatus = syncStatus.name,
    localOnly = localOnly
)

fun LocalStreakRunEntity.toDomain(cipher: FieldCipher): StreakRun {
    val noteRes = cipher.decryptWithStatus(reflectionNote)
    return StreakRun(
        id = id,
        userId = ownerKey,
        startedAtMs = startedAtMs,
        endedAtMs = endedAtMs,
        durationSeconds = durationSeconds,
        reflectionNote = (noteRes as? com.example.data.security.DecryptionResult.Success)?.value.orEmpty(),
        createdAt = createdAtMs.toLocalTimestampOrNull(),
        updatedAt = updatedAtMs.toLocalTimestampOrNull(),
        isDecryptionError = noteRes is com.example.data.security.DecryptionResult.Error
    )
}

fun StreakRun.toLocalEntity(
    ownerKey: String,
    cipher: FieldCipher,
    syncStatus: LocalSyncStatus,
    localOnly: Boolean,
    nowMs: Long = System.currentTimeMillis()
): LocalStreakRunEntity = LocalStreakRunEntity(
    id = id,
    ownerKey = ownerKey,
    startedAtMs = startedAtMs.coerceAtLeast(0L),
    endedAtMs = endedAtMs.coerceAtLeast(startedAtMs.coerceAtLeast(0L)),
    durationSeconds = durationSeconds.coerceAtLeast(0L),
    reflectionNote = cipher.encrypt(reflectionNote.take(500)),
    createdAtMs = createdAt.toEpochMs(nowMs),
    updatedAtMs = updatedAt.toEpochMs(nowMs),
    syncStatus = syncStatus.name,
    localOnly = localOnly
)

fun LocalJournalEntryEntity.toDomain(cipher: FieldCipher): JournalEntry {
    val titleRes = cipher.decryptWithStatus(title)
    val bodyRes = cipher.decryptWithStatus(body)
    val moodRes = cipher.decryptWithStatus(mood)
    val timeRes = cipher.decryptWithStatus(dueTimeLabel)
    val failed = titleRes is com.example.data.security.DecryptionResult.Error ||
        bodyRes is com.example.data.security.DecryptionResult.Error ||
        moodRes is com.example.data.security.DecryptionResult.Error ||
        timeRes is com.example.data.security.DecryptionResult.Error
    return JournalEntry(
        id = id,
        userId = ownerKey,
        section = section,
        title = (titleRes as? com.example.data.security.DecryptionResult.Success)?.value.orEmpty(),
        body = (bodyRes as? com.example.data.security.DecryptionResult.Success)?.value.orEmpty(),
        mood = (moodRes as? com.example.data.security.DecryptionResult.Success)?.value.orEmpty(),
        taskCompleted = taskCompleted,
        scheduledDateKey = scheduledDateKey,
        dueTimeLabel = (timeRes as? com.example.data.security.DecryptionResult.Success)?.value.orEmpty(),
        reminderMinutesBefore = reminderMinutesBefore,
        createdAt = createdAtMs.toLocalTimestampOrNull(),
        updatedAt = updatedAtMs.toLocalTimestampOrNull(),
        isDecryptionError = failed
    )
}

fun JournalEntry.toLocalEntity(
    ownerKey: String,
    cipher: FieldCipher,
    syncStatus: LocalSyncStatus,
    localOnly: Boolean,
    nowMs: Long = System.currentTimeMillis()
): LocalJournalEntryEntity = LocalJournalEntryEntity(
    id = id,
    ownerKey = ownerKey,
    section = sectionEnum.name,
    title = cipher.encrypt(title.take(140)),
    body = cipher.encrypt(body.take(4000)),
    mood = cipher.encrypt(mood.take(32)),
    taskCompleted = taskCompleted,
    scheduledDateKey = scheduledDateKey.take(16),
    dueTimeLabel = cipher.encrypt(dueTimeLabel.take(64)),
    reminderMinutesBefore = reminderMinutesBefore.coerceIn(0L, 1440L),
    createdAtMs = createdAt.toEpochMs(nowMs),
    updatedAtMs = updatedAt.toEpochMs(nowMs),
    syncStatus = syncStatus.name,
    localOnly = localOnly
)

fun LocalSupportSessionEntity.toDomain(cipher: FieldCipher): SupportSession {
    val noteRes = cipher.decryptWithStatus(outcomeNote)
    return SupportSession(
        id = id,
        userId = ownerKey,
        exerciseType = exerciseType,
        durationSeconds = durationSeconds,
        score = score,
        outcomeNote = (noteRes as? com.example.data.security.DecryptionResult.Success)?.value.orEmpty(),
        urgeIntensityBefore = urgeIntensityBefore,
        urgeIntensityAfter = urgeIntensityAfter,
        createdAt = createdAtMs.toLocalTimestampOrNull(),
        updatedAt = updatedAtMs.toLocalTimestampOrNull(),
        isDecryptionError = noteRes is com.example.data.security.DecryptionResult.Error
    )
}

fun SupportSession.toLocalEntity(
    ownerKey: String,
    cipher: FieldCipher,
    syncStatus: LocalSyncStatus,
    localOnly: Boolean,
    nowMs: Long = System.currentTimeMillis()
): LocalSupportSessionEntity = LocalSupportSessionEntity(
    id = id,
    ownerKey = ownerKey,
    exerciseType = exerciseEnum.name,
    durationSeconds = durationSeconds.coerceIn(0L, 7200L),
    score = score.coerceIn(0L, 100000L),
    outcomeNote = cipher.encrypt(outcomeNote.take(500)),
    urgeIntensityBefore = urgeIntensityBefore.coerceIn(1L, 10L),
    urgeIntensityAfter = urgeIntensityAfter.coerceIn(1L, 10L),
    createdAtMs = createdAt.toEpochMs(nowMs),
    updatedAtMs = updatedAt.toEpochMs(nowMs),
    syncStatus = syncStatus.name,
    localOnly = localOnly
)

fun LocalChallengeEntity.toDomain(): Challenge = Challenge(
    id = id,
    userId = ownerKey,
    title = title,
    description = description,
    targetDays = targetDays,
    completedDays = completedDays,
    status = status,
    createdAt = createdAtMs.toLocalTimestampOrNull(),
    updatedAt = updatedAtMs.toLocalTimestampOrNull()
)

fun Challenge.toLocalEntity(
    ownerKey: String,
    syncStatus: LocalSyncStatus,
    localOnly: Boolean,
    nowMs: Long = System.currentTimeMillis()
): LocalChallengeEntity = LocalChallengeEntity(
    id = id,
    ownerKey = ownerKey,
    title = title.trim().take(120).ifEmpty { "Personal Challenge" },
    description = description.take(500),
    targetDays = targetDays.coerceIn(1L, 365L),
    completedDays = completedDays.coerceIn(0L, targetDays.coerceIn(1L, 365L)),
    status = statusEnum.name,
    createdAtMs = createdAt.toEpochMs(nowMs),
    updatedAtMs = updatedAt.toEpochMs(nowMs),
    syncStatus = syncStatus.name,
    localOnly = localOnly
)
