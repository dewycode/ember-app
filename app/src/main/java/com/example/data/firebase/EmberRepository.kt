package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.AndroidConnectivityMonitor
import com.example.data.local.ConnectivityMonitor
import com.example.data.local.EmberDatabase
import com.example.data.local.EmberLocalStore
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalChallengeEntity
import com.example.data.local.LocalHabitDayEntity
import com.example.data.local.LocalJournalEntryEntity
import com.example.data.local.LocalJsonListCodec
import com.example.data.local.LocalProfileEntity
import com.example.data.local.LocalStreakRunEntity
import com.example.data.local.LocalSupportSessionEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.PendingSyncOpEntity
import com.example.data.local.SyncEntityType
import com.example.data.local.SyncOperationType
import com.example.data.local.toDomain
import com.example.data.local.toEpochMs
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
import com.example.data.security.FieldCipher
import com.example.data.security.LocalSecurityStore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * Local-first EMBER repository.
 *
 * Room is always the single source of truth observed by ViewModels and UI.
 * Guest Mode (`ownerKey == GUEST_OWNER_KEY`) persists exclusively in encrypted Room tables without
 * Firebase Authentication or Firestore network calls.
 * Authenticated users (`ownerKey == uid`) persist writes locally first, enqueue coalesced
 * [PendingSyncOpEntity] items when online/offline, flush automatically on reconnect, and apply
 * cloud snapshot updates without overwriting pending local edits or triggering sync loops.
 */
