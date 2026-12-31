package com.example.data.backup

import com.example.data.local.toEpochMs
import com.example.data.local.toLocalTimestampOrNull
import com.example.data.model.AccountabilityConfig
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.Challenge
import com.example.data.model.ChallengeStatus
import com.example.data.model.CommitmentConfig
import com.example.data.model.CommitmentStatus
import com.example.data.model.DnsProtectionConfig
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleRecord
import com.example.data.model.DnsRuleType
import com.example.data.model.EmberCatalog
import com.example.data.model.HabitDay
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.model.KeywordMatchMode
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.ProtectMode
import com.example.data.model.ProtectedFeature
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.StreakRun
import com.example.data.model.StudyChapter
import com.example.data.model.StudyCheckpoint
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyMode
import com.example.data.model.StudyPaper
import com.example.data.model.StudyPreferences
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import com.example.data.model.StudySubject
import com.example.data.model.SupportExerciseType
import com.example.data.model.SupportSession
import com.example.data.model.TimeDelayDisableRequest
import com.example.data.model.UserProfile
import com.example.data.model.WebsiteProtectionStatus
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Strict, schema-validated JSON codec for WILLGUARD backup payloads.
 * Uses Android's built-in org.json so zero external serialization dependencies are needed.
 * All records are validated thoroughly into immutable models before any Room transaction starts.
 */
object BackupSerializer {

    private val DATE_KEY_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private const val MAX_RECORDS_PER_TABLE = 20_000

    fun encode(payload: BackupPayload): ByteArray {
        val root = JSONObject()
        root.put("payloadSchema", BackupFormatConstants.CURRENT_APP_BACKUP_VERSION)
        root.put("pinExcluded", payload.pinExcluded)

        if (payload.profile != null) {
            root.put("profile", encodeProfile(payload.profile))
        } else {
            root.put("profile", JSONObject.NULL)
        }

        root.put("habitDays", JSONArray().apply { payload.habitDays.forEach { put(encodeHabitDay(it)) } })
        root.put("streakRuns", JSONArray().apply { payload.streakRuns.forEach { put(encodeStreakRun(it)) } })
        root.put("journalEntries", JSONArray().apply { payload.journalEntries.forEach { put(encodeJournalEntry(it)) } })
        root.put("supportSessions", JSONArray().apply { payload.supportSessions.forEach { put(encodeSupportSession(it)) } })
        root.put("challenges", JSONArray().apply { payload.challenges.forEach { put(encodeChallenge(it)) } })

        if (payload.commitmentConfig != null) {
            root.put("commitmentConfig", encodeCommitment(payload.commitmentConfig))
        } else {
            root.put("commitmentConfig", JSONObject.NULL)
        }

        if (payload.dnsProtectionConfig != null) {
            root.put("dnsProtectionConfig", encodeDnsConfig(payload.dnsProtectionConfig))
        } else {
            root.put("dnsProtectionConfig", JSONObject.NULL)
        }

        root.put("dnsCustomRules", JSONArray().apply { payload.dnsCustomRules.forEach { put(encodeDnsRule(it)) } })
        root.put("keywordRules", JSONArray().apply { payload.keywordRules.forEach { put(encodeKeywordRule(it)) } })

        if (payload.accountabilityConfig != null) {
            root.put("accountabilityConfig", encodeAccountabilityConfig(payload.accountabilityConfig))
        } else {
            root.put("accountabilityConfig", JSONObject.NULL)
        }

        root.put("timeDelayRequests", JSONArray().apply { payload.timeDelayRequests.forEach { put(encodeTimeDelayRequest(it)) } })

        root.put("studySubjects", JSONArray().apply { payload.studySubjects.forEach { put(encodeStudySubject(it)) } })
        root.put("studyPapers", JSONArray().apply { payload.studyPapers.forEach { put(encodeStudyPaper(it)) } })
        root.put("studyChapters", JSONArray().apply { payload.studyChapters.forEach { put(encodeStudyChapter(it)) } })
        root.put("studyCheckpoints", JSONArray().apply { payload.studyCheckpoints.forEach { put(encodeStudyCheckpoint(it)) } })
        root.put("studySessions", JSONArray().apply { payload.studySessions.forEach { put(encodeStudySession(it)) } })
        if (payload.studyPreferences != null) {
            root.put("studyPreferences", encodeStudyPreferences(payload.studyPreferences))
        } else {
            root.put("studyPreferences", JSONObject.NULL)
        }

        return root.toString().toByteArray(Charsets.UTF_8)
    }

    fun decodeAndValidate(plaintextBytes: ByteArray): BackupPayload {
        val text = String(plaintextBytes, Charsets.UTF_8)
        val root = try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw BackupException.InvalidPayload("Backup content could not be parsed as valid data.")
        }

        val payloadSchema = root.optInt("payloadSchema", -1)
        if (payloadSchema <= 0 || payloadSchema > BackupFormatConstants.CURRENT_APP_BACKUP_VERSION) {
            throw BackupException.UnsupportedVersion("Unsupported backup payload schema ($payloadSchema).")
        }

        val profile = if (root.has("profile") && !root.isNull("profile")) {
            decodeProfile(requireObject(root, "profile"))
        } else {
            null
        }

        val habitDays = decodeArray(root, "habitDays") { decodeHabitDay(it) }
            .distinctBy { it.dateKey }
        val streakRuns = decodeArray(root, "streakRuns") { decodeStreakRun(it) }
            .distinctBy { it.id }
        val journalEntries = decodeArray(root, "journalEntries") { decodeJournalEntry(it) }
            .distinctBy { it.id }
        val supportSessions = decodeArray(root, "supportSessions") { decodeSupportSession(it) }
            .distinctBy { it.id }
        val challenges = decodeArray(root, "challenges") { decodeChallenge(it) }
            .distinctBy { it.id }

        val commitmentConfig = if (root.has("commitmentConfig") && !root.isNull("commitmentConfig")) {
            decodeCommitment(requireObject(root, "commitmentConfig"))
        } else {
            null
        }

        val dnsConfig = if (root.has("dnsProtectionConfig") && !root.isNull("dnsProtectionConfig")) {
            decodeDnsConfig(requireObject(root, "dnsProtectionConfig"))
        } else {
            null
        }

