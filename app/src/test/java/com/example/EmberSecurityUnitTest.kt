package com.example

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.data.firebase.EmberRepository
import com.example.data.model.UserProfile
import com.example.data.security.LocalSecurityStore
import com.example.data.security.LockPolicy
import com.example.data.security.PinHashUtil
import com.example.ui.viewmodel.EmberViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class EmberSecurityUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun pinHashUtilUsesUniqueSaltsAndSlowPbkdf2() {
        val hash1 = PinHashUtil.hashPin("2468")
        val hash2 = PinHashUtil.hashPin("2468")

        assertNotEquals("Salted PBKDF2 hashes must differ per invocation", hash1, hash2)
        val parts = hash1.split('$')
        assertEquals(4, parts.size)
        assertTrue(parts[0] == "pbkdf2_sha256" || parts[0] == "pbkdf2_sha1")
        assertTrue((parts[1].toIntOrNull() ?: 0) >= 120_000)

        assertTrue(PinHashUtil.verifyPin("2468", hash1))
        assertTrue(PinHashUtil.verifyPin("2468", hash2))
        assertFalse(PinHashUtil.verifyPin("1357", hash1))
        // Legacy unsalted SHA-256 hash must never verify as a PBKDF2 record
        assertFalse(
            PinHashUtil.verifyPin(
                "2468",
                "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4"
            )
        )
        assertFalse(PinHashUtil.verifyPin("2468", "pbkdf2_sha256$10$00$00"))
        assertFalse(PinHashUtil.verifyPin("2468", null))
    }

    @Test
    fun localSecurityStorePersistsPerUserAndNeverStoresPlaintext() = runTest {
        val storeFile = File(tempFolder.root, "local_security_test.preferences_pb")
        val scope = TestScope(UnconfinedTestDispatcher(testScheduler))
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { storeFile }
        val store = LocalSecurityStore(dataStore)

        assertFalse(store.hasLocalPin("user_a"))
        store.savePin("user_a", "4829")

        assertTrue(store.hasLocalPin("user_a"))
        assertFalse(store.hasLocalPin("user_b"))
        assertTrue(store.verifyPin("user_a", "4829"))
        assertFalse(store.verifyPin("user_a", "0000"))
        assertFalse(store.verifyPin("user_b", "4829"))

        val prefs = dataStore.data.first().asMap().values.joinToString()
        assertFalse(prefs.contains("4829"))
        assertTrue(prefs.contains("pbkdf2_"))

        store.clearPin("user_a")
        assertFalse(store.hasLocalPin("user_a"))
        assertFalse(store.verifyPin("user_a", "4829"))
    }

    @Test
    fun lockPolicyPreventsMigrationLockoutWhilePreferringDeviceAuth() {
        // Migrated user or second-device sign-in with no local PIN and no device lock enrolled:
        // must NOT lock the user out of settings/reset.
        assertFalse(
            LockPolicy.hasActiveLock(
                inAppSettingsLock = true,
                biometricLockEnabled = true,
                hasLocalPin = false,
                canUseDeviceAuth = false
            )
        )

        // Device lock available + enabled: active and preferred over custom PIN
        assertTrue(
            LockPolicy.hasActiveLock(
                inAppSettingsLock = true,
                biometricLockEnabled = true,
                hasLocalPin = false,
                canUseDeviceAuth = true
            )
        )
        assertTrue(
            LockPolicy.shouldUseDeviceCredentialFirst(
                biometricLockEnabled = true,
                canUseDeviceAuth = true
            )
        )

        // Custom local PIN fallback when device screen lock is not available
        assertTrue(
            LockPolicy.hasActiveLock(
                inAppSettingsLock = true,
                biometricLockEnabled = false,
                hasLocalPin = true,
                canUseDeviceAuth = false
            )
        )
        assertFalse(
            LockPolicy.shouldUseDeviceCredentialFirst(
                biometricLockEnabled = true,
                canUseDeviceAuth = false
            )
        )
    }

    @Test
    fun userProfileCreateMapOmitsPinHashAndSanitizesCatalogIds() {
        val profile = UserProfile(
            userId = "uid_123",
            displayName = "Alex",
            completedLessonIds = listOf("lesson_urge_surfing", "invalid_lesson_id", "lesson_urge_surfing"),
            completedMeditationIds = listOf("med_anchor_breath", "invalid_med"),
            unlockedAchievementIds = listOf("first_24h", "bogus_achievement")
        )
        val createMap = profile.toCreateMap("uid_123")

        assertFalse("pinHash must never be written to Firestore", createMap.containsKey("pinHash"))
        assertEquals(listOf("lesson_urge_surfing"), createMap["completedLessonIds"])
        assertEquals(listOf("med_anchor_breath"), createMap["completedMeditationIds"])
        assertEquals(listOf("first_24h"), createMap["unlockedAchievementIds"])
    }

    @Test
    fun achievementThresholdQueriesSkipWhenAlreadyUnlockedAndLimitsAreBounded() {
        assertTrue(
            EmberRepository.shouldCheckAchievementThreshold(
                EmberRepository.ACHIEVEMENT_PRIVATE_REFLECTOR,
                listOf("first_24h")
            )
        )
        assertFalse(
            EmberRepository.shouldCheckAchievementThreshold(
                EmberRepository.ACHIEVEMENT_PRIVATE_REFLECTOR,
                listOf("first_24h", EmberRepository.ACHIEVEMENT_PRIVATE_REFLECTOR)
            )
        )
        assertTrue(
            EmberRepository.shouldCheckAchievementThreshold(
                EmberRepository.ACHIEVEMENT_URGE_NAVIGATOR,
                emptyList()
            )
        )
        assertFalse(
            EmberRepository.shouldCheckAchievementThreshold(
                EmberRepository.ACHIEVEMENT_URGE_NAVIGATOR,
                listOf(EmberRepository.ACHIEVEMENT_URGE_NAVIGATOR)
            )
        )
        assertEquals(180L, EmberRepository.HABIT_DAYS_LIMIT)
        assertEquals(50L, EmberRepository.STREAK_RUNS_LIMIT)
    }

    @Test
    fun streakBreakdownComputationRemainsAccurate() {
        val start = 1_700_000_000_000L
        val now = start + (2L * 86_400_000L) + (3L * 3_600_000L) + (15L * 60_000L) + 42_000L
        val breakdown = EmberViewModel.computeStreak(start, now)
        assertTrue(breakdown.isActive)
        assertEquals(2L, breakdown.days)
        assertEquals(3L, breakdown.hours)
        assertEquals(15L, breakdown.minutes)
        assertEquals(42L, breakdown.seconds)
    }
}
