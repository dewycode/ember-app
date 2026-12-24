package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ProtectMode(val label: String, val summary: String) {
    OFF("Off", "No friction applied. Tracking and urge support remain available anytime."),
    ON("On", "Balanced safeguards with confirmation prompts before streak resets or mode edits."),
    STRICT("Strict", "Maximum commitment lock. Requires cooldown reflection and PIN/lock verification to downgrade.")
}

enum class WebsiteProtectionStatus(val label: String, val detail: String) {
    UNAVAILABLE("Not available in-app", "Android restricts third-party traffic filtering without a local VPN or Private DNS profile."),
    SYSTEM_DNS_READY("System DNS guidance ready", "Use Android Private DNS in system settings for network-level filtering."),
    NOT_CONFIGURED("Not configured", "No active web filter is configured by WILLGUARD on this device.")
}

enum class JournalSection(val label: String) {
    JOURNAL("Journal"),
    NOTE("Notes"),
    TASK("Tasks"),
    SCHEDULE("Schedule")
}

enum class SupportExerciseType(
    val title: String,
    val description: String,
    val durationLabel: String
) {
    MEMORY_RECALL("Memory Recall", "Recall and tap illuminated ocean nodes in order.", "60 sec"),
    FIND_IT_FAST("Find It Fast", "Spot the target numbers in numerical sequence.", "45 sec"),
    WORD_SCRAMBLE("Word Scramble", "Unscramble calm focus words to redirect attention.", "60 sec"),
    STROOP_TEST("Stroop Test", "Select the ink color rather than the written word.", "45 sec"),
    MATH_BLITZ("Math Blitz", "Solve clean mental arithmetic prompts under pace.", "45 sec"),
    PACED_BREATHING("Paced Breathing", "4-7-8 calm cadence to settle the nervous system.", "2 min"),
    GROUNDING("Grounding", "5-4-3-2-1 sensory anchor to return to the room.", "2 min"),
    MEDITATION("Meditation", "Quiet timed mindfulness sit with gentle pacing.", "5 min")
}

enum class ChallengeStatus(val label: String) {
    ACTIVE("Active"),
    COMPLETED("Completed"),
    PAUSED("Paused")
}

enum class HabitType(val label: String, val subtitle: String, val targetMinutes: Int) {
    EXERCISE("Exercise", "Physical movement or training", 20),
    LEARNING("Learning", "Reading, study, or deliberate skill", 20),
    MINDFULNESS("Mindfulness", "Stillness, breathwork, or reflection", 10)
}

inline fun <reified T : Enum<T>> safeEnumValueOf(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name == raw } ?: default
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val streakStartedAtMs: Long = 0L,
    val bestStreakSeconds: Long = 0L,
    val previousStreakSeconds: Long = 0L,
    val protectMode: String = ProtectMode.ON.name,
    val inAppSettingsLock: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val websiteProtectionStatus: String = WebsiteProtectionStatus.NOT_CONFIGURED.name,
    val onboardingCompleted: Boolean = false,
    val reducedMotion: Boolean = false,
    val completedLessonIds: List<String> = emptyList(),
    val completedMeditationIds: List<String> = emptyList(),
    val unlockedAchievementIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val protectModeEnum: ProtectMode
        get() = safeEnumValueOf(protectMode, ProtectMode.ON)

    val websiteStatusEnum: WebsiteProtectionStatus
        get() = safeEnumValueOf(websiteProtectionStatus, WebsiteProtectionStatus.NOT_CONFIGURED)

    fun toCreateMap(
        uid: String,
        createdAtOverride: Timestamp? = null,
        updatedAtOverride: Timestamp? = null
    ): Map<String, Any> {
        return mapOf(
            "userId" to uid,
            "displayName" to displayName.take(80),
            "streakStartedAtMs" to streakStartedAtMs.coerceAtLeast(0L),
            "bestStreakSeconds" to bestStreakSeconds.coerceAtLeast(0L),
            "previousStreakSeconds" to previousStreakSeconds.coerceAtLeast(0L),
            "protectMode" to protectModeEnum.name,
            "inAppSettingsLock" to inAppSettingsLock,
            "biometricLockEnabled" to biometricLockEnabled,
            "websiteProtectionStatus" to websiteStatusEnum.name,
            "onboardingCompleted" to onboardingCompleted,
            "reducedMotion" to reducedMotion,
            "completedLessonIds" to completedLessonIds.filter { it in EmberCatalog.lessonIdSet }.distinct().take(40),
            "completedMeditationIds" to completedMeditationIds.filter { it in EmberCatalog.meditationIdSet }.distinct().take(40),
            "unlockedAchievementIds" to unlockedAchievementIds.filter { it in EmberCatalog.achievementIdSet }.distinct().take(60),
            "createdAt" to (createdAtOverride ?: FieldValue.serverTimestamp()),
            "updatedAt" to (updatedAtOverride ?: FieldValue.serverTimestamp())
        )
    }
}

