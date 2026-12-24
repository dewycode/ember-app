package com.example.data.accountability

import android.content.Context
import com.example.data.commitment.AndroidPermissionProbe
import com.example.data.commitment.EmberAccessibilityService
import com.example.data.local.AccountabilityLocalStore
import com.example.data.local.EmberDatabase
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityConfig
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityPartnerLink
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.PartnerLinkStatus
import com.example.data.model.PendingPartnerInvite
import com.example.data.model.PermissionHealthState
import com.example.data.model.ProtectedFeature
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.ProtectionStatusState
import com.example.data.model.TimeDelayCalculator
import com.example.data.model.TimeDelayDisableRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.util.UUID

/**
 * In-memory snapshot consumed by EmberAccessibilityService so Telegram Search detection
 * never reads Room on the main thread during accessibility event callbacks.
 */
object TelegramSearchRuntimeCache {
    @Volatile
    var enabled: Boolean = false

    @Volatile
    var lastBlockedAtMs: Long = 0L

    @Volatile
    var lastBlockedPackage: String = ""

    const val BLOCK_COOLDOWN_MS = 2_500L

    fun shouldSuppressReblock(nowMs: Long): Boolean =
        nowMs - lastBlockedAtMs < BLOCK_COOLDOWN_MS

    fun markBlocked(packageName: String, nowMs: Long) {
        lastBlockedPackage = packageName
        lastBlockedAtMs = nowMs
    }

    fun clearWhenLeftSearch() {
        // Keep cooldown timestamp short so quick bounce-backs don't flicker,
        // while allowing a new search attempt after cooldown expires.
        lastBlockedPackage = ""
    }
}

/**
 * Coordinates local-only Room persistence for Accountability Partner & Telegram Search Blocking
 * alongside optional authenticated Friend Mode Firestore communication.
 */