class EmberRepository(
    private val localDb: EmberLocalStore,
    private val cloudGateway: EmberCloudGateway,
    private val cipher: FieldCipher,
    private val localSecurityStore: LocalSecurityStore,
    private val sessionStore: AppSessionStore,
    private val connectivityMonitor: ConnectivityMonitor
) {
    constructor(
        context: Context,
        db: FirebaseFirestore? = null,
        auth: FirebaseAuth? = null
    ) : this(
        localDb = EmberDatabase.getInstance(context),
        cloudGateway = run {
            val resolvedDb = db ?: FirebaseRuntimeConfig.getFirestoreOrNull(context)
            val resolvedAuth = auth ?: FirebaseRuntimeConfig.getFirebaseAuthOrNull(context)
            if (resolvedDb != null && resolvedAuth != null) {
                FirestoreCloudGateway(resolvedDb, resolvedAuth)
            } else {
                UnavailableEmberCloudGateway
            }
        },
        cipher = AndroidKeystoreFieldCipher(),
        localSecurityStore = LocalSecurityStore(context),
        sessionStore = AppSessionStore(context),
        connectivityMonitor = AndroidConnectivityMonitor(context)
    )

    private val syncMutex = Mutex()
    private val remoteHydrateMutex = Mutex()
    private val _isSyncing = MutableStateFlow(false)
    private val _lastSyncError = MutableStateFlow<String?>(null)
    private val _lastSyncedAtMs = MutableStateFlow(0L)
    private var activeSyncJob: Job? = null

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

        val syncMetaFlow = combine(
            localDb.challengeDao().observeChallenges(ownerKey),
            localDb.pendingSyncOpDao().observeCountForOwner(ownerKey),
            connectivityMonitor.isOnline,
            _isSyncing,
            _lastSyncError
        ) { challenges, pendingCount, online, syncing, syncError ->
            LocalMetaBundle(challenges, pendingCount, online, syncing, syncError)
        }

        return combine(coreEntitiesFlow, syncMetaFlow, _lastSyncedAtMs) { core, meta, lastSyncedAtMs ->
            val profileEntity = core.profile ?: return@combine null
            val localOnlyJournalIds = core.journals
                .asSequence()
                .filter { it.localOnly }
                .map { it.id }
                .toSet()

            val effectiveLastSynced = maxOf(profileEntity.lastSyncedAtMs, lastSyncedAtMs)
            EmberLocalDashboardSnapshot(
                profile = profileEntity.toDomain(),
                isGuest = profileEntity.isGuest || ownerKey == GUEST_OWNER_KEY,
                cloudJournalSyncConsent = profileEntity.cloudJournalSyncConsent,
                localOnlyJournalIds = localOnlyJournalIds,
                habitDays = core.habits.map { it.toDomain() },
                streakRuns = core.runs.map { it.toDomain(cipher) },
                journalEntries = core.journals.map { it.toDomain(cipher) },
                supportSessions = core.sessions.map { it.toDomain(cipher) },
                challenges = meta.challenges.map { it.toDomain() },
                syncSummary = SyncSummary(
                    isGuest = ownerKey == GUEST_OWNER_KEY,
                    isOnline = meta.isOnline,
                    isSyncing = meta.isSyncing,
                    pendingCount = meta.pendingCount,
                    lastSyncedAtMs = effectiveLastSynced,
                    lastError = meta.lastError
                )
            )
        }.flowOn(Dispatchers.Default)
    }

    /**
     * Initializes local storage for [ownerKey] and starts two-way cloud synchronization when
     * authenticated. Returns `true` if a legacy cloud `pinHash` was removed during migration.
     */
    suspend fun initializeSession(
        ownerKey: String,
        defaultDisplayName: String,
        syncScope: CoroutineScope? = null
    ): Result<Boolean> {
        if (ownerKey == GUEST_OWNER_KEY) {
            stopCloudSync()
            ensureLocalProfileExists(
                ownerKey = GUEST_OWNER_KEY,
                defaultDisplayName = defaultDisplayName,
                isGuest = true
            )
            return Result.success(false)
        }

        return try {
            val isOnline = connectivityMonitor.isOnline.value
            val hadLegacyPin = if (isOnline) {
                runCatching {
                    cloudGateway.ensureProfileCleanAndCheckLegacyPin(ownerKey, defaultDisplayName)
                }.getOrDefault(false)
            } else {
                false
            }

            if ((!isOnline || syncScope == null) && localDb.profileDao().getProfile(ownerKey) == null) {
                ensureLocalProfileExists(
                    ownerKey = ownerKey,
                    defaultDisplayName = defaultDisplayName,
                    isGuest = false
                )
            }

            if (syncScope != null) {
                startCloudSync(ownerKey, defaultDisplayName, syncScope)
            }
            Result.success(hadLegacyPin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val scopeLabel = if (ownerKey == GUEST_OWNER_KEY) "guest" else "account"
            runCatching { Log.w(TAG, "Error initializing $scopeLabel session", e) }
            Result.failure(e)
        }
    }

    fun startCloudSync(uid: String, defaultDisplayName: String, scope: CoroutineScope) {
        if (uid == GUEST_OWNER_KEY || uid.isBlank()) return
        stopCloudSync()
        activeSyncJob = scope.launch {
            supervisorScope {
                launch {
                    cloudGateway.observeProfile(uid)
                        .catch { e -> handleListenerError("profile", e) }
                        .collect { batch ->
                            applyRemoteProfile(uid, defaultDisplayName, batch)
                        }
                }
                launch {
                    cloudGateway.observeHabitDays(uid)
                        .catch { e -> handleListenerError("habits", e) }
                        .collect { batch ->
                            applyRemoteHabitDays(uid, batch)
                        }
                }
                launch {
                    cloudGateway.observeStreakRuns(uid)
                        .catch { e -> handleListenerError("streak runs", e) }
                        .collect { batch ->
                            applyRemoteStreakRuns(uid, batch)
                        }
                }
                launch {
                    cloudGateway.observeJournalEntries(uid)
                        .catch { e -> handleListenerError("journal entries", e) }
                        .collect { batch ->
                            applyRemoteJournalEntries(uid, batch)
                        }
                }
                launch {
                    cloudGateway.observeSupportSessions(uid)
                        .catch { e -> handleListenerError("support sessions", e) }
                        .collect { batch ->
                            applyRemoteSupportSessions(uid, batch)
                        }
                }
                launch {
                    cloudGateway.observeChallenges(uid)
                        .catch { e -> handleListenerError("challenges", e) }
                        .collect { batch ->
                            applyRemoteChallenges(uid, batch)
                        }
                }
                launch {
                    connectivityMonitor.isOnline
                        .drop(1)
                        .collect { online ->
                            if (online && cloudGateway.currentUserId() == uid) {
                                flushPendingSync(uid)
                            }
                        }
                }
                // Initial flush of any offline changes queued in prior sessions
                if (connectivityMonitor.isOnline.value && cloudGateway.currentUserId() == uid) {
                    flushPendingSync(uid)
                }
            }
        }
    }

    private fun handleListenerError(streamName: String, error: Throwable) {
        if (error is CancellationException) throw error
        runCatching { Log.w(TAG, "Cloud sync listener paused for $streamName", error) }
        _lastSyncError.value = error.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Cloud sync paused — local data remains safe."
    }

    fun stopCloudSync() {
        activeSyncJob?.cancel()
        activeSyncJob = null
        _isSyncing.value = false
    }

    suspend fun flushPendingSync(uid: String, scopeTrigger: Boolean = false): Result<Unit> {
        if (uid == GUEST_OWNER_KEY || uid.isBlank()) return Result.success(Unit)
        if (cloudGateway.currentUserId() != uid) {
            return Result.failure(IllegalStateException("Signed-in user mismatch"))
        }
        return syncMutex.withLock {
            val ops = localDb.pendingSyncOpDao().getAllForOwner(uid)
            if (ops.isEmpty()) {
                _lastSyncError.value = null
                return@withLock Result.success(Unit)
            }
            _isSyncing.value = true
            var firstFailure: Exception? = null
            try {
                for (op in ops) {
                    if (cloudGateway.currentUserId() != uid) break
                    try {
                        executeSyncOp(uid, op)
                        localDb.pendingSyncOpDao().deleteByOpKey(op.opKey)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (firstFailure == null) firstFailure = e
                        localDb.pendingSyncOpDao().upsert(
                            op.copy(
                                attemptCount = op.attemptCount + 1,
                                lastAttemptAtMs = System.currentTimeMillis(),
                                lastError = e.localizedMessage ?: "Sync error"
                            )
                        )
                    }
                }
                if (firstFailure == null) {
                    val now = System.currentTimeMillis()
                    _lastSyncedAtMs.value = now
                    _lastSyncError.value = null
                    localDb.profileDao().getProfile(uid)?.let { prof ->
                        localDb.profileDao().upsert(prof.copy(lastSyncedAtMs = now))
                    }
                    Result.success(Unit)
                } else {
                    _lastSyncError.value = firstFailure.localizedMessage ?: "Waiting for connection to finish sync"
                    Result.failure(firstFailure)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    suspend fun completeOnboarding(
        ownerKey: String,
        startStreakNow: Boolean,
        displayName: String? = null,
        currentStreakStartedAtMs: Long = 0L,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        val current = ensureLocalProfileExists(ownerKey, displayName.orEmpty(), ownerKey == GUEST_OWNER_KEY)
        val nowMs = System.currentTimeMillis()
        val updated = current.copy(
            displayName = if (!displayName.isNullOrBlank()) displayName.trim().take(80) else current.displayName,
            streakStartedAtMs = if (startStreakNow && currentStreakStartedAtMs == 0L && current.streakStartedAtMs == 0L) {
                nowMs
            } else current.streakStartedAtMs,
            onboardingCompleted = true,
            updatedAtMs = nowMs
        )
        return persistProfileMutation(ownerKey, updated, syncScope)
    }

    suspend fun startStreak(ownerKey: String, syncScope: CoroutineScope? = null): Result<Unit> {
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val nowMs = System.currentTimeMillis()
        val updated = current.copy(
            streakStartedAtMs = nowMs,
            updatedAtMs = nowMs
        )
        return persistProfileMutation(ownerKey, updated, syncScope)
    }

    suspend fun resetStreak(
        ownerKey: String,
        reflectionNote: String,
        restartImmediately: Boolean,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        return try {
            val profile = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
            val nowMs = System.currentTimeMillis()
            val startedMs = profile.streakStartedAtMs
            val elapsedSec = if (startedMs > 0L && nowMs > startedMs) (nowMs - startedMs) / 1000L else 0L
            val isGuest = ownerKey == GUEST_OWNER_KEY
            val syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY else LocalSyncStatus.PENDING_UPSERT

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
                        syncStatus = syncStatus,
                        localOnly = isGuest,
                        nowMs = nowMs
                    )
                )
                if (!isGuest) {
                    enqueueSyncOp(ownerKey, SyncEntityType.STREAK_RUN, runId, SyncOperationType.UPSERT, nowMs)
                }
            }

            val updatedProfile = profile.copy(
                streakStartedAtMs = if (restartImmediately) nowMs else 0L,
                previousStreakSeconds = elapsedSec,
                bestStreakSeconds = maxOf(profile.bestStreakSeconds, elapsedSec),
                updatedAtMs = nowMs
            )
            persistProfileMutation(ownerKey, updatedProfile, syncScope)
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
            val nowMs = System.currentTimeMillis()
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

            val isGuest = ownerKey == GUEST_OWNER_KEY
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
                    syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY.name else LocalSyncStatus.PENDING_UPSERT.name,
                    localOnly = isGuest
                )
            )
            if (!isGuest) {
                enqueueSyncOp(ownerKey, SyncEntityType.HABIT_DAY, dateKey, SyncOperationType.UPSERT, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }

            if (updated.exerciseDone && updated.learningDone && updated.mindfulnessDone &&
                !unlockedIds.contains(ACHIEVEMENT_HABIT_TRIFECTA)
            ) {
                unlockAchievement(ownerKey, ACHIEVEMENT_HABIT_TRIFECTA, unlockedIds, syncScope)
            }
            Result.success(Unit)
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
            val nowMs = System.currentTimeMillis()
            val profile = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
            val isGuest = ownerKey == GUEST_OWNER_KEY
            val docId = existingId?.takeIf { it.isNotBlank() }
                ?: "je_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val existingEntity = localDb.journalDao().getById(ownerKey, docId)

            // Privacy guarantee: guest journals AND unconsented account journals remain strictly local.
            val keepLocalOnly = isGuest || !profile.cloudJournalSyncConsent || (existingEntity?.localOnly == true && !profile.cloudJournalSyncConsent)
            val syncStatus = if (keepLocalOnly) LocalSyncStatus.LOCAL_ONLY else LocalSyncStatus.PENDING_UPSERT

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
                    syncStatus = syncStatus,
                    localOnly = keepLocalOnly,
                    nowMs = existingEntity?.createdAtMs ?: nowMs
                ).copy(updatedAtMs = nowMs)
            )

            if (!keepLocalOnly) {
                enqueueSyncOp(ownerKey, SyncEntityType.JOURNAL_ENTRY, docId, SyncOperationType.UPSERT, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }

            if (existingId.isNullOrBlank() &&
                shouldCheckAchievementThreshold(ACHIEVEMENT_PRIVATE_REFLECTOR, existingUnlockedIds)
            ) {
                if (localDb.journalDao().countActiveForOwner(ownerKey) >= ACHIEVEMENT_THRESHOLD_COUNT) {
                    unlockAchievement(ownerKey, ACHIEVEMENT_PRIVATE_REFLECTOR, existingUnlockedIds, syncScope)
                }
            }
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
            val existing = localDb.journalDao().getById(ownerKey, entryId)
                ?: return Result.failure(IllegalStateException("Entry not found"))
            if (existing.taskCompleted == completed) return Result.success(Unit)
            val nowMs = System.currentTimeMillis()
            val keepLocalOnly = ownerKey == GUEST_OWNER_KEY || existing.localOnly
            localDb.journalDao().upsert(
                existing.copy(
                    taskCompleted = completed,
                    updatedAtMs = nowMs,
                    syncStatus = if (keepLocalOnly) LocalSyncStatus.LOCAL_ONLY.name else LocalSyncStatus.PENDING_UPSERT.name
                )
            )
            if (!keepLocalOnly) {
                enqueueSyncOp(ownerKey, SyncEntityType.JOURNAL_ENTRY, entryId, SyncOperationType.UPSERT, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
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
            val existing = localDb.journalDao().getById(ownerKey, entryId) ?: return Result.success(Unit)
            val nowMs = System.currentTimeMillis()
            if (ownerKey == GUEST_OWNER_KEY || existing.localOnly) {
                localDb.journalDao().deleteById(ownerKey, entryId)
                localDb.pendingSyncOpDao().deleteByOpKey(opKey(ownerKey, SyncEntityType.JOURNAL_ENTRY, entryId))
            } else {
                localDb.journalDao().upsert(
                    existing.copy(
                        syncStatus = LocalSyncStatus.PENDING_DELETE.name,
                        updatedAtMs = nowMs
                    )
                )
                enqueueSyncOp(ownerKey, SyncEntityType.JOURNAL_ENTRY, entryId, SyncOperationType.DELETE, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }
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
            val isGuest = ownerKey == GUEST_OWNER_KEY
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
                    syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY else LocalSyncStatus.PENDING_UPSERT,
                    localOnly = isGuest,
                    nowMs = nowMs
                )
            )
            if (!isGuest) {
                enqueueSyncOp(ownerKey, SyncEntityType.SUPPORT_SESSION, sessId, SyncOperationType.UPSERT, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }

            if (shouldCheckAchievementThreshold(ACHIEVEMENT_URGE_NAVIGATOR, existingUnlockedIds)) {
                if (localDb.supportSessionDao().countActiveForOwner(ownerKey) >= ACHIEVEMENT_THRESHOLD_COUNT) {
                    unlockAchievement(ownerKey, ACHIEVEMENT_URGE_NAVIGATOR, existingUnlockedIds, syncScope)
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
            val isGuest = ownerKey == GUEST_OWNER_KEY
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
                    syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY else LocalSyncStatus.PENDING_UPSERT,
                    localOnly = isGuest,
                    nowMs = nowMs
                )
            )
            if (!isGuest) {
                enqueueSyncOp(ownerKey, SyncEntityType.CHALLENGE, chalId, SyncOperationType.UPSERT, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }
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
            val nowMs = System.currentTimeMillis()
            val isGuest = ownerKey == GUEST_OWNER_KEY
            val nextDays = (existing.completedDays + 1L).coerceAtMost(existing.targetDays)
            val nextStatus = if (nextDays >= existing.targetDays) ChallengeStatus.COMPLETED else ChallengeStatus.ACTIVE
            localDb.challengeDao().upsert(
                existing.copy(
                    completedDays = nextDays,
                    status = nextStatus.name,
                    updatedAtMs = nowMs,
                    syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY.name else LocalSyncStatus.PENDING_UPSERT.name
                )
            )
            if (!isGuest) {
                enqueueSyncOp(ownerKey, SyncEntityType.CHALLENGE, challenge.id, SyncOperationType.UPSERT, nowMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }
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
    ): Result<Unit> {
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val next = current.copy(
            protectMode = protectMode?.name ?: current.protectMode,
            inAppSettingsLock = inAppSettingsLock ?: current.inAppSettingsLock,
            biometricLockEnabled = biometricLockEnabled ?: current.biometricLockEnabled,
            websiteProtectionStatus = websiteStatus?.name ?: current.websiteProtectionStatus,
            updatedAtMs = System.currentTimeMillis()
        )
        if (next == current) return Result.success(Unit)
        return persistProfileMutation(ownerKey, next, syncScope)
    }

    suspend fun updatePreferences(
        ownerKey: String,
        displayName: String? = null,
        reducedMotion: Boolean? = null,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val next = current.copy(
            displayName = displayName?.trim()?.take(80) ?: current.displayName,
            reducedMotion = reducedMotion ?: current.reducedMotion,
            updatedAtMs = System.currentTimeMillis()
        )
        if (next == current) return Result.success(Unit)
        return persistProfileMutation(ownerKey, next, syncScope)
    }

    suspend fun setCloudJournalSyncConsent(
        ownerKey: String,
        enabled: Boolean,
        syncScope: CoroutineScope? = null
    ): Result<Unit> {
        if (ownerKey == GUEST_OWNER_KEY) return Result.success(Unit)
        val current = ensureLocalProfileExists(ownerKey, "", isGuest = false)
        val nowMs = System.currentTimeMillis()
        localDb.profileDao().upsert(
            current.copy(
                cloudJournalSyncConsent = enabled,
                // Ensure an explicit opt-out is never overwritten by a later remote journal batch.
                lastSyncedAtMs = if (!enabled) maxOf(current.lastSyncedAtMs, 1L) else current.lastSyncedAtMs,
                updatedAtMs = nowMs
            )
        )
        if (enabled) {
            val localEntries = localDb.journalDao().getAllForOwner(ownerKey)
            for (entry in localEntries) {
                if (entry.localOnly && entry.syncStatus != LocalSyncStatus.PENDING_DELETE.name) {
                    localDb.journalDao().upsert(
                        entry.copy(
                            localOnly = false,
                            syncStatus = LocalSyncStatus.PENDING_UPSERT.name,
                            updatedAtMs = nowMs
                        )
                    )
                    enqueueSyncOp(ownerKey, SyncEntityType.JOURNAL_ENTRY, entry.id, SyncOperationType.UPSERT, nowMs)
                }
            }
            triggerBackgroundSync(ownerKey, syncScope)
        }
        return Result.success(Unit)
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
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val existingList = LocalJsonListCodec.decode(current.completedLessonIdsJson)
        if (existingList.contains(lessonId)) return Result.success(Unit)
        val validIds = (existingList + lessonId)
            .filter { it in EmberCatalog.lessonIdSet }
            .distinct()
            .take(40)
        return persistProfileMutation(
            ownerKey = ownerKey,
            updated = current.copy(
                completedLessonIdsJson = LocalJsonListCodec.encode(validIds),
                updatedAtMs = System.currentTimeMillis()
            ),
            syncScope = syncScope
        )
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
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val existingList = LocalJsonListCodec.decode(current.completedMeditationIdsJson)
        if (existingList.contains(meditationId)) return Result.success(Unit)
        val validIds = (existingList + meditationId)
            .filter { it in EmberCatalog.meditationIdSet }
            .distinct()
            .take(40)
        return persistProfileMutation(
            ownerKey = ownerKey,
            updated = current.copy(
                completedMeditationIdsJson = LocalJsonListCodec.encode(validIds),
                updatedAtMs = System.currentTimeMillis()
            ),
            syncScope = syncScope
        )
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
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val existingList = LocalJsonListCodec.decode(current.unlockedAchievementIdsJson)
        if (needed.all { it in existingList }) return Result.success(Unit)
        val validIds = (existingList + needed)
            .filter { it in EmberCatalog.achievementIdSet }
            .distinct()
            .take(60)
        return persistProfileMutation(
            ownerKey = ownerKey,
            updated = current.copy(
                unlockedAchievementIdsJson = LocalJsonListCodec.encode(validIds),
                updatedAtMs = System.currentTimeMillis()
            ),
            syncScope = syncScope
        )
    }

    suspend fun deleteLocalData(ownerKey: String): Result<Unit> {
        return try {
            localDb.profileDao().deleteByOwner(ownerKey)
            localDb.habitDayDao().deleteAllForOwner(ownerKey)
            localDb.streakRunDao().deleteAllForOwner(ownerKey)
            localDb.journalDao().deleteAllForOwner(ownerKey)
            localDb.supportSessionDao().deleteAllForOwner(ownerKey)
            localDb.challengeDao().deleteAllForOwner(ownerKey)
            localDb.pendingSyncOpDao().deleteAllForOwner(ownerKey)
            localSecurityStore.clearPin(ownerKey)
            if (ownerKey == GUEST_OWNER_KEY) {
                sessionStore.setGuestMode(false)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAccountAndLocalData(uid: String): Result<Unit> {
        if (uid == GUEST_OWNER_KEY || uid.isBlank()) {
            return deleteLocalData(GUEST_OWNER_KEY)
        }
        return try {
            stopCloudSync()
            cloudGateway.deleteAllCloudUserData(uid)
            deleteLocalData(uid)
            localDb.migrationStateDao().deleteByTargetUid(uid)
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
        currentIds: List<String>,
        syncScope: CoroutineScope?
    ): Result<Unit> {
        if (achievementId !in EmberCatalog.achievementIdSet || currentIds.contains(achievementId)) {
            return Result.success(Unit)
        }
        val current = ensureLocalProfileExists(ownerKey, "", ownerKey == GUEST_OWNER_KEY)
        val existingList = LocalJsonListCodec.decode(current.unlockedAchievementIdsJson)
        if (existingList.contains(achievementId)) return Result.success(Unit)
        val validIds = (existingList + achievementId)
            .filter { it in EmberCatalog.achievementIdSet }
            .distinct()
            .take(60)
        return persistProfileMutation(
            ownerKey = ownerKey,
            updated = current.copy(
                unlockedAchievementIdsJson = LocalJsonListCodec.encode(validIds),
                updatedAtMs = System.currentTimeMillis()
            ),
            syncScope = syncScope
        )
    }

    private suspend fun persistProfileMutation(
        ownerKey: String,
        updated: LocalProfileEntity,
        syncScope: CoroutineScope?
    ): Result<Unit> {
        return try {
            val isGuest = ownerKey == GUEST_OWNER_KEY
            localDb.profileDao().upsert(
                updated.copy(
                    isGuest = isGuest,
                    syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY.name else LocalSyncStatus.PENDING_UPSERT.name
                )
            )
            if (!isGuest) {
                enqueueSyncOp(ownerKey, SyncEntityType.PROFILE, ownerKey, SyncOperationType.UPSERT, updated.updatedAtMs)
                triggerBackgroundSync(ownerKey, syncScope)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun ensureLocalProfileExists(
        ownerKey: String,
        defaultDisplayName: String,
        isGuest: Boolean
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
            isGuest = isGuest,
            cloudJournalSyncConsent = false,
            syncStatus = if (isGuest) LocalSyncStatus.LOCAL_ONLY.name else LocalSyncStatus.PENDING_UPSERT.name
        )
        localDb.profileDao().upsert(created)
        if (!isGuest) {
            enqueueSyncOp(ownerKey, SyncEntityType.PROFILE, ownerKey, SyncOperationType.UPSERT, nowMs)
        }
        return created
    }

    private suspend fun enqueueSyncOp(
        ownerKey: String,
        entityType: SyncEntityType,
        entityId: String,
        operation: SyncOperationType,
        timestampMs: Long
    ) {
        if (ownerKey == GUEST_OWNER_KEY) return
        val key = opKey(ownerKey, entityType, entityId)
        val existing = localDb.pendingSyncOpDao().getByOpKey(key)
        localDb.pendingSyncOpDao().upsert(
            PendingSyncOpEntity(
                opKey = key,
                ownerKey = ownerKey,
                entityType = entityType.name,
                entityId = entityId,
                operation = operation.name,
                queuedAtMs = existing?.queuedAtMs ?: timestampMs,
                attemptCount = existing?.attemptCount ?: 0,
                lastAttemptAtMs = existing?.lastAttemptAtMs ?: 0L,
                lastError = null
            )
        )
    }

    private fun triggerBackgroundSync(uid: String, syncScope: CoroutineScope?) {
        if (uid == GUEST_OWNER_KEY || syncScope == null) return
        if (connectivityMonitor.isOnline.value && cloudGateway.currentUserId() == uid) {
            syncScope.launch {
                flushPendingSync(uid, scopeTrigger = true)
            }
        }
    }

    private suspend fun executeSyncOp(uid: String, op: PendingSyncOpEntity) {
        val type = SyncEntityType.valueOf(op.entityType)
        val operation = SyncOperationType.valueOf(op.operation)
        when (type) {
            SyncEntityType.PROFILE -> {
                val entity = localDb.profileDao().getProfile(uid) ?: return
                cloudGateway.upsertProfile(uid, entity.toDomain(), entity.createdAtMs)
                val latest = localDb.profileDao().getProfile(uid)
                if (latest != null && latest.updatedAtMs == entity.updatedAtMs) {
                    localDb.profileDao().upsert(
                        latest.copy(
                            syncStatus = LocalSyncStatus.SYNCED.name,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }

            SyncEntityType.HABIT_DAY -> {
                val entity = localDb.habitDayDao().getByDateKey(uid, op.entityId) ?: return
                cloudGateway.upsertHabitDay(uid, entity.toDomain(), entity.createdAtMs)
                val latest = localDb.habitDayDao().getByDateKey(uid, op.entityId)
                if (latest != null && latest.updatedAtMs == entity.updatedAtMs) {
                    localDb.habitDayDao().upsert(latest.copy(syncStatus = LocalSyncStatus.SYNCED.name, localOnly = false))
                }
            }

            SyncEntityType.STREAK_RUN -> {
                val entity = localDb.streakRunDao().getById(uid, op.entityId) ?: return
                cloudGateway.upsertStreakRun(uid, entity.toDomain(cipher), entity.createdAtMs)
                val latest = localDb.streakRunDao().getById(uid, op.entityId)
                if (latest != null && latest.updatedAtMs == entity.updatedAtMs) {
                    localDb.streakRunDao().upsert(latest.copy(syncStatus = LocalSyncStatus.SYNCED.name, localOnly = false))
                }
            }

            SyncEntityType.JOURNAL_ENTRY -> {
                if (operation == SyncOperationType.DELETE) {
                    cloudGateway.deleteJournalEntry(uid, op.entityId)
                    localDb.journalDao().deleteById(uid, op.entityId)
                } else {
                    val entity = localDb.journalDao().getById(uid, op.entityId) ?: return
                    if (entity.localOnly) return
                    cloudGateway.upsertJournalEntry(uid, entity.toDomain(cipher), entity.createdAtMs)
                    val latest = localDb.journalDao().getById(uid, op.entityId)
                    if (latest != null && latest.updatedAtMs == entity.updatedAtMs) {
                        localDb.journalDao().upsert(latest.copy(syncStatus = LocalSyncStatus.SYNCED.name))
                    }
                }
            }

            SyncEntityType.SUPPORT_SESSION -> {
                val entity = localDb.supportSessionDao().getById(uid, op.entityId) ?: return
                cloudGateway.upsertSupportSession(uid, entity.toDomain(cipher), entity.createdAtMs)
                val latest = localDb.supportSessionDao().getById(uid, op.entityId)
                if (latest != null && latest.updatedAtMs == entity.updatedAtMs) {
                    localDb.supportSessionDao().upsert(latest.copy(syncStatus = LocalSyncStatus.SYNCED.name, localOnly = false))
                }
            }

            SyncEntityType.CHALLENGE -> {
                val entity = localDb.challengeDao().getById(uid, op.entityId) ?: return
                cloudGateway.upsertChallenge(uid, entity.toDomain(), entity.createdAtMs)
                val latest = localDb.challengeDao().getById(uid, op.entityId)
                if (latest != null && latest.updatedAtMs == entity.updatedAtMs) {
                    localDb.challengeDao().upsert(latest.copy(syncStatus = LocalSyncStatus.SYNCED.name, localOnly = false))
                }
            }
        }
    }

    private suspend fun applyRemoteProfile(
        uid: String,
        defaultDisplayName: String,
        batch: RemoteSnapshotBatch<UserProfile>
    ) {
        if (batch.hasPendingWrites) return
        remoteHydrateMutex.withLock {
            val hasPendingProfileOp = localDb.pendingSyncOpDao().getByOpKey(opKey(uid, SyncEntityType.PROFILE, uid)) != null
            if (hasPendingProfileOp) return

            val remote = batch.items.firstOrNull()
            val local = localDb.profileDao().getProfile(uid)
            val nowMs = System.currentTimeMillis()
            if (remote == null) {
                if (local == null) {
                    ensureLocalProfileExists(uid, defaultDisplayName, isGuest = false)
                }
                return
            }

            // Preserve local journal consent if already set; if upgrading an existing cloud account with
            // remote journals already present, default consent to true on initial hydration.
            val existingJournalsSynced = localDb.journalDao().getAllForOwner(uid).any { !it.localOnly }
            val consent = local?.cloudJournalSyncConsent ?: existingJournalsSynced
            // Defer stamping lastSyncedAtMs on initial profile creation until journal hydration checks
            // whether this existing cloud account already has synced journal entries.
            val nextLastSyncedAtMs = when {
                local == null && !existingJournalsSynced -> 0L
                !batch.isFromCache -> nowMs
                else -> local?.lastSyncedAtMs ?: 0L
            }
            val candidate = remote.toLocalEntity(
                ownerKey = uid,
                isGuest = false,
                cloudJournalSyncConsent = consent,
                syncStatus = LocalSyncStatus.SYNCED,
                lastSyncedAtMs = nextLastSyncedAtMs,
                nowMs = nowMs
            )
            if (!profileContentEquals(local, candidate)) {
                localDb.profileDao().upsert(candidate)
            }
        }
    }

    private suspend fun applyRemoteHabitDays(uid: String, batch: RemoteSnapshotBatch<HabitDay>) {
        if (batch.hasPendingWrites) return
        val pendingKeys = localDb.pendingSyncOpDao().getAllForOwner(uid)
            .filter { it.entityType == SyncEntityType.HABIT_DAY.name }
            .mapTo(HashSet()) { it.entityId }
        val existingMap = localDb.habitDayDao().getAllForOwner(uid).associateBy { it.dateKey }
        val toUpsert = mutableListOf<LocalHabitDayEntity>()
        val nowMs = System.currentTimeMillis()

        for (day in batch.items) {
            if (day.dateKey in pendingKeys) continue
            val candidate = day.toLocalEntity(uid, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            val existing = existingMap[day.dateKey]
            if (!habitContentEquals(existing, candidate)) {
                toUpsert.add(candidate)
            }
        }
        if (toUpsert.isNotEmpty()) {
            localDb.habitDayDao().upsertAll(toUpsert)
        }
    }

    private suspend fun applyRemoteStreakRuns(uid: String, batch: RemoteSnapshotBatch<StreakRun>) {
        if (batch.hasPendingWrites) return
        val pendingIds = localDb.pendingSyncOpDao().getAllForOwner(uid)
            .filter { it.entityType == SyncEntityType.STREAK_RUN.name }
            .mapTo(HashSet()) { it.entityId }
        val existingMap = localDb.streakRunDao().getAllForOwner(uid).associateBy { it.id }
        val toUpsert = mutableListOf<LocalStreakRunEntity>()
        val nowMs = System.currentTimeMillis()

        for (run in batch.items) {
            if (run.id in pendingIds) continue
            val existing = existingMap[run.id]
            val existingDomain = existing?.toDomain(cipher)
            if (existingDomain == null ||
                existingDomain.reflectionNote != run.reflectionNote ||
                existingDomain.durationSeconds != run.durationSeconds ||
                existing.syncStatus != LocalSyncStatus.SYNCED.name
            ) {
                toUpsert.add(run.toLocalEntity(uid, cipher, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs))
            }
        }
        if (toUpsert.isNotEmpty()) {
            localDb.streakRunDao().upsertAll(toUpsert)
        }
    }

    private suspend fun applyRemoteJournalEntries(uid: String, batch: RemoteSnapshotBatch<JournalEntry>) {
        if (batch.hasPendingWrites) return
        remoteHydrateMutex.withLock {
            val pendingIds = localDb.pendingSyncOpDao().getAllForOwner(uid)
                .filter { it.entityType == SyncEntityType.JOURNAL_ENTRY.name }
                .mapTo(HashSet()) { it.entityId }
            val existingList = localDb.journalDao().getAllForOwner(uid)
            val existingMap = existingList.associateBy { it.id }
            val hadSyncedJournalsBefore = existingList.any { !it.localOnly }
            val hasLocalOnlyJournals = existingList.any { it.localOnly }
            val toUpsert = mutableListOf<LocalJournalEntryEntity>()
            val nowMs = System.currentTimeMillis()

            // Only auto-enable cloud journal sync on initial hydration before any local opt-out
            if (!hadSyncedJournalsBefore && !hasLocalOnlyJournals) {
                localDb.profileDao().getProfile(uid)?.let { prof ->
                    if (!prof.cloudJournalSyncConsent && prof.lastSyncedAtMs == 0L) {
                        if (batch.items.isNotEmpty()) {
                            localDb.profileDao().upsert(
                                prof.copy(
                                    cloudJournalSyncConsent = true,
                                    lastSyncedAtMs = if (!batch.isFromCache) nowMs else prof.lastSyncedAtMs
                                )
                            )
                        } else if (!batch.isFromCache) {
                            localDb.profileDao().upsert(prof.copy(lastSyncedAtMs = nowMs))
                        }
                    }
                }
            }

            for (entry in batch.items) {
                if (entry.id in pendingIds) continue
                val existing = existingMap[entry.id]
                val existingDomain = existing?.toDomain(cipher)
                if (existingDomain == null ||
                    existingDomain.title != entry.title ||
                    existingDomain.body != entry.body ||
                    existingDomain.mood != entry.mood ||
                    existingDomain.section != entry.section ||
                    existingDomain.taskCompleted != entry.taskCompleted ||
                    existingDomain.scheduledDateKey != entry.scheduledDateKey ||
                    existingDomain.dueTimeLabel != entry.dueTimeLabel ||
                    existingDomain.reminderMinutesBefore != entry.reminderMinutesBefore ||
                    existing.syncStatus != LocalSyncStatus.SYNCED.name
                ) {
                    toUpsert.add(entry.toLocalEntity(uid, cipher, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs))
                }
            }
            if (toUpsert.isNotEmpty()) {
                localDb.journalDao().upsertAll(toUpsert)
            }
            if (!batch.isFromCache) {
                val remoteIds = batch.items.map { it.id }
                if (remoteIds.isEmpty()) {
                    localDb.journalDao().deleteAllSyncedNonLocalOnly(uid)
                } else {
                    localDb.journalDao().deleteSyncedAbsentFromRemote(uid, remoteIds)
                }
            }
        }
    }

    private suspend fun applyRemoteSupportSessions(uid: String, batch: RemoteSnapshotBatch<SupportSession>) {
        if (batch.hasPendingWrites) return
        val pendingIds = localDb.pendingSyncOpDao().getAllForOwner(uid)
            .filter { it.entityType == SyncEntityType.SUPPORT_SESSION.name }
            .mapTo(HashSet()) { it.entityId }
        val existingMap = localDb.supportSessionDao().getAllForOwner(uid).associateBy { it.id }
        val toUpsert = mutableListOf<LocalSupportSessionEntity>()
        val nowMs = System.currentTimeMillis()

        for (session in batch.items) {
            if (session.id in pendingIds) continue
            val existing = existingMap[session.id]
            val existingDomain = existing?.toDomain(cipher)
            if (existingDomain == null ||
                existingDomain.outcomeNote != session.outcomeNote ||
                existingDomain.urgeIntensityAfter != session.urgeIntensityAfter ||
                existingDomain.score != session.score ||
                existing.syncStatus != LocalSyncStatus.SYNCED.name
            ) {
                toUpsert.add(session.toLocalEntity(uid, cipher, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs))
            }
        }
        if (toUpsert.isNotEmpty()) {
            localDb.supportSessionDao().upsertAll(toUpsert)
        }
    }

    private suspend fun applyRemoteChallenges(uid: String, batch: RemoteSnapshotBatch<Challenge>) {
        if (batch.hasPendingWrites) return
        val pendingIds = localDb.pendingSyncOpDao().getAllForOwner(uid)
            .filter { it.entityType == SyncEntityType.CHALLENGE.name }
            .mapTo(HashSet()) { it.entityId }
        val existingMap = localDb.challengeDao().getAllForOwner(uid).associateBy { it.id }
        val toUpsert = mutableListOf<LocalChallengeEntity>()
        val nowMs = System.currentTimeMillis()

        for (challenge in batch.items) {
            if (challenge.id in pendingIds) continue
            val candidate = challenge.toLocalEntity(uid, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            val existing = existingMap[challenge.id]
            if (existing == null ||
                existing.title != candidate.title ||
                existing.description != candidate.description ||
                existing.completedDays != candidate.completedDays ||
                existing.targetDays != candidate.targetDays ||
                existing.status != candidate.status ||
                existing.syncStatus != candidate.syncStatus
            ) {
                toUpsert.add(candidate)
            }
        }
        if (toUpsert.isNotEmpty()) {
            localDb.challengeDao().upsertAll(toUpsert)
        }
        if (!batch.isFromCache) {
            val remoteIds = batch.items.map { it.id }
            if (remoteIds.isEmpty()) {
                localDb.challengeDao().deleteAllSyncedNonLocalOnly(uid)
            } else {
                localDb.challengeDao().deleteSyncedAbsentFromRemote(uid, remoteIds)
            }
        }
    }

    private fun profileContentEquals(a: LocalProfileEntity?, b: LocalProfileEntity): Boolean {
        if (a == null) return false
        return a.displayName == b.displayName &&
            a.streakStartedAtMs == b.streakStartedAtMs &&
            a.bestStreakSeconds == b.bestStreakSeconds &&
            a.previousStreakSeconds == b.previousStreakSeconds &&
            a.protectMode == b.protectMode &&
            a.inAppSettingsLock == b.inAppSettingsLock &&
            a.biometricLockEnabled == b.biometricLockEnabled &&
            a.websiteProtectionStatus == b.websiteProtectionStatus &&
            a.onboardingCompleted == b.onboardingCompleted &&
            a.reducedMotion == b.reducedMotion &&
            a.completedLessonIdsJson == b.completedLessonIdsJson &&
            a.completedMeditationIdsJson == b.completedMeditationIdsJson &&
            a.unlockedAchievementIdsJson == b.unlockedAchievementIdsJson &&
            a.syncStatus == b.syncStatus &&
            a.cloudJournalSyncConsent == b.cloudJournalSyncConsent
    }

    private fun habitContentEquals(a: LocalHabitDayEntity?, b: LocalHabitDayEntity): Boolean {
        if (a == null) return false
        return a.exerciseDone == b.exerciseDone &&
            a.learningDone == b.learningDone &&
            a.mindfulnessDone == b.mindfulnessDone &&
            a.exerciseMinutes == b.exerciseMinutes &&
            a.learningMinutes == b.learningMinutes &&
            a.mindfulnessMinutes == b.mindfulnessMinutes &&
            a.trackedClean == b.trackedClean &&
            a.syncStatus == b.syncStatus
    }

    private fun opKey(ownerKey: String, type: SyncEntityType, id: String): String =
        "$ownerKey:${type.name}:$id"

    private data class LocalCoreBundle(
        val profile: LocalProfileEntity?,
        val habits: List<LocalHabitDayEntity>,
        val runs: List<LocalStreakRunEntity>,
        val journals: List<LocalJournalEntryEntity>,
        val sessions: List<LocalSupportSessionEntity>
    )

    private data class LocalMetaBundle(
        val challenges: List<LocalChallengeEntity>,
        val pendingCount: Int,
        val isOnline: Boolean,
        val isSyncing: Boolean,
        val lastError: String?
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