@Keep
@IgnoreExtraProperties
data class HabitDay(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val exerciseDone: Boolean = false,
    val learningDone: Boolean = false,
    val mindfulnessDone: Boolean = false,
    val exerciseMinutes: Long = 0L,
    val learningMinutes: Long = 0L,
    val mindfulnessMinutes: Long = 0L,
    val trackedClean: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val completedCount: Int
        get() = listOf(exerciseDone, learningDone, mindfulnessDone).count { it }

    fun toCreateMap(
        uid: String,
        createdAtOverride: Timestamp? = null,
        updatedAtOverride: Timestamp? = null
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "dateKey" to dateKey,
        "exerciseDone" to exerciseDone,
        "learningDone" to learningDone,
        "mindfulnessDone" to mindfulnessDone,
        "exerciseMinutes" to exerciseMinutes.coerceIn(0L, 600L),
        "learningMinutes" to learningMinutes.coerceIn(0L, 600L),
        "mindfulnessMinutes" to mindfulnessMinutes.coerceIn(0L, 600L),
        "trackedClean" to trackedClean,
        "createdAt" to (createdAtOverride ?: FieldValue.serverTimestamp()),
        "updatedAt" to (updatedAtOverride ?: FieldValue.serverTimestamp())
    )
}

@Keep
@IgnoreExtraProperties
data class StreakRun(
    @DocumentId val id: String = "",
    val userId: String = "",
    val startedAtMs: Long = 0L,
    val endedAtMs: Long = 0L,
    val durationSeconds: Long = 0L,
    val reflectionNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(
        uid: String,
        createdAtOverride: Timestamp? = null,
        updatedAtOverride: Timestamp? = null
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "startedAtMs" to startedAtMs.coerceAtLeast(0L),
        "endedAtMs" to endedAtMs.coerceAtLeast(startedAtMs.coerceAtLeast(0L)),
        "durationSeconds" to durationSeconds.coerceAtLeast(0L),
        "reflectionNote" to reflectionNote.take(500),
        "createdAt" to (createdAtOverride ?: FieldValue.serverTimestamp()),
        "updatedAt" to (updatedAtOverride ?: FieldValue.serverTimestamp())
    )
}

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val section: String = JournalSection.JOURNAL.name,
    val title: String = "",
    val body: String = "",
    val mood: String = "",
    val taskCompleted: Boolean = false,
    val scheduledDateKey: String = "",
    val dueTimeLabel: String = "",
    val reminderMinutesBefore: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sectionEnum: JournalSection
        get() = safeEnumValueOf(section, JournalSection.JOURNAL)

    fun toCreateMap(
        uid: String,
        createdAtOverride: Timestamp? = null,
        updatedAtOverride: Timestamp? = null
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "section" to sectionEnum.name,
        "title" to title.take(140),
        "body" to body.take(4000),
        "mood" to mood.take(32),
        "taskCompleted" to taskCompleted,
        "scheduledDateKey" to scheduledDateKey.take(16),
        "dueTimeLabel" to dueTimeLabel.take(64),
        "reminderMinutesBefore" to reminderMinutesBefore.coerceIn(0L, 1440L),
        "createdAt" to (createdAtOverride ?: FieldValue.serverTimestamp()),
        "updatedAt" to (updatedAtOverride ?: FieldValue.serverTimestamp())
    )
}

