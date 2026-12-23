package com.example

import com.example.data.local.EmberMigrationEngine
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalJournalEntryEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.model.JournalSection
import com.example.ui.screens.SupportTriggerCatalog
import com.example.ui.viewmodel.EmberViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class Prototype2CoreValidationTest {

    @Test
    fun dateKeysAndLast7HandleYearEndAndLeapYearBoundaries() {
        val prevTz = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

            // Year-end boundary: 2027-01-01 00:05 UTC
            val newYears = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(2027, Calendar.JANUARY, 1, 0, 5, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            assertEquals("2027-01-01", EmberViewModel.todayDateKey(newYears))
            val yearEndWindow = EmberViewModel.last7DateKeys(newYears).map { it.first }
            assertEquals(
                listOf(
                    "2026-12-26",
                    "2026-12-27",
                    "2026-12-28",
                    "2026-12-29",
                    "2026-12-30",
                    "2026-12-31",
                    "2027-01-01"
                ),
                yearEndWindow
            )

            // Leap-year boundary: 2024-03-01 12:00 UTC
            val leapDayNext = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                set(2024, Calendar.MARCH, 1, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val leapWindow = EmberViewModel.last7DateKeys(leapDayNext).map { it.first }
            assertEquals(
                listOf(
                    "2024-02-24",
                    "2024-02-25",
                    "2024-02-26",
                    "2024-02-27",
                    "2024-02-28",
                    "2024-02-29",
                    "2024-03-01"
                ),
                leapWindow
            )
        } finally {
            TimeZone.setDefault(prevTz)
        }
    }

    @Test
    fun computeStreakHandlesInactiveFutureAndExact24HourBoundaries() {
        val base = 1_750_000_000_000L

        val inactive = EmberViewModel.computeStreak(0L, base)
        assertFalse(inactive.isActive)
        assertEquals(0L, inactive.totalSeconds)

        val futureStart = EmberViewModel.computeStreak(base + 10_000L, base)
        assertTrue(futureStart.isActive)
        assertEquals(0L, futureStart.totalSeconds)

        val exactOneDay = EmberViewModel.computeStreak(base, base + 86_400_000L)
        assertEquals(1L, exactOneDay.days)
        assertEquals(0L, exactOneDay.hours)
        assertEquals(0L, exactOneDay.minutes)
        assertEquals(0L, exactOneDay.seconds)
        assertEquals("24h 00m to next 24h", exactOneDay.remainingToNext24hLabel)

        assertEquals("0m", EmberViewModel.formatDurationShort(0L))
        assertEquals("45m", EmberViewModel.formatDurationShort(45L * 60L))
        assertEquals("3h 10m", EmberViewModel.formatDurationShort((3L * 3600L) + (10L * 60L)))
        assertEquals("2d 4h", EmberViewModel.formatDurationShort((2L * 86400L) + (4L * 3600L)))
    }

    @Test
    fun supportTriggerFormatterOrdersDeduplicatesAndClampsTo500Chars() {
        assertEquals("", SupportTriggerCatalog.formatOutcomeNote(emptyList(), "   "))
        assertEquals("Felt calmer", SupportTriggerCatalog.formatOutcomeNote(emptyList(), "  Felt calmer  "))
        assertEquals(
            "Triggers: Stress, Late Night",
            SupportTriggerCatalog.formatOutcomeNote(listOf("Late Night", "Stress", "Unknown"), "")
        )
        assertEquals(
            "Triggers: Boredom, Fatigue | Took a short walk",
            SupportTriggerCatalog.formatOutcomeNote(setOf("Fatigue", "Boredom"), "Took a short walk")
        )
        val longNote = "a".repeat(600)
        val formatted = SupportTriggerCatalog.formatOutcomeNote(setOf("Stress"), longNote)
        assertEquals(500, formatted.length)
        assertTrue(formatted.startsWith("Triggers: Stress | "))
    }

    @Test
    fun avoidLocalOnlyJournalCollisionsReKeysWithoutOverwritingCloudIds() {
        val guest1 = sampleJournalEntity("je_shared")
        val guest2 = sampleJournalEntity("je_shared_local")
        val guest3 = sampleJournalEntity("je_unique")
        val cloudIds = setOf("je_shared", "je_shared_local")

        val resolved = EmberMigrationEngine.avoidLocalOnlyJournalCollisions(
            guestJournals = listOf(guest1, guest2, guest3),
            cloudJournalIds = cloudIds,
            targetUid = "uid_123"
        )

        assertEquals(3, resolved.size)
        val resolvedIds = resolved.map { it.id }.toSet()
        assertEquals(3, resolvedIds.size)
        assertTrue(resolvedIds.none { it in cloudIds })
        assertTrue("je_unique" in resolvedIds)
        assertTrue(resolved.all { it.ownerKey == "uid_123" })
        assertTrue(resolved.all { it.localOnly })
        assertTrue(resolved.all { it.syncStatus == LocalSyncStatus.LOCAL_ONLY.name })
    }

    private fun sampleJournalEntity(id: String) = LocalJournalEntryEntity(
        ownerKey = GUEST_OWNER_KEY,
        id = id,
        section = JournalSection.JOURNAL.name,
        title = "enc_title",
        body = "enc_body",
        mood = "Calm",
        taskCompleted = false,
        scheduledDateKey = "",
        dueTimeLabel = "",
        reminderMinutesBefore = 0L,
        createdAtMs = 1_750_000_000_000L,
        updatedAtMs = 1_750_000_000_000L,
        syncStatus = LocalSyncStatus.LOCAL_ONLY.name,
        localOnly = true
    )
}
