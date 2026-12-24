package com.example.data.local

import com.example.data.firebase.CloudAccountSnapshot
import com.example.data.firebase.EmberCloudGateway
import com.example.data.model.AccountDataSummary
import com.example.data.model.Challenge
import com.example.data.model.ChallengeStatus
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.JournalEntry
import com.example.data.model.MergeStrategy
import com.example.data.model.MigrationPhase
import com.example.data.model.MigrationUiState
import com.example.data.model.ProtectMode
import com.example.data.model.StreakRun
import com.example.data.model.SupportSession
import com.example.data.model.UserProfile
import com.example.data.security.AppSessionStore
import com.example.data.security.FieldCipher
import com.example.data.security.LocalSecurityStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Coordinates safe, idempotent, resumable migration from local Guest Mode (`local_guest`)
 * to a signed-in Google account (`uid`).
 *
 * Guarantees:
 * - Never overwrites cloud or guest data silently when cloud data already exists.
 * - Preserves original record IDs and timestamps (`createdAtMs`) to prevent duplicates.
 * - Keeps private journal entries strictly on-device (`localOnly = true`) unless explicitly consented.
 * - Verifies cloud writes with a server read-back before clearing any guest staging data.
 */
class EmberMigrationEngine(
    private val db: EmberLocalStore,
    private val cloudGateway: EmberCloudGateway,
    private val cipher: FieldCipher,
    private val localSecurityStore: LocalSecurityStore,
    private val sessionStore: AppSessionStore
) {
    private val _uiState = MutableStateFlow(MigrationUiState())
    val uiState: StateFlow<MigrationUiState> = _uiState.asStateFlow()

    suspend fun hasUnmigratedGuestData(): Boolean {
        val guestProfile = db.profileDao().getProfile(GUEST_OWNER_KEY) ?: return false
        val summary = buildGuestSummary(guestProfile)
        return summary.hasAnyMeaningfulData
    }

    suspend fun getResumableMigration(targetUid: String): MigrationStateEntity? {
        val existing = db.migrationStateDao().getByTargetUid(targetUid) ?: return null
        return if (existing.phase in listOf(
                MigrationPhase.UPLOADING.name,
                MigrationPhase.VERIFYING.name,
                MigrationPhase.FINALIZING.name,
                MigrationPhase.FAILED.name
            )
        ) {
            existing
        } else null
    }

    suspend fun beginInspection(targetUid: String, targetEmail: String) {
        _uiState.value = MigrationUiState(
            phase = MigrationPhase.DETECTING,
            targetUid = targetUid,
            targetEmail = targetEmail,
            statusLabel = "Checking existing cloud data..."
        )
        try {
            val guestProfile = db.profileDao().getProfile(GUEST_OWNER_KEY)
            val guestSummary = buildGuestSummary(guestProfile)
            val resumable = getResumableMigration(targetUid)

            val cloudSnapshot = cloudGateway.fetchCloudSnapshot(targetUid, fromServer = false)
            val cloudSummary = cloudSnapshot.toSummary()
            val cloudHasData = cloudSnapshot.hasMeaningfulData

            val defaultStrategy = when {
                resumable != null -> runCatching { MergeStrategy.valueOf(resumable.mergeStrategy) }
                    .getOrDefault(if (cloudHasData) MergeStrategy.MERGE_COMBINE else MergeStrategy.UPLOAD_GUEST)
                cloudHasData -> MergeStrategy.MERGE_COMBINE
                else -> MergeStrategy.UPLOAD_GUEST
            }

            _uiState.value = MigrationUiState(
                phase = if (resumable?.phase == MigrationPhase.FAILED.name) {
                    MigrationPhase.FAILED
                } else {
                    MigrationPhase.AWAITING_DECISION
                },
                targetUid = targetUid,
                targetEmail = targetEmail,
                guestSummary = guestSummary,
                cloudSummary = cloudSummary,
                cloudHasExistingData = cloudHasData,
                selectedStrategy = defaultStrategy,
                includePrivateJournal = resumable?.includePrivateJournal ?: false,
                totalItems = resumable?.totalItems ?: 0,
                completedItems = resumable?.completedItems ?: 0,
                statusLabel = if (resumable != null) {
                    "A previous migration was interrupted. Ready to resume safely."
                } else if (cloudHasData) {
                    "Existing WILLGUARD cloud data found on this Google account."
                } else {
                    "Ready to back up your guest progress to your Google account."
                },
                errorMessage = resumable?.errorMessage
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val guestProfile = db.profileDao().getProfile(GUEST_OWNER_KEY)
            val guestSummary = buildGuestSummary(guestProfile)
            _uiState.value = MigrationUiState(
                phase = MigrationPhase.FAILED,
                targetUid = targetUid,
                targetEmail = targetEmail,
                guestSummary = guestSummary,
                selectedStrategy = MergeStrategy.UPLOAD_GUEST,
                statusLabel = "Could not inspect Google account",
                errorMessage = e.localizedMessage ?: "Network unavailable. Your guest data remains safe on this device."
            )
        }
    }

    fun updateSelection(strategy: MergeStrategy? = null, includePrivateJournal: Boolean? = null) {
        _uiState.update { current ->
            current.copy(
                selectedStrategy = strategy ?: current.selectedStrategy,
                includePrivateJournal = includePrivateJournal ?: current.includePrivateJournal
            )
        }
    }

    fun dismiss() {
        _uiState.value = MigrationUiState()
    }

    suspend fun executeMigration(
        targetUid: String,
        strategy: MergeStrategy,
        includePrivateJournal: Boolean
    ): Result<Unit> {
        require(targetUid.isNotBlank()) { "Target user ID required" }
        val migrationDao = db.migrationStateDao()
        val previousCheckpoint = migrationDao.getByTargetUid(targetUid)
        val alreadyUploadedKeys = if (
            previousCheckpoint != null &&
            previousCheckpoint.mergeStrategy == strategy.name &&
            previousCheckpoint.includePrivateJournal == includePrivateJournal
        ) {
            LocalJsonListCodec.decode(previousCheckpoint.uploadedIdsJson).toMutableSet()
        } else {
            mutableSetOf()
        }

        return try {
            _uiState.update {
                it.copy(
                    phase = MigrationPhase.UPLOADING,
                    selectedStrategy = strategy,
                    includePrivateJournal = includePrivateJournal,
                    errorMessage = null,
                    statusLabel = "Preparing guest records..."
                )
            }

            val guestProfileEntity = db.profileDao().getProfile(GUEST_OWNER_KEY)
                ?: return Result.failure(IllegalStateException("No guest profile found to migrate."))
            val guestProfile = guestProfileEntity.toDomain()
            val guestHabits = db.habitDayDao().getAllForOwner(GUEST_OWNER_KEY)
            val guestRuns = db.streakRunDao().getAllForOwner(GUEST_OWNER_KEY)
            val guestJournals = db.journalDao().getAllForOwner(GUEST_OWNER_KEY)
            val guestSessions = db.supportSessionDao().getAllForOwner(GUEST_OWNER_KEY)
            val guestChallenges = db.challengeDao().getAllForOwner(GUEST_OWNER_KEY)

            val cloudSnapshot = cloudGateway.fetchCloudSnapshot(targetUid, fromServer = true)

            val plan = buildMigrationPlan(
                targetUid = targetUid,
                strategy = strategy,
                includePrivateJournal = includePrivateJournal,
                guestProfileEntity = guestProfileEntity,
                guestProfile = guestProfile,
                guestHabits = guestHabits,
                guestRuns = guestRuns,
                guestJournals = guestJournals,
                guestSessions = guestSessions,
                guestChallenges = guestChallenges,
                cloud = cloudSnapshot
            )

            val totalSteps = 1 + plan.habitsToUpload.size +
                plan.runsToUpload.size +
                plan.journalsToUpload.size +
                plan.sessionsToUpload.size +
                plan.challengesToUpload.size +
                plan.cloudJournalsToDelete.size

            var completed = alreadyUploadedKeys.size.coerceAtMost(totalSteps)

            suspend fun persistCheckpoint(phase: MigrationPhase, error: String? = null) {
                migrationDao.upsert(
                    MigrationStateEntity(
                        targetUid = targetUid,
                        sourceGuestKey = GUEST_OWNER_KEY,
                        mergeStrategy = strategy.name,
                        includePrivateJournal = includePrivateJournal,
                        phase = phase.name,
                        totalItems = totalSteps,
                        completedItems = completed,
                        uploadedIdsJson = LocalJsonListCodec.encode(alreadyUploadedKeys.toList()),
                        verified = phase == MigrationPhase.COMPLETED,
                        errorMessage = error,
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
                _uiState.update {
                    it.copy(
                        phase = phase,
                        totalItems = totalSteps,
                        completedItems = completed,
                        errorMessage = error
                    )
                }
            }

            persistCheckpoint(MigrationPhase.UPLOADING)

            suspend fun runUploadStep(stepKey: String, label: String, action: suspend () -> Unit) {
                if (stepKey in alreadyUploadedKeys) {
                    return
                }
                _uiState.update { it.copy(statusLabel = label) }
                action()
                alreadyUploadedKeys.add(stepKey)
                completed = alreadyUploadedKeys.size.coerceAtMost(totalSteps)
                persistCheckpoint(MigrationPhase.UPLOADING)
            }

            if (plan.uploadProfile) {
                runUploadStep("profile:$targetUid", "Syncing profile & streak...") {
                    cloudGateway.upsertProfile(
                        uid = targetUid,
                        profile = plan.finalProfile,
                        createdAtMs = plan.finalProfileCreatedAtMs
                    )
                }
            } else {
                alreadyUploadedKeys.add("profile:$targetUid")
                completed = alreadyUploadedKeys.size.coerceAtMost(totalSteps)
            }

            for ((day, createdAtMs) in plan.habitsToUpload) {
                runUploadStep("habit:${day.dateKey}", "Syncing habit check-ins...") {
                    cloudGateway.upsertHabitDay(targetUid, day, createdAtMs)
                }
            }

            for ((run, createdAtMs) in plan.runsToUpload) {
                runUploadStep("run:${run.id}", "Syncing streak history...") {
                    cloudGateway.upsertStreakRun(targetUid, run, createdAtMs)
                }
            }

            for ((entry, createdAtMs) in plan.journalsToUpload) {
                runUploadStep("journal:${entry.id}", "Syncing consented journal entries...") {
                    cloudGateway.upsertJournalEntry(targetUid, entry, createdAtMs)
                }
            }

            for ((session, createdAtMs) in plan.sessionsToUpload) {
                runUploadStep("session:${session.id}", "Syncing support sessions...") {
                    cloudGateway.upsertSupportSession(targetUid, session, createdAtMs)
                }
            }

            for ((challenge, createdAtMs) in plan.challengesToUpload) {
                runUploadStep("challenge:${challenge.id}", "Syncing challenges...") {
                    cloudGateway.upsertChallenge(targetUid, challenge, createdAtMs)
                }
            }

            for (entryId in plan.cloudJournalsToDelete) {
                runUploadStep("delete_journal:$entryId", "Updating cloud records...") {
                    cloudGateway.deleteJournalEntry(targetUid, entryId)
                }
            }

            // Step 10: Mandatory read-back verification from Firestore BEFORE touching guest data
            _uiState.update {
                it.copy(
                    phase = MigrationPhase.VERIFYING,
                    statusLabel = "Verifying cloud synchronization..."
                )
            }
            persistCheckpoint(MigrationPhase.VERIFYING)

            val verifiedCloud = cloudGateway.fetchCloudSnapshot(targetUid, fromServer = true)
            verifyCloudWrite(plan, verifiedCloud)

            // Only now is cloud persistence verified — commit target local state in Room & retire guest staging
            _uiState.update {
                it.copy(
                    phase = MigrationPhase.FINALIZING,
                    statusLabel = "Finalizing local storage..."
                )
            }
            persistCheckpoint(MigrationPhase.FINALIZING)

            finalizeLocalStorageAfterVerification(
                targetUid = targetUid,
                includePrivateJournal = includePrivateJournal,
                strategy = strategy,
                plan = plan,
                verifiedCloud = verifiedCloud
            )

            // Migrate device-local PBKDF2 PIN from guest owner to target UID if present, keeping PIN local
            localSecurityStore.migratePinIfTargetEmpty(GUEST_OWNER_KEY, targetUid)
            localSecurityStore.clearPin(GUEST_OWNER_KEY)

            // Clear guest staging ONLY after verification & target Room commit succeeded
            clearGuestStagingTables()
            sessionStore.setGuestMode(false)
            migrationDao.deleteByTargetUid(targetUid)

            _uiState.update {
                it.copy(
                    phase = MigrationPhase.COMPLETED,
                    completedItems = totalSteps,
                    totalItems = totalSteps,
                    statusLabel = "Account linked and verified.",
                    errorMessage = null
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Migration interrupted. Your guest data is safely preserved on this device."
            migrationDao.upsert(
                MigrationStateEntity(
                    targetUid = targetUid,
                    sourceGuestKey = GUEST_OWNER_KEY,
                    mergeStrategy = strategy.name,
                    includePrivateJournal = includePrivateJournal,
                    phase = MigrationPhase.FAILED.name,
                    totalItems = _uiState.value.totalItems,
                    completedItems = alreadyUploadedKeys.size,
                    uploadedIdsJson = LocalJsonListCodec.encode(alreadyUploadedKeys.toList()),
                    verified = false,
                    errorMessage = msg,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            _uiState.update {
                it.copy(
                    phase = MigrationPhase.FAILED,
                    errorMessage = msg,
                    statusLabel = "Migration paused — guest data preserved"
                )
            }
            Result.failure(e)
        }
    }

    /**
     * Allows a signed-in user to keep their guest data completely separate/discarded in favor of
     * keeping only cloud data, or abandon a pending migration cleanly.
     */
    suspend fun discardGuestDataAndKeepCloud(targetUid: String): Result<Unit> {
        return executeMigration(
            targetUid = targetUid,
            strategy = MergeStrategy.KEEP_CLOUD_ONLY,
            includePrivateJournal = false
        )
    }

    private fun buildMigrationPlan(
        targetUid: String,
        strategy: MergeStrategy,
        includePrivateJournal: Boolean,
        guestProfileEntity: LocalProfileEntity,
        guestProfile: UserProfile,
        guestHabits: List<LocalHabitDayEntity>,
        guestRuns: List<LocalStreakRunEntity>,
        guestJournals: List<LocalJournalEntryEntity>,
        guestSessions: List<LocalSupportSessionEntity>,
        guestChallenges: List<LocalChallengeEntity>,
        cloud: CloudAccountSnapshot
    ): MigrationPlan {
        val nowMs = System.currentTimeMillis()
        val cloudProfile = cloud.profile

        return when (strategy) {
            MergeStrategy.KEEP_CLOUD_ONLY -> {
                val baseCloud = cloudProfile ?: UserProfile(userId = targetUid, onboardingCompleted = true)
                MigrationPlan(
                    uploadProfile = cloudProfile == null,
                    finalProfile = baseCloud.copy(userId = targetUid),
                    finalProfileCreatedAtMs = baseCloud.createdAt.toEpochMs(nowMs),
                    habitsToUpload = emptyList(),
                    runsToUpload = emptyList(),
                    journalsToUpload = emptyList(),
                    sessionsToUpload = emptyList(),
                    challengesToUpload = emptyList(),
                    cloudJournalsToDelete = emptyList(),
                    localOnlyJournalsToKeep = emptyList()
                )
            }

            MergeStrategy.UPLOAD_GUEST, MergeStrategy.REPLACE_CLOUD_WITH_GUEST -> {
                val mergedConsent = includePrivateJournal
                val targetProfile = guestProfile.copy(
                    userId = targetUid,
                    id = targetUid
                )
                val decryptedJournals = guestJournals.map { it to it.toDomain(cipher).copy(userId = targetUid) }
                val journalsForCloud = if (includePrivateJournal) {
                    decryptedJournals.map { (entity, domain) -> domain to entity.createdAtMs }
                } else emptyList()
                val cloudJournalIds = cloud.journalEntries.mapTo(HashSet()) { it.id }
                val localOnlyJournals = if (!includePrivateJournal) {
                    avoidLocalOnlyJournalCollisions(
                        guestJournals = decryptedJournals.map { it.first },
                        cloudJournalIds = cloudJournalIds,
                        targetUid = targetUid
                    )
                } else emptyList()

                val staleCloudJournalsToDelete = if (
                    strategy == MergeStrategy.REPLACE_CLOUD_WITH_GUEST && includePrivateJournal
                ) {
                    val guestIds = guestJournals.mapTo(HashSet()) { it.id }
                    cloud.journalEntries.filter { it.id !in guestIds }.map { it.id }
                } else emptyList()

                MigrationPlan(
                    uploadProfile = true,
                    finalProfile = targetProfile,
                    finalProfileCreatedAtMs = guestProfileEntity.createdAtMs,
                    habitsToUpload = guestHabits.map { it.toDomain().copy(userId = targetUid) to it.createdAtMs },
                    runsToUpload = guestRuns.map { it.toDomain(cipher).copy(userId = targetUid) to it.createdAtMs },
                    journalsToUpload = journalsForCloud,
                    sessionsToUpload = guestSessions.map { it.toDomain(cipher).copy(userId = targetUid) to it.createdAtMs },
                    challengesToUpload = guestChallenges.map { it.toDomain().copy(userId = targetUid) to it.createdAtMs },
                    cloudJournalsToDelete = staleCloudJournalsToDelete,
                    localOnlyJournalsToKeep = localOnlyJournals,
                    finalJournalSyncConsent = mergedConsent
                )
            }

            MergeStrategy.MERGE_COMBINE -> {
                val mergedProfile = mergeProfiles(targetUid, guestProfile, cloudProfile)
                val profileCreatedMs = minPositive(
                    guestProfileEntity.createdAtMs,
                    cloudProfile?.createdAt.toEpochMs(guestProfileEntity.createdAtMs)
                )

                val cloudHabitsByKey = cloud.habitDays.associateBy { it.dateKey }
                val mergedHabits = guestHabits.map { guestEntity ->
                    val g = guestEntity.toDomain()
                    val c = cloudHabitsByKey[g.dateKey]
                    val merged = if (c == null) {
                        g.copy(userId = targetUid)
                    } else {
                        HabitDay(
                            id = g.dateKey,
                            userId = targetUid,
                            dateKey = g.dateKey,
                            exerciseDone = g.exerciseDone || c.exerciseDone,
                            learningDone = g.learningDone || c.learningDone,
                            mindfulnessDone = g.mindfulnessDone || c.mindfulnessDone,
                            exerciseMinutes = maxOf(g.exerciseMinutes, c.exerciseMinutes),
                            learningMinutes = maxOf(g.learningMinutes, c.learningMinutes),
                            mindfulnessMinutes = maxOf(g.mindfulnessMinutes, c.mindfulnessMinutes),
                            trackedClean = g.trackedClean && c.trackedClean
                        )
                    }
                    val createdMs = minPositive(guestEntity.createdAtMs, c?.createdAt.toEpochMs(guestEntity.createdAtMs))
                    merged to createdMs
                }

                val cloudRunIds = cloud.streakRuns.mapTo(HashSet()) { it.id }
                val runsToUpload = guestRuns
                    .filter { it.id !in cloudRunIds }
                    .map { it.toDomain(cipher).copy(userId = targetUid) to it.createdAtMs }

                val cloudSessionIds = cloud.supportSessions.mapTo(HashSet()) { it.id }
                val sessionsToUpload = guestSessions
                    .filter { it.id !in cloudSessionIds }
                    .map { it.toDomain(cipher).copy(userId = targetUid) to it.createdAtMs }

                val cloudChallengesById = cloud.challenges.associateBy { it.id }
                val challengesToUpload = guestChallenges.mapNotNull { guestEntity ->
                    val g = guestEntity.toDomain()
                    val c = cloudChallengesById[g.id]
                    if (c != null && c.statusEnum == ChallengeStatus.COMPLETED) {
                        null
                    } else if (c != null && c.completedDays >= g.completedDays) {
                        null
                    } else {
                        g.copy(userId = targetUid) to guestEntity.createdAtMs
                    }
                }

                val cloudJournalIds = cloud.journalEntries.mapTo(HashSet()) { it.id }
                val journalsToUpload = if (includePrivateJournal) {
                    guestJournals
                        .filter { it.id !in cloudJournalIds }
                        .map { it.toDomain(cipher).copy(userId = targetUid) to it.createdAtMs }
                } else emptyList()

                val localOnlyJournals = if (!includePrivateJournal) {
                    avoidLocalOnlyJournalCollisions(
                        guestJournals = guestJournals,
                        cloudJournalIds = cloudJournalIds,
                        targetUid = targetUid
                    )
                } else emptyList()

                val consent = includePrivateJournal || cloud.journalEntries.isNotEmpty()

                MigrationPlan(
                    uploadProfile = true,
                    finalProfile = mergedProfile,
                    finalProfileCreatedAtMs = profileCreatedMs,
                    habitsToUpload = mergedHabits,
                    runsToUpload = runsToUpload,
                    journalsToUpload = journalsToUpload,
                    sessionsToUpload = sessionsToUpload,
                    challengesToUpload = challengesToUpload,
                    cloudJournalsToDelete = emptyList(),
                    localOnlyJournalsToKeep = localOnlyJournals,
                    finalJournalSyncConsent = consent
                )
            }
        }
    }

    private fun mergeProfiles(
        targetUid: String,
        guest: UserProfile,
        cloud: UserProfile?
    ): UserProfile {
        if (cloud == null) return guest.copy(userId = targetUid, id = targetUid)
        val mergedStreakStart = when {
            guest.streakStartedAtMs > 0L && cloud.streakStartedAtMs > 0L ->
                minOf(guest.streakStartedAtMs, cloud.streakStartedAtMs)
            guest.streakStartedAtMs > 0L -> guest.streakStartedAtMs
            else -> cloud.streakStartedAtMs
        }
        val mergedMode = if (guest.protectModeEnum.ordinal >= cloud.protectModeEnum.ordinal) {
            guest.protectModeEnum.name
        } else {
            cloud.protectModeEnum.name
        }
        return UserProfile(
            id = targetUid,
            userId = targetUid,
            displayName = guest.displayName.ifBlank { cloud.displayName }.take(80),
            streakStartedAtMs = mergedStreakStart,
            bestStreakSeconds = maxOf(guest.bestStreakSeconds, cloud.bestStreakSeconds),
            previousStreakSeconds = maxOf(guest.previousStreakSeconds, cloud.previousStreakSeconds),
            protectMode = mergedMode,
            inAppSettingsLock = guest.inAppSettingsLock || cloud.inAppSettingsLock,
            biometricLockEnabled = guest.biometricLockEnabled || cloud.biometricLockEnabled,
            websiteProtectionStatus = if (guest.websiteProtectionStatus != cloud.websiteProtectionStatus &&
                guest.websiteProtectionStatus == com.example.data.model.WebsiteProtectionStatus.SYSTEM_DNS_READY.name
            ) guest.websiteProtectionStatus else cloud.websiteProtectionStatus,
            onboardingCompleted = guest.onboardingCompleted || cloud.onboardingCompleted,
            reducedMotion = guest.reducedMotion || cloud.reducedMotion,
            completedLessonIds = (cloud.completedLessonIds + guest.completedLessonIds)
                .filter { it in EmberCatalog.lessonIdSet }.distinct().take(40),
            completedMeditationIds = (cloud.completedMeditationIds + guest.completedMeditationIds)
                .filter { it in EmberCatalog.meditationIdSet }.distinct().take(40),
            unlockedAchievementIds = (cloud.unlockedAchievementIds + guest.unlockedAchievementIds)
                .filter { it in EmberCatalog.achievementIdSet }.distinct().take(60)
        )
    }

    private fun verifyCloudWrite(plan: MigrationPlan, verifiedCloud: CloudAccountSnapshot) {
        if (plan.uploadProfile) {
            check(verifiedCloud.profile != null) {
                "Cloud verification failed: profile was not readable back from Firestore."
            }
        }
        plan.habitsToUpload.forEach { (day, _) ->
            check(verifiedCloud.containsRecord(SyncEntityType.HABIT_DAY, day.dateKey)) {
                "Cloud verification failed for habit day ${day.dateKey}."
            }
        }
        plan.runsToUpload.forEach { (run, _) ->
            check(verifiedCloud.containsRecord(SyncEntityType.STREAK_RUN, run.id)) {
                "Cloud verification failed for streak run ${run.id}."
            }
        }
        plan.journalsToUpload.forEach { (entry, _) ->
            check(verifiedCloud.containsRecord(SyncEntityType.JOURNAL_ENTRY, entry.id)) {
                "Cloud verification failed for journal entry ${entry.id}."
            }
        }
        plan.sessionsToUpload.forEach { (session, _) ->
            check(verifiedCloud.containsRecord(SyncEntityType.SUPPORT_SESSION, session.id)) {
                "Cloud verification failed for support session ${session.id}."
            }
        }
        plan.challengesToUpload.forEach { (challenge, _) ->
            check(verifiedCloud.containsRecord(SyncEntityType.CHALLENGE, challenge.id)) {
                "Cloud verification failed for challenge ${challenge.id}."
            }
        }
        plan.cloudJournalsToDelete.forEach { deletedId ->
            check(!verifiedCloud.containsRecord(SyncEntityType.JOURNAL_ENTRY, deletedId)) {
                "Cloud verification failed: stale journal $deletedId still exists."
            }
        }
    }

    private suspend fun finalizeLocalStorageAfterVerification(
        targetUid: String,
        includePrivateJournal: Boolean,
        strategy: MergeStrategy,
        plan: MigrationPlan,
        verifiedCloud: CloudAccountSnapshot
    ) {
        val nowMs = System.currentTimeMillis()
        val resolvedProfile = verifiedCloud.profile ?: plan.finalProfile
        val consent = when (strategy) {
            MergeStrategy.KEEP_CLOUD_ONLY -> verifiedCloud.journalEntries.isNotEmpty()
            else -> plan.finalJournalSyncConsent
        }

        db.profileDao().upsert(
            resolvedProfile.toLocalEntity(
                ownerKey = targetUid,
                isGuest = false,
                cloudJournalSyncConsent = consent,
                syncStatus = LocalSyncStatus.SYNCED,
                lastSyncedAtMs = nowMs,
                nowMs = nowMs
            )
        )

        db.habitDayDao().upsertAll(
            verifiedCloud.habitDays.map {
                it.toLocalEntity(targetUid, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            }
        )
        db.streakRunDao().upsertAll(
            verifiedCloud.streakRuns.map {
                it.toLocalEntity(targetUid, cipher, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            }
        )
        db.journalDao().deleteAllSyncedNonLocalOnly(targetUid)
        db.journalDao().upsertAll(
            verifiedCloud.journalEntries.map {
                it.toLocalEntity(targetUid, cipher, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            }
        )
        if (!includePrivateJournal && plan.localOnlyJournalsToKeep.isNotEmpty()) {
            db.journalDao().upsertAll(plan.localOnlyJournalsToKeep)
        }
        db.supportSessionDao().upsertAll(
            verifiedCloud.supportSessions.map {
                it.toLocalEntity(targetUid, cipher, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            }
        )
        db.challengeDao().deleteAllSyncedNonLocalOnly(targetUid)
        db.challengeDao().upsertAll(
            verifiedCloud.challenges.map {
                it.toLocalEntity(targetUid, LocalSyncStatus.SYNCED, localOnly = false, nowMs = nowMs)
            }
        )
        db.pendingSyncOpDao().deleteAllForOwner(targetUid)
    }

    private suspend fun clearGuestStagingTables() {
        db.profileDao().deleteByOwner(GUEST_OWNER_KEY)
        db.habitDayDao().deleteAllForOwner(GUEST_OWNER_KEY)
        db.streakRunDao().deleteAllForOwner(GUEST_OWNER_KEY)
        db.journalDao().deleteAllForOwner(GUEST_OWNER_KEY)
        db.supportSessionDao().deleteAllForOwner(GUEST_OWNER_KEY)
        db.challengeDao().deleteAllForOwner(GUEST_OWNER_KEY)
        db.pendingSyncOpDao().deleteAllForOwner(GUEST_OWNER_KEY)
    }

    private suspend fun buildGuestSummary(profileEntity: LocalProfileEntity?): AccountDataSummary {
        val domain = profileEntity?.toDomain()
        val habits = db.habitDayDao().getAllForOwner(GUEST_OWNER_KEY)
        val runs = db.streakRunDao().getAllForOwner(GUEST_OWNER_KEY)
        val journals = db.journalDao().getAllForOwner(GUEST_OWNER_KEY)
        val sessions = db.supportSessionDao().getAllForOwner(GUEST_OWNER_KEY)
        val challenges = db.challengeDao().getAllForOwner(GUEST_OWNER_KEY)

        return AccountDataSummary(
            hasProfile = profileEntity != null,
            streakActive = (domain?.streakStartedAtMs ?: 0L) > 0L,
            bestStreakSeconds = domain?.bestStreakSeconds ?: 0L,
            habitDaysCount = habits.size,
            streakRunsCount = runs.size,
            journalCount = journals.size,
            supportSessionsCount = sessions.size,
            challengesCount = challenges.size,
            lessonsCount = domain?.completedLessonIds?.size ?: 0,
            meditationsCount = domain?.completedMeditationIds?.size ?: 0,
            achievementsCount = domain?.unlockedAchievementIds?.size ?: 0
        )
    }

    private fun minPositive(a: Long, b: Long): Long = when {
        a > 0L && b > 0L -> minOf(a, b)
        a > 0L -> a
        else -> b
    }

    private data class MigrationPlan(
        val uploadProfile: Boolean,
        val finalProfile: UserProfile,
        val finalProfileCreatedAtMs: Long,
        val habitsToUpload: List<Pair<HabitDay, Long>>,
        val runsToUpload: List<Pair<StreakRun, Long>>,
        val journalsToUpload: List<Pair<JournalEntry, Long>>,
        val sessionsToUpload: List<Pair<SupportSession, Long>>,
        val challengesToUpload: List<Pair<Challenge, Long>>,
        val cloudJournalsToDelete: List<String>,
        val localOnlyJournalsToKeep: List<LocalJournalEntryEntity>,
        val finalJournalSyncConsent: Boolean = false
    )

    companion object {
        internal fun avoidLocalOnlyJournalCollisions(
            guestJournals: List<LocalJournalEntryEntity>,
            cloudJournalIds: Set<String>,
            targetUid: String
        ): List<LocalJournalEntryEntity> {
            val reserved = HashSet<String>(cloudJournalIds)
            return guestJournals.map { entity ->
                var resolvedId = entity.id
                if (resolvedId in reserved) {
                    var suffix = 1
                    var candidate = "${entity.id}_local"
                    while (candidate in reserved) {
                        suffix += 1
                        candidate = "${entity.id}_local_$suffix"
                    }
                    resolvedId = candidate
                }
                reserved.add(resolvedId)
                entity.copy(
                    id = resolvedId,
                    ownerKey = targetUid,
                    syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
                    localOnly = true
                )
            }
        }
    }
}
