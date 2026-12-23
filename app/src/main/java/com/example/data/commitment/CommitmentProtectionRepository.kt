package com.example.data.commitment

import android.content.Context
import com.example.data.local.CommitmentLocalStore
import com.example.data.local.CommitmentRecordEntity
import com.example.data.local.EmberDatabase
import com.example.data.local.PermissionInterruptionEntity
import com.example.data.local.PermissionStatusEntity
import com.example.data.model.AlertDeduplicationPolicy
import com.example.data.model.CommitmentCalculator
import com.example.data.model.CommitmentConfig
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentDuration
import com.example.data.model.CommitmentStatus
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionInterruptionRecord
import com.example.data.model.PermissionProbeResult
import com.example.data.model.PermissionStatusRecord
import com.example.data.model.ProtectionPermissionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Coordinates persisted commitment state, real-time OS permission probes,
 * interruption history, expiration checks, and deduplicated local notifications.
 */
class CommitmentProtectionRepository(
    private val store: CommitmentLocalStore,
    private val probe: PermissionProbe,
    private val notifier: ProtectionNotifier,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val alertCooldownMs: Long = AlertDeduplicationPolicy.DEFAULT_COOLDOWN_MS
) {
    private val mutex = Mutex()

    fun observeDashboard(): Flow<CommitmentDashboardSnapshot> {
        return combine(
            store.commitmentRecordDao().observe(),
            store.permissionStatusDao().observeAll(),
            store.permissionInterruptionDao().observeRecent(limit = 50)
        ) { recordEntity, statusEntities, interruptionEntities ->
            val nowMs = clock()
            val config = recordEntity?.toModel() ?: CommitmentConfig()
            val statuses = statusEntities.mapNotNull { it.toModel() }
                .sortedBy { it.type.ordinal }
            val interruptions = interruptionEntities.mapNotNull { it.toModel() }
            val timer = CommitmentCalculator.computeTimer(config, nowMs)
            val readiness = CommitmentCalculator.computeReadiness(config, statuses)
            val lastEvaluation = statuses.maxOfOrNull { it.lastCheckedAtMs } ?: 0L

            CommitmentDashboardSnapshot(
                config = config,
                timer = timer,
                permissionStatuses = statuses,
                interruptions = interruptions,
                readiness = readiness,
                lastEvaluationAtMs = lastEvaluation
            )
        }
    }

    suspend fun getSnapshot(): CommitmentDashboardSnapshot = mutex.withLock {
        val nowMs = clock()
        val config = store.commitmentRecordDao().get()?.toModel() ?: CommitmentConfig()
        val statuses = store.permissionStatusDao().getAll().mapNotNull { it.toModel() }
            .sortedBy { it.type.ordinal }
        val interruptions = emptyList<PermissionInterruptionRecord>()
        CommitmentDashboardSnapshot(
            config = config,
            timer = CommitmentCalculator.computeTimer(config, nowMs),
            permissionStatuses = statuses,
            interruptions = interruptions,
            readiness = CommitmentCalculator.computeReadiness(config, statuses),
            lastEvaluationAtMs = statuses.maxOfOrNull { it.lastCheckedAtMs } ?: 0L
        )
    }

    suspend fun recordAccessibilityDisclosureAccepted() = mutex.withLock {
        val nowMs = clock()
        val existing = store.commitmentRecordDao().get()?.toModel() ?: CommitmentConfig()
        store.commitmentRecordDao().upsert(
            CommitmentRecordEntity.fromModel(
                existing.copy(
                    accessibilityDisclosureAcceptedAtMs = nowMs,
                    updatedAtMs = nowMs
                )
            )
        )
    }

    suspend fun activateCommitment(
        duration: CommitmentDuration,
        enabledPermissions: Set<ProtectionPermissionType>,
        accessibilityDisclosureAccepted: Boolean
    ): CommitmentConfig = mutex.withLock {
        val nowMs = clock()
        val existing = store.commitmentRecordDao().get()?.toModel() ?: CommitmentConfig()
        val disclosureTimestamp = when {
            accessibilityDisclosureAccepted -> nowMs
            existing.accessibilityDisclosureAcceptedAtMs > 0L -> existing.accessibilityDisclosureAcceptedAtMs
            else -> 0L
        }
        val effectivePermissions = if (
            ProtectionPermissionType.ACCESSIBILITY in enabledPermissions &&
            disclosureTimestamp <= 0L
        ) {
            enabledPermissions - ProtectionPermissionType.ACCESSIBILITY
        } else {
            enabledPermissions
        }

        val config = CommitmentConfig(
            durationDays = duration.days,
            status = CommitmentStatus.ACTIVE,
            startAtMs = nowMs,
            endAtMs = nowMs + duration.durationMs,
            enabledPermissions = effectivePermissions,
            accessibilityDisclosureAcceptedAtMs = disclosureTimestamp,
            completedAtMs = 0L,
            completionAcknowledged = false,
            updatedAtMs = nowMs
        )
        store.commitmentRecordDao().upsert(CommitmentRecordEntity.fromModel(config))
        evaluateLocked(config, nowMs, source = "commitment_activated")
        config
    }

    suspend fun endCommitmentEarly() = mutex.withLock {
        val nowMs = clock()
        val existing = store.commitmentRecordDao().get()?.toModel() ?: return@withLock
        val updated = existing.copy(
            status = CommitmentStatus.CANCELLED,
            completedAtMs = nowMs,
            completionAcknowledged = true,
            updatedAtMs = nowMs
        )
        store.commitmentRecordDao().upsert(CommitmentRecordEntity.fromModel(updated))
        ProtectionPermissionType.entries.forEach { type ->
            store.permissionInterruptionDao().resolveOpenForPermission(type.name, nowMs)
            notifier.cancelAlert(type)
        }
    }

    suspend fun acknowledgeCompletion() = mutex.withLock {
        val nowMs = clock()
        val existing = store.commitmentRecordDao().get()?.toModel() ?: return@withLock
        if (existing.status == CommitmentStatus.COMPLETED) {
            store.commitmentRecordDao().upsert(
                CommitmentRecordEntity.fromModel(
                    existing.copy(
                        completionAcknowledged = true,
                        updatedAtMs = nowMs
                    )
                )
            )
        }
    }

    suspend fun resetForNewCommitment() = mutex.withLock {
        val nowMs = clock()
        val existing = store.commitmentRecordDao().get()?.toModel() ?: CommitmentConfig()
        store.commitmentRecordDao().upsert(
            CommitmentRecordEntity.fromModel(
                existing.copy(
                    status = CommitmentStatus.INACTIVE,
                    startAtMs = 0L,
                    endAtMs = 0L,
                    completedAtMs = 0L,
                    completionAcknowledged = true,
                    updatedAtMs = nowMs
                )
            )
        )
        ProtectionPermissionType.entries.forEach { type ->
            notifier.cancelAlert(type)
        }
    }

    suspend fun evaluateAndRecordPermissions(source: String): CommitmentConfig = mutex.withLock {
        val nowMs = clock()
        var config = store.commitmentRecordDao().get()?.toModel() ?: CommitmentConfig()

        // Check expiration from persisted timestamps (no continuous background timer required)
        if (config.status == CommitmentStatus.ACTIVE && config.endAtMs > 0L && nowMs >= config.endAtMs) {
            config = config.copy(
                status = CommitmentStatus.COMPLETED,
                completedAtMs = nowMs,
                completionAcknowledged = false,
                updatedAtMs = nowMs
            )
            store.commitmentRecordDao().upsert(CommitmentRecordEntity.fromModel(config))
            ProtectionPermissionType.entries.forEach { type ->
                store.permissionInterruptionDao().resolveOpenForPermission(type.name, nowMs)
                notifier.cancelAlert(type)
            }
            notifier.notifyCommitmentCompleted(config.durationDays)
        }

        evaluateLocked(config, nowMs, source)
        config
    }

    suspend fun onSystemComponentChanged(
        type: ProtectionPermissionType,
        overrideResult: PermissionProbeResult? = null,
        source: String
    ) = mutex.withLock {
        val nowMs = clock()
        val config = store.commitmentRecordDao().get()?.toModel() ?: CommitmentConfig()
        val probeResult = overrideResult ?: probe.check(type)
        processSinglePermissionLocked(config, type, probeResult, nowMs, source)
    }

    private suspend fun evaluateLocked(
        config: CommitmentConfig,
        nowMs: Long,
        source: String
    ) {
        val results = probe.checkAll()
        for (type in ProtectionPermissionType.entries) {
            val result = results[type] ?: PermissionProbeResult(
                state = PermissionHealthState.UNABLE_TO_VERIFY,
                detail = "Probe returned no status."
            )
            processSinglePermissionLocked(config, type, result, nowMs, source)
        }
        store.permissionInterruptionDao().trimOldEntries(keepCount = 100)
    }

    private suspend fun processSinglePermissionLocked(
        config: CommitmentConfig,
        type: ProtectionPermissionType,
        probeResult: PermissionProbeResult,
        nowMs: Long,
        source: String
    ) {
        val previous = store.permissionStatusDao().get(type.name)?.toModel()
        val previousState = previous?.state ?: PermissionHealthState.UNABLE_TO_VERIFY
        val stateChanged = previous == null || previous.state != probeResult.state
        val isMonitored = type in config.enabledPermissions
        val commitmentActive = config.status == CommitmentStatus.ACTIVE

        var lastAlertSentAtMs = previous?.lastAlertSentAtMs ?: 0L

        if (probeResult.state == PermissionHealthState.ACTIVE) {
            // Reset cooldown and close any open interruption immediately upon restoration
            lastAlertSentAtMs = 0L
            store.permissionInterruptionDao().resolveOpenForPermission(type.name, nowMs)
            notifier.cancelAlert(type)
        } else if (commitmentActive && isMonitored && probeResult.state.requiresAttention) {
            val openInterruption = store.permissionInterruptionDao().getOpenForPermission(type.name)
            if (openInterruption == null) {
                store.permissionInterruptionDao().upsert(
                    PermissionInterruptionEntity.fromModel(
                        PermissionInterruptionRecord(
                            id = idGenerator(),
                            permissionType = type,
                            previousState = previousState,
                            detectedState = probeResult.state,
                            reason = probeResult.detail,
                            detectedAtMs = nowMs,
                            restoredAtMs = null,
                            source = source
                        )
                    )
                )
            } else if (openInterruption.detectedState != probeResult.state.name) {
                store.permissionInterruptionDao().upsert(
                    openInterruption.copy(
                        detectedState = probeResult.state.name,
                        reason = probeResult.detail,
                        source = source
                    )
                )
            }

            // Avoid self-alert spam when Notifications itself is disabled/muted
            val canAttemptLocalAlert = type != ProtectionPermissionType.NOTIFICATIONS &&
                AlertDeduplicationPolicy.shouldSendAlert(
                    commitmentActive = true,
                    isPermissionMonitored = true,
                    currentState = probeResult.state,
                    lastAlertSentAtMs = lastAlertSentAtMs,
                    nowMs = nowMs,
                    cooldownMs = alertCooldownMs
                )

            if (canAttemptLocalAlert) {
                val delivered = notifier.notifyInterruption(type, probeResult.state, probeResult.detail)
                if (delivered) {
                    lastAlertSentAtMs = nowMs
                }
            }
        } else if (!probeResult.state.requiresAttention) {
            store.permissionInterruptionDao().resolveOpenForPermission(type.name, nowMs)
            notifier.cancelAlert(type)
        }

        val updatedRecord = PermissionStatusRecord(
            type = type,
            state = probeResult.state,
            detail = probeResult.detail,
            lastCheckedAtMs = nowMs,
            lastChangedAtMs = if (stateChanged) nowMs else previous.lastChangedAtMs,
            lastAlertSentAtMs = lastAlertSentAtMs,
            isDeviceOwnerSupported = probeResult.isDeviceOwnerSupported
        )
        store.permissionStatusDao().upsert(PermissionStatusEntity.fromModel(updatedRecord))
    }

    companion object {
        @Volatile
        private var INSTANCE: CommitmentProtectionRepository? = null

        fun getInstance(context: Context): CommitmentProtectionRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appContext = context.applicationContext
                    CommitmentProtectionRepository(
                        store = EmberDatabase.getInstance(appContext),
                        probe = AndroidPermissionProbe(appContext),
                        notifier = AndroidProtectionNotifier(appContext)
                    ).also { INSTANCE = it }
                }
            }
        }
    }
}
