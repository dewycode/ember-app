package com.example.data.firebase

import com.example.data.local.SyncEntityType
import com.example.data.model.AccountDataSummary
import com.example.data.model.Challenge
import com.example.data.model.ChallengeStatus
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.JournalEntry
import com.example.data.model.ProtectMode
import com.example.data.model.StreakRun
import com.example.data.model.SupportSession
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

data class CloudAccountSnapshot(
    val profile: UserProfile? = null,
    val habitDays: List<HabitDay> = emptyList(),
    val streakRuns: List<StreakRun> = emptyList(),
    val journalEntries: List<JournalEntry> = emptyList(),
    val supportSessions: List<SupportSession> = emptyList(),
    val challenges: List<Challenge> = emptyList()
) {
    val hasMeaningfulData: Boolean
        get() {
            val p = profile ?: return habitDays.isNotEmpty() ||
                streakRuns.isNotEmpty() ||
                journalEntries.isNotEmpty() ||
                supportSessions.isNotEmpty() ||
                challenges.isNotEmpty()
            return p.onboardingCompleted ||
                p.streakStartedAtMs > 0L ||
                p.bestStreakSeconds > 0L ||
                p.completedLessonIds.isNotEmpty() ||
                p.completedMeditationIds.isNotEmpty() ||
                p.unlockedAchievementIds.isNotEmpty() ||
                habitDays.isNotEmpty() ||
                streakRuns.isNotEmpty() ||
                journalEntries.isNotEmpty() ||
                supportSessions.isNotEmpty() ||
                challenges.isNotEmpty()
        }

    fun toSummary(): AccountDataSummary {
        val p = profile
        return AccountDataSummary(
            hasProfile = p != null,
            streakActive = (p?.streakStartedAtMs ?: 0L) > 0L,
            bestStreakSeconds = p?.bestStreakSeconds ?: 0L,
            habitDaysCount = habitDays.size,
            streakRunsCount = streakRuns.size,
            journalCount = journalEntries.size,
            supportSessionsCount = supportSessions.size,
            challengesCount = challenges.size,
            lessonsCount = p?.completedLessonIds?.size ?: 0,
            meditationsCount = p?.completedMeditationIds?.size ?: 0,
            achievementsCount = p?.unlockedAchievementIds?.size ?: 0
        )
    }

    fun containsRecord(entityType: SyncEntityType, entityId: String): Boolean {
        return when (entityType) {
            SyncEntityType.PROFILE -> profile != null
            SyncEntityType.HABIT_DAY -> habitDays.any { it.dateKey == entityId || it.id == entityId }
            SyncEntityType.STREAK_RUN -> streakRuns.any { it.id == entityId }
            SyncEntityType.JOURNAL_ENTRY -> journalEntries.any { it.id == entityId }
            SyncEntityType.SUPPORT_SESSION -> supportSessions.any { it.id == entityId }
            SyncEntityType.CHALLENGE -> challenges.any { it.id == entityId }
        }
    }
}

data class RemoteSnapshotBatch<T>(
    val items: List<T>,
    val hasPendingWrites: Boolean,
    val isFromCache: Boolean
)

interface EmberCloudGateway {
    fun currentUserId(): String?
    fun observeProfile(uid: String): Flow<RemoteSnapshotBatch<UserProfile>>
    fun observeHabitDays(uid: String): Flow<RemoteSnapshotBatch<HabitDay>>
    fun observeStreakRuns(uid: String): Flow<RemoteSnapshotBatch<StreakRun>>
    fun observeJournalEntries(uid: String): Flow<RemoteSnapshotBatch<JournalEntry>>
    fun observeSupportSessions(uid: String): Flow<RemoteSnapshotBatch<SupportSession>>
    fun observeChallenges(uid: String): Flow<RemoteSnapshotBatch<Challenge>>

