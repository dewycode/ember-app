package com.example.data.onboarding

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.onboardingPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ember_onboarding"
)

data class OnboardingPreferences(
    val completed: Boolean = false,
    val skipped: Boolean = false,
    val personalIntention: String = "",
    val startingFocus: String = "",
    val currentStep: Int = 0,
    val privateDnsSetupOpened: Boolean = false
)

/**
 * Local-only DataStore persisting onboarding completion status, optional personal intention,
 * optional starting focus selection, and in-progress step index so onboarding survives
 * rotation, backgrounding, and returning from Android Settings.
 *
 * Strictly on-device. Never synchronized to any external server.
 */
class OnboardingPreferencesStore internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.applicationContext.onboardingPreferencesDataStore)

    private val completedKey = booleanPreferencesKey("onboarding_completed")
    private val skippedKey = booleanPreferencesKey("onboarding_skipped")
    private val personalIntentionKey = stringPreferencesKey("personal_intention")
    private val startingFocusKey = stringPreferencesKey("starting_focus")
    private val currentStepKey = intPreferencesKey("onboarding_step")
    private val privateDnsSetupOpenedKey = booleanPreferencesKey("private_dns_setup_opened")

    val preferences: Flow<OnboardingPreferences> = dataStore.data.map { prefs ->
        OnboardingPreferences(
            completed = prefs[completedKey] ?: false,
            skipped = prefs[skippedKey] ?: false,
            personalIntention = prefs[personalIntentionKey].orEmpty(),
            startingFocus = prefs[startingFocusKey].orEmpty(),
            currentStep = (prefs[currentStepKey] ?: 0).coerceIn(0, MAX_STEP_INDEX),
            privateDnsSetupOpened = prefs[privateDnsSetupOpenedKey] ?: false
        )
    }

    suspend fun saveIntentionAndFocus(intention: String, startingFocus: String) {
        val cleanIntention = intention.trim().take(MAX_INTENTION_LENGTH)
        val cleanFocus = startingFocus.trim().take(MAX_FOCUS_LENGTH)
        dataStore.edit { prefs ->
            prefs[personalIntentionKey] = cleanIntention
            prefs[startingFocusKey] = cleanFocus
        }
    }

    suspend fun saveCurrentStep(step: Int) {
        dataStore.edit { prefs ->
            prefs[currentStepKey] = step.coerceIn(0, MAX_STEP_INDEX)
        }
    }

    suspend fun markPrivateDnsSetupOpened() {
        dataStore.edit { prefs ->
            prefs[privateDnsSetupOpenedKey] = true
        }
    }

    suspend fun markCompleted(
        skipped: Boolean,
        intention: String? = null,
        startingFocus: String? = null
    ) {
        dataStore.edit { prefs ->
            prefs[completedKey] = true
            prefs[skippedKey] = skipped
            prefs[currentStepKey] = 0
            if (intention != null) {
                prefs[personalIntentionKey] = intention.trim().take(MAX_INTENTION_LENGTH)
            }
            if (startingFocus != null) {
                prefs[startingFocusKey] = startingFocus.trim().take(MAX_FOCUS_LENGTH)
            }
        }
    }

    suspend fun clear() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    companion object {
        const val MAX_STEP_INDEX = 4
        const val MAX_INTENTION_LENGTH = 500
        const val MAX_FOCUS_LENGTH = 60

        val STARTING_FOCUS_OPTIONS: List<String> = listOf(
            "Late-night scrolling",
            "Morning focus",
            "Presence offline"
        )
    }
}
