package com.example.data.model

import kotlin.math.max

/**
 * Voluntary commitment durations supported by EMBER.
 */
enum class CommitmentDuration(
    val days: Int,
    val label: String,
    val subtitle: String
) {
    DAYS_3(3, "3 Days", "Short reset"),
    DAYS_7(7, "7 Days", "Full week check-in"),
    DAYS_15(15, "15 Days", "Two-week steady build"),
    DAYS_30(30, "30 Days", "Monthly habit foundation"),
    DAYS_90(90, "90 Days", "Long-term commitment");

    val durationMs: Long
        get() = days.toLong() * MILLIS_PER_DAY

    companion object {
        const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        const val MILLIS_PER_HOUR = 60L * 60L * 1000L
        const val MILLIS_PER_MINUTE = 60L * 1000L

        fun fromDays(days: Int): CommitmentDuration =
            entries.firstOrNull { it.days == days } ?: DAYS_7
    }
}

enum class CommitmentStatus {
    INACTIVE,
    ACTIVE,
    COMPLETED,
    CANCELLED;

    companion object {
        fun fromName(raw: String?): CommitmentStatus =
            entries.firstOrNull { it.name == raw } ?: INACTIVE
    }
}

enum class ProtectionPermissionType(
    val displayName: String,
    val shortLabel: String,
    val affectedFeatures: String,
    val purposeDescription: String,
    val limitationNote: String,
    val settingsActionHint: String,
    val requiresProminentDisclosure: Boolean = false
) {
    ACCESSIBILITY(
        displayName = "Accessibility Service",
        shortLabel = "Accessibility",
        affectedFeatures = "Live service connection checks and immediate disable-state detection",
        purposeDescription = "Checks only whether WILLGUARD's own commitment service remains enabled and connected. WILLGUARD does not read screen content, capture text, or block system settings.",
        limitationNote = "Android and device manufacturers may disable or stop Accessibility services under battery optimization or memory pressure. WILLGUARD cannot guarantee uninterrupted operation.",
        settingsActionHint = "Open Accessibility Settings",
        requiresProminentDisclosure = true
    ),
    USAGE_ACCESS(
        displayName = "Usage Access",
        shortLabel = "Usage Access",
        affectedFeatures = "Voluntary protection readiness checks for app-usage monitoring",
        purposeDescription = "Verifies whether Android Usage Access (PACKAGE_USAGE_STATS) is granted so WILLGUARD can report accurate readiness status.",
        limitationNote = "You can revoke Usage Access anytime in Android Settings; WILLGUARD detects the revocation and notifies you rather than blocking changes.",
        settingsActionHint = "Open Usage Access Settings"
    ),
    DEVICE_ADMIN(
        displayName = "Device Admin",
        shortLabel = "Device Admin",
        affectedFeatures = "Voluntary deactivation warning step and accountability status check",
        purposeDescription = "Uses standard, non-destructive Android Device Admin with zero wipe, lock, or password-reset privileges.",
        limitationNote = "Ordinary Device Admin is NOT device-owner or profile-owner control. It adds a deactivation step before removal, but does NOT make WILLGUARD impossible to uninstall.",
        settingsActionHint = "Open Device Admin Settings"
    ),
    NOTIFICATIONS(
        displayName = "Notifications",
        shortLabel = "Notifications",
        affectedFeatures = "Local interruption alerts when a monitored permission is turned off",
        purposeDescription = "Sends local, rate-limited alerts on this device when a monitored commitment permission becomes unavailable.",
        limitationNote = "If system notifications or WILLGUARD's alert channel are disabled, interruption alerts cannot be delivered and will appear only inside the app.",
        settingsActionHint = "Open Notification Settings"
    );

    companion object {
        fun fromName(raw: String?): ProtectionPermissionType? =
            entries.firstOrNull { it.name == raw }
    }
}

/**
 * Exact 5-state permission representation. Unknown status must NEVER be reported as ACTIVE.
 */
