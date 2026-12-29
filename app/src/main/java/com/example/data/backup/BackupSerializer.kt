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
