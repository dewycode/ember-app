package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.accountability.AccountabilityNotifier
import com.example.data.accountability.AccountabilityRepository
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.MyselfChallengeState
import com.example.data.model.MyselfChallengeEngine
import com.example.data.model.PartnerLinkStatus
import com.example.data.model.ProtectedFeature
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Coordinates Accountability Partner modes (Friend, Myself, Time Delay) and
 * Telegram Search Blocking without holding in-memory timers as the source of truth.
 */
class AccountabilityViewModel(
    private val repository: AccountabilityRepository,
    private val appContext: Context
) : ViewModel() {

    private val _tickerOverrideMs = MutableStateFlow(System.currentTimeMillis())

    private val tickerMs: StateFlow<Long> = kotlinx.coroutines.flow.flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(now)
            kotlinx.coroutines.delay(1_000L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = System.currentTimeMillis()
    )

    val dashboard: StateFlow<AccountabilityDashboard> = combine(
        repository.observeDashboard(),
        tickerMs,
        _tickerOverrideMs
    ) { dash, tick, override ->
        dash.copy(nowMs = maxOf(tick, override))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AccountabilityDashboard()
    )

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _activeChallenge = MutableStateFlow<MyselfChallengeState?>(null)
    val activeChallenge: StateFlow<MyselfChallengeState?> = _activeChallenge.asStateFlow()

    init {
        // Watch incoming partner requests and owner link updates via the single shared dashboard flow.
        viewModelScope.launch {
            dashboard.collect { dash ->
                val activeOwnerLink = dash.partnerLinkAsOwner?.takeIf {
                    it.statusEnum == PartnerLinkStatus.ACTIVE
                }
                if (activeOwnerLink != null &&
                    dash.config.activePartnerLinkId != activeOwnerLink.id
                ) {
                    repository.syncLocalPartnerCache(activeOwnerLink)
                } else if (!dash.isSignedIn && dash.config.activePartnerLinkId.isNotEmpty()) {
                    repository.syncLocalPartnerCache(null)
                }
                val firstPendingIncoming = dash.incomingPartnerRequests.firstOrNull {
                    it.statusEnum == AccountabilityRequestStatus.PENDING &&
                        it.expiresAtMs > System.currentTimeMillis()
                }
                if (firstPendingIncoming != null) {
                    AccountabilityNotifier.notifyIncomingPartnerRequest(
                        context = appContext,
                        requestId = firstPendingIncoming.id,
                        requesterName = firstPendingIncoming.ownerDisplayName,
                        featureLabel = firstPendingIncoming.featureLabel
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun refresh() {
        _tickerOverrideMs.value = System.currentTimeMillis()
        repository.triggerRefresh()
    }

    fun setMode(mode: AccountabilityMode) {
        viewModelScope.launch {
            repository.updateMode(mode)
            _message.value = when (mode) {
                AccountabilityMode.NONE -> "Accountability mode turned off."
                AccountabilityMode.FRIEND -> "Friend Mode requires cloud partner sync, which is unavailable in local-first mode."
                AccountabilityMode.MYSELF -> "Myself Mode selected. Protected changes now require completing a challenge."
                AccountabilityMode.TIME_DELAY -> "Time Delay Mode selected. Protected changes now require a ${dashboard.value.config.timeDelayHours}-hour wait."
            }
        }
    }

    fun toggleProtectedFeature(feature: ProtectedFeature, enabled: Boolean) {
        viewModelScope.launch {
            val current = dashboard.value.config.protectedFeatures.toMutableSet()
            if (enabled) current.add(feature) else current.remove(feature)
            repository.updateProtectedFeatures(current)
        }
    }

    fun updateMyselfSettings(length: Int, timeLimitSeconds: Int, maxAttempts: Int) {
        viewModelScope.launch {
            repository.updateMyselfSettings(length, timeLimitSeconds, maxAttempts)
            _message.value = "Myself Mode challenge settings saved."
        }
    }

    fun updateTimeDelayHours(hours: Int) {
        viewModelScope.launch {
            repository.updateTimeDelayHours(hours)
            _message.value = "Time Delay updated to ${hours.coerceIn(1, 168)} hours."
        }
    }

    fun setBlockTelegramSearch(enabled: Boolean, disclosureAccepted: Boolean = false) {
        viewModelScope.launch {
            repository.setBlockTelegramSearch(enabled, disclosureAccepted)
            _message.value = if (enabled) {
                "Telegram Search Blocking enabled. Ensure WILLGUARD Accessibility Service is active."
            } else {
                "Telegram Search Blocking turned off."
            }
        }
    }

    // -------------------------------------------------------------------------
    // Myself Mode Challenge
    // -------------------------------------------------------------------------

    fun startNewChallenge() {
        val cfg = dashboard.value.config
        _activeChallenge.value = MyselfChallengeEngine.generate(
            length = cfg.myselfChallengeLength,
            timeLimitSeconds = cfg.myselfTimeLimitSeconds,
            maxAttempts = cfg.myselfMaxAttempts,
            nowMs = System.currentTimeMillis()
        )
    }

    fun clearChallenge() {
        _activeChallenge.value = null
    }

    fun submitChallengeAttempt(input: String): com.example.data.model.ChallengeCheckResult? {
        val current = _activeChallenge.value ?: return null
        val result = MyselfChallengeEngine.checkAttempt(current, input, System.currentTimeMillis())
        _activeChallenge.value = result.updatedState
        return result
    }

    // -------------------------------------------------------------------------
    // Time Delay & Emergency Recovery
    // -------------------------------------------------------------------------

    fun createTimeDelayRequest(
        feature: ProtectedFeature,
        reason: String,
        isEmergencyRecovery: Boolean = false,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val req = repository.createTimeDelayRequest(
                feature = feature,
                reason = reason,
                isEmergencyRecovery = isEmergencyRecovery
            )
            _message.value = if (isEmergencyRecovery) {
                "Emergency recovery started (24-hour waiting period). Protection stays active."
            } else {
                "Time delay started for ${req.feature.title}. Protection stays active until it completes."
            }
            onCreated()
        }
    }

    fun cancelTimeDelayRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelTimeDelayRequest(requestId)
            _message.value = "Pending request cancelled. Protection remains active."
        }
    }

    fun confirmTimeDelayRequest(requestId: String, onConfirmed: (ProtectedFeature, Boolean) -> Unit) {
        viewModelScope.launch {
            repository.confirmTimeDelayRequestIfReady(requestId)
                .onSuccess { req ->
                    _message.value = if (req.isEmergencyRecovery) {
                        "Emergency recovery confirmed. Accountability mode reset to Off."
                    } else {
                        "Waiting period completed for ${req.feature.title}."
                    }
                    onConfirmed(req.feature, req.isEmergencyRecovery)
                }
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Request is not ready yet."
                }
        }
    }

    // -------------------------------------------------------------------------
    // Friend Mode (Authenticated Firestore)
    // -------------------------------------------------------------------------

    fun createPartnerInvite(ownerDisplayName: String) {
        viewModelScope.launch {
            repository.createPartnerInvite(ownerDisplayName)
                .onSuccess {
                    _message.value = "Single-use invitation created. Share the token securely with your trusted partner."
                }
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Could not create partner invitation."
                }
        }
    }

    fun acceptPartnerInvite(shareToken: String, partnerDisplayName: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repository.acceptPartnerInvite(shareToken, partnerDisplayName)
                .onSuccess {
                    _message.value = "Connected as an accountability partner."
                    onSuccess()
                }
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Could not accept invitation."
                }
        }
    }

    fun revokePartnerLink(linkId: String) {
        viewModelScope.launch {
            repository.revokePartnerLink(linkId)
                .onSuccess {
                    _message.value = "Accountability partner link disconnected."
                }
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Could not disconnect partner link."
                }
        }
    }

    fun requestFriendApproval(
        ownerDisplayName: String,
        feature: ProtectedFeature,
        reason: String,
        onCreated: () -> Unit = {}
    ) {
        val activeLink = dashboard.value.partnerLinkAsOwner?.takeIf {
            it.statusEnum == PartnerLinkStatus.ACTIVE
        }
        if (activeLink == null) {
            _message.value = "No active partner connected. Use Emergency Recovery if your partner is unavailable."
            return
        }
        viewModelScope.launch {
            repository.createFriendApprovalRequest(activeLink, ownerDisplayName, feature, reason)
                .onSuccess {
                    _message.value = "Approval request sent to ${activeLink.partnerDisplayName.ifBlank { "your partner" }}."
                    onCreated()
                }
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Could not create approval request."
                }
        }
    }

    fun decideIncomingRequest(request: AccountabilityApprovalRequest, approve: Boolean) {
        viewModelScope.launch {
            repository.decidePartnerRequest(request.id, approve)
                .onSuccess {
                    _message.value = if (approve) {
                        "Approved request for ${request.ownerDisplayName}."
                    } else {
                        "Rejected request for ${request.ownerDisplayName}."
                    }
                }
                .onFailure { err ->
                    _message.value = err.localizedMessage ?: "Could not record your decision."
                }
        }
    }

    fun cancelOutgoingFriendRequest(requestId: String) {
        viewModelScope.launch {
            repository.cancelFriendRequest(requestId)
                .onSuccess { _message.value = "Approval request cancelled." }
                .onFailure { err -> _message.value = err.localizedMessage ?: "Could not cancel request." }
        }
    }

    fun markFriendRequestExpired(requestId: String) {
        viewModelScope.launch {
            repository.markFriendRequestExpired(requestId)
                .onSuccess { _message.value = "Request marked expired." }
                .onFailure { err -> _message.value = err.localizedMessage ?: "Could not update request." }
        }
    }

    fun consumeApprovedFriendRequest(request: AccountabilityApprovalRequest, onAllowed: () -> Unit) {
        viewModelScope.launch {
            repository.consumeApprovedFriendRequest(request.id)
                .onSuccess { onAllowed() }
                .onFailure { err -> _message.value = err.localizedMessage ?: "Approval could not be applied." }
        }
    }
}