enum class PermissionHealthState(
    val displayLabel: String,
    val isHealthy: Boolean,
    val requiresAttention: Boolean
) {
    ACTIVE("Active", isHealthy = true, requiresAttention = false),
    DISABLED("Disabled", isHealthy = false, requiresAttention = true),
    NEEDS_ATTENTION("Needs attention", isHealthy = false, requiresAttention = true),
    NOT_SUPPORTED("Not supported", isHealthy = false, requiresAttention = false),
    UNABLE_TO_VERIFY("Unable to verify", isHealthy = false, requiresAttention = true);

    companion object {
        fun fromName(raw: String?): PermissionHealthState =
            entries.firstOrNull { it.name == raw } ?: UNABLE_TO_VERIFY
    }
}

enum class ProtectionReadiness(
    val displayLabel: String,
    val summary: String
) {
    INACTIVE("Not started", "Select a duration to begin a voluntary commitment."),
    READY("Protected & monitored", "All selected commitment permissions are active."),
    ATTENTION_NEEDED("Needs attention", "One or more permissions need verification or channel setup."),
    INTERRUPTED("Protection interrupted", "A selected permission is currently disabled."),
    NOT_MONITORED("Timer only", "No optional system permissions were selected for monitoring.");
}

data class CommitmentConfig(
    val durationDays: Int = 7,
    val status: CommitmentStatus = CommitmentStatus.INACTIVE,
    val startAtMs: Long = 0L,
    val endAtMs: Long = 0L,
    val enabledPermissions: Set<ProtectionPermissionType> = setOf(
        ProtectionPermissionType.ACCESSIBILITY,
        ProtectionPermissionType.USAGE_ACCESS,
        ProtectionPermissionType.DEVICE_ADMIN,
        ProtectionPermissionType.NOTIFICATIONS
    ),
    val accessibilityDisclosureAcceptedAtMs: Long = 0L,
    val completedAtMs: Long = 0L,
    val completionAcknowledged: Boolean = false,
    val updatedAtMs: Long = 0L
)

data class PermissionStatusRecord(
    val type: ProtectionPermissionType,
    val state: PermissionHealthState,
    val detail: String,
    val lastCheckedAtMs: Long,
    val lastChangedAtMs: Long,
    val lastAlertSentAtMs: Long = 0L,
    val isDeviceOwnerSupported: Boolean = false
)

data class PermissionInterruptionRecord(
    val id: String,
    val permissionType: ProtectionPermissionType,
    val previousState: PermissionHealthState,
    val detectedState: PermissionHealthState,
    val reason: String,
    val detectedAtMs: Long,
    val restoredAtMs: Long? = null,
    val source: String = "app_check"
) {
    val isOpen: Boolean get() = restoredAtMs == null
}

data class CommitmentTimerSnapshot(
    val remainingMs: Long,
    val elapsedMs: Long,
    val totalMs: Long,
    val remainingDays: Int,
    val remainingHours: Int,
    val remainingMinutes: Int,
    val progressFraction: Float,
    val isExpired: Boolean
)

data class CommitmentDashboardSnapshot(
    val config: CommitmentConfig = CommitmentConfig(),
    val timer: CommitmentTimerSnapshot = CommitmentCalculator.computeTimer(CommitmentConfig(), 0L),
    val permissionStatuses: List<PermissionStatusRecord> = emptyList(),
    val interruptions: List<PermissionInterruptionRecord> = emptyList(),
    val readiness: ProtectionReadiness = ProtectionReadiness.INACTIVE,
    val lastEvaluationAtMs: Long = 0L
) {
    val activeInterruptions: List<PermissionInterruptionRecord>
        get() = interruptions.filter { it.isOpen }

    val interruptedMonitoredPermissions: List<PermissionStatusRecord>
        get() = if (config.status != CommitmentStatus.ACTIVE) {
            emptyList()
        } else {
            permissionStatuses.filter { record ->
                record.type in config.enabledPermissions && record.state.requiresAttention
            }
        }

    val shouldShowCompletionBanner: Boolean
        get() = config.status == CommitmentStatus.COMPLETED && !config.completionAcknowledged

    val shouldShowWarningBanner: Boolean
        get() = interruptedMonitoredPermissions.isNotEmpty()
}

data class PermissionProbeResult(
    val state: PermissionHealthState,
    val detail: String,
    val isDeviceOwnerSupported: Boolean = false
)

object CommitmentCalculator {