@Keep
@IgnoreExtraProperties
data class SupportSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val exerciseType: String = SupportExerciseType.PACED_BREATHING.name,
    val durationSeconds: Long = 0L,
    val score: Long = 0L,
    val outcomeNote: String = "",
    val urgeIntensityBefore: Long = 5L,
    val urgeIntensityAfter: Long = 3L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val exerciseEnum: SupportExerciseType
        get() = safeEnumValueOf(exerciseType, SupportExerciseType.PACED_BREATHING)

    fun toCreateMap(
        uid: String,
        createdAtOverride: Timestamp? = null,
        updatedAtOverride: Timestamp? = null
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "exerciseType" to exerciseEnum.name,
        "durationSeconds" to durationSeconds.coerceIn(0L, 7200L),
        "score" to score.coerceIn(0L, 100000L),
        "outcomeNote" to outcomeNote.take(500),
        "urgeIntensityBefore" to urgeIntensityBefore.coerceIn(1L, 10L),
        "urgeIntensityAfter" to urgeIntensityAfter.coerceIn(1L, 10L),
        "createdAt" to (createdAtOverride ?: FieldValue.serverTimestamp()),
        "updatedAt" to (updatedAtOverride ?: FieldValue.serverTimestamp())
    )
}

@Keep
@IgnoreExtraProperties
data class Challenge(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val targetDays: Long = 7L,
    val completedDays: Long = 0L,
    val status: String = ChallengeStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ChallengeStatus
        get() = safeEnumValueOf(status, ChallengeStatus.ACTIVE)

    fun toCreateMap(
        uid: String,
        createdAtOverride: Timestamp? = null,
        updatedAtOverride: Timestamp? = null
    ): Map<String, Any> = mapOf(
        "userId" to uid,
        "title" to title.trim().take(120).ifEmpty { "Personal Challenge" },
        "description" to description.take(500),
        "targetDays" to targetDays.coerceIn(1L, 365L),
        "completedDays" to completedDays.coerceIn(0L, targetDays.coerceIn(1L, 365L)),
        "status" to statusEnum.name,
        "createdAt" to (createdAtOverride ?: FieldValue.serverTimestamp()),
        "updatedAt" to (updatedAtOverride ?: FieldValue.serverTimestamp())
    )
}

data class SyncSummary(
    val isGuest: Boolean = true,
    val isOnline: Boolean = true,
    val isSyncing: Boolean = false,
    val pendingCount: Int = 0,
    val lastSyncedAtMs: Long = 0L,
    val lastError: String? = null
)

enum class MergeStrategy {
    UPLOAD_GUEST,
    MERGE_COMBINE,
    KEEP_CLOUD_ONLY,
    REPLACE_CLOUD_WITH_GUEST
}

enum class MigrationPhase {
    IDLE,
    DETECTING,
    AWAITING_DECISION,
    UPLOADING,
    VERIFYING,
    FINALIZING,
    COMPLETED,
    FAILED
}

data class AccountDataSummary(
    val hasProfile: Boolean = false,
    val streakActive: Boolean = false,
    val bestStreakSeconds: Long = 0L,
    val habitDaysCount: Int = 0,
    val streakRunsCount: Int = 0,
    val journalCount: Int = 0,
    val supportSessionsCount: Int = 0,
    val challengesCount: Int = 0,
    val lessonsCount: Int = 0,
    val meditationsCount: Int = 0,
    val achievementsCount: Int = 0
) {
    val hasAnyMeaningfulData: Boolean
        get() = hasProfile && (
            streakActive ||
                bestStreakSeconds > 0L ||
                habitDaysCount > 0 ||
                streakRunsCount > 0 ||
                journalCount > 0 ||
                supportSessionsCount > 0 ||
                challengesCount > 0 ||
                lessonsCount > 0 ||
                meditationsCount > 0 ||
                achievementsCount > 0
            )

    val totalRecordCount: Int
        get() = habitDaysCount + streakRunsCount + journalCount + supportSessionsCount + challengesCount
}

