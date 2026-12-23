package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.AccountabilityConfig
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.ProtectedFeature
import com.example.data.model.TimeDelayDisableRequest

/**
 * Local-only Room table for Accountability Partner settings and Telegram Search Blocking.
 * Preserved across Guest Mode, process death, and device reboot.
 */
@Entity(tableName = "accountability_config")
data class AccountabilityConfigEntity(
    @PrimaryKey val id: String = DEFAULT_ID,
    val mode: String = AccountabilityMode.NONE.name,
    val protectedFeaturesCsv: String = ProtectedFeature.toCsv(ProtectedFeature.defaultSet),
    val myselfChallengeLength: Int = AccountabilityConfig.DEFAULT_CHALLENGE_LENGTH,
    val myselfTimeLimitSeconds: Int = AccountabilityConfig.DEFAULT_CHALLENGE_TIME_SECONDS,
    val myselfMaxAttempts: Int = AccountabilityConfig.DEFAULT_CHALLENGE_MAX_ATTEMPTS,
    val timeDelayHours: Int = AccountabilityConfig.DEFAULT_TIME_DELAY_HOURS,
    val activePartnerLinkId: String = "",
    val activePartnerUid: String = "",
    val activePartnerDisplayName: String = "",
    val blockTelegramSearch: Boolean = false,
    val telegramDisclosureAcceptedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    companion object {
        const val DEFAULT_ID = "default"
    }
}

/**
 * Local-only persisted Time Delay & Emergency Recovery disable requests.
 * Remaining wait time is always derived from unlockAtMs rather than an in-memory timer.
 */
@Entity(
    tableName = "time_delay_requests",
    indices = [
        Index(value = ["status", "unlockAtMs"]),
        Index(value = ["feature"])
    ]
)
data class TimeDelayRequestEntity(
    @PrimaryKey val id: String,
    val feature: String,
    val reason: String,
    val requestedAtMs: Long,
    val unlockAtMs: Long,
    val status: String,
    val isEmergencyRecovery: Boolean,
    val resolvedAtMs: Long
)

fun AccountabilityConfigEntity.toDomain(): AccountabilityConfig = AccountabilityConfig(
    mode = AccountabilityMode.fromName(mode),
    protectedFeatures = ProtectedFeature.parseCsv(protectedFeaturesCsv),
    myselfChallengeLength = myselfChallengeLength.coerceIn(8, 32),
    myselfTimeLimitSeconds = myselfTimeLimitSeconds.coerceIn(30, 300),
    myselfMaxAttempts = myselfMaxAttempts.coerceIn(1, 10),
    timeDelayHours = timeDelayHours.coerceIn(1, 168),
    activePartnerLinkId = activePartnerLinkId,
    activePartnerUid = activePartnerUid,
    activePartnerDisplayName = activePartnerDisplayName,
    blockTelegramSearch = blockTelegramSearch,
    telegramDisclosureAcceptedAtMs = telegramDisclosureAcceptedAtMs,
    updatedAtMs = updatedAtMs
)

fun AccountabilityConfig.toEntity(): AccountabilityConfigEntity = AccountabilityConfigEntity(
    id = AccountabilityConfigEntity.DEFAULT_ID,
    mode = mode.name,
    protectedFeaturesCsv = ProtectedFeature.toCsv(protectedFeatures),
    myselfChallengeLength = myselfChallengeLength.coerceIn(8, 32),
    myselfTimeLimitSeconds = myselfTimeLimitSeconds.coerceIn(30, 300),
    myselfMaxAttempts = myselfMaxAttempts.coerceIn(1, 10),
    timeDelayHours = timeDelayHours.coerceIn(1, 168),
    activePartnerLinkId = activePartnerLinkId,
    activePartnerUid = activePartnerUid,
    activePartnerDisplayName = activePartnerDisplayName,
    blockTelegramSearch = blockTelegramSearch,
    telegramDisclosureAcceptedAtMs = telegramDisclosureAcceptedAtMs,
    updatedAtMs = updatedAtMs
)

fun TimeDelayRequestEntity.toDomain(): TimeDelayDisableRequest = TimeDelayDisableRequest(
    id = id,
    feature = ProtectedFeature.fromName(feature) ?: ProtectedFeature.DNS_PROTECTION,
    reason = reason,
    requestedAtMs = requestedAtMs,
    unlockAtMs = unlockAtMs,
    status = AccountabilityRequestStatus.fromName(status),
    isEmergencyRecovery = isEmergencyRecovery,
    resolvedAtMs = resolvedAtMs
)

fun TimeDelayDisableRequest.toEntity(): TimeDelayRequestEntity = TimeDelayRequestEntity(
    id = id,
    feature = feature.name,
    reason = reason,
    requestedAtMs = requestedAtMs,
    unlockAtMs = unlockAtMs,
    status = status.name,
    isEmergencyRecovery = isEmergencyRecovery,
    resolvedAtMs = resolvedAtMs
)