    suspend fun fetchCloudSnapshot(uid: String, fromServer: Boolean = false): CloudAccountSnapshot
    suspend fun ensureProfileCleanAndCheckLegacyPin(uid: String, defaultDisplayName: String): Boolean
    suspend fun upsertProfile(uid: String, profile: UserProfile, createdAtMs: Long)
    suspend fun upsertHabitDay(uid: String, day: HabitDay, createdAtMs: Long)
    suspend fun upsertStreakRun(uid: String, run: StreakRun, createdAtMs: Long)
    suspend fun upsertJournalEntry(uid: String, entry: JournalEntry, createdAtMs: Long)
    suspend fun deleteJournalEntry(uid: String, entryId: String)
    suspend fun upsertSupportSession(uid: String, session: SupportSession, createdAtMs: Long)
    suspend fun upsertChallenge(uid: String, challenge: Challenge, createdAtMs: Long)
    suspend fun deleteAllCloudUserData(uid: String)
}

class FirestoreCloudGateway(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : EmberCloudGateway {

    override fun currentUserId(): String? = auth.currentUser?.uid

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private fun safeCreatedAt(createdAtMs: Long): Timestamp? {
        if (createdAtMs <= 0L) return null
        val boundedMs = minOf(createdAtMs, System.currentTimeMillis() - 1_000L).coerceAtLeast(1_000L)
        return Timestamp(Date(boundedMs))
    }

    override fun observeProfile(uid: String): Flow<RemoteSnapshotBatch<UserProfile>> {
        val docRef = userDoc(uid)
        return docRef.snapshots()
            .map { snapshot ->
                val profile = if (snapshot.exists()) {
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
                RemoteSnapshotBatch(
                    items = listOfNotNull(profile),
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                logStreamError(error, OperationType.GET, docRef.path, uid)
                throw error
            }
    }

    override fun observeHabitDays(uid: String): Flow<RemoteSnapshotBatch<HabitDay>> {
        val colRef = userDoc(uid).collection("habit_days")
        val query = colRef
            .orderBy("dateKey", Query.Direction.DESCENDING)
            .limit(EmberRepository.HABIT_DAYS_LIMIT)
        return query.snapshots()
            .map { snapshot ->
                RemoteSnapshotBatch(
                    items = snapshot.toObjects(HabitDay::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                logStreamError(error, OperationType.LIST, colRef.path, uid)
                throw error
            }
    }

    override fun observeStreakRuns(uid: String): Flow<RemoteSnapshotBatch<StreakRun>> {
        val colRef = userDoc(uid).collection("streak_runs")
        val query = colRef
            .orderBy("endedAtMs", Query.Direction.DESCENDING)
            .limit(EmberRepository.STREAK_RUNS_LIMIT)
        return query.snapshots()
            .map { snapshot ->
                RemoteSnapshotBatch(
                    items = snapshot.toObjects(StreakRun::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                logStreamError(error, OperationType.LIST, colRef.path, uid)
                throw error
            }
    }

    override fun observeJournalEntries(uid: String): Flow<RemoteSnapshotBatch<JournalEntry>> {
        val colRef = userDoc(uid).collection("journal_entries")
        return colRef.snapshots()
            .map { snapshot ->
                RemoteSnapshotBatch(
                    items = snapshot.toObjects(JournalEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                logStreamError(error, OperationType.LIST, colRef.path, uid)
                throw error
            }
    }

    override fun observeSupportSessions(uid: String): Flow<RemoteSnapshotBatch<SupportSession>> {
        val colRef = userDoc(uid).collection("support_sessions")
        return colRef.snapshots()
            .map { snapshot ->
                RemoteSnapshotBatch(
                    items = snapshot.toObjects(SupportSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                logStreamError(error, OperationType.LIST, colRef.path, uid)
                throw error
            }
    }

    override fun observeChallenges(uid: String): Flow<RemoteSnapshotBatch<Challenge>> {
        val colRef = userDoc(uid).collection("challenges")
        return colRef.snapshots()
            .map { snapshot ->
                RemoteSnapshotBatch(
                    items = snapshot.toObjects(Challenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
                    hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                    isFromCache = snapshot.metadata.isFromCache
                )
            }
            .catch { error ->
                logStreamError(error, OperationType.LIST, colRef.path, uid)
                throw error
            }
    }

    override suspend fun fetchCloudSnapshot(uid: String, fromServer: Boolean): CloudAccountSnapshot {
        val source = if (fromServer) Source.SERVER else Source.DEFAULT
        val docRef = userDoc(uid)
        val profileSnap = docRef.get(source).await()
        val profile = if (profileSnap.exists()) {
            profileSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null

        val habits = docRef.collection("habit_days").get(source).await()
            .toObjects(HabitDay::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val runs = docRef.collection("streak_runs").get(source).await()
            .toObjects(StreakRun::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val journals = docRef.collection("journal_entries").get(source).await()
            .toObjects(JournalEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val sessions = docRef.collection("support_sessions").get(source).await()
            .toObjects(SupportSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val challenges = docRef.collection("challenges").get(source).await()
            .toObjects(Challenge::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

        return CloudAccountSnapshot(
            profile = profile,
            habitDays = habits,
            streakRuns = runs,
            journalEntries = journals,
            supportSessions = sessions,
            challenges = challenges
        )
    }

    override suspend fun ensureProfileCleanAndCheckLegacyPin(uid: String, defaultDisplayName: String): Boolean {
        val docRef = userDoc(uid)
        val existing = docRef.get().await()
        if (!existing.exists()) {
            return false
        }
        if (existing.contains("pinHash")) {
            val hadNonBlankLegacyPin = !existing.getString("pinHash").isNullOrBlank()
            docRef.update(
                mapOf(
                    "pinHash" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            return hadNonBlankLegacyPin
        }
        return false
    }

    override suspend fun upsertProfile(uid: String, profile: UserProfile, createdAtMs: Long) {
        val docRef = userDoc(uid)
        val updates = mapOf(
            "displayName" to profile.displayName.take(80),
            "streakStartedAtMs" to profile.streakStartedAtMs.coerceAtLeast(0L),
            "bestStreakSeconds" to profile.bestStreakSeconds.coerceAtLeast(0L),
            "previousStreakSeconds" to profile.previousStreakSeconds.coerceAtLeast(0L),
            "protectMode" to profile.protectModeEnum.name,
            "inAppSettingsLock" to profile.inAppSettingsLock,
            "biometricLockEnabled" to profile.biometricLockEnabled,
            "websiteProtectionStatus" to profile.websiteStatusEnum.name,
            "onboardingCompleted" to profile.onboardingCompleted,
            "reducedMotion" to profile.reducedMotion,
            "completedLessonIds" to profile.completedLessonIds.filter { it in EmberCatalog.lessonIdSet }.distinct().take(40),
            "completedMeditationIds" to profile.completedMeditationIds.filter { it in EmberCatalog.meditationIdSet }.distinct().take(40),
            "unlockedAchievementIds" to profile.unlockedAchievementIds.filter { it in EmberCatalog.achievementIdSet }.distinct().take(60),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.update(updates).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                docRef.set(profile.toCreateMap(uid, createdAtOverride = safeCreatedAt(createdAtMs))).await()
            } else {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
                throw e
            }
        }
    }

    override suspend fun upsertHabitDay(uid: String, day: HabitDay, createdAtMs: Long) {
        val docRef = userDoc(uid).collection("habit_days").document(day.dateKey)
        val updates = mapOf(
            "exerciseDone" to day.exerciseDone,
            "learningDone" to day.learningDone,
            "mindfulnessDone" to day.mindfulnessDone,
            "exerciseMinutes" to day.exerciseMinutes.coerceIn(0L, 600L),
            "learningMinutes" to day.learningMinutes.coerceIn(0L, 600L),
            "mindfulnessMinutes" to day.mindfulnessMinutes.coerceIn(0L, 600L),
            "trackedClean" to day.trackedClean,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.update(updates).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                docRef.set(day.toCreateMap(uid, createdAtOverride = safeCreatedAt(createdAtMs))).await()
            } else {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
                throw e
            }
        }
    }

    override suspend fun upsertStreakRun(uid: String, run: StreakRun, createdAtMs: Long) {
        val docRef = userDoc(uid).collection("streak_runs").document(run.id)
        val snap = docRef.get().await()
        if (snap.exists()) {
            docRef.update(
                mapOf(
                    "reflectionNote" to run.reflectionNote.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(run.toCreateMap(uid, createdAtOverride = safeCreatedAt(createdAtMs))).await()
        }
    }

    override suspend fun upsertJournalEntry(uid: String, entry: JournalEntry, createdAtMs: Long) {
        val docRef = userDoc(uid).collection("journal_entries").document(entry.id)
        val updates = mapOf(
            "section" to entry.sectionEnum.name,
            "title" to entry.title.take(140),
            "body" to entry.body.take(4000),
            "mood" to entry.mood.take(32),
            "taskCompleted" to entry.taskCompleted,
            "scheduledDateKey" to entry.scheduledDateKey.take(16),
            "dueTimeLabel" to entry.dueTimeLabel.take(64),
            "reminderMinutesBefore" to entry.reminderMinutesBefore.coerceIn(0L, 1440L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.update(updates).await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                docRef.set(entry.toCreateMap(uid, createdAtOverride = safeCreatedAt(createdAtMs))).await()
            } else {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
                throw e
            }
        }
    }

    override suspend fun deleteJournalEntry(uid: String, entryId: String) {
        val docRef = userDoc(uid).collection("journal_entries").document(entryId)
        try {
            docRef.delete().await()
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.NOT_FOUND) {
                handleFirestoreError(e, OperationType.DELETE, docRef.path)
                throw e
            }
        }
    }

    override suspend fun upsertSupportSession(uid: String, session: SupportSession, createdAtMs: Long) {
        val docRef = userDoc(uid).collection("support_sessions").document(session.id)
        val snap = docRef.get().await()
        if (snap.exists()) {
            docRef.update(
                mapOf(
                    "outcomeNote" to session.outcomeNote.take(500),
                    "urgeIntensityAfter" to session.urgeIntensityAfter.coerceIn(1L, 10L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(session.toCreateMap(uid, createdAtOverride = safeCreatedAt(createdAtMs))).await()
        }
    }

    override suspend fun upsertChallenge(uid: String, challenge: Challenge, createdAtMs: Long) {
        val docRef = userDoc(uid).collection("challenges").document(challenge.id)
        val snap = docRef.get().await()
        if (snap.exists()) {
            val existingStatus = snap.getString("status")
            if (existingStatus == ChallengeStatus.COMPLETED.name) {
                return
            }
            docRef.update(
                mapOf(
                    "title" to challenge.title.trim().take(120).ifEmpty { "Personal Challenge" },
                    "description" to challenge.description.take(500),
                    "targetDays" to challenge.targetDays.coerceIn(1L, 365L),
                    "completedDays" to challenge.completedDays.coerceIn(0L, challenge.targetDays.coerceIn(1L, 365L)),
                    "status" to challenge.statusEnum.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            docRef.set(challenge.toCreateMap(uid, createdAtOverride = safeCreatedAt(createdAtMs))).await()
        }
    }

    override suspend fun deleteAllCloudUserData(uid: String) {
        val docRef = userDoc(uid)
        val subcollections = listOf(
            "habit_days",
            "streak_runs",
            "journal_entries",
            "support_sessions",
            "challenges"
        )
        for (sub in subcollections) {
            val docs = docRef.collection(sub).get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        }
        docRef.delete().await()
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
