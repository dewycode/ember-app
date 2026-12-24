package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.EmberRepository
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.model.Challenge
import com.example.data.model.HabitDay
import com.example.data.model.HabitType
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.model.ProtectMode
import com.example.data.model.StreakRun
import com.example.data.model.SupportExerciseType
import com.example.data.model.SupportSession
import com.example.data.model.SyncSummary
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WebsiteProtectionStatus
import com.example.data.security.LocalSecurityStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class EmberDashboardData(
    val profile: UserProfile,
    val habitDays: List<HabitDay>,
    val streakRuns: List<StreakRun>,
    val journalEntries: List<JournalEntry>,
    val supportSessions: List<SupportSession>,
    val challenges: List<Challenge>,
    val isGuest: Boolean = false,
    val cloudJournalSyncConsent: Boolean = false,
    val localOnlyJournalIds: Set<String> = emptySet(),
    val syncSummary: SyncSummary = SyncSummary(isGuest = isGuest)
)

data class StreakBreakdown(
    val isActive: Boolean,
    val totalSeconds: Long,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long,
    val progressToNext24h: Float,
    val remainingToNext24hLabel: String
)

class EmberViewModel(
    private val repository: EmberRepository,
    private val localSecurityStore: LocalSecurityStore,
    private val currentOwnerKey: String,
    private val initialDisplayName: String
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isMutating = MutableStateFlow(false)
    val isMutating: StateFlow<Boolean> = _isMutating.asStateFlow()

    val hasLocalPin: StateFlow<Boolean> = localSecurityStore
        .observeHasLocalPin(currentOwnerKey)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = false
        )

    val nowMillis: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1000L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = System.currentTimeMillis()
    )

    /**
     * Observes Room directly as the single source of truth for UI.
     * Works offline and in Guest Mode without requiring Firestore availability.
     */
    val uiState: StateFlow<UiState<EmberDashboardData>> = repository
        .observeDashboard(currentOwnerKey)
        .map { snapshot ->
            if (snapshot == null) {
                UiState.Loading
            } else {
                UiState.Success(
                    EmberDashboardData(
                        profile = snapshot.profile,
                        habitDays = snapshot.habitDays,
                        streakRuns = snapshot.streakRuns,
                        journalEntries = snapshot.journalEntries,
                        supportSessions = snapshot.supportSessions,
                        challenges = snapshot.challenges,
                        isGuest = snapshot.isGuest,
                        cloudJournalSyncConsent = snapshot.cloudJournalSyncConsent,
                        localOnlyJournalIds = snapshot.localOnlyJournalIds,
                        syncSummary = snapshot.syncSummary
                    )
                )
            }
        }
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing local WILLGUARD state", error)
            emit(UiState.Error(error.message ?: "Unable to load local WILLGUARD data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Lazily,
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            val result = repository.initializeSession(
                ownerKey = currentOwnerKey,
                defaultDisplayName = initialDisplayName,
                syncScope = viewModelScope
            )
            if (result.getOrNull() == true) {
                _actionMessage.value =
                    "For security, your PIN is now stored only on this device. Set a local PIN or enable device lock in Protect."
            }
        }
    }

    fun stopSync() {
        repository.stopCloudSync()
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun syncNow() {
        if (currentOwnerKey == GUEST_OWNER_KEY) return
        runMutation("Could not sync right now", successMsg = "Cloud sync complete.") {
            repository.flushPendingSync(currentOwnerKey)
        }
    }

    fun setCloudJournalSyncConsent(enabled: Boolean) {
        if (currentOwnerKey == GUEST_OWNER_KEY) return
        val msg = if (enabled) {
            "Private journal cloud sync enabled."
        } else {
            "New journal entries will remain strictly on this device."
        }
        runMutation("Could not update journal sync setting", successMsg = msg) {
            repository.setCloudJournalSyncConsent(currentOwnerKey, enabled, viewModelScope)
        }
    }

    fun deleteLocalData(onDone: () -> Unit = {}) {
        runMutation("Could not delete local data", successMsg = "Local device data deleted.", onSuccess = onDone) {
            repository.deleteLocalData(currentOwnerKey)
        }
    }

    fun deleteAccountAndLocalData(onDone: () -> Unit = {}) {
        runMutation("Could not delete cloud account data", onSuccess = onDone) {
            repository.deleteAccountAndLocalData(currentOwnerKey)
        }
    }

    fun completeOnboarding(
        startStreakNow: Boolean,
        displayName: String?,
        currentStreakStartedAtMs: Long = 0L
    ) {
        runMutation("Could not complete setup") {
            repository.completeOnboarding(
                ownerKey = currentOwnerKey,
                startStreakNow = startStreakNow,
                displayName = displayName,
                currentStreakStartedAtMs = currentStreakStartedAtMs,
                syncScope = viewModelScope
            )
        }
    }

    fun startStreak() {
        runMutation("Could not start streak") {
            repository.startStreak(currentOwnerKey, viewModelScope)
        }
    }

    fun resetStreak(reflectionNote: String, restartImmediately: Boolean) {
        runMutation("Could not reset streak", successMsg = "Streak logged to Journey history.") {
            repository.resetStreak(currentOwnerKey, reflectionNote, restartImmediately, viewModelScope)
        }
    }

    fun toggleHabit(dateKey: String, habitType: HabitType, currentDay: HabitDay?, unlockedIds: List<String>) {
        runMutation("Could not update habit") {
            repository.toggleHabit(currentOwnerKey, dateKey, habitType, currentDay, unlockedIds, viewModelScope)
        }
    }

    fun saveJournalEntry(
        existingId: String?,
        section: JournalSection,
        title: String,
        body: String,
        mood: String,
        scheduledDateKey: String,
        dueTimeLabel: String,
        reminderMinutesBefore: Long,
        unlockedIds: List<String>,
        onSaved: () -> Unit = {}
    ) {
        runMutation("Could not save entry", onSuccess = onSaved) {
            repository.saveJournalEntry(
                ownerKey = currentOwnerKey,
                existingId = existingId,
                section = section,
                title = title,
                body = body,
                mood = mood,
                scheduledDateKey = scheduledDateKey,
                dueTimeLabel = dueTimeLabel,
                reminderMinutesBefore = reminderMinutesBefore,
                existingUnlockedIds = unlockedIds,
                syncScope = viewModelScope
            )
        }
    }

    fun toggleTaskCompletion(entryId: String, completed: Boolean) {
        runMutation("Could not update task") {
            repository.toggleTaskCompletion(currentOwnerKey, entryId, completed, viewModelScope)
        }
    }

    fun deleteJournalEntry(entryId: String) {
        runMutation("Could not delete item") {
            repository.deleteJournalEntry(currentOwnerKey, entryId, viewModelScope)
        }
    }

    fun logSupportSession(
        exerciseType: SupportExerciseType,
        durationSeconds: Long,
        score: Long,
        urgeBefore: Int,
        urgeAfter: Int,
        outcomeNote: String,
        unlockedIds: List<String>,
        onSaved: () -> Unit = {}
    ) {
        runMutation("Could not save support session", successMsg = "Support session saved.", onSuccess = onSaved) {
            repository.logSupportSession(
                ownerKey = currentOwnerKey,
                exerciseType = exerciseType,
                durationSeconds = durationSeconds,
                score = score,
                urgeBefore = urgeBefore,
                urgeAfter = urgeAfter,
                outcomeNote = outcomeNote,
                existingUnlockedIds = unlockedIds,
                syncScope = viewModelScope
            )
        }
    }

    fun createChallenge(title: String, description: String, targetDays: Int, onSaved: () -> Unit = {}) {
        runMutation("Could not create challenge", onSuccess = onSaved) {
            repository.createChallenge(currentOwnerKey, title, description, targetDays, viewModelScope)
        }
    }

    fun incrementChallengeDay(challenge: Challenge) {
        runMutation("Could not update challenge") {
            repository.incrementChallengeDay(currentOwnerKey, challenge, viewModelScope)
        }
    }

    fun saveLocalPin(pin: String) {
        runMutation("Could not save local PIN", successMsg = "Local PIN saved on this device.") {
            localSecurityStore.savePin(currentOwnerKey, pin)
            repository.updateProtectSettings(
                ownerKey = currentOwnerKey,
                biometricLockEnabled = true,
                syncScope = viewModelScope
            )
        }
    }

    suspend fun verifyLocalPin(pin: String): Boolean {
        return localSecurityStore.verifyPin(currentOwnerKey, pin)
    }

    fun clearLocalPin() {
        runMutation("Could not remove local PIN", successMsg = "Local PIN removed from this device.") {
            localSecurityStore.clearPin(currentOwnerKey)
            repository.updateProtectSettings(
                ownerKey = currentOwnerKey,
                biometricLockEnabled = false,
                inAppSettingsLock = false,
                syncScope = viewModelScope
            )
        }
    }

    fun updateProtectSettings(
        protectMode: ProtectMode? = null,
        inAppSettingsLock: Boolean? = null,
        biometricLockEnabled: Boolean? = null,
        websiteStatus: WebsiteProtectionStatus? = null
    ) {
        runMutation("Could not update protection settings") {
            repository.updateProtectSettings(
                ownerKey = currentOwnerKey,
                protectMode = protectMode,
                inAppSettingsLock = inAppSettingsLock,
                biometricLockEnabled = biometricLockEnabled,
                websiteStatus = websiteStatus,
                syncScope = viewModelScope
            )
        }
    }

    fun updatePreferences(displayName: String? = null, reducedMotion: Boolean? = null) {
        runMutation("Could not save preferences", successMsg = "Preferences updated.") {
            repository.updatePreferences(currentOwnerKey, displayName, reducedMotion, viewModelScope)
        }
    }

    fun completeLesson(lessonId: String, currentIds: List<String>) {
        runMutation("Could not mark lesson complete", successMsg = "Lesson marked complete.") {
            repository.completeLesson(currentOwnerKey, lessonId, currentIds, viewModelScope)
        }
    }

    fun completeMeditation(meditationId: String, durationSeconds: Long, currentIds: List<String>, unlockedIds: List<String>) {
        runMutation("Could not save meditation", successMsg = "Meditation completed.") {
            val res = repository.completeMeditation(currentOwnerKey, meditationId, currentIds, viewModelScope)
            if (res.isSuccess) {
                repository.logSupportSession(
                    ownerKey = currentOwnerKey,
                    exerciseType = SupportExerciseType.MEDITATION,
                    durationSeconds = durationSeconds,
                    score = durationSeconds,
                    urgeBefore = 4,
                    urgeAfter = 2,
                    outcomeNote = "Completed guided meditation",
                    existingUnlockedIds = unlockedIds,
                    syncScope = viewModelScope
                )
            } else res
        }
    }

    fun syncStreakAchievements(streakDays: Long, currentIds: List<String>) {
        viewModelScope.launch {
            repository.syncStreakAchievements(currentOwnerKey, streakDays, currentIds, viewModelScope)
        }
    }

    private fun runMutation(
        fallbackError: String,
        successMsg: String? = null,
        onSuccess: () -> Unit = {},
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isMutating.value = true
            val result = block()
            _isMutating.value = false
            result.fold(
                onSuccess = {
                    if (successMsg != null) _actionMessage.value = successMsg
                    onSuccess()
                },
                onFailure = { e ->
                    _actionMessage.value = e.localizedMessage ?: fallbackError
                }
            )
        }
    }

    companion object {
        private const val TAG = "EmberVM"

        fun computeStreak(startedAtMs: Long, nowMs: Long): StreakBreakdown {
            if (startedAtMs <= 0L || nowMs <= startedAtMs) {
                return StreakBreakdown(
                    isActive = startedAtMs > 0L,
                    totalSeconds = 0L,
                    days = 0L,
                    hours = 0L,
                    minutes = 0L,
                    seconds = 0L,
                    progressToNext24h = 0f,
                    remainingToNext24hLabel = "24h 00m to next milestone"
                )
            }
            val totalSec = (nowMs - startedAtMs) / 1000L
            val days = totalSec / 86400L
            val remDay = totalSec % 86400L
            val hours = remDay / 3600L
            val minutes = (remDay % 3600L) / 60L
            val seconds = remDay % 60L
            val progress = (remDay.toFloat() / 86400f).coerceIn(0f, 1f)
            val secRemaining = 86400L - remDay
            val remH = secRemaining / 3600L
            val remM = (secRemaining % 3600L) / 60L
            return StreakBreakdown(
                isActive = true,
                totalSeconds = totalSec,
                days = days,
                hours = hours,
                minutes = minutes,
                seconds = seconds,
                progressToNext24h = progress,
                remainingToNext24hLabel = String.format(Locale.US, "%dh %02dm to next 24h", remH, remM)
            )
        }

        fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return fmt.format(Date(nowMs))
        }

        fun last7DateKeys(nowMs: Long = System.currentTimeMillis()): List<Pair<String, String>> {
            val cal = Calendar.getInstance()
            cal.timeInMillis = nowMs
            cal.add(Calendar.DAY_OF_YEAR, -6)
            val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val labelFmt = SimpleDateFormat("EEE", Locale.US)
            return List(7) {
                val pair = keyFmt.format(cal.time) to labelFmt.format(cal.time).take(2)
                cal.add(Calendar.DAY_OF_YEAR, 1)
                pair
            }
        }

        fun formatDurationShort(totalSeconds: Long): String {
            if (totalSeconds <= 0L) return "0m"
            val d = totalSeconds / 86400L
            val h = (totalSeconds % 86400L) / 3600L
            val m = (totalSeconds % 3600L) / 60L
            return when {
                d > 0 -> "${d}d ${h}h"
                h > 0 -> "${h}h ${m}m"
                else -> "${m}m"
            }
        }
    }
}