class AccountabilityRepository(
    private val localStore: AccountabilityLocalStore,
    private val remoteGateway: AccountabilityRemoteGateway? = null,
    private val accessibilityProbeProvider: () -> Pair<ProtectionStatusState, String> = {
        ProtectionStatusState.UNABLE_TO_VERIFY to "Accessibility Service status unavailable."
    },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { "td_${UUID.randomUUID().toString().replace("-", "").take(20)}" }
) {
    private val refreshNonce = MutableStateFlow(0)
    private val latestInviteFlow = MutableStateFlow<PendingPartnerInvite?>(null)
    private val authUidFlow = MutableStateFlow(remoteGateway?.currentUid.orEmpty())

    fun triggerRefresh() {
        val nextUid = remoteGateway?.currentUid.orEmpty()
        if (nextUid != authUidFlow.value) {
            latestInviteFlow.value = null
            authUidFlow.value = nextUid
        }
        refreshNonce.value += 1
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDashboard(): Flow<AccountabilityDashboard> {
        val ownerLinksFlow = authUidFlow.flatMapLatest { uid ->
            if (uid.isBlank() || remoteGateway == null) flowOf(emptyList())
            else remoteGateway.observeOwnerLinks(uid)
        }
        val partnerLinksFlow = authUidFlow.flatMapLatest { uid ->
            if (uid.isBlank() || remoteGateway == null) flowOf(emptyList())
            else remoteGateway.observePartnerLinks(uid)
        }
        val outgoingReqFlow = authUidFlow.flatMapLatest { uid ->
            if (uid.isBlank() || remoteGateway == null) flowOf(emptyList())
            else remoteGateway.observeOutgoingRequests(uid)
        }
        val incomingReqFlow = authUidFlow.flatMapLatest { uid ->
            if (uid.isBlank() || remoteGateway == null) flowOf(emptyList())
            else remoteGateway.observeIncomingRequests(uid)
        }

        val remoteCombined = combine(
            ownerLinksFlow,
            partnerLinksFlow,
            outgoingReqFlow,
            incomingReqFlow,
            latestInviteFlow
        ) { ownerLinks, partnerLinks, outgoing, incoming, invite ->
            RemoteAccountabilityState(ownerLinks, partnerLinks, outgoing, incoming, invite)
        }

        return combine(
            localStore.accountabilityConfigDao().observeConfig(),
            localStore.timeDelayRequestDao().observeAll(),
            remoteCombined,
            authUidFlow,
            refreshNonce
        ) { configEntity, delayEntities, remote, activeUid, _ ->
            val nowMs = clockMs()
            val config = configEntity?.toDomain() ?: AccountabilityConfig()
            val delayRequests = delayEntities.map { it.toDomain() }

            // Sync runtime cache for EmberAccessibilityService.
            TelegramSearchRuntimeCache.enabled =
                config.blockTelegramSearch && config.telegramDisclosureAcceptedAtMs > 0L

            val (a11yState, a11yDetail) = accessibilityProbeProvider()
            val (tgState, tgDetail) = evaluateTelegramBlockStatus(config, a11yState)

            val activeOwnerLink = remote.ownerLinks.firstOrNull { it.statusEnum == PartnerLinkStatus.ACTIVE }
                ?: remote.ownerLinks.firstOrNull { it.statusEnum == PartnerLinkStatus.INVITED }

            AccountabilityDashboard(
                config = config,
                timeDelayRequests = delayRequests,
                isSignedIn = activeUid.isNotBlank(),
                currentUserUid = activeUid,
                partnerLinkAsOwner = activeOwnerLink,
                partnerLinksAsPartner = remote.partnerLinks.filter { it.statusEnum == PartnerLinkStatus.ACTIVE },
                outgoingRequests = remote.outgoingRequests,
                incomingPartnerRequests = remote.incomingRequests,
                latestInvite = remote.latestInvite,
                accessibilityState = a11yState,
                accessibilityDetail = a11yDetail,
                telegramBlockStatus = tgState,
                telegramBlockDetail = tgDetail,
                nowMs = nowMs
            )
        }
    }

    suspend fun getConfig(): AccountabilityConfig =
        localStore.accountabilityConfigDao().getConfig()?.toDomain() ?: AccountabilityConfig()

    suspend fun updateMode(mode: AccountabilityMode) {
        val current = getConfig()
        val updated = current.copy(mode = mode, updatedAtMs = clockMs())
        localStore.accountabilityConfigDao().upsert(updated.toEntity())
        triggerRefresh()
    }

    suspend fun updateProtectedFeatures(features: Set<ProtectedFeature>) {
        val current = getConfig()
        val updated = current.copy(protectedFeatures = features, updatedAtMs = clockMs())
        localStore.accountabilityConfigDao().upsert(updated.toEntity())
        triggerRefresh()
    }

    suspend fun updateMyselfSettings(length: Int, timeLimitSeconds: Int, maxAttempts: Int) {
        val current = getConfig()
        val updated = current.copy(
            myselfChallengeLength = length.coerceIn(8, 32),
            myselfTimeLimitSeconds = timeLimitSeconds.coerceIn(30, 300),
            myselfMaxAttempts = maxAttempts.coerceIn(1, 10),
            updatedAtMs = clockMs()
        )
        localStore.accountabilityConfigDao().upsert(updated.toEntity())
        triggerRefresh()
    }

    suspend fun updateTimeDelayHours(hours: Int) {
        val current = getConfig()
        val updated = current.copy(
            timeDelayHours = hours.coerceIn(1, 168),
            updatedAtMs = clockMs()
        )
        localStore.accountabilityConfigDao().upsert(updated.toEntity())
        triggerRefresh()
    }

    suspend fun setBlockTelegramSearch(enabled: Boolean, disclosureAccepted: Boolean = false) {
        val current = getConfig()
        val now = clockMs()
        val acceptedAt = when {
            disclosureAccepted -> now
            else -> current.telegramDisclosureAcceptedAtMs
        }
        val updated = current.copy(
            blockTelegramSearch = enabled,
            telegramDisclosureAcceptedAtMs = acceptedAt,
            updatedAtMs = now
        )
        localStore.accountabilityConfigDao().upsert(updated.toEntity())
        TelegramSearchRuntimeCache.enabled =
            updated.blockTelegramSearch && updated.telegramDisclosureAcceptedAtMs > 0L
        triggerRefresh()
    }

    suspend fun syncLocalPartnerCache(link: AccountabilityPartnerLink?) {
        val current = getConfig()
        val updated = if (link != null && link.statusEnum == PartnerLinkStatus.ACTIVE) {
            current.copy(
                activePartnerLinkId = link.id,
                activePartnerUid = link.partnerUid,
                activePartnerDisplayName = link.partnerDisplayName,
                updatedAtMs = clockMs()
            )
        } else {
            current.copy(
                activePartnerLinkId = "",
                activePartnerUid = "",
                activePartnerDisplayName = "",
                updatedAtMs = clockMs()
            )
        }
        localStore.accountabilityConfigDao().upsert(updated.toEntity())
    }

    // -------------------------------------------------------------------------
    // Time Delay & Emergency Recovery (Persisted in Room)
    // -------------------------------------------------------------------------

    suspend fun createTimeDelayRequest(
        feature: ProtectedFeature,
        reason: String,
        delayHours: Int? = null,
        isEmergencyRecovery: Boolean = false
    ): TimeDelayDisableRequest {
        val config = getConfig()
        val now = clockMs()
        val hours = (delayHours ?: if (isEmergencyRecovery) {
            AccountabilityConfig.EMERGENCY_RECOVERY_HOURS
        } else {
            config.timeDelayHours
        }).coerceIn(1, 168)

        val request = TimeDelayDisableRequest(
            id = idGenerator(),
            feature = feature,
            reason = reason.trim().take(200),
            requestedAtMs = now,
            unlockAtMs = now + hours * TimeDelayCalculator.HOUR_MS,
            status = AccountabilityRequestStatus.PENDING,
            isEmergencyRecovery = isEmergencyRecovery,
            resolvedAtMs = 0L
        )
        localStore.timeDelayRequestDao().upsert(request.toEntity())
        triggerRefresh()
        return request
    }

    suspend fun cancelTimeDelayRequest(requestId: String) {
        localStore.timeDelayRequestDao().updateStatus(
            id = requestId,
            status = AccountabilityRequestStatus.CANCELLED.name,
            resolvedAtMs = clockMs()
        )
        triggerRefresh()
    }

    suspend fun confirmTimeDelayRequestIfReady(requestId: String): Result<TimeDelayDisableRequest> {
        val entity = localStore.timeDelayRequestDao().getById(requestId)
            ?: return Result.failure(IllegalStateException("Request not found."))
        val request = entity.toDomain()
        val eval = TimeDelayCalculator.evaluate(request, clockMs())
        if (!eval.isReadyToConfirm) {
            return Result.failure(
                IllegalStateException(
                    if (eval.clockRollbackDetected) {
                        "Device clock rollback detected. Protection remains active until the full delay passes."
                    } else {
                        "Waiting period is still active (${eval.formattedRemaining})."
                    }
                )
            )
        }
        val resolvedAt = clockMs()
        localStore.timeDelayRequestDao().updateStatus(
            id = requestId,
            status = AccountabilityRequestStatus.CONSUMED.name,
            resolvedAtMs = resolvedAt
        )
        triggerRefresh()
        return Result.success(
            request.copy(status = AccountabilityRequestStatus.CONSUMED, resolvedAtMs = resolvedAt)
        )
    }

    suspend fun findReadyTimeDelayRequests(): List<TimeDelayDisableRequest> {
        val now = clockMs()
        return localStore.timeDelayRequestDao().getAll()
            .map { it.toDomain() }
            .filter { TimeDelayCalculator.evaluate(it, now).isReadyToConfirm }
    }

    // -------------------------------------------------------------------------
    // Friend Mode (Authenticated Firestore)
    // -------------------------------------------------------------------------

    suspend fun createPartnerInvite(ownerDisplayName: String): Result<PendingPartnerInvite> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.createInvite(ownerDisplayName).onSuccess { invite ->
            latestInviteFlow.value = invite
            triggerRefresh()
        }
    }

    suspend fun acceptPartnerInvite(shareToken: String, partnerDisplayName: String): Result<String> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.acceptInvite(shareToken, partnerDisplayName).onSuccess {
            triggerRefresh()
        }
    }

    suspend fun revokePartnerLink(linkId: String): Result<Unit> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.revokeLink(linkId).onSuccess {
            syncLocalPartnerCache(null)
            latestInviteFlow.value = null
            triggerRefresh()
        }
    }

    suspend fun createFriendApprovalRequest(
        link: AccountabilityPartnerLink,
        ownerDisplayName: String,
        feature: ProtectedFeature,
        reason: String
    ): Result<String> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.createApprovalRequest(link, ownerDisplayName, feature, reason).onSuccess {
            triggerRefresh()
        }
    }

    suspend fun decidePartnerRequest(requestId: String, approve: Boolean): Result<Unit> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.decideRequest(requestId, approve).onSuccess { triggerRefresh() }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.cancelRequest(requestId).onSuccess { triggerRefresh() }
    }

    suspend fun markFriendRequestExpired(requestId: String): Result<Unit> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.markRequestExpired(requestId).onSuccess { triggerRefresh() }
    }

    suspend fun consumeApprovedFriendRequest(requestId: String): Result<Unit> {
        val gw = remoteGateway
            ?: return Result.failure(IllegalStateException("Cloud service is unavailable."))
        return gw.consumeApprovedRequest(requestId).onSuccess { triggerRefresh() }
    }

    private data class RemoteAccountabilityState(
        val ownerLinks: List<AccountabilityPartnerLink>,
        val partnerLinks: List<AccountabilityPartnerLink>,
        val outgoingRequests: List<AccountabilityApprovalRequest>,
        val incomingRequests: List<AccountabilityApprovalRequest>,
        val latestInvite: PendingPartnerInvite?
    )

    companion object {
        @Volatile
        private var INSTANCE: AccountabilityRepository? = null

        fun getInstance(context: Context): AccountabilityRepository {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                INSTANCE ?: AccountabilityRepository(
                    localStore = EmberDatabase.getInstance(appContext),
                    remoteGateway = null,
                    accessibilityProbeProvider = { probeAccessibility(appContext) }
                ).also { INSTANCE = it }
            }
        }

        fun probeAccessibility(context: Context): Pair<ProtectionStatusState, String> {
            val result = AndroidPermissionProbe(context).check(ProtectionPermissionType.ACCESSIBILITY)
            val mapped = when (result.state) {
                PermissionHealthState.ACTIVE ->
                    if (EmberAccessibilityService.isConnected) ProtectionStatusState.ACTIVE
                    else ProtectionStatusState.NEEDS_ATTENTION
                PermissionHealthState.DISABLED -> ProtectionStatusState.PERMISSION_REQUIRED
                PermissionHealthState.NEEDS_ATTENTION -> ProtectionStatusState.NEEDS_ATTENTION
                PermissionHealthState.NOT_SUPPORTED -> ProtectionStatusState.UNSUPPORTED
                PermissionHealthState.UNABLE_TO_VERIFY -> ProtectionStatusState.UNABLE_TO_VERIFY
            }
            return mapped to result.detail
        }

        fun evaluateTelegramBlockStatus(
            config: AccountabilityConfig,
            accessibilityState: ProtectionStatusState
        ): Pair<ProtectionStatusState, String> = when {
            !config.blockTelegramSearch ->
                ProtectionStatusState.DISABLED to "Telegram Search Blocking is turned off."
            config.telegramDisclosureAcceptedAtMs <= 0L ->
                ProtectionStatusState.PERMISSION_REQUIRED to "Accept the Accessibility disclosure before enabling Telegram Search Blocking."
            accessibilityState != ProtectionStatusState.ACTIVE ->
                ProtectionStatusState.PERMISSION_REQUIRED to "Enable WILLGUARD Accessibility Service in Android Settings so Telegram Search can be detected."
            else ->
                ProtectionStatusState.USER_CONFIGURED to "Monitoring supported Telegram search screens (best-effort; Telegram updates may change UI signals)."
        }
    }
}
