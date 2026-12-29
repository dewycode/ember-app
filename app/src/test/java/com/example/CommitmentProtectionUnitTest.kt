package com.example

import com.example.data.commitment.CommitmentProtectionRepository
import com.example.data.commitment.PermissionProbe
import com.example.data.commitment.ProtectionNotifier
import com.example.data.local.CommitmentLocalStore
import com.example.data.local.CommitmentRecordDao
import com.example.data.local.CommitmentRecordEntity
import com.example.data.local.PermissionInterruptionDao
import com.example.data.local.PermissionInterruptionEntity
import com.example.data.local.PermissionStatusDao
import com.example.data.local.PermissionStatusEntity
import com.example.data.model.AlertDeduplicationPolicy
import com.example.data.model.CommitmentCalculator
import com.example.data.model.CommitmentDuration
import com.example.data.model.CommitmentStatus
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionProbeResult
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.ProtectionReadiness
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommitmentProtectionUnitTest {

    private class InMemoryCommitmentStore : CommitmentLocalStore {
        val recordFlow = MutableStateFlow<CommitmentRecordEntity?>(null)
        val statusFlow = MutableStateFlow<Map<String, PermissionStatusEntity>>(emptyMap())
        val interruptionsFlow = MutableStateFlow<List<PermissionInterruptionEntity>>(emptyList())

        private val recordDao = object : CommitmentRecordDao {
            override fun observe(id: String): Flow<CommitmentRecordEntity?> = recordFlow
            override suspend fun get(id: String): CommitmentRecordEntity? = recordFlow.value
            override suspend fun upsert(entity: CommitmentRecordEntity) {
                recordFlow.value = entity
            }

            override suspend fun deleteAll() {
                recordFlow.value = null
            }
        }

        private val statusDao = object : PermissionStatusDao {
            override fun observeAll(): Flow<List<PermissionStatusEntity>> =
                statusFlow.map { it.values.toList() }

            override suspend fun getAll(): List<PermissionStatusEntity> =
                statusFlow.value.values.toList()

            override suspend fun get(type: String): PermissionStatusEntity? =
                statusFlow.value[type]

            override suspend fun upsert(entity: PermissionStatusEntity) {
                statusFlow.value = statusFlow.value + (entity.permissionType to entity)
            }

            override suspend fun upsertAll(entities: List<PermissionStatusEntity>) {
                val next = statusFlow.value.toMutableMap()
                entities.forEach { next[it.permissionType] = it }
                statusFlow.value = next
            }

            override suspend fun deleteAll() {
                statusFlow.value = emptyMap()
            }
        }

        private val interruptionDao = object : PermissionInterruptionDao {
            override fun observeRecent(limit: Int): Flow<List<PermissionInterruptionEntity>> =
                interruptionsFlow.map { list ->
                    list.sortedByDescending { it.detectedAtMs }.take(limit)
                }

            override suspend fun getOpenForPermission(type: String): PermissionInterruptionEntity? =
                interruptionsFlow.value.firstOrNull { it.permissionType == type && it.restoredAtMs == null }

            override suspend fun getAllOpen(): List<PermissionInterruptionEntity> =
                interruptionsFlow.value.filter { it.restoredAtMs == null }

            override suspend fun upsert(entity: PermissionInterruptionEntity) {
                val next = interruptionsFlow.value.filterNot { it.id == entity.id } + entity
                interruptionsFlow.value = next
            }

            override suspend fun resolveOpenForPermission(type: String, restoredAtMs: Long) {
                interruptionsFlow.value = interruptionsFlow.value.map { item ->
                    if (item.permissionType == type && item.restoredAtMs == null) {
                        item.copy(restoredAtMs = restoredAtMs)
                    } else {
                        item
                    }
                }
            }

            override suspend fun trimOldEntries(keepCount: Int) {
                interruptionsFlow.value = interruptionsFlow.value
                    .sortedByDescending { it.detectedAtMs }
                    .take(keepCount)
            }

            override suspend fun deleteAll() {
                interruptionsFlow.value = emptyList()
            }
        }

        override fun commitmentRecordDao(): CommitmentRecordDao = recordDao
        override fun permissionStatusDao(): PermissionStatusDao = statusDao
        override fun permissionInterruptionDao(): PermissionInterruptionDao = interruptionDao
    }

    private class FakePermissionProbe(
        initial: Map<ProtectionPermissionType, PermissionProbeResult> = defaultActiveMap()
    ) : PermissionProbe {
        var states: MutableMap<ProtectionPermissionType, PermissionProbeResult> = initial.toMutableMap()

        override fun checkAll(): Map<ProtectionPermissionType, PermissionProbeResult> =
            ProtectionPermissionType.entries.associateWith { check(it) }

        override fun check(type: ProtectionPermissionType): PermissionProbeResult =
            states[type] ?: PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Unconfigured fake state"
            )

        companion object {
            fun defaultActiveMap(): Map<ProtectionPermissionType, PermissionProbeResult> =
                ProtectionPermissionType.entries.associateWith { type ->
                    PermissionProbeResult(
                        state = PermissionHealthState.ACTIVE,
                        detail = "${type.displayName} active",
                        isDeviceOwnerSupported = false
                    )
                }
        }
    }

    private class FakeNotifier : ProtectionNotifier {
        data class SentAlert(
            val type: ProtectionPermissionType,
            val state: PermissionHealthState,
            val detail: String
        )

        val sentAlerts = mutableListOf<SentAlert>()
        val cancelledTypes = mutableListOf<ProtectionPermissionType>()
        val completedDurations = mutableListOf<Int>()
        var canDeliver: Boolean = true

        override fun notifyInterruption(
            type: ProtectionPermissionType,
            state: PermissionHealthState,
            detail: String
        ): Boolean {
            if (!canDeliver) return false
            sentAlerts += SentAlert(type, state, detail)
            return true
        }

        override fun notifyCommitmentCompleted(durationDays: Int): Boolean {
            if (!canDeliver) return false
            completedDurations += durationDays
            return true
        }

        override fun cancelAlert(type: ProtectionPermissionType) {
            cancelledTypes += type
        }
    }

    private fun createRepo(
        store: InMemoryCommitmentStore,
        probe: FakePermissionProbe,
        notifier: FakeNotifier,
        nowMsRef: LongArray
    ): CommitmentProtectionRepository {
        var seq = 0
        return CommitmentProtectionRepository(
            store = store,
            probe = probe,
            notifier = notifier,
            clock = { nowMsRef[0] },
            idGenerator = { "int_${++seq}" },
            alertCooldownMs = AlertDeduplicationPolicy.DEFAULT_COOLDOWN_MS
        )
    }

    @Test
    fun allFiveDurations_calculateExactStartEndAndRemainingTime() = runTest {
        val expectedDays = listOf(3, 7, 15, 30, 90)
        assertEquals(expectedDays, CommitmentDuration.entries.map { it.days })

        for (duration in CommitmentDuration.entries) {
            val store = InMemoryCommitmentStore()
            val probe = FakePermissionProbe()
            val notifier = FakeNotifier()
            val now = longArrayOf(1_700_000_000_000L)
            val repo = createRepo(store, probe, notifier, now)

            val config = repo.activateCommitment(
                duration = duration,
                enabledPermissions = ProtectionPermissionType.entries.toSet(),
                accessibilityDisclosureAccepted = true
            )

            assertEquals(CommitmentStatus.ACTIVE, config.status)
            assertEquals(duration.days, config.durationDays)
            assertEquals(duration.durationMs, config.endAtMs - config.startAtMs)

            // Advance 1 day + 2 hours
            now[0] += CommitmentDuration.MILLIS_PER_DAY + (2 * CommitmentDuration.MILLIS_PER_HOUR)
            val snapshot = repo.observeDashboard().first()
            assertEquals(duration.days - 2, snapshot.timer.remainingDays)
            assertEquals(22, snapshot.timer.remainingHours)
            assertFalse(snapshot.timer.isExpired)
            assertEquals(ProtectionReadiness.READY, snapshot.readiness)
        }
    }

    @Test
    fun appRestartAndReboot_preserveCommitmentFromPersistedTimestamps() = runTest {
        val store = InMemoryCommitmentStore()
        val probe = FakePermissionProbe()
        val notifier = FakeNotifier()
        val now = longArrayOf(1_700_000_000_000L)

        // Session 1 starts a 30-day commitment
        val repo1 = createRepo(store, probe, notifier, now)
        val started = repo1.activateCommitment(
            duration = CommitmentDuration.DAYS_30,
            enabledPermissions = setOf(
                ProtectionPermissionType.USAGE_ACCESS,
                ProtectionPermissionType.NOTIFICATIONS
            ),
            accessibilityDisclosureAccepted = false
        )

        // Simulate app restart & device reboot 10 days later (fresh repository instance)
        now[0] += 10L * CommitmentDuration.MILLIS_PER_DAY
        val repo2 = createRepo(store, probe, notifier, now)
        repo2.evaluateAndRecordPermissions(source = "boot_completed")
        val afterReboot = repo2.observeDashboard().first()

        assertEquals(CommitmentStatus.ACTIVE, afterReboot.config.status)
        assertEquals(started.startAtMs, afterReboot.config.startAtMs)
        assertEquals(started.endAtMs, afterReboot.config.endAtMs)
        assertEquals(20, afterReboot.timer.remainingDays)
        assertEquals(0, afterReboot.timer.remainingHours)
        assertEquals(1f / 3f, afterReboot.timer.progressFraction, 0.001f)
    }

    @Test
    fun accessibilityStates_requireExplicitConsentAndHandleUnboundAndErrors() = runTest {
        val store = InMemoryCommitmentStore()
        val probe = FakePermissionProbe()
        val notifier = FakeNotifier()
        val now = longArrayOf(1_700_000_000_000L)
        val repo = createRepo(store, probe, notifier, now)

        // Without consent, Accessibility is NOT silently added to monitored set
        val noConsent = repo.activateCommitment(
            duration = CommitmentDuration.DAYS_7,
            enabledPermissions = setOf(ProtectionPermissionType.ACCESSIBILITY),
            accessibilityDisclosureAccepted = false
        )
        assertFalse(ProtectionPermissionType.ACCESSIBILITY in noConsent.enabledPermissions)

        // With consent, Accessibility is monitored
        repo.activateCommitment(
            duration = CommitmentDuration.DAYS_7,
            enabledPermissions = setOf(ProtectionPermissionType.ACCESSIBILITY),
            accessibilityDisclosureAccepted = true
        )

        // Enabled in Settings but not connected -> NEEDS_ATTENTION (never ACTIVE)
        probe.states[ProtectionPermissionType.ACCESSIBILITY] = PermissionProbeResult(
            state = PermissionHealthState.NEEDS_ATTENTION,
            detail = "Service unbound"
        )
        repo.evaluateAndRecordPermissions("app_resume")
        var snapshot = repo.observeDashboard().first()
        assertEquals(ProtectionReadiness.ATTENTION_NEEDED, snapshot.readiness)
        assertTrue(snapshot.shouldShowWarningBanner)

        // System error -> UNABLE_TO_VERIFY (never ACTIVE)
        probe.states[ProtectionPermissionType.ACCESSIBILITY] = PermissionProbeResult(
            state = PermissionHealthState.UNABLE_TO_VERIFY,
            detail = "Restricted"
        )
        repo.evaluateAndRecordPermissions("app_resume")
        snapshot = repo.observeDashboard().first()
        assertEquals(
            PermissionHealthState.UNABLE_TO_VERIFY,
            snapshot.permissionStatuses.first { it.type == ProtectionPermissionType.ACCESSIBILITY }.state
        )

        // Disabled -> INTERRUPTED
        probe.states[ProtectionPermissionType.ACCESSIBILITY] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Turned off"
        )
        repo.evaluateAndRecordPermissions("accessibility_unbound")
        snapshot = repo.observeDashboard().first()
        assertEquals(ProtectionReadiness.INTERRUPTED, snapshot.readiness)
    }

    @Test
    fun usageAccessDeviceAdminAndNotifications_transitionsAndHonestDeviceOwnerFlag() = runTest {
        val store = InMemoryCommitmentStore()
        val probe = FakePermissionProbe()
        val notifier = FakeNotifier()
        val now = longArrayOf(1_700_000_000_000L)
        val repo = createRepo(store, probe, notifier, now)

        repo.activateCommitment(
            duration = CommitmentDuration.DAYS_15,
            enabledPermissions = setOf(
                ProtectionPermissionType.USAGE_ACCESS,
                ProtectionPermissionType.DEVICE_ADMIN,
                ProtectionPermissionType.NOTIFICATIONS
            ),
            accessibilityDisclosureAccepted = false
        )

        // Revoke Usage Access, disable Device Admin, mute Notification channel
        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Revoked"
        )
        probe.states[ProtectionPermissionType.DEVICE_ADMIN] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Deactivated",
            isDeviceOwnerSupported = false
        )
        probe.states[ProtectionPermissionType.NOTIFICATIONS] = PermissionProbeResult(
            state = PermissionHealthState.NEEDS_ATTENTION,
            detail = "Alert channel muted"
        )
        repo.evaluateAndRecordPermissions("periodic_worker")

        val snap = repo.observeDashboard().first()
        assertEquals(3, snap.interruptedMonitoredPermissions.size)
        val adminRecord = snap.permissionStatuses.first { it.type == ProtectionPermissionType.DEVICE_ADMIN }
        assertFalse(adminRecord.isDeviceOwnerSupported)
        // Notifications self-alert must not attempt to notify itself
        assertFalse(notifier.sentAlerts.any { it.type == ProtectionPermissionType.NOTIFICATIONS })
        // Usage Access & Device Admin alerts should fire
        assertTrue(notifier.sentAlerts.any { it.type == ProtectionPermissionType.USAGE_ACCESS })
        assertTrue(notifier.sentAlerts.any { it.type == ProtectionPermissionType.DEVICE_ADMIN })

        // Verify NOT_SUPPORTED is respected without falsely flagging as INTERRUPTED
        probe.states[ProtectionPermissionType.DEVICE_ADMIN] = PermissionProbeResult(
            state = PermissionHealthState.NOT_SUPPORTED,
            detail = "Not available"
        )
        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.ACTIVE,
            detail = "Restored"
        )
        probe.states[ProtectionPermissionType.NOTIFICATIONS] = PermissionProbeResult(
            state = PermissionHealthState.ACTIVE,
            detail = "Enabled"
        )
        repo.evaluateAndRecordPermissions("app_resume")
        val after = repo.observeDashboard().first()
        assertEquals(ProtectionReadiness.READY, after.readiness)
        assertFalse(after.shouldShowWarningBanner)
    }

    @Test
    fun alertCooldown_preventsDuplicateSpamAndResetsUponRestoration() = runTest {
        val store = InMemoryCommitmentStore()
        val probe = FakePermissionProbe()
        val notifier = FakeNotifier()
        val now = longArrayOf(1_700_000_000_000L)
        val repo = createRepo(store, probe, notifier, now)

        repo.activateCommitment(
            duration = CommitmentDuration.DAYS_7,
            enabledPermissions = setOf(ProtectionPermissionType.USAGE_ACCESS),
            accessibilityDisclosureAccepted = false
        )

        // First interruption triggers 1 alert
        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Revoked"
        )
        repo.evaluateAndRecordPermissions("periodic_worker")
        assertEquals(1, notifier.sentAlerts.size)

        // Rechecking 1 hour later -> suppressed by 6h cooldown
        now[0] += CommitmentDuration.MILLIS_PER_HOUR
        repo.evaluateAndRecordPermissions("periodic_worker")
        assertEquals(1, notifier.sentAlerts.size)
        // Interruption history should NOT duplicate open row
        assertEquals(1, repo.observeDashboard().first().interruptions.size)

        // Rechecking after 6 hours -> allowed to remind once
        now[0] += 5L * CommitmentDuration.MILLIS_PER_HOUR
        repo.evaluateAndRecordPermissions("periodic_worker")
        assertEquals(2, notifier.sentAlerts.size)

        // Restore permission -> clears alert, resolves history with restoredAtMs, resets cooldown
        now[0] += 10L * CommitmentDuration.MILLIS_PER_MINUTE
        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.ACTIVE,
            detail = "Granted"
        )
        repo.evaluateAndRecordPermissions("app_resume")
        val restoredSnap = repo.observeDashboard().first()
        assertFalse(restoredSnap.shouldShowWarningBanner)
        assertNotNull(restoredSnap.interruptions.first().restoredAtMs)
        assertTrue(ProtectionPermissionType.USAGE_ACCESS in notifier.cancelledTypes)

        // Interrupt again 5 minutes later -> alerts immediately because cooldown reset on restore
        now[0] += 5L * CommitmentDuration.MILLIS_PER_MINUTE
        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Revoked again"
        )
        repo.evaluateAndRecordPermissions("periodic_worker")
        assertEquals(3, notifier.sentAlerts.size)
        assertEquals(2, repo.observeDashboard().first().interruptions.size)
        assertNull(repo.observeDashboard().first().interruptions.first().restoredAtMs)
    }

    @Test
    fun expiration_transitionsToCompletedAndNotifiesOnce() = runTest {
        val store = InMemoryCommitmentStore()
        val probe = FakePermissionProbe()
        val notifier = FakeNotifier()
        val now = longArrayOf(1_700_000_000_000L)
        val repo = createRepo(store, probe, notifier, now)

        repo.activateCommitment(
            duration = CommitmentDuration.DAYS_3,
            enabledPermissions = setOf(ProtectionPermissionType.USAGE_ACCESS),
            accessibilityDisclosureAccepted = false
        )

        // Create an open interruption before expiration
        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Off"
        )
        repo.evaluateAndRecordPermissions("periodic_worker")

        // Jump past 3-day end timestamp
        now[0] += CommitmentDuration.DAYS_3.durationMs + 1_000L
        repo.evaluateAndRecordPermissions("periodic_worker")
        val completedSnap = repo.observeDashboard().first()

        assertEquals(CommitmentStatus.COMPLETED, completedSnap.config.status)
        assertTrue(completedSnap.timer.isExpired)
        assertEquals(1f, completedSnap.timer.progressFraction, 0.001f)
        assertEquals("Completed", CommitmentCalculator.formatRemainingLabel(completedSnap.timer))
        assertTrue(completedSnap.shouldShowCompletionBanner)
        assertFalse(completedSnap.shouldShowWarningBanner)
        assertEquals(listOf(3), notifier.completedDurations)

        // Subsequent check must NOT send a duplicate completion notification
        repo.evaluateAndRecordPermissions("app_resume")
        assertEquals(listOf(3), notifier.completedDurations)

        // Acknowledging completion hides the banner
        repo.acknowledgeCompletion()
        assertFalse(repo.observeDashboard().first().shouldShowCompletionBanner)

        // Starting another commitment resets cleanly to INACTIVE
        repo.resetForNewCommitment()
        assertEquals(CommitmentStatus.INACTIVE, repo.observeDashboard().first().config.status)
    }

    @Test
    fun notificationPermissionDenied_doesNotBlockMonitoringOrDashboardWarning() = runTest {
        val store = InMemoryCommitmentStore()
        val probe = FakePermissionProbe()
        val notifier = FakeNotifier().apply { canDeliver = false }
        val now = longArrayOf(1_700_000_000_000L)
        val repo = createRepo(store, probe, notifier, now)

        repo.activateCommitment(
            duration = CommitmentDuration.DAYS_90,
            enabledPermissions = setOf(ProtectionPermissionType.USAGE_ACCESS),
            accessibilityDisclosureAccepted = false
        )

        probe.states[ProtectionPermissionType.USAGE_ACCESS] = PermissionProbeResult(
            state = PermissionHealthState.DISABLED,
            detail = "Revoked while notifications denied"
        )
        repo.evaluateAndRecordPermissions("periodic_worker")
        val snap = repo.observeDashboard().first()

        assertTrue(snap.shouldShowWarningBanner)
        assertEquals(0, notifier.sentAlerts.size)
        // Alert timestamp remains 0 so if notifications are granted later, alert can send immediately
        val usageStatus = snap.permissionStatuses.first { it.type == ProtectionPermissionType.USAGE_ACCESS }
        assertEquals(0L, usageStatus.lastAlertSentAtMs)
    }
}
