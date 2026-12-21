package com.example.data.model

/**
 * Sample preview fixtures strictly for Compose @Preview rendering.
 * Never referenced in production repositories, ViewModels, or Firestore initialization.
 */
object SamplePreviewData {
    val previewProfile = UserProfile(
        id = "preview_uid",
        userId = "preview_uid",
        displayName = "Morgan",
        streakStartedAtMs = System.currentTimeMillis() - (12L * 86_400_000L + 5L * 3_600_000L),
        bestStreakSeconds = 21L * 86_400L,
        previousStreakSeconds = 9L * 86_400L,
        protectMode = ProtectMode.ON.name,
        inAppSettingsLock = true,
        biometricLockEnabled = false,
        websiteProtectionStatus = WebsiteProtectionStatus.SYSTEM_DNS_READY.name,
        onboardingCompleted = true,
        reducedMotion = false,
        completedLessonIds = listOf("lesson_urge_surfing", "lesson_cue_routine"),
        completedMeditationIds = listOf("med_anchor_breath"),
        unlockedAchievementIds = listOf("first_24h", "seven_days")
    )

    val previewTodayHabit = HabitDay(
        id = "2026-12-15",
        userId = "preview_uid",
        dateKey = "2026-12-15",
        exerciseDone = true,
        learningDone = true,
        mindfulnessDone = false,
        exerciseMinutes = 30,
        learningMinutes = 25,
        mindfulnessMinutes = 0,
        trackedClean = true
    )

    val previewJournalEntries = listOf(
        JournalEntry(
            id = "j1",
            userId = "preview_uid",
            section = JournalSection.JOURNAL.name,
            title = "Steady afternoon focus",
            body = "Switched phone to grayscale at 8 PM and read twenty pages instead of scrolling.",
            mood = "Calm"
        ),
        JournalEntry(
            id = "j2",
            userId = "preview_uid",
            section = JournalSection.TASK.name,
            title = "Leave charger outside bedroom",
            body = "Evening anchor routine",
            taskCompleted = true
        )
    )
}
