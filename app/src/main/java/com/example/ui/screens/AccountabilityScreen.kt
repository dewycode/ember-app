package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.dns.PrivateDnsIntents
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.ChallengeCheckResult
import com.example.data.model.MyselfChallengeState
import com.example.data.model.ProtectedFeature
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors

@Composable
fun AccountabilityScreen(
    dashboard: AccountabilityDashboard,
    isGuest: Boolean,
    userDisplayName: String,
    activeChallenge: MyselfChallengeState?,
    onBack: () -> Unit,
    onConnectGoogle: () -> Unit,
    onSelectMode: (AccountabilityMode) -> Unit,
    onToggleProtectedFeature: (ProtectedFeature, Boolean) -> Unit,
    onUpdateMyselfSettings: (Int, Int, Int) -> Unit,
    onStartNewChallenge: () -> Unit,
    onSubmitChallenge: (String) -> ChallengeCheckResult?,
    onClearChallenge: () -> Unit,
    onCreateTimeDelayRequest: (ProtectedFeature, String, Boolean) -> Unit,
    onCancelTimeDelayRequest: (String) -> Unit,
    onConfirmTimeDelayRequest: (String, (ProtectedFeature, Boolean) -> Unit) -> Unit,
    onSetBlockTelegramSearch: (Boolean, Boolean) -> Unit,
    onCreatePartnerInvite: (String) -> Unit,
    onAcceptPartnerInvite: (String, String) -> Unit,
    onRevokePartnerLink: (String) -> Unit,
    onRequestFriendApproval: (String, ProtectedFeature, String) -> Unit,
    onDecideIncomingRequest: (AccountabilityApprovalRequest, Boolean) -> Unit,
    onCancelOutgoingFriendRequest: (String) -> Unit,
    onMarkFriendRequestExpired: (String) -> Unit,
    onConsumeApprovedFriendRequest: (AccountabilityApprovalRequest, () -> Unit) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    var showTelegramDisclosure by remember { mutableStateOf(false) }
    var showTelegramInfo by remember { mutableStateOf(false) }
    var showEmergencyRecovery by remember { mutableStateOf(false) }
    var pendingEnableMode by remember { mutableStateOf<AccountabilityMode?>(null) }
    var gatedAction by remember { mutableStateOf<Pair<ProtectedFeature, () -> Unit>?>(null) }
    var showPreviewChallenge by remember { mutableStateOf(false) }

    fun copyToken(token: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("WILLGUARD Partner Invite", token))
        onNotify("Invitation token copied to clipboard.")
    }

    fun openAccessibility() {
        if (!PrivateDnsIntents.openAccessibilitySettings(context)) {
            onNotify("Open Android Settings → Accessibility → WILLGUARD Commitment Check.")
        }
    }

    fun runWithGateIfProtected(feature: ProtectedFeature, action: () -> Unit) {
        if (!dashboard.config.isFeatureProtected(feature)) {
            action()
            return
        }
        when (dashboard.config.mode) {
            AccountabilityMode.NONE -> action()
            AccountabilityMode.MYSELF -> {
                onStartNewChallenge()
                gatedAction = feature to action
            }
            AccountabilityMode.TIME_DELAY,
            AccountabilityMode.FRIEND -> {
                gatedAction = feature to action
            }
        }
    }

    fun handleModeSelection(target: AccountabilityMode) {
        val current = dashboard.config.mode
        if (target == current) return
        val isLoweringOrChanging = current != AccountabilityMode.NONE &&
            dashboard.config.isFeatureProtected(ProtectedFeature.ACCOUNTABILITY_SETTINGS)
        if (isLoweringOrChanging) {
            runWithGateIfProtected(ProtectedFeature.ACCOUNTABILITY_SETTINGS) {
                onSelectMode(target)
            }
        } else if (target != AccountabilityMode.NONE) {
            pendingEnableMode = target
        } else {
            onSelectMode(target)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Summary header
            EmberCard(
                containerColor = EmberColors.ElevatedCard,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Accountability & App Safeguards",
                    style = MaterialTheme.typography.titleLarge,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Active mode: ${dashboard.config.mode.title} • ${dashboard.config.protectedFeatures.size} protected ${if (dashboard.config.protectedFeatures.size == 1) "control" else "controls"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryBright
                )
            }

            // Feature 2: Dedicated Telegram Search Blocking card
            TelegramSearchBlockCard(
                dashboard = dashboard,
                onRequestToggle = { enable ->
                    if (enable) {
                        if (dashboard.config.telegramDisclosureAcceptedAtMs <= 0L) {
                            showTelegramDisclosure = true
                        } else {
                            onSetBlockTelegramSearch(true, false)
                        }
                    } else {
                        runWithGateIfProtected(ProtectedFeature.TELEGRAM_SEARCH_BLOCK) {
                            onSetBlockTelegramSearch(false, false)
                        }
                    }
                },
                onOpenInfo = { showTelegramInfo = true },
                onOpenAccessibilitySettings = ::openAccessibility
            )

            // Feature 1: Mode selector (Off / Friend / Myself / Time Delay)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Accountability Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                AccountabilityMode.entries.forEach { mode ->
                    val selected = dashboard.config.mode == mode
                    Surface(
                        onClick = { handleModeSelection(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) EmberColors.PrimaryContainer else EmberColors.Card,
                        border = BorderStroke(
                            1.dp,
                            if (selected) EmberColors.PrimaryBright else EmberColors.Border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("accountability_mode_${mode.name.lowercase()}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (selected) EmberColors.PrimaryBright else EmberColors.MutedText,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = mode.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = mode.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmberColors.SecondaryText
                                )
                            }
                            Text(
                                text = mode.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                    }
                }
            }

            // Protected feature selection
            ProtectedFeaturesCard(
                selectedFeatures = dashboard.config.protectedFeatures,
                onToggleFeature = { feature, checked ->
                    if (!checked && dashboard.config.isFeatureProtected(ProtectedFeature.ACCOUNTABILITY_SETTINGS)) {
                        runWithGateIfProtected(ProtectedFeature.ACCOUNTABILITY_SETTINGS) {
                            onToggleProtectedFeature(feature, false)
                        }
                    } else {
                        onToggleProtectedFeature(feature, checked)
                    }
                }
            )

            // Active mode-specific panels
            when (dashboard.config.mode) {
                AccountabilityMode.FRIEND -> FriendModeSection(
                    dashboard = dashboard,
                    isGuest = isGuest,
                    onConnectGoogle = onConnectGoogle,
                    onCreateInvite = { onCreatePartnerInvite(userDisplayName) },
                    onCopyShareToken = ::copyToken,
                    onAcceptInvite = { token -> onAcceptPartnerInvite(token, userDisplayName) },
                    onRevokeLink = onRevokePartnerLink,
                    onCancelOutgoingRequest = onCancelOutgoingFriendRequest,
                    onMarkExpired = onMarkFriendRequestExpired,
                    onDecideIncoming = onDecideIncomingRequest,
                    onStartEmergencyRecovery = { showEmergencyRecovery = true }
                )

                AccountabilityMode.MYSELF -> MyselfModeSection(
                    dashboard = dashboard,
                    onUpdateSettings = onUpdateMyselfSettings,
                    onPreviewChallenge = {
                        onStartNewChallenge()
                        showPreviewChallenge = true
                    }
                )

                AccountabilityMode.TIME_DELAY -> TimeDelaySection(
                    dashboard = dashboard,
                    onCancelRequest = onCancelTimeDelayRequest,
                    onConfirmRequest = { reqId ->
                        onConfirmTimeDelayRequest(reqId) { feature, isEmergency ->
                            when {
                                isEmergency -> onSelectMode(AccountabilityMode.NONE)
                                feature == ProtectedFeature.TELEGRAM_SEARCH_BLOCK -> onSetBlockTelegramSearch(false, false)
                                feature == ProtectedFeature.ACCOUNTABILITY_SETTINGS -> onSelectMode(AccountabilityMode.NONE)
                            }
                        }
                    }
                )

                AccountabilityMode.NONE -> Unit
            }

            // Show pending emergency recovery requests even if mode switched
            if (dashboard.config.mode != AccountabilityMode.TIME_DELAY &&
                dashboard.timeDelayRequests.any {
                    it.status == AccountabilityRequestStatus.PENDING ||
                        it.status == AccountabilityRequestStatus.READY_TO_CONFIRM
                }
            ) {
                TimeDelaySection(
                    dashboard = dashboard,
                    onCancelRequest = onCancelTimeDelayRequest,
                    onConfirmRequest = { reqId ->
                        onConfirmTimeDelayRequest(reqId) { feature, isEmergency ->
                            if (isEmergency || feature == ProtectedFeature.ACCOUNTABILITY_SETTINGS) {
                                onSelectMode(AccountabilityMode.NONE)
                            } else if (feature == ProtectedFeature.TELEGRAM_SEARCH_BLOCK) {
                                onSetBlockTelegramSearch(false, false)
                            }
                        }
                    }
                )
            }

            // Safety & recovery note
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = EmberColors.MilestoneAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Safety & Recovery",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.PrimaryText
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Accountability never creates a permanent lockout. If a trusted partner is unavailable, use the 24-hour Emergency Recovery option. Ordinary Android apps cannot prevent uninstallation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                if (dashboard.config.mode == AccountabilityMode.FRIEND) {
                    Spacer(modifier = Modifier.height(10.dp))
                    EmberSecondaryButton(
                        text = "Start 24h Emergency Recovery",
                        onClick = { showEmergencyRecovery = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // Dialogs
    pendingEnableMode?.let { mode ->
        AccountabilityEnableWarningDialog(
            mode = mode,
            onConfirm = {
                onSelectMode(mode)
                pendingEnableMode = null
            },
            onDismiss = { pendingEnableMode = null }
        )
    }

    if (showTelegramDisclosure) {
        TelegramSearchDisclosureDialog(
            onAccept = {
                showTelegramDisclosure = false
                onSetBlockTelegramSearch(true, true)
            },
            onDismiss = { showTelegramDisclosure = false }
        )
    }

    if (showTelegramInfo) {
        TelegramSearchInfoDialog(onDismiss = { showTelegramInfo = false })
    }

    if (showEmergencyRecovery) {
        EmergencyRecoveryDialog(
            onConfirm = { reason ->
                showEmergencyRecovery = false
                onCreateTimeDelayRequest(ProtectedFeature.ACCOUNTABILITY_SETTINGS, reason, true)
            },
            onDismiss = { showEmergencyRecovery = false }
        )
    }

    // Preview Myself Challenge
    if (showPreviewChallenge && activeChallenge != null) {
        MyselfChallengeDialog(
            featureTitle = "preview mode",
            challenge = activeChallenge,
            nowMs = dashboard.nowMs,
            onSubmit = onSubmitChallenge,
            onRegenerate = onStartNewChallenge,
            onPassed = {
                showPreviewChallenge = false
                onClearChallenge()
                onNotify("Challenge passed!")
            },
            onDismiss = {
                showPreviewChallenge = false
                onClearChallenge()
            }
        )
    }

    // Active accountability gate dialog for protected actions
    val currentGate = gatedAction
    if (currentGate != null) {
        val (feature, action) = currentGate
        when (dashboard.config.mode) {
            AccountabilityMode.MYSELF -> {
                activeChallenge?.let { ch ->
                    MyselfChallengeDialog(
                        featureTitle = feature.title,
                        challenge = ch,
                        nowMs = dashboard.nowMs,
                        onSubmit = onSubmitChallenge,
                        onRegenerate = onStartNewChallenge,
                        onPassed = {
                            gatedAction = null
                            onClearChallenge()
                            action()
                        },
                        onDismiss = {
                            gatedAction = null
                            onClearChallenge()
                        }
                    )
                }
            }
            AccountabilityMode.TIME_DELAY -> {
                TimeDelayRequestDialog(
                    feature = feature,
                    delayHours = dashboard.config.timeDelayHours,
                    onCreate = { reason ->
                        gatedAction = null
                        onCreateTimeDelayRequest(feature, reason, false)
                    },
                    onDismiss = { gatedAction = null }
                )
            }
            AccountabilityMode.FRIEND -> {
                val approved = dashboard.outgoingRequests.firstOrNull {
                    it.featureEnum == feature &&
                        it.statusEnum == AccountabilityRequestStatus.APPROVED &&
                        it.expiresAtMs > dashboard.nowMs
                }
                FriendApprovalRequestDialog(
                    feature = feature,
                    partnerName = dashboard.partnerLinkAsOwner?.partnerDisplayName.orEmpty(),
                    approvedRequest = approved,
                    onSendRequest = { reason ->
                        gatedAction = null
                        onRequestFriendApproval(userDisplayName, feature, reason)
                    },
                    onUseApproved = { req ->
                        gatedAction = null
                        onConsumeApprovedFriendRequest(req, action)
                    },
                    onEmergencyRecovery = {
                        gatedAction = null
                        showEmergencyRecovery = true
                    },
                    onDismiss = { gatedAction = null }
                )
            }
            AccountabilityMode.NONE -> gatedAction = null
        }
    }
}
