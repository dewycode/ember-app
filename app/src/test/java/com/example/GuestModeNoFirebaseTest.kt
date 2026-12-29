package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.EmberRepository
import com.example.data.local.AndroidConnectivityMonitor
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.model.HabitType
import com.example.data.model.JournalSection
import com.example.data.model.LocalTimestamp
import com.example.data.security.AppSessionStore
import com.example.data.security.LocalSecurityStore
import com.example.data.security.SoftwareAesFieldCipher
import com.example.ui.EmberAppRoot
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuestModeNoFirebaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appLaunchesDirectlyIntoTodayWithoutAuthGateWhenOnboardingComplete() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = EmberDatabase.getInstance(context)
        val repo = EmberRepository(
            localDb = db,
            cipher = SoftwareAesFieldCipher(ByteArray(32) { idx -> (idx + 3).toByte() }),
            localSecurityStore = LocalSecurityStore(context),
            sessionStore = AppSessionStore(context),
            connectivityMonitor = AndroidConnectivityMonitor(context)
        )
        runBlocking {
            assertTrue(repo.initializeSession(GUEST_OWNER_KEY, "Morgan").isSuccess)
            assertTrue(
                repo.completeOnboarding(
                    ownerKey = GUEST_OWNER_KEY,
                    startStreakNow = true,
                    displayName = "Morgan"
                ).isSuccess
            )
            assertTrue(
                repo.toggleHabit(
                    ownerKey = GUEST_OWNER_KEY,
                    dateKey = "2026-12-24",
                    habitType = HabitType.EXERCISE,
                    currentDay = null,
                    unlockedIds = emptyList()
                ).isSuccess
            )
            assertTrue(
                repo.saveJournalEntry(
                    ownerKey = GUEST_OWNER_KEY,
                    existingId = null,
                    section = JournalSection.JOURNAL,
                    title = "Local Entry",
                    body = "Saved directly in Room without any account.",
                    mood = "Calm",
                    scheduledDateKey = "",
                    dueTimeLabel = "",
                    reminderMinutesBefore = 0L,
                    existingUnlockedIds = emptyList()
                ).isSuccess
            )
        }

        composeRule.setContent {
            EmberAppRoot()
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            runCatching {
                composeRule.onNodeWithText("Daily Habits").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        assertFalse(
            "Sign-in screen must never appear",
            runCatching {
                composeRule.onNodeWithText("Continue with Google").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        )

        val snapshot = runBlocking {
            repo.observeDashboard(GUEST_OWNER_KEY).filterNotNull().first()
        }
        assertEquals("Morgan", snapshot.profile.displayName)
        assertTrue(snapshot.profile.streakStartedAtMs > 0L)
        assertEquals(1, snapshot.habitDays.count { it.exerciseDone })
        assertEquals("Local Entry", snapshot.journalEntries.firstOrNull()?.title)
    }

    @Test
    fun localTimestampPreservesDateRoundTripAndOrdering() {
        val t1 = LocalTimestamp(Date(1_700_000_000_123L))
        val t2 = LocalTimestamp(Date(1_700_000_001_456L))
        assertEquals(1_700_000_000_123L, t1.toDate().time)
        assertTrue(t1 < t2)
        assertNotNull(EmberDatabase.getInstance(ApplicationProvider.getApplicationContext()))
    }
}