    fun computeTimer(config: CommitmentConfig, nowMs: Long): CommitmentTimerSnapshot {
        val totalMs = when {
            config.endAtMs > config.startAtMs -> config.endAtMs - config.startAtMs
            else -> CommitmentDuration.fromDays(config.durationDays).durationMs
        }.coerceAtLeast(1L)

        if (config.status == CommitmentStatus.INACTIVE || config.startAtMs <= 0L || config.endAtMs <= 0L) {
            return CommitmentTimerSnapshot(
                remainingMs = totalMs,
                elapsedMs = 0L,
                totalMs = totalMs,
                remainingDays = config.durationDays,
                remainingHours = 0,
                remainingMinutes = 0,
                progressFraction = 0f,
                isExpired = false
            )
        }

        val elapsedMs = (nowMs - config.startAtMs).coerceIn(0L, totalMs)
        val remainingMs = max(0L, config.endAtMs - nowMs)
        val isExpired = config.status == CommitmentStatus.COMPLETED || nowMs >= config.endAtMs

        val remainingDays = (remainingMs / CommitmentDuration.MILLIS_PER_DAY).toInt()
        val afterDays = remainingMs % CommitmentDuration.MILLIS_PER_DAY
        val remainingHours = (afterDays / CommitmentDuration.MILLIS_PER_HOUR).toInt()
        val afterHours = afterDays % CommitmentDuration.MILLIS_PER_HOUR
        val remainingMinutes = (afterHours / CommitmentDuration.MILLIS_PER_MINUTE).toInt()

        val progress = (elapsedMs.toDouble() / totalMs.toDouble()).toFloat().coerceIn(0f, 1f)
        return CommitmentTimerSnapshot(
            remainingMs = remainingMs,
            elapsedMs = elapsedMs,
            totalMs = totalMs,
            remainingDays = remainingDays,
            remainingHours = remainingHours,
            remainingMinutes = remainingMinutes,
            progressFraction = if (isExpired) 1f else progress,
            isExpired = isExpired
        )
    }

    fun computeReadiness(
        config: CommitmentConfig,
        statuses: List<PermissionStatusRecord>
    ): ProtectionReadiness {
        if (config.status != CommitmentStatus.ACTIVE) return ProtectionReadiness.INACTIVE
        if (config.enabledPermissions.isEmpty()) return ProtectionReadiness.NOT_MONITORED

        val monitoredStatuses = config.enabledPermissions.mapNotNull { type ->
            statuses.firstOrNull { it.type == type }
        }
        if (monitoredStatuses.size < config.enabledPermissions.size) {
            return ProtectionReadiness.ATTENTION_NEEDED
        }
        val relevant = monitoredStatuses.filter { it.state != PermissionHealthState.NOT_SUPPORTED }
        if (relevant.isEmpty()) {
            return ProtectionReadiness.ATTENTION_NEEDED
        }
        return when {
            relevant.any { it.state == PermissionHealthState.DISABLED } -> ProtectionReadiness.INTERRUPTED
            relevant.any {
                it.state == PermissionHealthState.NEEDS_ATTENTION ||
                    it.state == PermissionHealthState.UNABLE_TO_VERIFY
            } -> ProtectionReadiness.ATTENTION_NEEDED
            else -> ProtectionReadiness.READY
        }
    }

    fun formatRemainingLabel(timer: CommitmentTimerSnapshot): String {
        if (timer.isExpired) return "Completed"
        return when {
            timer.remainingDays > 0 -> "${timer.remainingDays}d ${timer.remainingHours}h remaining"
            timer.remainingHours > 0 -> "${timer.remainingHours}h ${timer.remainingMinutes}m remaining"
            else -> "${max(1, timer.remainingMinutes)}m remaining"
        }
    }
}

/**
 * Deduplicates local interruption alerts so EMBER never spams notifications.
 */
object AlertDeduplicationPolicy {
    const val DEFAULT_COOLDOWN_MS: Long = 6L * 60L * 60L * 1000L // 6 hours

    fun shouldSendAlert(
        commitmentActive: Boolean,
        isPermissionMonitored: Boolean,
        currentState: PermissionHealthState,
        lastAlertSentAtMs: Long,
        nowMs: Long,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS
    ): Boolean {
        if (!commitmentActive || !isPermissionMonitored) return false
        if (!currentState.requiresAttention) return false
        if (lastAlertSentAtMs <= 0L) return true
        return (nowMs - lastAlertSentAtMs) >= cooldownMs
    }
}
