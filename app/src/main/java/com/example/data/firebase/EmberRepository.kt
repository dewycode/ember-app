package com.example.data.firebase

import android.content.Context
import android.util.Log
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.example.data.journal.JournalReminderCoordinator
import com.example.data.journal.WorkManagerJournalReminderScheduler
import com.example.data.local.AndroidConnectivityMonitor
import com.example.data.local.ConnectivityMonitor
import com.example.data.local.EmberDatabase
import com.example.data.local.EmberLocalStore
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalHabitDayEntity
import com.example.data.local.LocalJsonListCodec
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.toDomain
import com.example.data.local.toLocalEntity
import com.example.data.model.Challenge
import com.example.data.model.ChallengeStatus
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.model.ProtectMode
import com.example.data.model.StreakRun
import com.example.data.model.SupportExerciseType
import com.example.data.model.SupportSession
import com.example.data.model.SyncSummary
import com.example.data.model.UserProfile
import com.example.data.model.WebsiteProtectionStatus
import com.example.data.security.AndroidKeystoreFieldCipher
import com.example.data.security.AppSessionStore
import com.example.data.security.DecryptionResult
import com.example.data.security.FieldCipher
import com.example.data.security.LocalSecurityStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class EmberLocalDashboardSnapshot(
    val profile: UserProfile,
    val isGuest: Boolean,
    val cloudJournalSyncConsent: Boolean,
    val localOnlyJournalIds: Set<String>,
    val habitDays: List<HabitDay>,
    val streakRuns: List<StreakRun>,
    val journalEntries: List<JournalEntry>,
    val supportSessions: List<SupportSession>,
    val challenges: List<Challenge>,
    val syncSummary: SyncSummary
)

/**
 * Local-first WILLGUARD repository.
 *
 * Room ([EmberDatabase] v4) is the sole source of truth for all structured records.
 * All data persists exclusively on device under [GUEST_OWNER_KEY] (or the caller-supplied
 * ownerKey) with encrypted sensitive fields via [FieldCipher], zero cloud calls, and zero
 * authentication requirements.
 */