data class MigrationUiState(
    val phase: MigrationPhase = MigrationPhase.IDLE,
    val targetUid: String = "",
    val targetEmail: String = "",
    val guestSummary: AccountDataSummary = AccountDataSummary(),
    val cloudSummary: AccountDataSummary = AccountDataSummary(),
    val cloudHasExistingData: Boolean = false,
    val selectedStrategy: MergeStrategy = MergeStrategy.MERGE_COMBINE,
    val includePrivateJournal: Boolean = false,
    val totalItems: Int = 0,
    val completedItems: Int = 0,
    val statusLabel: String = "",
    val errorMessage: String? = null
)

data class LessonItem(
    val id: String,
    val title: String,
    val category: String,
    val readMinutes: Int,
    val summary: String,
    val paragraphs: List<String>,
    val keyTakeaway: String
)

data class MeditationGuide(
    val id: String,
    val title: String,
    val focus: String,
    val durationMinutes: Int,
    val cadenceDescription: String,
    val prompt: String
)

data class MilestoneSpec(
    val id: String,
    val title: String,
    val requiredDays: Int,
    val description: String
)

data class AchievementSpec(
    val id: String,
    val title: String,
    val category: String,
    val criteriaDescription: String,
    val guidance: String
)

object EmberCatalog {
    val milestones = listOf(
        MilestoneSpec("m_1", "First Day", 1, "Complete 24 hours of intentional self-control."),
        MilestoneSpec("m_3", "72-Hour Reset", 3, "Cross the initial impulse threshold."),
        MilestoneSpec("m_7", "One Full Week", 7, "Seven consecutive days of steady rhythm."),
        MilestoneSpec("m_14", "Two-Week Anchor", 14, "Habits begin replacing old cue-response loops."),
        MilestoneSpec("m_30", "Thirty Days", 30, "A full monthly cycle of deliberate discipline."),
        MilestoneSpec("m_90", "Ninety-Day Foundation", 90, "Deep neural and behavioral baseline shift.")
    )

    val achievements = listOf(
        AchievementSpec("first_24h", "First 24 Hours", "Streak", "Reach 1 full day on an active streak.", "Begin your streak from Today and hold steady through your first day."),
        AchievementSpec("seven_days", "Seven-Day Rhythm", "Streak", "Hold a streak for 7 consecutive days.", "Use daily habits and urge support to build momentum across one full week."),
        AchievementSpec("thirty_days", "Thirty-Day Horizon", "Streak", "Hold a streak for 30 consecutive days.", "Stay anchored through one complete month of focused recovery."),
        AchievementSpec("urge_navigator", "Pause & Redirect", "Support", "Complete 3 Urge Support sessions.", "Open Urge Support whenever a craving rises and complete a cognitive or breathing reset."),
        AchievementSpec("habit_trifecta", "Balanced Day", "Habits", "Complete Exercise, Learning, and Mindfulness in one day.", "Check off all three daily habit anchors on the Today dashboard."),
        AchievementSpec("private_reflector", "Clear Mind", "Journal", "Write 3 private journal or reflection entries.", "Capture triggers, patterns, or wins inside your Journal.")
    )

