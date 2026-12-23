package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.security.SecureRandom
import kotlin.math.max

/**
 * Three deliberate accountability modes that make disabling selected protection features
 * intentional rather than impulsive.
 */
enum class AccountabilityMode(
    val title: String,
    val badge: String,
    val summary: String,
    val limitations: String
) {
    NONE(
        title = "Off",
        badge = "No extra step",
        summary = "Selected protection features can be changed immediately.",
        limitations = "No accountability barrier is active."
    ),
    FRIEND(
        title = "Friend Mode",
        badge = "Trusted partner",
        summary = "A verified, signed-in accountability partner must approve before selected protections can be disabled.",
        limitations = "Requires Google Sign-In and internet connectivity. Includes a 24-hour emergency recovery option if your partner is unavailable."
    ),
    MYSELF(
        title = "Myself Mode",
        badge = "Deliberate challenge",
        summary = "Complete a timed random-text typing challenge with limited attempts before disabling selected features.",
        limitations = "A mindfulness friction step, not a cryptographic security barrier. Works offline and in Guest Mode."
    ),
    TIME_DELAY(
        title = "Time Delay Mode",
        badge = "24-hour wait",
        summary = "Create a disable request and wait 24 hours while protection stays active before confirming the change.",
        limitations = "Calculated from persisted timestamps and survives restarts/reboots. Significant device clock changes are flagged."
    );

    companion object {
        fun fromName(raw: String?): AccountabilityMode =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

/**
 * Protection features that can be placed under Accountability Partner protection.
 */
enum class ProtectedFeature(
    val title: String,
    val shortLabel: String,
    val description: String
) {
    DNS_PROTECTION(
        title = "DNS & Keyword Protection",
        shortLabel = "DNS & Keyword",
        description = "Switching away from VPN/DNS rules or disabling Keyword Shield."
    ),
    TELEGRAM_SEARCH_BLOCK(
        title = "Telegram Search Blocking",
        shortLabel = "Telegram Search",
        description = "Turning off Telegram Search restrictions."
    ),
    COMMITMENT_PROTECTION(
        title = "Commitment Protection",
        shortLabel = "Commitment",
        description = "Ending an active commitment early."
    ),
    PROTECT_MODE(
        title = "Protection Mode",
        shortLabel = "Protect Mode",
        description = "Lowering Strict or On protection mode."
    ),
    ACCOUNTABILITY_SETTINGS(
        title = "Accountability Settings",
        shortLabel = "Accountability",
        description = "Changing or removing your accountability mode."
    );

    companion object {
        fun fromName(raw: String?): ProtectedFeature? =
            entries.firstOrNull { it.name == raw }

        fun parseCsv(csv: String?): Set<ProtectedFeature> {
            if (csv.isNullOrBlank()) return emptySet()
            return csv.split(',')
                .mapNotNull { fromName(it.trim()) }
                .toSet()
        }

        fun toCsv(features: Set<ProtectedFeature>): String =
            features.sortedBy { it.ordinal }.joinToString(",") { it.name }

        val defaultSet: Set<ProtectedFeature> = setOf(
            TELEGRAM_SEARCH_BLOCK,
            DNS_PROTECTION,
            COMMITMENT_PROTECTION,
            ACCOUNTABILITY_SETTINGS
        )
    }
}

enum class AccountabilityRequestStatus(val label: String) {
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CANCELLED("Cancelled"),
    EXPIRED("Expired"),
    READY_TO_CONFIRM("Ready to confirm"),
    CONSUMED("Used");

    companion object {
        fun fromName(raw: String?): AccountabilityRequestStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PartnerLinkStatus(val label: String) {
    INVITED("Waiting for partner"),
    ACTIVE("Connected"),
    REVOKED("Disconnected");

    companion object {
        fun fromName(raw: String?): PartnerLinkStatus =
            entries.firstOrNull { it.name == raw } ?: INVITED
    }
}

/**
 * Local-only accountability configuration & Telegram Search Blocking setting.
 * Stored in Room so Guest Mode and offline operation work seamlessly.
 */
data class AccountabilityConfig(
    val mode: AccountabilityMode = AccountabilityMode.NONE,
    val protectedFeatures: Set<ProtectedFeature> = ProtectedFeature.defaultSet,
    val myselfChallengeLength: Int = DEFAULT_CHALLENGE_LENGTH,
    val myselfTimeLimitSeconds: Int = DEFAULT_CHALLENGE_TIME_SECONDS,
    val myselfMaxAttempts: Int = DEFAULT_CHALLENGE_MAX_ATTEMPTS,
    val timeDelayHours: Int = DEFAULT_TIME_DELAY_HOURS,
    val activePartnerLinkId: String = "",
    val activePartnerUid: String = "",
    val activePartnerDisplayName: String = "",
    val blockTelegramSearch: Boolean = false,
    val telegramDisclosureAcceptedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    fun isFeatureProtected(feature: ProtectedFeature): Boolean =
        mode != AccountabilityMode.NONE && feature in protectedFeatures

    companion object {
        const val DEFAULT_CHALLENGE_LENGTH = 16
        const val DEFAULT_CHALLENGE_TIME_SECONDS = 90
        const val DEFAULT_CHALLENGE_MAX_ATTEMPTS = 3
        const val DEFAULT_TIME_DELAY_HOURS = 24
        const val EMERGENCY_RECOVERY_HOURS = 24
    }
}

/**
 * Local persisted Time Delay or Emergency Recovery request.
 * Never depends on an in-memory timer; always derives remaining time from unlockAtMs.
 */
data class TimeDelayDisableRequest(
    val id: String,
    val feature: ProtectedFeature,
    val reason: String,
    val requestedAtMs: Long,
    val unlockAtMs: Long,
    val status: AccountabilityRequestStatus,
    val isEmergencyRecovery: Boolean = false,
    val resolvedAtMs: Long = 0L
)

data class TimeDelayEvaluation(
    val status: AccountabilityRequestStatus,
    val remainingMs: Long,
    val progressFraction: Float,
    val isReadyToConfirm: Boolean,
    val clockRollbackDetected: Boolean,
    val formattedRemaining: String
)

/**
 * Pure-JVM calculator for Time Delay requests (survives restarts and device reboots).
 */
object TimeDelayCalculator {
    const val HOUR_MS = 60L * 60L * 1000L

    fun evaluate(request: TimeDelayDisableRequest, nowMs: Long): TimeDelayEvaluation {
        if (request.status != AccountabilityRequestStatus.PENDING &&
            request.status != AccountabilityRequestStatus.READY_TO_CONFIRM
        ) {
            return TimeDelayEvaluation(
                status = request.status,
                remainingMs = 0L,
                progressFraction = 1f,
                isReadyToConfirm = false,
                clockRollbackDetected = false,
                formattedRemaining = request.status.label
            )
        }
        val clockRollback = nowMs + 60_000L < request.requestedAtMs
        val totalDuration = max(1L, request.unlockAtMs - request.requestedAtMs)
        val remaining = if (clockRollback) totalDuration else max(0L, request.unlockAtMs - nowMs)
        val elapsed = (totalDuration - remaining).coerceIn(0L, totalDuration)
        val ready = !clockRollback && remaining == 0L
        return TimeDelayEvaluation(
            status = if (ready) AccountabilityRequestStatus.READY_TO_CONFIRM else AccountabilityRequestStatus.PENDING,
            remainingMs = remaining,
            progressFraction = elapsed.toFloat() / totalDuration.toFloat(),
            isReadyToConfirm = ready,
            clockRollbackDetected = clockRollback,
            formattedRemaining = when {
                clockRollback -> "Clock change detected — waiting"
                ready -> "Ready to confirm"
                else -> formatDuration(remaining)
            }
        )
    }

    fun formatDuration(remainingMs: Long): String {
        val totalSec = max(0L, remainingMs / 1000L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m remaining"
            minutes > 0L -> "${minutes}m ${seconds}s remaining"
            else -> "${seconds}s remaining"
        }
    }
}

/**
 * Pure-JVM random text challenge generator and validator for Myself Mode.
 * Uses an unambiguous alphabet (omits 0, O, 1, l, I) for accessibility.
 */
data class MyselfChallengeState(
    val challengeText: String,
    val startedAtMs: Long,
    val expiresAtMs: Long,
    val attemptsUsed: Int = 0,
    val maxAttempts: Int = AccountabilityConfig.DEFAULT_CHALLENGE_MAX_ATTEMPTS
) {
    val attemptsRemaining: Int get() = (maxAttempts - attemptsUsed).coerceAtLeast(0)
}

enum class ChallengeAttemptOutcome {
    PASSED,
    WRONG_TEXT,
    EXPIRED,
    NO_ATTEMPTS_LEFT
}

data class ChallengeCheckResult(
    val outcome: ChallengeAttemptOutcome,
    val updatedState: MyselfChallengeState,
    val message: String
)

object MyselfChallengeEngine {
    // Readable, unambiguous alphabet (excludes 0/O, 1/I/l)
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun generate(
        length: Int = AccountabilityConfig.DEFAULT_CHALLENGE_LENGTH,
        timeLimitSeconds: Int = AccountabilityConfig.DEFAULT_CHALLENGE_TIME_SECONDS,
        maxAttempts: Int = AccountabilityConfig.DEFAULT_CHALLENGE_MAX_ATTEMPTS,
        nowMs: Long = System.currentTimeMillis()
    ): MyselfChallengeState {
        val safeLen = length.coerceIn(8, 32)
        val safeLimitSec = timeLimitSeconds.coerceIn(30, 300)
        val safeMaxAttempts = maxAttempts.coerceIn(1, 10)
        val raw = buildString {
            for (i in 0 until safeLen) {
                if (i > 0 && i % 4 == 0) append(' ')
                append(ALPHABET[random.nextInt(ALPHABET.length)])
            }
        }
        return MyselfChallengeState(
            challengeText = raw,
            startedAtMs = nowMs,
            expiresAtMs = nowMs + safeLimitSec * 1000L,
            attemptsUsed = 0,
            maxAttempts = safeMaxAttempts
        )
    }

    fun normalizeForComparison(input: String): String =
        input.uppercase().replace(Regex("\\s+"), "")

    fun checkAttempt(
        state: MyselfChallengeState,
        userInput: String,
        nowMs: Long = System.currentTimeMillis()
    ): ChallengeCheckResult {
        if (nowMs > state.expiresAtMs) {
            return ChallengeCheckResult(
                outcome = ChallengeAttemptOutcome.EXPIRED,
                updatedState = state,
                message = "Time limit expired. Start a new challenge to continue."
            )
        }
        if (state.attemptsUsed >= state.maxAttempts) {
            return ChallengeCheckResult(
                outcome = ChallengeAttemptOutcome.NO_ATTEMPTS_LEFT,
                updatedState = state,
                message = "No attempts remaining. Generate a new challenge."
            )
        }
        val expected = normalizeForComparison(state.challengeText)
        val actual = normalizeForComparison(userInput)
        if (expected == actual && actual.isNotEmpty()) {
            return ChallengeCheckResult(
                outcome = ChallengeAttemptOutcome.PASSED,
                updatedState = state.copy(attemptsUsed = state.attemptsUsed + 1),
                message = "Challenge completed."
            )
        }
        val next = state.copy(attemptsUsed = state.attemptsUsed + 1)
        return if (next.attemptsRemaining == 0) {
            ChallengeCheckResult(
                outcome = ChallengeAttemptOutcome.NO_ATTEMPTS_LEFT,
                updatedState = next,
                message = "Text did not match. No attempts remaining — start a new challenge."
            )
        } else {
            ChallengeCheckResult(
                outcome = ChallengeAttemptOutcome.WRONG_TEXT,
                updatedState = next,
                message = "Text did not match. ${next.attemptsRemaining} ${if (next.attemptsRemaining == 1) "attempt" else "attempts"} remaining."
            )
        }
    }
}

/**
 * Firestore document for a verified Friend Mode accountability link.
 * Only the SHA-256 hash of the random invite code is stored — never plaintext codes.
 * No browsing history, URLs, keywords, or Telegram content is ever stored here.
 */
@Keep
@IgnoreExtraProperties
data class AccountabilityPartnerLink(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerDisplayName: String = "",
    val partnerUid: String = "",
    val partnerDisplayName: String = "",
    val inviteCodeHash: String = "",
    val status: String = PartnerLinkStatus.INVITED.name,
    val expiresAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val statusEnum: PartnerLinkStatus
        get() = PartnerLinkStatus.fromName(status)
}

/**
 * Firestore document for a Friend Mode approval request to disable a selected feature.
 * Contains ONLY the high-level feature label and optional brief reason — zero private activity.
 */
@Keep
@IgnoreExtraProperties
data class AccountabilityApprovalRequest(
    @DocumentId val id: String = "",
    val linkId: String = "",
    val ownerUid: String = "",
    val ownerDisplayName: String = "",
    val partnerUid: String = "",
    val featureKey: String = ProtectedFeature.DNS_PROTECTION.name,
    val featureLabel: String = ProtectedFeature.DNS_PROTECTION.title,
    val reason: String = "",
    val status: String = AccountabilityRequestStatus.PENDING.name,
    val expiresAtMs: Long = 0L,
    val decidedByUid: String = "",
    val decidedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val statusEnum: AccountabilityRequestStatus
        get() = AccountabilityRequestStatus.fromName(status)

    val featureEnum: ProtectedFeature
        get() = ProtectedFeature.fromName(featureKey) ?: ProtectedFeature.DNS_PROTECTION
}

data class PendingPartnerInvite(
    val linkId: String,
    val rawInviteCode: String,
    val shareString: String,
    val expiresAtMs: Long
)

data class AccountabilityDashboard(
    val config: AccountabilityConfig = AccountabilityConfig(),
    val timeDelayRequests: List<TimeDelayDisableRequest> = emptyList(),
    val isSignedIn: Boolean = false,
    val currentUserUid: String = "",
    val partnerLinkAsOwner: AccountabilityPartnerLink? = null,
    val partnerLinksAsPartner: List<AccountabilityPartnerLink> = emptyList(),
    val outgoingRequests: List<AccountabilityApprovalRequest> = emptyList(),
    val incomingPartnerRequests: List<AccountabilityApprovalRequest> = emptyList(),
    val latestInvite: PendingPartnerInvite? = null,
    val accessibilityState: ProtectionStatusState = ProtectionStatusState.PERMISSION_REQUIRED,
    val accessibilityDetail: String = "Accessibility Service status has not been checked yet.",
    val telegramBlockStatus: ProtectionStatusState = ProtectionStatusState.DISABLED,
    val telegramBlockDetail: String = "Telegram Search Blocking is turned off.",
    val nowMs: Long = System.currentTimeMillis()
)
