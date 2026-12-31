package com.example.data.study

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.StudyDefaults
import com.example.data.model.StudyMode
import com.example.data.model.StudyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.studyPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ember_study_prefs"
)

/**
 * Local-only DataStore persisting Study Mode timer goals, mode preference,
 * Pomodoro interval settings, and optional syllabus period label.
 */
class StudyPreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.studyPreferencesDataStore)

    private val dailyGoalMinutesKey = intPreferencesKey("daily_goal_minutes")
    private val defaultFocusMinutesKey = intPreferencesKey("default_focus_minutes")
    private val selectedModeKey = stringPreferencesKey("selected_mode")
    private val selectedSubjectIdKey = stringPreferencesKey("selected_subject_id")
    private val pomodoroFocusKey = intPreferencesKey("pomodoro_focus_minutes")
    private val pomodoroShortBreakKey = intPreferencesKey("pomodoro_short_break_minutes")
    private val pomodoroLongBreakKey = intPreferencesKey("pomodoro_long_break_minutes")
    private val pomodoroCyclesKey = intPreferencesKey("pomodoro_cycles")
    private val syllabusPeriodLabelKey = stringPreferencesKey("syllabus_period_label")
    private val notificationsEnabledKey = booleanPreferencesKey("study_notifications_enabled")
    private val autoStartBreaksKey = booleanPreferencesKey("auto_start_breaks")
    private val flipClockEnabledKey = booleanPreferencesKey("flip_clock_enabled")
    private val ambientSoundVolumeKey = floatPreferencesKey("ambient_sound_volume")

    val preferences: Flow<StudyPreferences> = dataStore.data.map { prefs ->
        StudyPreferences(
            dailyGoalMinutes = (prefs[dailyGoalMinutesKey] ?: StudyDefaults.DEFAULT_DAILY_GOAL_MINUTES)
                .coerceIn(15, 720),
            defaultFocusMinutes = (prefs[defaultFocusMinutesKey] ?: StudyDefaults.DEFAULT_FOCUS_MINUTES)
                .coerceIn(StudyDefaults.MIN_FOCUS_MINUTES, StudyDefaults.MAX_FOCUS_MINUTES),
            selectedMode = StudyMode.fromName(prefs[selectedModeKey]),
            selectedSubjectId = prefs[selectedSubjectIdKey]?.takeIf { it.isNotBlank() },
            pomodoroFocusMinutes = (prefs[pomodoroFocusKey] ?: StudyDefaults.DEFAULT_POMODORO_FOCUS_MINUTES)
                .coerceIn(5, 180),
            pomodoroShortBreakMinutes = (prefs[pomodoroShortBreakKey] ?: StudyDefaults.DEFAULT_POMODORO_SHORT_BREAK_MINUTES)
                .coerceIn(StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES, StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES),
            pomodoroLongBreakMinutes = (prefs[pomodoroLongBreakKey] ?: StudyDefaults.DEFAULT_POMODORO_LONG_BREAK_MINUTES)
                .coerceIn(5, 90),
            pomodoroCyclesBeforeLongBreak = (prefs[pomodoroCyclesKey] ?: StudyDefaults.DEFAULT_POMODORO_CYCLES)
                .coerceIn(StudyDefaults.MIN_POMODORO_CYCLES, StudyDefaults.MAX_POMODORO_CYCLES),
            syllabusPeriodLabel = prefs[syllabusPeriodLabelKey].orEmpty().trim().take(32),
            notificationsEnabled = prefs[notificationsEnabledKey] ?: true,
            autoStartBreaks = prefs[autoStartBreaksKey] ?: false,
            flipClockEnabled = prefs[flipClockEnabledKey] ?: false,
            ambientSoundVolume = (prefs[ambientSoundVolumeKey] ?: 0.6f).coerceIn(0f, 1f)
        )
    }

    suspend fun getSnapshot(): StudyPreferences = preferences.first()

    suspend fun updateAll(value: StudyPreferences) {
        dataStore.edit { prefs ->
            prefs[dailyGoalMinutesKey] = value.dailyGoalMinutes.coerceIn(15, 720)
            prefs[defaultFocusMinutesKey] = value.defaultFocusMinutes.coerceIn(
                StudyDefaults.MIN_FOCUS_MINUTES,
                StudyDefaults.MAX_FOCUS_MINUTES
            )
            prefs[selectedModeKey] = value.selectedMode.name
            if (value.selectedSubjectId.isNullOrBlank()) {
                prefs.remove(selectedSubjectIdKey)
            } else {
                prefs[selectedSubjectIdKey] = value.selectedSubjectId
            }
            prefs[pomodoroFocusKey] = value.pomodoroFocusMinutes.coerceIn(5, 180)
            prefs[pomodoroShortBreakKey] = value.pomodoroShortBreakMinutes.coerceIn(1, 60)
            prefs[pomodoroLongBreakKey] = value.pomodoroLongBreakMinutes.coerceIn(5, 90)
            prefs[pomodoroCyclesKey] = value.pomodoroCyclesBeforeLongBreak.coerceIn(1, 12)
            prefs[syllabusPeriodLabelKey] = value.syllabusPeriodLabel.trim().take(32)
            prefs[notificationsEnabledKey] = value.notificationsEnabled
            prefs[autoStartBreaksKey] = value.autoStartBreaks
            prefs[flipClockEnabledKey] = value.flipClockEnabled
            prefs[ambientSoundVolumeKey] = value.ambientSoundVolume.coerceIn(0f, 1f)
        }
    }

    suspend fun setSelectedMode(mode: StudyMode) {
        dataStore.edit { it[selectedModeKey] = mode.name }
    }

    suspend fun setDefaultFocusMinutes(minutes: Int) {
        dataStore.edit {
            it[defaultFocusMinutesKey] = minutes.coerceIn(
                StudyDefaults.MIN_FOCUS_MINUTES,
                StudyDefaults.MAX_FOCUS_MINUTES
            )
        }
    }

    suspend fun setSelectedSubjectId(subjectId: String?) {
        dataStore.edit { prefs ->
            if (subjectId.isNullOrBlank()) {
                prefs.remove(selectedSubjectIdKey)
            } else {
                prefs[selectedSubjectIdKey] = subjectId
            }
        }
    }

    suspend fun updateSettings(
        dailyGoalMinutes: Int,
        pomodoroFocusMinutes: Int,
        pomodoroShortBreakMinutes: Int,
        pomodoroLongBreakMinutes: Int,
        pomodoroCycles: Int,
        syllabusPeriodLabel: String,
        notificationsEnabled: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[dailyGoalMinutesKey] = dailyGoalMinutes.coerceIn(15, 720)
            prefs[pomodoroFocusKey] = pomodoroFocusMinutes.coerceIn(5, 180)
            prefs[pomodoroShortBreakKey] = pomodoroShortBreakMinutes.coerceIn(1, 60)
            prefs[pomodoroLongBreakKey] = pomodoroLongBreakMinutes.coerceIn(5, 90)
            prefs[pomodoroCyclesKey] = pomodoroCycles.coerceIn(1, 12)
            prefs[syllabusPeriodLabelKey] = syllabusPeriodLabel.trim().take(32)
            prefs[notificationsEnabledKey] = notificationsEnabled
        }
    }

    suspend fun updatePomodoroSession(
        cycles: Int,
        shortBreakMinutes: Int,
        autoStartBreaks: Boolean
    ) {
        dataStore.edit { prefs ->
            prefs[pomodoroCyclesKey] = cycles.coerceIn(
                StudyDefaults.MIN_POMODORO_CYCLES,
                StudyDefaults.MAX_POMODORO_CYCLES
            )
            prefs[pomodoroShortBreakKey] = shortBreakMinutes.coerceIn(
                StudyDefaults.MIN_POMODORO_SHORT_BREAK_MINUTES,
                StudyDefaults.MAX_POMODORO_SHORT_BREAK_MINUTES
            )
            prefs[autoStartBreaksKey] = autoStartBreaks
        }
    }

    suspend fun setFlipClockEnabled(enabled: Boolean) {
        dataStore.edit { it[flipClockEnabledKey] = enabled }
    }

    suspend fun setAmbientSoundVolume(volume: Float) {
        dataStore.edit { it[ambientSoundVolumeKey] = volume.coerceIn(0f, 1f) }
    }

    suspend fun clear() {
        dataStore.edit { it.clear() }
    }
}