        val dnsCustomRules = decodeArray(root, "dnsCustomRules") { decodeDnsRule(it) }
            .distinctBy { it.domain to it.ruleType }
        val keywordRules = decodeArray(root, "keywordRules") { decodeKeywordRule(it) }
            .distinctBy { it.keyword }

        val accountabilityConfig = if (root.has("accountabilityConfig") && !root.isNull("accountabilityConfig")) {
            decodeAccountabilityConfig(requireObject(root, "accountabilityConfig"))
        } else {
            null
        }

        val timeDelayRequests = decodeArray(root, "timeDelayRequests") { decodeTimeDelayRequest(it) }
            .distinctBy { it.id }

        // Study Mode (added in backup schema v2; v1 backups default cleanly to empty/null).
        val studySubjects = decodeArray(root, "studySubjects") { decodeStudySubject(it) }
            .distinctBy { it.id }
        val subjectIds = studySubjects.map { it.id }.toSet()

        val studyPapers = decodeArray(root, "studyPapers") { decodeStudyPaper(it) }
            .distinctBy { it.id }
            .filter { it.subjectId in subjectIds }
        val paperSubjectMap = studyPapers.associate { it.id to it.subjectId }

        val studyChapters = decodeArray(root, "studyChapters") { decodeStudyChapter(it) }
            .distinctBy { it.id }
            .filter { ch ->
                ch.subjectId in subjectIds &&
                    (ch.paperId == null || paperSubjectMap[ch.paperId] == ch.subjectId)
            }
        val chapterIds = studyChapters.map { it.id }.toSet()

        val studyCheckpoints = decodeArray(root, "studyCheckpoints") { decodeStudyCheckpoint(it) }
            .distinctBy { it.id }
            .filter { it.chapterId in chapterIds }

        var activeSlotClaimed = false
        val studySessions = decodeArray(root, "studySessions") { decodeStudySession(it) }
            .distinctBy { it.id }
            .map { s ->
                // Safe restore rule: convert RUNNING -> PAUSED with cleared segment clocks
                // and enforce at most one active session across the restored payload.
                if (s.status.isActive) {
                    if (activeSlotClaimed) {
                        s.copy(
                            status = StudySessionStatus.COMPLETED,
                            segmentStartWallMs = null,
                            segmentStartElapsedMs = null,
                            segmentStartBootCount = null,
                            pendingNextPhase = null
                        )
                    } else {
                        activeSlotClaimed = true
                        s.copy(
                            status = if (s.status == StudySessionStatus.RUNNING) {
                                StudySessionStatus.PAUSED
                            } else {
                                s.status
                            },
                            segmentStartWallMs = null,
                            segmentStartElapsedMs = null,
                            segmentStartBootCount = null
                        )
                    }
                } else {
                    s
                }
            }

        val studyPreferences = if (root.has("studyPreferences") && !root.isNull("studyPreferences")) {
            decodeStudyPreferences(requireObject(root, "studyPreferences"))
        } else {
            null
        }