    val lessons = listOf(
        LessonItem(
            id = "lesson_urge_surfing",
            title = "Urge Surfing: Riding the 15-Minute Wave",
            category = "Neurobiology",
            readMinutes = 4,
            summary = "How cravings peak and subside when observed without acting on them.",
            paragraphs = listOf(
                "An urge often feels permanent at the moment it arrives, yet physiologically most acute craving waves rise, crest, and subside within 10 to 20 minutes if they are not reinforced.",
                "Fighting an urge with pure white-knuckle suppression can amplify mental noise. Instead, naming the physical sensation—restlessness, chest tightness, mental bargaining—creates cognitive distance.",
                "Pairing a 60-second attention shift (such as paced breathing or a visual scan exercise) with physical movement allows your prefrontal cortex to regain executive control."
            ),
            keyTakeaway = "You do not have to win the whole week in this minute—only hold space for the next 10 minutes."
        ),
        LessonItem(
            id = "lesson_cue_routine",
            title = "Designing Friction Around Late-Night Cues",
            category = "Environment",
            readMinutes = 3,
            summary = "Practical environmental shifts that reduce reliance on exhausted willpower.",
            paragraphs = listOf(
                "Decision fatigue peaks late in the evening. Relying solely on willpower at 11:30 PM puts the burden on your most depleted mental state.",
                "Identify your highest-risk context—boredom after work, solitary scrolling in bed, or stress—and insert a single physical barrier: charging devices outside the bedroom or switching to Strict Protect mode.",
                "Replace the empty slot with a predetermined low-friction routine: a book, warm tea, or a 5-minute journal check-in."
            ),
            keyTakeaway = "Environment design protects future you before willpower is tested."
        ),
        LessonItem(
            id = "lesson_dopamine_baseline",
            title = "Restoring Sensitivity to Everyday Effort",
            category = "Habits",
            readMinutes = 5,
            summary = "Why supernormal digital stimulation flattens ordinary motivation.",
            paragraphs = listOf(
                "High-intensity, effortless stimulation spikes dopamine rapidly and triggers a compensatory dip below baseline, making ordinary reading, training, or conversation feel dull.",
                "During recovery, mild boredom or restlessness is not a sign that something is wrong—it is the nervous system recalibrating its baseline.",
                "Consistent low-stimulation anchors—a brisk walk, deliberate learning, and unhurried stillness—rebuild satisfaction from real-world effort."
            ),
            keyTakeaway = "Calm stillness is the soil where genuine drive returns."
        ),
        LessonItem(
            id = "lesson_lapse_recovery",
            title = "Breaking the Abstinence Violation Spiral",
            category = "Mindset",
            readMinutes = 4,
            summary = "Why shame fuels relapses and how objective reflection stops a slip.",
            paragraphs = listOf(
                "A single setback becomes a prolonged spiral only when self-criticism convinces you that previous progress was erased.",
                "Nothing you built—every day of neural recalibration, every completed habit, every lesson learned—disappears overnight.",
                "Treat any reset like an engineer reviewing flight telemetry: log the antecedent trigger calmly, tighten one environmental safeguard, and restart immediately."
            ),
            keyTakeaway = "Objective curiosity outperforms shame every time."
        )
    )

    val meditations = listOf(
        MeditationGuide(
            id = "med_anchor_breath",
            title = "Ocean Tide Breath",
            focus = "Down-regulate acute restlessness",
            durationMinutes = 3,
            cadenceDescription = "4s inhale • 2s pause • 6s exhale",
            prompt = "Notice the contact of your feet on the floor. Let each exhale lengthen slightly longer than the inhale."
        ),
        MeditationGuide(
            id = "med_body_scan",
            title = "Quiet Horizon Scan",
            focus = "Release jaw, shoulder, and chest tension",
            durationMinutes = 5,
            cadenceDescription = "Natural unforced rhythm",
            prompt = "Move attention slowly from forehead to jaw, shoulders, hands, and chest without trying to fix anything."
        ),
        MeditationGuide(
            id = "med_evening_reset",
            title = "Evening Decompression",
            focus = "Close the day cleanly before sleep",
            durationMinutes = 8,
            cadenceDescription = "Slow nasal breathing",
            prompt = "Set down unfinished mental loops for tomorrow. Acknowledge one steady choice you made today."
        )
    )

    val motivationalQuotes = listOf(
        "Discipline is choosing what you want most over what interrupts right now.",
        "Calm focus compounds quietly—one ordinary day at a time.",
        "Notice the impulse, breathe through the crest, and keep your promise to tomorrow.",
        "Clarity grows in the space between stimulus and response."
    )

    val lessonIdSet: Set<String> by lazy { lessons.mapTo(HashSet()) { it.id } }
    val meditationIdSet: Set<String> by lazy { meditations.mapTo(HashSet()) { it.id } }
    val achievementIdSet: Set<String> by lazy { achievements.mapTo(HashSet()) { it.id } }
}
