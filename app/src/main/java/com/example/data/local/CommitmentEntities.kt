package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.CommitmentConfig
import com.example.data.model.CommitmentStatus
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionInterruptionRecord
import com.example.data.model.PermissionStatusRecord
import com.example.data.model.ProtectionPermissionType

/**
 * Persisted device-level voluntary commitment record.
 * Kept separate from user account tables so Guest Mode and Google accounts share
 * accurate OS-level protection status without losing progress on sign-in or migration.
 */
@Entity(tableName = "commitment_records")
data class CommitmentRecordEntity(
    @PrimaryKey val id: String = DEVICE_RECORD_ID,
    val durationDays: Int = 7,
    val status: String = CommitmentStatus.INACTIVE.name,
    val startAtMs: Long = 0L,
    val endAtMs: Long = 0L,
    val enabledPermissionsCsv: String = "",
    val accessibilityDisclosureAcceptedAtMs: Long = 0L,
    val completedAtMs: Long = 0L,
    val completionAcknowledged: Boolean = false,
    val updatedAtMs: Long = 0L
) {
    fun toModel(): CommitmentConfig {
        val parsed = if (enabledPermissionsCsv.isBlank()) {
            emptySet()
        } else {
            enabledPermissionsCsv.split(",")
                .mapNotNull { token -> ProtectionPermissionType.fromName(token.trim()) }
                .toSet()
        }
        return CommitmentConfig(
            durationDays = durationDays,
            status = CommitmentStatus.fromName(status),
            startAtMs = startAtMs,
            endAtMs = endAtMs,
            enabledPermissions = parsed,
            accessibilityDisclosureAcceptedAtMs = accessibilityDisclosureAcceptedAtMs,
            completedAtMs = completedAtMs,
            completionAcknowledged = completionAcknowledged,
            updatedAtMs = updatedAtMs
        )
    }

    companion object {
        const val DEVICE_RECORD_ID = "device"

        fun fromModel(model: CommitmentConfig): CommitmentRecordEntity = CommitmentRecordEntity(
            id = DEVICE_RECORD_ID,
            durationDays = model.durationDays,
            status = model.status.name,
            startAtMs = model.startAtMs,
            endAtMs = model.endAtMs,
            enabledPermissionsCsv = model.enabledPermissions.joinToString(",") { it.name },
            accessibilityDisclosureAcceptedAtMs = model.accessibilityDisclosureAcceptedAtMs,
            completedAtMs = model.completedAtMs,
            completionAcknowledged = model.completionAcknowledged,
            updatedAtMs = model.updatedAtMs
        )
    }
}

@Entity(tableName = "permission_statuses")
data class PermissionStatusEntity(
    @PrimaryKey val permissionType: String,
    val state: String,
    val detail: String,
    val lastCheckedAtMs: Long,
    val lastChangedAtMs: Long,
    val lastAlertSentAtMs: Long = 0L,
    val isDeviceOwnerSupported: Boolean = false
) {
    fun toModel(): PermissionStatusRecord? {
        val type = ProtectionPermissionType.fromName(permissionType) ?: return null
        return PermissionStatusRecord(
            type = type,
            state = PermissionHealthState.fromName(state),
            detail = detail,
            lastCheckedAtMs = lastCheckedAtMs,
            lastChangedAtMs = lastChangedAtMs,
            lastAlertSentAtMs = lastAlertSentAtMs,
            isDeviceOwnerSupported = isDeviceOwnerSupported
        )
    }

    companion object {
        fun fromModel(model: PermissionStatusRecord): PermissionStatusEntity = PermissionStatusEntity(
            permissionType = model.type.name,
            state = model.state.name,
            detail = model.detail,
            lastCheckedAtMs = model.lastCheckedAtMs,
            lastChangedAtMs = model.lastChangedAtMs,
            lastAlertSentAtMs = model.lastAlertSentAtMs,
            isDeviceOwnerSupported = model.isDeviceOwnerSupported
        )
    }
}

@Entity(
    tableName = "permission_interruptions",
    indices = [
        Index(value = ["detectedAtMs"]),
        Index(value = ["permissionType", "restoredAtMs"])
    ]
)
data class PermissionInterruptionEntity(
    @PrimaryKey val id: String,
    val permissionType: String,
    val previousState: String,
    val detectedState: String,
    val reason: String,
    val detectedAtMs: Long,
    val restoredAtMs: Long? = null,
    val source: String = "app_check"
) {
    fun toModel(): PermissionInterruptionRecord? {
        val type = ProtectionPermissionType.fromName(permissionType) ?: return null
        return PermissionInterruptionRecord(
            id = id,
            permissionType = type,
            previousState = PermissionHealthState.fromName(previousState),
            detectedState = PermissionHealthState.fromName(detectedState),
            reason = reason,
            detectedAtMs = detectedAtMs,
            restoredAtMs = restoredAtMs,
            source = source
        )
    }

    companion object {
        fun fromModel(model: PermissionInterruptionRecord): PermissionInterruptionEntity =
            PermissionInterruptionEntity(
                id = model.id,
                permissionType = model.permissionType.name,
                previousState = model.previousState.name,
                detectedState = model.detectedState.name,
                reason = model.reason,
                detectedAtMs = model.detectedAtMs,
                restoredAtMs = model.restoredAtMs,
                source = model.source
            )
    }
}