        return BackupPayload(
            profile = profile,
            habitDays = habitDays,
            streakRuns = streakRuns,
            journalEntries = journalEntries,
            supportSessions = supportSessions,
            challenges = challenges,
            commitmentConfig = commitmentConfig,
            dnsProtectionConfig = dnsConfig,
            dnsCustomRules = dnsCustomRules,
            keywordRules = keywordRules,
            accountabilityConfig = accountabilityConfig,
            timeDelayRequests = timeDelayRequests,
            studySubjects = studySubjects,
            studyPapers = studyPapers,
            studyChapters = studyChapters,
            studyCheckpoints = studyCheckpoints,
            studySessions = studySessions,
            studyPreferences = studyPreferences,
            pinExcluded = root.optBoolean("pinExcluded", true)
        )
    }

    fun buildSummary(header: BackupHeader, payload: BackupPayload): BackupPreviewSummary {
        var journalCount = 0
        var noteCount = 0
        var taskCount = 0
        var scheduleCount = 0
        payload.journalEntries.forEach { entry ->
            when (entry.sectionEnum) {
                JournalSection.JOURNAL -> journalCount++
                JournalSection.NOTE -> noteCount++
                JournalSection.TASK -> taskCount++
                JournalSection.SCHEDULE -> scheduleCount++
            }
        }
        return BackupPreviewSummary(
            createdAtMs = header.createdAtMs,
            formatVersion = header.formatVersion,
            appBackupVersion = header.appBackupVersion,
            appVersionName = header.appVersionName,
            dbSchemaVersion = header.dbSchemaVersion,
            hasProfile = payload.profile != null,
            displayName = payload.profile?.displayName.orEmpty(),
            habitDayCount = payload.habitDays.size,
            streakRunCount = payload.streakRuns.size,
            journalEntryCount = journalCount,
            noteCount = noteCount,
            taskCount = taskCount,
            scheduleCount = scheduleCount,
            supportSessionCount = payload.supportSessions.size,
            challengeCount = payload.challenges.size,
            hasCommitment = payload.commitmentConfig != null,
            dnsRuleCount = payload.dnsCustomRules.size,
            keywordRuleCount = payload.keywordRules.size,
            hasDnsConfig = payload.dnsProtectionConfig != null,
            hasAccountabilityConfig = payload.accountabilityConfig != null,
            timeDelayRequestCount = payload.timeDelayRequests.size,
            studySubjectCount = payload.studySubjects.size,
            studyPaperCount = payload.studyPapers.size,
            studyChapterCount = payload.studyChapters.size,
            studyCheckpointCount = payload.studyCheckpoints.size,
            studySessionCount = payload.studySessions.size,
            pinExcluded = payload.pinExcluded,
            totalRecords = payload.totalRecordCount
        )
    }

    // --- Profile ---
    private fun encodeProfile(p: UserProfile) = JSONObject().apply {
        put("displayName", p.displayName.take(80))
        put("streakStartedAtMs", p.streakStartedAtMs.coerceAtLeast(0L))
        put("bestStreakSeconds", p.bestStreakSeconds.coerceAtLeast(0L))
        put("previousStreakSeconds", p.previousStreakSeconds.coerceAtLeast(0L))
        put("protectMode", p.protectModeEnum.name)
        put("websiteProtectionStatus", p.websiteStatusEnum.name)
        put("onboardingCompleted", p.onboardingCompleted)
        put("reducedMotion", p.reducedMotion)
        put("completedLessonIds", encodeStringArray(p.completedLessonIds.filter { it in EmberCatalog.lessonIdSet }))
        put("completedMeditationIds", encodeStringArray(p.completedMeditationIds.filter { it in EmberCatalog.meditationIdSet }))
        put("unlockedAchievementIds", encodeStringArray(p.unlockedAchievementIds.filter { it in EmberCatalog.achievementIdSet }))
        put("createdAtMs", p.createdAt.toEpochMs(0L))
        put("updatedAtMs", p.updatedAt.toEpochMs(0L))
        // Intentionally never exports PIN credentials or active hardware-lock flags.
    }

    private fun decodeProfile(obj: JSONObject): UserProfile {
        val protectModeRaw = obj.optString("protectMode", ProtectMode.ON.name)
        val protectMode = requireEnum<ProtectMode>(protectModeRaw, "profile.protectMode").name
        val webStatusRaw = obj.optString("websiteProtectionStatus", WebsiteProtectionStatus.NOT_CONFIGURED.name)
        val webStatus = requireEnum<WebsiteProtectionStatus>(webStatusRaw, "profile.websiteProtectionStatus").name
        return UserProfile(
            displayName = obj.optString("displayName", "").take(80),
            streakStartedAtMs = requireNonNegativeLong(obj, "streakStartedAtMs", "profile.streakStartedAtMs"),
            bestStreakSeconds = requireNonNegativeLong(obj, "bestStreakSeconds", "profile.bestStreakSeconds"),
            previousStreakSeconds = requireNonNegativeLong(obj, "previousStreakSeconds", "profile.previousStreakSeconds"),
            protectMode = protectMode,
            // Reset device-local lock flags since PIN hashes are never exported in backups.
            inAppSettingsLock = false,
            biometricLockEnabled = false,
            websiteProtectionStatus = webStatus,
            onboardingCompleted = obj.optBoolean("onboardingCompleted", false),
            reducedMotion = obj.optBoolean("reducedMotion", false),
            completedLessonIds = decodeStringArray(obj, "completedLessonIds")
                .filter { it in EmberCatalog.lessonIdSet }.distinct().take(40),
            completedMeditationIds = decodeStringArray(obj, "completedMeditationIds")
                .filter { it in EmberCatalog.meditationIdSet }.distinct().take(40),
            unlockedAchievementIds = decodeStringArray(obj, "unlockedAchievementIds")
                .filter { it in EmberCatalog.achievementIdSet }.distinct().take(60),
            createdAt = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull(),
            updatedAt = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull()
        )
    }

    // --- HabitDay ---
    private fun encodeHabitDay(h: HabitDay) = JSONObject().apply {
        put("dateKey", h.dateKey)
        put("exerciseDone", h.exerciseDone)
        put("learningDone", h.learningDone)
        put("mindfulnessDone", h.mindfulnessDone)
        put("exerciseMinutes", h.exerciseMinutes.coerceIn(0L, 600L))
        put("learningMinutes", h.learningMinutes.coerceIn(0L, 600L))
        put("mindfulnessMinutes", h.mindfulnessMinutes.coerceIn(0L, 600L))
        put("trackedClean", h.trackedClean)
        put("createdAtMs", h.createdAt.toEpochMs(0L))
        put("updatedAtMs", h.updatedAt.toEpochMs(0L))
    }

    private fun decodeHabitDay(obj: JSONObject): HabitDay {
        val dateKey = requireNonBlankString(obj, "dateKey", "habitDay.dateKey")
        if (!DATE_KEY_REGEX.matches(dateKey)) {
            throw BackupException.InvalidPayload("Invalid habit date key in backup.")
        }
        return HabitDay(
            id = dateKey,
            dateKey = dateKey,
            exerciseDone = obj.optBoolean("exerciseDone", false),
            learningDone = obj.optBoolean("learningDone", false),
            mindfulnessDone = obj.optBoolean("mindfulnessDone", false),
            exerciseMinutes = obj.optLong("exerciseMinutes", 0L).coerceIn(0L, 600L),
            learningMinutes = obj.optLong("learningMinutes", 0L).coerceIn(0L, 600L),
            mindfulnessMinutes = obj.optLong("mindfulnessMinutes", 0L).coerceIn(0L, 600L),
            trackedClean = obj.optBoolean("trackedClean", true),
            createdAt = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull(),
            updatedAt = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull()
        )
    }

    // --- StreakRun ---
    private fun encodeStreakRun(r: StreakRun) = JSONObject().apply {
        put("id", r.id)
        put("startedAtMs", r.startedAtMs.coerceAtLeast(0L))
        put("endedAtMs", r.endedAtMs.coerceAtLeast(0L))
        put("durationSeconds", r.durationSeconds.coerceAtLeast(0L))
        put("reflectionNote", r.reflectionNote.take(500))
        put("createdAtMs", r.createdAt.toEpochMs(0L))
        put("updatedAtMs", r.updatedAt.toEpochMs(0L))
    }

    private fun decodeStreakRun(obj: JSONObject): StreakRun {
        val id = requireNonBlankString(obj, "id", "streakRun.id").take(128)
        val started = requireNonNegativeLong(obj, "startedAtMs", "streakRun.startedAtMs")
        val ended = requireNonNegativeLong(obj, "endedAtMs", "streakRun.endedAtMs").coerceAtLeast(started)
        return StreakRun(
            id = id,
            startedAtMs = started,
            endedAtMs = ended,
            durationSeconds = requireNonNegativeLong(obj, "durationSeconds", "streakRun.durationSeconds"),
            reflectionNote = obj.optString("reflectionNote", "").take(500),
            createdAt = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull(),
            updatedAt = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull()
        )
    }

    // --- JournalEntry (Journal / Note / Task / Schedule) ---
    private fun encodeJournalEntry(j: JournalEntry) = JSONObject().apply {
        put("id", j.id)
        put("section", j.sectionEnum.name)
        put("title", j.title.take(140))
        put("body", j.body.take(4000))
        put("mood", j.mood.take(32))
        put("taskCompleted", j.taskCompleted)
        put("scheduledDateKey", j.scheduledDateKey.take(16))
        put("dueTimeLabel", j.dueTimeLabel.take(64))
        put("reminderMinutesBefore", j.reminderMinutesBefore.coerceIn(0L, 1440L))
        put("createdAtMs", j.createdAt.toEpochMs(0L))
        put("updatedAtMs", j.updatedAt.toEpochMs(0L))
    }

    private fun decodeJournalEntry(obj: JSONObject): JournalEntry {
        val id = requireNonBlankString(obj, "id", "journalEntry.id").take(128)
        val section = requireEnum<JournalSection>(
            obj.optString("section", ""),
            "journalEntry.section"
        ).name
        val scheduled = obj.optString("scheduledDateKey", "").take(16)
        if (scheduled.isNotBlank() && !DATE_KEY_REGEX.matches(scheduled)) {
            throw BackupException.InvalidPayload("Invalid scheduled date in journal entry.")
        }
        return JournalEntry(
            id = id,
            section = section,
            title = obj.optString("title", "").take(140),
            body = obj.optString("body", "").take(4000),
            mood = obj.optString("mood", "").take(32),
            taskCompleted = obj.optBoolean("taskCompleted", false),
            scheduledDateKey = scheduled,
            dueTimeLabel = obj.optString("dueTimeLabel", "").take(64),
            reminderMinutesBefore = obj.optLong("reminderMinutesBefore", 0L).coerceIn(0L, 1440L),
            createdAt = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull(),
            updatedAt = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull()
        )
    }

    // --- SupportSession ---
    private fun encodeSupportSession(s: SupportSession) = JSONObject().apply {
        put("id", s.id)
        put("exerciseType", s.exerciseEnum.name)
        put("durationSeconds", s.durationSeconds.coerceIn(0L, 7200L))
        put("score", s.score.coerceIn(0L, 100000L))
        put("outcomeNote", s.outcomeNote.take(500))
        put("urgeIntensityBefore", s.urgeIntensityBefore.coerceIn(1L, 10L))
        put("urgeIntensityAfter", s.urgeIntensityAfter.coerceIn(1L, 10L))
        put("createdAtMs", s.createdAt.toEpochMs(0L))
        put("updatedAtMs", s.updatedAt.toEpochMs(0L))
    }

    private fun decodeSupportSession(obj: JSONObject): SupportSession {
        val id = requireNonBlankString(obj, "id", "supportSession.id").take(128)
        val exerciseType = requireEnum<SupportExerciseType>(
            obj.optString("exerciseType", ""),
            "supportSession.exerciseType"
        ).name
        return SupportSession(
            id = id,
            exerciseType = exerciseType,
            durationSeconds = obj.optLong("durationSeconds", 0L).coerceIn(0L, 7200L),
            score = obj.optLong("score", 0L).coerceIn(0L, 100000L),
            outcomeNote = obj.optString("outcomeNote", "").take(500),
            urgeIntensityBefore = obj.optLong("urgeIntensityBefore", 5L).coerceIn(1L, 10L),
            urgeIntensityAfter = obj.optLong("urgeIntensityAfter", 3L).coerceIn(1L, 10L),
            createdAt = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull(),
            updatedAt = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull()
        )
    }

    // --- Challenge ---
    private fun encodeChallenge(c: Challenge) = JSONObject().apply {
        put("id", c.id)
        put("title", c.title.take(120))
        put("description", c.description.take(500))
        put("targetDays", c.targetDays.coerceIn(1L, 365L))
        put("completedDays", c.completedDays.coerceIn(0L, 365L))
        put("status", c.statusEnum.name)
        put("createdAtMs", c.createdAt.toEpochMs(0L))
        put("updatedAtMs", c.updatedAt.toEpochMs(0L))
    }

    private fun decodeChallenge(obj: JSONObject): Challenge {
        val id = requireNonBlankString(obj, "id", "challenge.id").take(128)
        val targetDays = obj.optLong("targetDays", 7L).coerceIn(1L, 365L)
        val status = requireEnum<ChallengeStatus>(
            obj.optString("status", ChallengeStatus.ACTIVE.name),
            "challenge.status"
        ).name
        return Challenge(
            id = id,
            title = obj.optString("title", "Personal Challenge").trim().take(120).ifEmpty { "Personal Challenge" },
            description = obj.optString("description", "").take(500),
            targetDays = targetDays,
            completedDays = obj.optLong("completedDays", 0L).coerceIn(0L, targetDays),
            status = status,
            createdAt = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull(),
            updatedAt = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L).toLocalTimestampOrNull()
        )
    }

    // --- CommitmentConfig ---
    private fun encodeCommitment(c: CommitmentConfig) = JSONObject().apply {
        put("durationDays", c.durationDays.coerceIn(1, 365))
        put("status", c.status.name)
        put("startAtMs", c.startAtMs.coerceAtLeast(0L))
        put("endAtMs", c.endAtMs.coerceAtLeast(0L))
        put("enabledPermissions", encodeStringArray(c.enabledPermissions.map { it.name }))
        put("completedAtMs", c.completedAtMs.coerceAtLeast(0L))
        put("completionAcknowledged", c.completionAcknowledged)
        put("updatedAtMs", c.updatedAtMs.coerceAtLeast(0L))
        // OS accessibility disclosure timestamp is device-specific and intentionally reset on restore.
    }

    private fun decodeCommitment(obj: JSONObject): CommitmentConfig {
        val status = requireEnum<CommitmentStatus>(
            obj.optString("status", CommitmentStatus.INACTIVE.name),
            "commitment.status"
        )
        val perms = decodeStringArray(obj, "enabledPermissions")
            .mapNotNull { ProtectionPermissionType.fromName(it) }
            .toSet()
        return CommitmentConfig(
            durationDays = obj.optInt("durationDays", 7).coerceIn(1, 365),
            status = status,
            startAtMs = obj.optLong("startAtMs", 0L).coerceAtLeast(0L),
            endAtMs = obj.optLong("endAtMs", 0L).coerceAtLeast(0L),
            enabledPermissions = perms,
            accessibilityDisclosureAcceptedAtMs = 0L,
            completedAtMs = obj.optLong("completedAtMs", 0L).coerceAtLeast(0L),
            completionAcknowledged = obj.optBoolean("completionAcknowledged", false),
            updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L)
        )
    }

    // --- DnsProtectionConfig ---
    private fun encodeDnsConfig(d: DnsProtectionConfig) = JSONObject().apply {
        put("method", d.method.name)
        put("selectedPresetId", d.selectedPresetId.take(64))
        put("customProviderName", d.customProviderName.take(60))
        put("customProviderHostname", d.customProviderHostname.take(255))
        put("vpnUpstreamIpv4", d.vpnUpstreamIpv4.take(45))
        put("vpnUpstreamIpv6", d.vpnUpstreamIpv6.take(64))
        put("blockAdultCategory", d.blockAdultCategory)
        put("blockGamblingCategory", d.blockGamblingCategory)
        put("blockMalwareCategory", d.blockMalwareCategory)
        put("keywordShieldEnabled", d.keywordShieldEnabled)
        put("updatedAtMs", d.updatedAtMs.coerceAtLeast(0L))
        // OS setup confirmations, VPN consent, and Accessibility disclosure are device-specific.
    }

    private fun decodeDnsConfig(obj: JSONObject): DnsProtectionConfig {
        val method = requireEnum<DnsProtectionMethod>(
            obj.optString("method", DnsProtectionMethod.ANDROID_PRIVATE_DNS.name),
            "dnsConfig.method"
        )
        return DnsProtectionConfig(
            method = method,
            selectedPresetId = obj.optString("selectedPresetId", DnsProtectionConfig().selectedPresetId).take(64),
            customProviderName = obj.optString("customProviderName", "").take(60),
            customProviderHostname = obj.optString("customProviderHostname", "").take(255),
            privateDnsConfirmedAtMs = 0L,
            customDnsConfirmedAtMs = 0L,
            vpnConsentAcceptedAtMs = 0L,
            vpnUpstreamIpv4 = obj.optString("vpnUpstreamIpv4", DnsProtectionConfig().vpnUpstreamIpv4).take(45),
            vpnUpstreamIpv6 = obj.optString("vpnUpstreamIpv6", DnsProtectionConfig().vpnUpstreamIpv6).take(64),
            blockAdultCategory = obj.optBoolean("blockAdultCategory", true),
            blockGamblingCategory = obj.optBoolean("blockGamblingCategory", true),
            blockMalwareCategory = obj.optBoolean("blockMalwareCategory", true),
            keywordShieldEnabled = obj.optBoolean("keywordShieldEnabled", false),
            keywordDisclosureAcceptedAtMs = 0L,
            updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L)
        )
    }

    // --- DnsRuleRecord ---
    private fun encodeDnsRule(r: DnsRuleRecord) = JSONObject().apply {
        put("id", r.id)
        put("domain", r.domain.take(255))
        put("ruleType", r.ruleType.name)
        put("note", r.note.take(120))
        put("enabled", r.enabled)
        put("createdAtMs", r.createdAtMs.coerceAtLeast(0L))
    }

    private fun decodeDnsRule(obj: JSONObject): DnsRuleRecord {
        val id = requireNonBlankString(obj, "id", "dnsRule.id").take(128)
        val domain = requireNonBlankString(obj, "domain", "dnsRule.domain").take(255)
        val ruleType = requireEnum<DnsRuleType>(obj.optString("ruleType", ""), "dnsRule.ruleType")
        return DnsRuleRecord(
            id = id,
            domain = domain,
            ruleType = ruleType,
            note = obj.optString("note", "").take(120),
            enabled = obj.optBoolean("enabled", true),
            createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L)
        )
    }

    // --- KeywordRuleRecord ---
    private fun encodeKeywordRule(k: KeywordRuleRecord) = JSONObject().apply {
        put("id", k.id)
        put("keyword", k.keyword.take(120))
        put("matchMode", k.matchMode.name)
        put("enabled", k.enabled)
        put("createdAtMs", k.createdAtMs.coerceAtLeast(0L))
    }

    private fun decodeKeywordRule(obj: JSONObject): KeywordRuleRecord {
        val id = requireNonBlankString(obj, "id", "keywordRule.id").take(128)
        val keyword = requireNonBlankString(obj, "keyword", "keywordRule.keyword").take(120)
        val matchMode = requireEnum<KeywordMatchMode>(
            obj.optString("matchMode", KeywordMatchMode.CONTAINS.name),
            "keywordRule.matchMode"
        )
        return KeywordRuleRecord(
            id = id,
            keyword = keyword,
            matchMode = matchMode,
            enabled = obj.optBoolean("enabled", true),
            createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L)
        )
    }

    // --- AccountabilityConfig ---
    private fun encodeAccountabilityConfig(a: AccountabilityConfig) = JSONObject().apply {
        put("mode", a.mode.name)
        put("protectedFeaturesCsv", ProtectedFeature.toCsv(a.protectedFeatures))
        put("myselfChallengeLength", a.myselfChallengeLength.coerceIn(8, 32))
        put("myselfTimeLimitSeconds", a.myselfTimeLimitSeconds.coerceIn(30, 300))
        put("myselfMaxAttempts", a.myselfMaxAttempts.coerceIn(1, 10))
        put("timeDelayHours", a.timeDelayHours.coerceIn(1, 168))
        put("blockTelegramSearch", a.blockTelegramSearch)
        put("updatedAtMs", a.updatedAtMs.coerceAtLeast(0L))
        // Legacy cloud partner identifiers & device-specific Accessibility disclosure excluded.
    }

    private fun decodeAccountabilityConfig(obj: JSONObject): AccountabilityConfig {
        val mode = requireEnum<AccountabilityMode>(
            obj.optString("mode", AccountabilityMode.NONE.name),
            "accountabilityConfig.mode"
        )
        return AccountabilityConfig(
            mode = mode,
            protectedFeatures = ProtectedFeature.parseCsv(obj.optString("protectedFeaturesCsv", "")),
            myselfChallengeLength = obj.optInt("myselfChallengeLength", AccountabilityConfig.DEFAULT_CHALLENGE_LENGTH).coerceIn(8, 32),
            myselfTimeLimitSeconds = obj.optInt("myselfTimeLimitSeconds", AccountabilityConfig.DEFAULT_CHALLENGE_TIME_SECONDS).coerceIn(30, 300),
            myselfMaxAttempts = obj.optInt("myselfMaxAttempts", AccountabilityConfig.DEFAULT_CHALLENGE_MAX_ATTEMPTS).coerceIn(1, 10),
            timeDelayHours = obj.optInt("timeDelayHours", AccountabilityConfig.DEFAULT_TIME_DELAY_HOURS).coerceIn(1, 168),
            activePartnerLinkId = "",
            activePartnerUid = "",
            activePartnerDisplayName = "",
            blockTelegramSearch = obj.optBoolean("blockTelegramSearch", false),
            telegramDisclosureAcceptedAtMs = 0L,
            updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L)
        )
    }

    // --- TimeDelayDisableRequest ---
    private fun encodeTimeDelayRequest(t: TimeDelayDisableRequest) = JSONObject().apply {
        put("id", t.id)
        put("feature", t.feature.name)
        put("reason", t.reason.take(200))
        put("requestedAtMs", t.requestedAtMs.coerceAtLeast(0L))
        put("unlockAtMs", t.unlockAtMs.coerceAtLeast(0L))
        put("status", t.status.name)
        put("isEmergencyRecovery", t.isEmergencyRecovery)
        put("resolvedAtMs", t.resolvedAtMs.coerceAtLeast(0L))
    }

    private fun decodeTimeDelayRequest(obj: JSONObject): TimeDelayDisableRequest {
        val id = requireNonBlankString(obj, "id", "timeDelayRequest.id").take(128)
        val feature = requireEnum<ProtectedFeature>(
            obj.optString("feature", ""),
            "timeDelayRequest.feature"
        )
        val status = requireEnum<AccountabilityRequestStatus>(
            obj.optString("status", AccountabilityRequestStatus.PENDING.name),
            "timeDelayRequest.status"
        )
        return TimeDelayDisableRequest(
            id = id,
            feature = feature,
            reason = obj.optString("reason", "").take(200),
            requestedAtMs = obj.optLong("requestedAtMs", 0L).coerceAtLeast(0L),
            unlockAtMs = obj.optLong("unlockAtMs", 0L).coerceAtLeast(0L),
            status = status,
            isEmergencyRecovery = obj.optBoolean("isEmergencyRecovery", false),
            resolvedAtMs = obj.optLong("resolvedAtMs", 0L).coerceAtLeast(0L)
        )
    }

    // --- Study Mode ---
    private fun encodeStudySubject(s: StudySubject) = JSONObject().apply {
        put("id", s.id)
        put("name", s.name.take(80))
        put("sortOrder", s.sortOrder)
        put("isArchived", s.isArchived)
        put("createdAtMs", s.createdAtMs.coerceAtLeast(0L))
        put("updatedAtMs", s.updatedAtMs.coerceAtLeast(0L))
        if (s.archivedAtMs != null) put("archivedAtMs", s.archivedAtMs) else put("archivedAtMs", JSONObject.NULL)
    }

    private fun decodeStudySubject(obj: JSONObject): StudySubject = StudySubject(
        id = requireNonBlankString(obj, "id", "studySubject.id").take(128),
        name = requireNonBlankString(obj, "name", "studySubject.name").take(80),
        sortOrder = obj.optInt("sortOrder", 0),
        isArchived = obj.optBoolean("isArchived", false),
        createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L),
        updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L),
        archivedAtMs = if (obj.has("archivedAtMs") && !obj.isNull("archivedAtMs")) obj.optLong("archivedAtMs", 0L).coerceAtLeast(0L) else null
    )

    private fun encodeStudyPaper(p: StudyPaper) = JSONObject().apply {
        put("id", p.id)
        put("subjectId", p.subjectId)
        put("name", p.name.take(80))
        put("sortOrder", p.sortOrder)
        put("isArchived", p.isArchived)
        put("createdAtMs", p.createdAtMs.coerceAtLeast(0L))
        put("updatedAtMs", p.updatedAtMs.coerceAtLeast(0L))
        if (p.archivedAtMs != null) put("archivedAtMs", p.archivedAtMs) else put("archivedAtMs", JSONObject.NULL)
    }

    private fun decodeStudyPaper(obj: JSONObject): StudyPaper = StudyPaper(
        id = requireNonBlankString(obj, "id", "studyPaper.id").take(128),
        subjectId = requireNonBlankString(obj, "subjectId", "studyPaper.subjectId").take(128),
        name = requireNonBlankString(obj, "name", "studyPaper.name").take(80),
        sortOrder = obj.optInt("sortOrder", 0),
        isArchived = obj.optBoolean("isArchived", false),
        createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L),
        updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L),
        archivedAtMs = if (obj.has("archivedAtMs") && !obj.isNull("archivedAtMs")) obj.optLong("archivedAtMs", 0L).coerceAtLeast(0L) else null
    )

    private fun encodeStudyChapter(c: StudyChapter) = JSONObject().apply {
        put("id", c.id)
        put("subjectId", c.subjectId)
        if (c.paperId != null) put("paperId", c.paperId) else put("paperId", JSONObject.NULL)
        put("name", c.name.take(80))
        put("chapterNumber", c.chapterNumber.coerceAtLeast(1))
        put("sortOrder", c.sortOrder)
        put("isArchived", c.isArchived)
        put("createdAtMs", c.createdAtMs.coerceAtLeast(0L))
        put("updatedAtMs", c.updatedAtMs.coerceAtLeast(0L))
        if (c.archivedAtMs != null) put("archivedAtMs", c.archivedAtMs) else put("archivedAtMs", JSONObject.NULL)
    }

    private fun decodeStudyChapter(obj: JSONObject): StudyChapter = StudyChapter(
        id = requireNonBlankString(obj, "id", "studyChapter.id").take(128),
        subjectId = requireNonBlankString(obj, "subjectId", "studyChapter.subjectId").take(128),
        paperId = if (obj.has("paperId") && !obj.isNull("paperId")) obj.optString("paperId", "").takeIf { it.isNotBlank() }?.take(128) else null,
        name = requireNonBlankString(obj, "name", "studyChapter.name").take(80),
        chapterNumber = obj.optInt("chapterNumber", 1).coerceAtLeast(1),
        sortOrder = obj.optInt("sortOrder", 0),
        isArchived = obj.optBoolean("isArchived", false),
        createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L),
        updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L),
        archivedAtMs = if (obj.has("archivedAtMs") && !obj.isNull("archivedAtMs")) obj.optLong("archivedAtMs", 0L).coerceAtLeast(0L) else null
    )

    private fun encodeStudyCheckpoint(cp: StudyCheckpoint) = JSONObject().apply {
        put("id", cp.id)
        put("chapterId", cp.chapterId)
        put("title", cp.title.take(80))
        put("isCompleted", cp.isCompleted)
        put("sortOrder", cp.sortOrder)
        put("isCustom", cp.isCustom)
        if (cp.completedAtMs != null) put("completedAtMs", cp.completedAtMs) else put("completedAtMs", JSONObject.NULL)
        put("createdAtMs", cp.createdAtMs.coerceAtLeast(0L))
        put("updatedAtMs", cp.updatedAtMs.coerceAtLeast(0L))
    }

    private fun decodeStudyCheckpoint(obj: JSONObject): StudyCheckpoint = StudyCheckpoint(
        id = requireNonBlankString(obj, "id", "studyCheckpoint.id").take(128),
        chapterId = requireNonBlankString(obj, "chapterId", "studyCheckpoint.chapterId").take(128),
        title = requireNonBlankString(obj, "title", "studyCheckpoint.title").take(80),
        isCompleted = obj.optBoolean("isCompleted", false),
        sortOrder = obj.optInt("sortOrder", 0),
        isCustom = obj.optBoolean("isCustom", false),
        completedAtMs = if (obj.has("completedAtMs") && !obj.isNull("completedAtMs")) obj.optLong("completedAtMs", 0L).coerceAtLeast(0L) else null,
        createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L),
        updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L)
    )

    private fun encodeStudySession(s: StudySession) = JSONObject().apply {
        put("id", s.id)
        if (s.subjectId != null) put("subjectId", s.subjectId) else put("subjectId", JSONObject.NULL)
        put("subjectNameSnapshot", s.subjectNameSnapshot.take(80))
        if (s.paperId != null) put("paperId", s.paperId) else put("paperId", JSONObject.NULL)
        if (s.chapterId != null) put("chapterId", s.chapterId) else put("chapterId", JSONObject.NULL)
        put("localDateKey", s.localDateKey)
        put("mode", s.mode.name)
        put("phase", s.phase.name)
        put("status", s.status.name)
        put("plannedDurationMs", s.plannedDurationMs.coerceAtLeast(0L))
        put("accumulatedActiveMs", s.accumulatedActiveMs.coerceAtLeast(0L))
        put("startedAtMs", s.startedAtMs.coerceAtLeast(0L))
        if (s.endedAtMs != null) put("endedAtMs", s.endedAtMs) else put("endedAtMs", JSONObject.NULL)
        put("completedCycles", s.completedCycles.coerceAtLeast(0))
        put("targetCycles", s.targetCycles.coerceIn(1, 12))
        put("pomodoroFocusMinutes", s.pomodoroFocusMinutes.coerceIn(1, 180))
        put("pomodoroShortBreakMinutes", s.pomodoroShortBreakMinutes.coerceIn(1, 60))
        put("pomodoroLongBreakMinutes", s.pomodoroLongBreakMinutes.coerceIn(1, 90))
        if (s.pendingNextPhase != null) put("pendingNextPhase", s.pendingNextPhase.name) else put("pendingNextPhase", JSONObject.NULL)
        put("createdAtMs", s.createdAtMs.coerceAtLeast(0L))
        put("updatedAtMs", s.updatedAtMs.coerceAtLeast(0L))
    }

    private fun decodeStudySession(obj: JSONObject): StudySession {
        val dateKey = requireNonBlankString(obj, "localDateKey", "studySession.localDateKey")
        if (!DATE_KEY_REGEX.matches(dateKey)) {
            throw BackupException.InvalidPayload("Invalid study session date key in backup.")
        }
        val mode = requireEnum<StudyMode>(obj.optString("mode", StudyMode.FOCUS.name), "studySession.mode")
        val phase = requireEnum<StudySessionPhase>(obj.optString("phase", StudySessionPhase.STUDY.name), "studySession.phase")
        val status = requireEnum<StudySessionStatus>(obj.optString("status", StudySessionStatus.COMPLETED.name), "studySession.status")
        val pendingNext = if (obj.has("pendingNextPhase") && !obj.isNull("pendingNextPhase")) {
            obj.optString("pendingNextPhase", "").takeIf { it.isNotBlank() }?.let {
                requireEnum<StudySessionPhase>(it, "studySession.pendingNextPhase")
            }
        } else null
        return StudySession(
            id = requireNonBlankString(obj, "id", "studySession.id").take(128),
            subjectId = if (obj.has("subjectId") && !obj.isNull("subjectId")) obj.optString("subjectId", "").takeIf { it.isNotBlank() }?.take(128) else null,
            subjectNameSnapshot = obj.optString("subjectNameSnapshot", "").take(80),
            paperId = if (obj.has("paperId") && !obj.isNull("paperId")) obj.optString("paperId", "").takeIf { it.isNotBlank() }?.take(128) else null,
            chapterId = if (obj.has("chapterId") && !obj.isNull("chapterId")) obj.optString("chapterId", "").takeIf { it.isNotBlank() }?.take(128) else null,
            localDateKey = dateKey,
            mode = mode,
            phase = phase,
            status = status,
            plannedDurationMs = obj.optLong("plannedDurationMs", 0L).coerceAtLeast(0L),
            accumulatedActiveMs = obj.optLong("accumulatedActiveMs", 0L).coerceAtLeast(0L),
            segmentStartWallMs = null,
            segmentStartElapsedMs = null,
            segmentStartBootCount = null,
            startedAtMs = obj.optLong("startedAtMs", 0L).coerceAtLeast(0L),
            endedAtMs = if (obj.has("endedAtMs") && !obj.isNull("endedAtMs")) obj.optLong("endedAtMs", 0L).coerceAtLeast(0L) else null,
            completedCycles = obj.optInt("completedCycles", 0).coerceAtLeast(0),
            targetCycles = obj.optInt("targetCycles", StudyDefaults.DEFAULT_POMODORO_CYCLES).coerceIn(1, 12),
            pomodoroFocusMinutes = obj.optInt("pomodoroFocusMinutes", StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES).coerceIn(1, 180),
            pomodoroShortBreakMinutes = obj.optInt("pomodoroShortBreakMinutes", StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES).coerceIn(1, 60),
            pomodoroLongBreakMinutes = obj.optInt("pomodoroLongBreakMinutes", StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES).coerceIn(1, 90),
            pendingNextPhase = pendingNext,
            createdAtMs = obj.optLong("createdAtMs", 0L).coerceAtLeast(0L),
            updatedAtMs = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L)
        )
    }

    private fun encodeStudyPreferences(p: StudyPreferences) = JSONObject().apply {
        put("dailyGoalMinutes", p.dailyGoalMinutes.coerceIn(15, 720))
        put("defaultFocusMinutes", p.defaultFocusMinutes.coerceIn(StudyDefaults.MIN_FOCUS_MINUTES, StudyDefaults.MAX_FOCUS_MINUTES))
        put("selectedMode", p.selectedMode.name)
        if (p.selectedSubjectId != null) put("selectedSubjectId", p.selectedSubjectId) else put("selectedSubjectId", JSONObject.NULL)
        put("pomodoroFocusMinutes", p.pomodoroFocusMinutes.coerceIn(5, 180))
        put("pomodoroShortBreakMinutes", p.pomodoroShortBreakMinutes.coerceIn(1, 60))
        put("pomodoroLongBreakMinutes", p.pomodoroLongBreakMinutes.coerceIn(5, 90))
        put("pomodoroCyclesBeforeLongBreak", p.pomodoroCyclesBeforeLongBreak.coerceIn(1, 12))
        put("syllabusPeriodLabel", p.syllabusPeriodLabel.take(32))
        put("notificationsEnabled", p.notificationsEnabled)
        put("autoStartBreaks", p.autoStartBreaks)
        put("flipClockEnabled", p.flipClockEnabled)
        put("ambientSoundVolume", p.ambientSoundVolume.coerceIn(0f, 1f).toDouble())
    }

    private fun decodeStudyPreferences(obj: JSONObject): StudyPreferences {
        val mode = requireEnum<StudyMode>(obj.optString("selectedMode", StudyMode.FOCUS.name), "studyPreferences.selectedMode")
        val rawVolume = obj.optDouble("ambientSoundVolume", 0.6)
        val safeVolume = if (rawVolume.isFinite()) rawVolume.toFloat().coerceIn(0f, 1f) else 0.6f
        return StudyPreferences(
            dailyGoalMinutes = obj.optInt("dailyGoalMinutes", StudyDefaults.DEFAULT_DAILY_GOAL_MINUTES).coerceIn(15, 720),
            defaultFocusMinutes = obj.optInt("defaultFocusMinutes", StudyDefaults.DEFAULT_FOCUS_MINUTES).coerceIn(StudyDefaults.MIN_FOCUS_MINUTES, StudyDefaults.MAX_FOCUS_MINUTES),
            selectedMode = mode,
            selectedSubjectId = if (obj.has("selectedSubjectId") && !obj.isNull("selectedSubjectId")) obj.optString("selectedSubjectId", "").takeIf { it.isNotBlank() }?.take(128) else null,
            pomodoroFocusMinutes = obj.optInt("pomodoroFocusMinutes", StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES).coerceIn(5, 180),
            pomodoroShortBreakMinutes = obj.optInt("pomodoroShortBreakMinutes", StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES).coerceIn(1, 60),
            pomodoroLongBreakMinutes = obj.optInt("pomodoroLongBreakMinutes", StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES).coerceIn(5, 90),
            pomodoroCyclesBeforeLongBreak = obj.optInt("pomodoroCyclesBeforeLongBreak", StudyDefaults.DEFAULT_POMODORO_CYCLES).coerceIn(1, 12),
            syllabusPeriodLabel = obj.optString("syllabusPeriodLabel", "").trim().take(32),
            notificationsEnabled = obj.optBoolean("notificationsEnabled", true),
            autoStartBreaks = obj.optBoolean("autoStartBreaks", false),
            flipClockEnabled = obj.optBoolean("flipClockEnabled", false),
            ambientSoundVolume = safeVolume
        )
    }

    // --- JSON helpers ---
    private fun encodeStringArray(values: List<String>) = JSONArray().apply {
        values.forEach { put(it) }
    }

    private fun decodeStringArray(obj: JSONObject, key: String): List<String> {
        val arr = obj.optJSONArray(key) ?: return emptyList()
        val out = ArrayList<String>(arr.length().coerceAtMost(200))
        for (i in 0 until arr.length().coerceAtMost(200)) {
            val s = arr.optString(i, "")
            if (s.isNotBlank()) out.add(s)
        }
        return out
    }

    private fun requireObject(parent: JSONObject, key: String): JSONObject =
        parent.optJSONObject(key)
            ?: throw BackupException.InvalidPayload("Backup section '$key' is malformed.")

    private fun <T> decodeArray(root: JSONObject, key: String, mapper: (JSONObject) -> T): List<T> {
        if (!root.has(key) || root.isNull(key)) return emptyList()
        val arr = root.optJSONArray(key)
            ?: throw BackupException.InvalidPayload("Backup section '$key' must be a list.")
        if (arr.length() > MAX_RECORDS_PER_TABLE) {
            throw BackupException.InvalidPayload("Backup section '$key' exceeds safe record limits.")
        }
        val list = ArrayList<T>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i)
                ?: throw BackupException.InvalidPayload("Invalid item in backup section '$key'.")
            list.add(mapper(item))
        }
        return list
    }

    private fun requireNonBlankString(obj: JSONObject, key: String, fieldLabel: String): String {
        val value = obj.optString(key, "").trim()
        if (value.isEmpty()) {
            throw BackupException.InvalidPayload("Missing required field '$fieldLabel'.")
        }
        return value
    }

    private fun requireNonNegativeLong(obj: JSONObject, key: String, fieldLabel: String): Long {
        if (!obj.has(key) || obj.isNull(key)) return 0L
        val value = try {
            obj.getLong(key)
        } catch (_: JSONException) {
            throw BackupException.InvalidPayload("Invalid numeric field '$fieldLabel'.")
        }
        if (value < 0L) {
            throw BackupException.InvalidPayload("Field '$fieldLabel' cannot be negative.")
        }
        return value
    }

    private inline fun <reified T : Enum<T>> requireEnum(raw: String, fieldLabel: String): T {
        return enumValues<T>().firstOrNull { it.name == raw }
            ?: throw BackupException.InvalidPayload("Invalid value '$raw' for '$fieldLabel'.")
    }
}