class EmberRepository(
    private val localDb: EmberLocalStore,
    private val cipher: FieldCipher,
    private val localSecurityStore: LocalSecurityStore,
    private val sessionStore: AppSessionStore,
    private val connectivityMonitor: ConnectivityMonitor,
    private val reminderScheduler: JournalReminderCoordinator? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    constructor(context: Context) : this(
        localDb = EmberDatabase.getInstance(context),
        cipher = AndroidKeystoreFieldCipher(),
        localSecurityStore = LocalSecurityStore(context),
        sessionStore = AppSessionStore(context),
        connectivityMonitor = AndroidConnectivityMonitor(context),
        reminderScheduler = WorkManagerJournalReminderScheduler(context)
    )

    fun close() {
        connectivityMonitor.close()
    }

    private suspend fun <T> runInTransaction(block: suspend () -> T): T {
        return if (localDb is RoomDatabase) {
            localDb.withTransaction(block)
        } else {
            block()
        }
    }

    private fun dateKeyForEpochMs(epochMs: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))
    }

    fun observeDashboard(ownerKey: String): Flow<EmberLocalDashboardSnapshot?> {
        val coreEntitiesFlow = combine(
            localDb.profileDao().observeProfile(ownerKey),
            localDb.habitDayDao().observeHabitDays(ownerKey),
            localDb.streakRunDao().observeStreakRuns(ownerKey),
            localDb.journalDao().observeEntries(ownerKey),
            localDb.supportSessionDao().observeSessions(ownerKey)
        ) { profile, habits, runs, journals, sessions ->
            LocalCoreBundle(profile, habits, runs, journals, sessions)
        }

        return combine(
            coreEntitiesFlow,
            localDb.challengeDao().observeChallenges(ownerKey),
            connectivityMonitor.isOnline
        ) { core, challenges, isOnline ->
            val profileEntity = core.profile ?: return@combine null
            val localOnlyJournalIds = core.journals
                .asSequence()
                .map { it.id }
                .toSet()

            EmberLocalDashboardSnapshot(
                profile = profileEntity.toDomain(),
                isGuest = true,
                cloudJournalSyncConsent = false,
                localOnlyJournalIds = localOnlyJournalIds,
                habitDays = core.habits.map { it.toDomain() },
                streakRuns = core.runs.map { it.toDomain(cipher) },
                journalEntries = core.journals.map { it.toDomain(cipher) },
                supportSessions = core.sessions.map { it.toDomain(cipher) },
                challenges = challenges.map { it.toDomain() },
                syncSummary = SyncSummary(
                    isGuest = true,
                    isOnline = isOnline,
                    isSyncing = false,
                    pendingCount = 0,
                    lastSyncedAtMs = 0L,
                    lastError = null
                )
            )
        }.flowOn(Dispatchers.Default)
    }

    /**
     * Ensures the local Room profile exists for [ownerKey]. No authentication or network
     * access is performed.
     */
    suspend fun initializeSession(
        ownerKey: String = GUEST_OWNER_KEY,
        defaultDisplayName: String = "",
        syncScope: CoroutineScope? = null
    ): Result<Boolean> {
        return try {
            ensureLocalProfileExists(
                ownerKey = ownerKey,
                defaultDisplayName = defaultDisplayName
            )
            Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            runCatching { Log.w(TAG, "Error initializing local session", e) }
            Result.failure(e)
        }
    }

    fun stopCloudSync() {
        // No-op in local-first mode.
    }

    suspend fun completeOnboarding(
        ownerKey: String,
        startStreakNow: Boolean,
        displayName: String? = null,
        currentStreakStartedAtMs: Long = 0L,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        val current = ensureLocalProfileExists(ownerKey, displayName.orEmpty())
        val nowMs = System.currentTimeMillis()
        val updated = current.copy(
            displayName = if (!displayName.isNullOrBlank()) displayName.trim().take(80) else current.displayName,
            streakStartedAtMs = if (startStreakNow && currentStreakStartedAtMs == 0L && current.streakStartedAtMs == 0L) {
                nowMs
            } else current.streakStartedAtMs,
            onboardingCompleted = true,
            updatedAtMs = nowMs
        )
        return persistProfileMutation(updated)
    }

    suspend fun startStreak(ownerKey: String, syncScope: CoroutineScope? = null): Result<Unit> {
        val current = ensureLocalProfileExists(ownerKey, "")
        val nowMs = System.currentTimeMillis()
        val updated = current.copy(
            streakStartedAtMs = nowMs,
            updatedAtMs = nowMs
        )
        return persistProfileMutation(updated)
    }

    suspend fun resetStreak(
        ownerKey: String,
        reflectionNote: String,
        restartImmediately: Boolean,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        return try {
            runInTransaction {
                val profile = ensureLocalProfileExists(ownerKey, "")
                val nowMs = clockMs()
                val startedMs = profile.streakStartedAtMs
                val elapsedSec = if (startedMs > 0L && nowMs > startedMs) (nowMs - startedMs) / 1000L else 0L

                if (startedMs > 0L && elapsedSec > 0L) {
                    val runId = "run_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    val run = StreakRun(
                        id = runId,
                        userId = ownerKey,
                        startedAtMs = startedMs,
                        endedAtMs = nowMs,
                        durationSeconds = elapsedSec,
                        reflectionNote = reflectionNote.trim().take(500)
                    )
                    localDb.streakRunDao().upsert(
                        run.toLocalEntity(
                            ownerKey = ownerKey,
                            cipher = cipher,
                            syncStatus = LocalSyncStatus.LOCAL_ONLY,
                            localOnly = true,
                            nowMs = nowMs
                        )
                    )
                }

                // Mark today's calendar row as a reset day while preserving completed habit logs.
                val todayKey = dateKeyForEpochMs(nowMs)
                val existingDay = localDb.habitDayDao().getByDateKey(ownerKey, todayKey)
                val resetDay = if (existingDay != null) {
                    existingDay.copy(
                        trackedClean = false,
                        updatedAtMs = nowMs,
                        syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
                        localOnly = true
                    )
                } else {
                    LocalHabitDayEntity(
                        ownerKey = ownerKey,
                        dateKey = todayKey,
                        exerciseDone = false,
                        learningDone = false,
                        mindfulnessDone = false,
                        exerciseMinutes = 0L,
                        learningMinutes = 0L,
                        mindfulnessMinutes = 0L,
                        trackedClean = false,
                        createdAtMs = nowMs,
                        updatedAtMs = nowMs,
                        syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
                        localOnly = true
                    )
                }
                localDb.habitDayDao().upsert(resetDay)

                val updatedProfile = profile.copy(
                    streakStartedAtMs = if (restartImmediately) nowMs else 0L,
                    previousStreakSeconds = elapsedSec,
                    bestStreakSeconds = maxOf(profile.bestStreakSeconds, elapsedSec),
                    updatedAtMs = nowMs
                )
                persistProfileMutation(updatedProfile)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleHabit(
        ownerKey: String,
        dateKey: String,
        habitType: HabitType,
        currentDay: HabitDay?,
        unlockedIds: List<String>,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateKey)) { "Invalid dateKey" }
        return try {
            runInTransaction {
                val nowMs = clockMs()
                val existingEntity = localDb.habitDayDao().getByDateKey(ownerKey, dateKey)
                val base = existingEntity?.toDomain() ?: currentDay ?: HabitDay(userId = ownerKey, dateKey = dateKey, trackedClean = true)

                val updated = when (habitType) {
                    HabitType.EXERCISE -> {
                        val next = !base.exerciseDone
                        base.copy(
                            exerciseDone = next,
                            exerciseMinutes = if (next) maxOf(base.exerciseMinutes, habitType.targetMinutes.toLong()) else 0L
                        )
                    }
                    HabitType.LEARNING -> {
                        val next = !base.learningDone
                        base.copy(
                            learningDone = next,
                            learningMinutes = if (next) maxOf(base.learningMinutes, habitType.targetMinutes.toLong()) else 0L
                        )
                    }
                    HabitType.MINDFULNESS -> {
                        val next = !base.mindfulnessDone
                        base.copy(
                            mindfulnessDone = next,
                            mindfulnessMinutes = if (next) maxOf(base.mindfulnessMinutes, habitType.targetMinutes.toLong()) else 0L
                        )
                    }
                }

                val createdMs = existingEntity?.createdAtMs ?: nowMs
                localDb.habitDayDao().upsert(
                    LocalHabitDayEntity(
                        ownerKey = ownerKey,
                        dateKey = dateKey,
                        exerciseDone = updated.exerciseDone,
                        learningDone = updated.learningDone,
                        mindfulnessDone = updated.mindfulnessDone,
                        exerciseMinutes = updated.exerciseMinutes.coerceIn(0L, 600L),
                        learningMinutes = updated.learningMinutes.coerceIn(0L, 600L),
                        mindfulnessMinutes = updated.mindfulnessMinutes.coerceIn(0L, 600L),
                        trackedClean = updated.trackedClean,
                        createdAtMs = createdMs,
                        updatedAtMs = nowMs,
                        syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
                        localOnly = true
                    )
                )

                if (updated.exerciseDone && updated.learningDone && updated.mindfulnessDone &&
                    !unlockedIds.contains(ACHIEVEMENT_HABIT_TRIFECTA)
                ) {
                    unlockAchievement(ownerKey, ACHIEVEMENT_HABIT_TRIFECTA, unlockedIds)
                }
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveJournalEntry(
        ownerKey: String,
        existingId: String?,
        section: JournalSection,
        title: String,
        body: String,
        mood: String,
        scheduledDateKey: String,
        dueTimeLabel: String,
        reminderMinutesBefore: Long,
        existingUnlockedIds: List<String>,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        val cleanTitle = title.trim().take(140)
        val cleanBody = body.trim().take(4000)
        if (cleanTitle.isEmpty() && cleanBody.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a title or note content."))
        }
        return try {
            val savedEntry = runInTransaction {
                val nowMs = clockMs()
                ensureLocalProfileExists(ownerKey, "")
                val docId = existingId?.takeIf { it.isNotBlank() }
                    ?: "je_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                val existingEntity = localDb.journalDao().getById(ownerKey, docId)

                // Refuse to overwrite an existing record if any encrypted column failed to decrypt.
                if (existingEntity != null) {
                    val hasUnreadableField =
                        cipher.decryptWithStatus(existingEntity.title) is DecryptionResult.Error ||
                            cipher.decryptWithStatus(existingEntity.body) is DecryptionResult.Error ||
                            cipher.decryptWithStatus(existingEntity.mood) is DecryptionResult.Error ||
                            cipher.decryptWithStatus(existingEntity.dueTimeLabel) is DecryptionResult.Error
                    if (hasUnreadableField) {
                        throw IllegalStateException(
                            "This record cannot be edited because its encryption key is unavailable. Original encrypted data was preserved."
                        )
                    }
                }

                val domainEntry = JournalEntry(
                    id = docId,
                    userId = ownerKey,
                    section = section.name,
                    title = cleanTitle,
                    body = cleanBody,
                    mood = mood.trim().take(32),
                    taskCompleted = existingEntity?.taskCompleted ?: false,
                    scheduledDateKey = scheduledDateKey.trim().take(16),
                    dueTimeLabel = dueTimeLabel.trim().take(64),
                    reminderMinutesBefore = reminderMinutesBefore.coerceIn(0L, 1440L)
                )

                localDb.journalDao().upsert(
                    domainEntry.toLocalEntity(
                        ownerKey = ownerKey,
                        cipher = cipher,
                        syncStatus = LocalSyncStatus.LOCAL_ONLY,
                        localOnly = true,
                        nowMs = existingEntity?.createdAtMs ?: nowMs
                    ).copy(updatedAtMs = nowMs)
                )

                if (existingId.isNullOrBlank() &&
                    shouldCheckAchievementThreshold(ACHIEVEMENT_PRIVATE_REFLECTOR, existingUnlockedIds)
                ) {
                    if (localDb.journalDao().countActiveForOwner(ownerKey) >= ACHIEVEMENT_THRESHOLD_COUNT) {
                        unlockAchievement(ownerKey, ACHIEVEMENT_PRIVATE_REFLECTOR, existingUnlockedIds)
                    }
                }
                domainEntry
            }
            runCatching { reminderScheduler?.syncForEntry(savedEntry, clockMs()) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompletion(
        ownerKey: String,
        entryId: String,
        completed: Boolean,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        require(entryId.isNotBlank()) { "Entry ID required" }
        return try {
            val updatedEntity = runInTransaction {
                val existing = localDb.journalDao().getById(ownerKey, entryId)
                    ?: throw IllegalStateException("Entry not found")
                if (existing.taskCompleted == completed) return@runInTransaction existing
                val next = existing.copy(
                    taskCompleted = completed,
                    updatedAtMs = clockMs(),
                    syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
                    localOnly = true
                )
                localDb.journalDao().upsert(next)
                next
            }
            if (completed) {
                runCatching { reminderScheduler?.cancelForEntry(entryId) }
            } else {
                val domain = updatedEntity.toDomain(cipher)
                if (!domain.isDecryptionError) {
                    runCatching { reminderScheduler?.syncForEntry(domain, clockMs()) }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteJournalEntry(
        ownerKey: String,
        entryId: String,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        require(entryId.isNotBlank()) { "Entry ID required" }
        return try {
            localDb.journalDao().deleteById(ownerKey, entryId)
            runCatching { reminderScheduler?.cancelForEntry(entryId) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun logSupportSession(
        ownerKey: String,
        exerciseType: SupportExerciseType,
        durationSeconds: Long,
        score: Long,
        urgeBefore: Int,
        urgeAfter: Int,
        outcomeNote: String,
        existingUnlockedIds: List<String>,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        return try {
            val nowMs = System.currentTimeMillis()
            val sessId = "ss_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val session = SupportSession(
                id = sessId,
                userId = ownerKey,
                exerciseType = exerciseType.name,
                durationSeconds = durationSeconds.coerceIn(0L, 7200L),
                score = score.coerceIn(0L, 100000L),
                outcomeNote = outcomeNote.trim().take(500),
                urgeIntensityBefore = urgeBefore.coerceIn(1, 10).toLong(),
                urgeIntensityAfter = urgeAfter.coerceIn(1, 10).toLong()
            )
            localDb.supportSessionDao().upsert(
                session.toLocalEntity(
                    ownerKey = ownerKey,
                    cipher = cipher,
                    syncStatus = LocalSyncStatus.LOCAL_ONLY,
                    localOnly = true,
                    nowMs = nowMs
                )
            )

            if (shouldCheckAchievementThreshold(ACHIEVEMENT_URGE_NAVIGATOR, existingUnlockedIds)) {
                if (localDb.supportSessionDao().countActiveForOwner(ownerKey) >= ACHIEVEMENT_THRESHOLD_COUNT) {
                    unlockAchievement(ownerKey, ACHIEVEMENT_URGE_NAVIGATOR, existingUnlockedIds)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createChallenge(
        ownerKey: String,
        title: String,
        description: String,
        targetDays: Int,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Challenge title required"))
        return try {
            val nowMs = System.currentTimeMillis()
            val chalId = "ch_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val challenge = Challenge(
                id = chalId,
                userId = ownerKey,
                title = cleanTitle,
                description = description.trim().take(500),
                targetDays = targetDays.coerceIn(1, 365).toLong(),
                completedDays = 0L,
                status = ChallengeStatus.ACTIVE.name
            )
            localDb.challengeDao().upsert(
                challenge.toLocalEntity(
                    ownerKey = ownerKey,
                    syncStatus = LocalSyncStatus.LOCAL_ONLY,
                    localOnly = true,
                    nowMs = nowMs
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun incrementChallengeDay(
        ownerKey: String,
        challenge: Challenge,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        if (challenge.id.isBlank() || challenge.statusEnum == ChallengeStatus.COMPLETED) {
            return Result.success(Unit)
        }
        return try {
            val existing = localDb.challengeDao().getById(ownerKey, challenge.id)
                ?: return Result.failure(IllegalStateException("Challenge not found"))
            val nextDays = (existing.completedDays + 1L).coerceAtMost(existing.targetDays)
            val nextStatus = if (nextDays >= existing.targetDays) ChallengeStatus.COMPLETED else ChallengeStatus.ACTIVE
            localDb.challengeDao().upsert(
                existing.copy(
                    completedDays = nextDays,
                    status = nextStatus.name,
                    updatedAtMs = System.currentTimeMillis(),
                    syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
                    localOnly = true
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateProtectSettings(
        ownerKey: String,
        protectMode: ProtectMode? = null,
        inAppSettingsLock: Boolean? = null,
        biometricLockEnabled: Boolean? = null,
        websiteStatus: WebsiteProtectionStatus? = null,
        syncScope: CoroutineScope? = null
    ): Result<Unit> = try {
        runInTransaction {
            val current = ensureLocalProfileExists(ownerKey, "")
            val next = current.copy(
                protectMode = protectMode?.name ?: current.protectMode,
                inAppSettingsLock = inAppSettingsLock ?: current.inAppSettingsLock,
                biometricLockEnabled = biometricLockEnabled ?: current.biometricLockEnabled,
                websiteProtectionStatus = websiteStatus?.name ?: current.websiteProtectionStatus,
                updatedAtMs = clockMs()
            )
            if (next == current) Result.success(Unit) else persistProfileMutation(next)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updatePreferences(
        ownerKey: String,
        displayName: String? = null,
        reducedMotion: Boolean? = null,
        syncScope: CoroutineScope? = null
    ): Result<Unit> = try {
        runInTransaction {
            val current = ensureLocalProfileExists(ownerKey, "")
            val next = current.copy(
                displayName = displayName?.trim()?.take(80) ?: current.displayName,
                reducedMotion = reducedMotion ?: current.reducedMotion,
                updatedAtMs = clockMs()
            )
            if (next == current) Result.success(Unit) else persistProfileMutation(next)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun completeLesson(
        ownerKey: String,
        lessonId: String,
        currentIds: List<String>,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        if (lessonId !in EmberCatalog.lessonIdSet || currentIds.contains(lessonId)) {
            return Result.success(Unit)
        }
        return try {
            runInTransaction {
                val current = ensureLocalProfileExists(ownerKey, "")
                val existingList = LocalJsonListCodec.decode(current.completedLessonIdsJson)
                if (existingList.contains(lessonId)) return@runInTransaction Result.success(Unit)
                val validIds = (existingList + lessonId)
                    .filter { it in EmberCatalog.lessonIdSet }
                    .distinct()
                    .take(40)
                persistProfileMutation(
                    current.copy(
                        completedLessonIdsJson = LocalJsonListCodec.encode(validIds),
                        updatedAtMs = clockMs()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun completeMeditation(
        ownerKey: String,
        meditationId: String,
        currentIds: List<String>,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        if (meditationId !in EmberCatalog.meditationIdSet || currentIds.contains(meditationId)) {
            return Result.success(Unit)
        }
        return try {
            runInTransaction {
                val current = ensureLocalProfileExists(ownerKey, "")
                val existingList = LocalJsonListCodec.decode(current.completedMeditationIdsJson)
                if (existingList.contains(meditationId)) return@runInTransaction Result.success(Unit)
                val validIds = (existingList + meditationId)
                    .filter { it in EmberCatalog.meditationIdSet }
                    .distinct()
                    .take(40)
                persistProfileMutation(
                    current.copy(
                        completedMeditationIdsJson = LocalJsonListCodec.encode(validIds),
                        updatedAtMs = clockMs()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncStreakAchievements(
        ownerKey: String,
        streakDays: Long,
        currentIds: List<String>,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        val needed = buildList {
            if (streakDays >= 1L && !currentIds.contains("first_24h")) add("first_24h")
            if (streakDays >= 7L && !currentIds.contains("seven_days")) add("seven_days")
            if (streakDays >= 30L && !currentIds.contains("thirty_days")) add("thirty_days")
        }
        if (needed.isEmpty()) return Result.success(Unit)
        return try {
            runInTransaction {
                val current = ensureLocalProfileExists(ownerKey, "")
                val existingList = LocalJsonListCodec.decode(current.unlockedAchievementIdsJson)
                if (needed.all { it in existingList }) return@runInTransaction Result.success(Unit)
                val validIds = (existingList + needed)
                    .filter { it in EmberCatalog.achievementIdSet }
                    .distinct()
                    .take(60)
                persistProfileMutation(
                    current.copy(
                        unlockedAchievementIdsJson = LocalJsonListCodec.encode(validIds),
                        updatedAtMs = clockMs()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteLocalData(ownerKey: String): Result<Unit> {
        return try {
            runCatching { reminderScheduler?.cancelAll() }
            runInTransaction {
                localDb.profileDao().deleteByOwner(ownerKey)
                localDb.habitDayDao().deleteAllForOwner(ownerKey)
                localDb.streakRunDao().deleteAllForOwner(ownerKey)
                localDb.journalDao().deleteAllForOwner(ownerKey)
                localDb.supportSessionDao().deleteAllForOwner(ownerKey)
                localDb.challengeDao().deleteAllForOwner(ownerKey)
                localDb.pendingSyncOpDao().deleteAllForOwner(ownerKey)
                localDb.migrationStateDao().clearAll()
                // Recreate a clean local profile so the app stays usable without an account gate.
                ensureLocalProfileExists(ownerKey = ownerKey, defaultDisplayName = "")
            }
            localSecurityStore.clearPin(ownerKey)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun unlockAchievement(
        ownerKey: String,
        achievementId: String,
        currentIds: List<String>
    ): Result<Unit> {
        if (achievementId !in EmberCatalog.achievementIdSet || currentIds.contains(achievementId)) {
            return Result.success(Unit)
        }
        val current = ensureLocalProfileExists(ownerKey, "")
        val existingList = LocalJsonListCodec.decode(current.unlockedAchievementIdsJson)
        if (existingList.contains(achievementId)) return Result.success(Unit)
        val validIds = (existingList + achievementId)
            .filter { it in EmberCatalog.achievementIdSet }
            .distinct()
            .take(60)
        return persistProfileMutation(
            current.copy(
                unlockedAchievementIdsJson = LocalJsonListCodec.encode(validIds),
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun persistProfileMutation(updated: LocalProfileEntity): Result<Unit> {
        return try {
            localDb.profileDao().upsert(
                updated.copy(
                    isGuest = true,
                    cloudJournalSyncConsent = false,
                    syncStatus = LocalSyncStatus.LOCAL_ONLY.name
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun ensureLocalProfileExists(
        ownerKey: String,
        defaultDisplayName: String
    ): LocalProfileEntity {
        localDb.profileDao().getProfile(ownerKey)?.let { return it }
        val nowMs = System.currentTimeMillis()
        val created = LocalProfileEntity(
            ownerKey = ownerKey,
            userId = ownerKey,
            displayName = defaultDisplayName.trim().take(80),
            streakStartedAtMs = 0L,
            bestStreakSeconds = 0L,
            previousStreakSeconds = 0L,
            protectMode = ProtectMode.ON.name,
            onboardingCompleted = false,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
            isGuest = true,
            cloudJournalSyncConsent = false,
            syncStatus = LocalSyncStatus.LOCAL_ONLY.name
        )
        localDb.profileDao().upsert(created)
        return created
    }

    private data class LocalCoreBundle(
        val profile: LocalProfileEntity?,
        val habits: List<LocalHabitDayEntity>,
        val runs: List<com.example.data.local.LocalStreakRunEntity>,
        val journals: List<com.example.data.local.LocalJournalEntryEntity>,
        val sessions: List<com.example.data.local.LocalSupportSessionEntity>
    )

    companion object {
        private const val TAG = "EmberRepo"
        const val HABIT_DAYS_LIMIT = 180L
        const val STREAK_RUNS_LIMIT = 50L
        const val ACHIEVEMENT_THRESHOLD_COUNT = 3
        const val ACHIEVEMENT_PRIVATE_REFLECTOR = "private_reflector"
        const val ACHIEVEMENT_URGE_NAVIGATOR = "urge_navigator"
        const val ACHIEVEMENT_HABIT_TRIFECTA = "habit_trifecta"

        fun shouldCheckAchievementThreshold(achievementId: String, unlockedIds: List<String>): Boolean {
            return !unlockedIds.contains(achievementId)
        }
    }
}
