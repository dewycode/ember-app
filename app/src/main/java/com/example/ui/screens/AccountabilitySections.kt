package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.PartnerLinkStatus
import com.example.data.model.ProtectedFeature
import com.example.data.model.ProtectionStatusState
import com.example.data.model.TimeDelayCalculator
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular

@Composable
fun TelegramSearchBlockCard(
    dashboard: AccountabilityDashboard,
    onRequestToggle: (Boolean) -> Unit,
    onOpenInfo: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit
) {
    EmberCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("telegram_search_block_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SearchOff,
                    contentDescription = null,
                    tint = EmberColors.PrimaryBright,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Block Telegram Search",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
            }
            IconButton(
                onClick = onOpenInfo,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("telegram_search_info_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "About Telegram Search Blocking",
                    tint = EmberColors.SecondaryText
                )
            }
            Switch(
                checked = dashboard.config.blockTelegramSearch,
                onCheckedChange = onRequestToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = EmberColors.Background,
                    checkedTrackColor = EmberColors.SecondaryBlue,
                    uncheckedThumbColor = EmberColors.MutedText,
                    uncheckedTrackColor = EmberColors.SecondaryBackground,
                    uncheckedBorderColor = EmberColors.ControlBorder
                ),
                modifier = Modifier.testTag("telegram_search_block_switch")
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Restrict access to Telegram's search functionality while allowing other Telegram features to remain available.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Detection Status",
                style = MaterialTheme.typography.labelMedium,
                color = EmberColors.MutedText
            )
            ProtectionStatusBadge(state = dashboard.telegramBlockStatus)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = dashboard.telegramBlockDetail,
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        if (dashboard.config.blockTelegramSearch && dashboard.accessibilityState != ProtectionStatusState.ACTIVE) {
            Spacer(modifier = Modifier.height(10.dp))
            EmberSecondaryButton(
                text = "Open Accessibility Settings",
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("telegram_open_accessibility_button")
            )
        }
    }
}

@Composable
fun FriendModeSection(
    dashboard: AccountabilityDashboard,
    isGuest: Boolean,
    onConnectGoogle: () -> Unit,
    onCreateInvite: () -> Unit,
    onCopyShareToken: (String) -> Unit,
    onAcceptInvite: (String) -> Unit,
    onRevokeLink: (String) -> Unit,
    onCancelOutgoingRequest: (String) -> Unit,
    onMarkExpired: (String) -> Unit,
    onDecideIncoming: (AccountabilityApprovalRequest, Boolean) -> Unit,
    onStartEmergencyRecovery: () -> Unit
) {
    var acceptTokenInput by remember { mutableStateOf("") }

    EmberCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("friend_mode_section_card")
    ) {
        Text(
            text = "Friend Mode: Trusted Partner",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Uses signed-in Google verification and single-use SHA-256 hashed invite tokens. Your partner never sees browsing activity, keywords, or Telegram content.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (isGuest || !dashboard.isSignedIn) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmberColors.AmberContainer,
                border = BorderStroke(1.dp, EmberColors.MilestoneAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sign in with Google required for Friend Mode",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.WarnText
                    )
                    Text(
                        text = "Friend Mode needs verified accounts so only your chosen partner can approve requests. Guest Mode continues to support Myself Mode and 24-hour Time Delay Mode offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    EmberPrimaryButton(
                        text = "Sign in with Google",
                        onClick = onConnectGoogle,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            return@EmberCard
        }

        val ownerLink = dashboard.partnerLinkAsOwner
        if (ownerLink != null && ownerLink.statusEnum == PartnerLinkStatus.ACTIVE) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmberColors.TealContainer,
                border = BorderStroke(1.dp, EmberColors.SuccessTeal.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Connected Partner: ${ownerLink.partnerDisplayName.ifBlank { "Trusted Partner" }}",
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.SuccessTeal
                    )
                    Text(
                        text = "Approvals are tied to their verified Google account. Only high-level feature names are shared.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    EmberSecondaryButton(
                        text = "Disconnect Partner",
                        onClick = { onRevokeLink(ownerLink.id) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            EmberPrimaryButton(
                text = if (ownerLink?.statusEnum == PartnerLinkStatus.INVITED) "Generate New Invite Token" else "Invite a Trusted Partner",
                onClick = onCreateInvite,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("friend_create_invite_button")
            )
            val invite = dashboard.latestInvite
            if (invite != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Primary.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Single-Use Share Token",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmberColors.SecondaryText
                            )
                            Text(
                                text = invite.shareString,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.PrimaryBright
                            )
                        }
                        IconButton(
                            onClick = { onCopyShareToken(invite.shareString) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy partner invitation token",
                                tint = EmberColors.PrimaryBright
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Accept a Friend's Invitation",
            style = MaterialTheme.typography.titleSmall,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = acceptTokenInput,
            onValueChange = { acceptTokenInput = it },
            label = { Text("Paste EMBER:linkId:XXXX-XXXX-XXXX") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = EmberColors.FocusRing,
                unfocusedBorderColor = EmberColors.ControlBorder,
                focusedTextColor = EmberColors.PrimaryText,
                unfocusedTextColor = EmberColors.PrimaryText
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("friend_accept_token_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        EmberSecondaryButton(
            text = "Accept Partner Invitation",
            onClick = {
                onAcceptInvite(acceptTokenInput)
                acceptTokenInput = ""
            },
            enabled = acceptTokenInput.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("friend_accept_invite_button")
        )

        // Incoming requests waiting for this user as a trusted partner
        if (dashboard.incomingPartnerRequests.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Requests Waiting for Your Review",
                style = MaterialTheme.typography.titleSmall,
                color = EmberColors.PrimaryBright
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dashboard.incomingPartnerRequests.take(5).forEach { req ->
                    val expired = dashboard.nowMs > req.expiresAtMs && req.statusEnum == AccountabilityRequestStatus.PENDING
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmberColors.SecondaryBackground,
                        border = BorderStroke(1.dp, EmberColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${req.ownerDisplayName} • ${req.featureLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            if (req.reason.isNotBlank()) {
                                Text(
                                    text = "Note: ${req.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmberColors.SecondaryText
                                )
                            }
                            Text(
                                text = if (expired) "Expired" else "Status: ${req.statusEnum.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmberColors.MutedText
                            )
                            if (req.statusEnum == AccountabilityRequestStatus.PENDING && !expired) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EmberPrimaryButton(
                                        text = "Approve",
                                        onClick = { onDecideIncoming(req, true) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    EmberSecondaryButton(
                                        text = "Reject",
                                        onClick = { onDecideIncoming(req, false) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Outgoing approval requests
        if (dashboard.outgoingRequests.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Your Sent Requests",
                style = MaterialTheme.typography.titleSmall,
                color = EmberColors.PrimaryText
            )
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                dashboard.outgoingRequests.take(5).forEach { req ->
                    val expired = dashboard.nowMs > req.expiresAtMs && (
                        req.statusEnum == AccountabilityRequestStatus.PENDING ||
                            req.statusEnum == AccountabilityRequestStatus.APPROVED
                        )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmberColors.SecondaryBackground,
                        border = BorderStroke(1.dp, EmberColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = req.featureLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = if (expired) "Expired" else "Status: ${req.statusEnum.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    expired || req.statusEnum == AccountabilityRequestStatus.REJECTED -> EmberColors.DangerCoral
                                    req.statusEnum == AccountabilityRequestStatus.APPROVED -> EmberColors.SuccessTeal
                                    else -> EmberColors.MilestoneAmber
                                }
                            )
                            if (req.statusEnum == AccountabilityRequestStatus.PENDING) {
                                EmberSecondaryButton(
                                    text = if (expired) "Mark Expired" else "Cancel Request",
                                    onClick = {
                                        if (expired) onMarkExpired(req.id) else onCancelOutgoingRequest(req.id)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        EmberSecondaryButton(
            text = "Partner Unavailable? Start 24h Emergency Recovery",
            onClick = onStartEmergencyRecovery,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyselfModeSection(
    dashboard: AccountabilityDashboard,
    onUpdateSettings: (length: Int, timeLimitSeconds: Int, maxAttempts: Int) -> Unit,
    onPreviewChallenge: () -> Unit
) {
    val cfg = dashboard.config
    EmberCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("myself_mode_section_card")
    ) {
        Text(
            text = "Myself Mode: Challenge Settings",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Uses readable characters (excluding 0/O and 1/I/l). Works offline and in Guest Mode. This is a deliberate pause step, not a cryptographic lock.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("Text length", style = MaterialTheme.typography.labelMedium, color = EmberColors.SecondaryText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(12, 16, 24).forEach { len ->
                FilterChip(
                    selected = cfg.myselfChallengeLength == len,
                    onClick = { onUpdateSettings(len, cfg.myselfTimeLimitSeconds, cfg.myselfMaxAttempts) },
                    label = { Text("$len chars") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmberColors.PrimaryContainer,
                        selectedLabelColor = EmberColors.PrimaryBright
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Time limit", style = MaterialTheme.typography.labelMedium, color = EmberColors.SecondaryText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(60, 90, 120).forEach { sec ->
                FilterChip(
                    selected = cfg.myselfTimeLimitSeconds == sec,
                    onClick = { onUpdateSettings(cfg.myselfChallengeLength, sec, cfg.myselfMaxAttempts) },
                    label = { Text("${sec}s") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmberColors.PrimaryContainer,
                        selectedLabelColor = EmberColors.PrimaryBright
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Attempt limit", style = MaterialTheme.typography.labelMedium, color = EmberColors.SecondaryText)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2, 3, 5).forEach { attempts ->
                FilterChip(
                    selected = cfg.myselfMaxAttempts == attempts,
                    onClick = { onUpdateSettings(cfg.myselfChallengeLength, cfg.myselfTimeLimitSeconds, attempts) },
                    label = { Text("$attempts attempts") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmberColors.PrimaryContainer,
                        selectedLabelColor = EmberColors.PrimaryBright
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        EmberSecondaryButton(
            text = "Preview Challenge",
            onClick = onPreviewChallenge,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("myself_preview_challenge_button")
        )
    }
}

@Composable
fun TimeDelaySection(
    dashboard: AccountabilityDashboard,
    onCancelRequest: (String) -> Unit,
    onConfirmRequest: (String) -> Unit
) {
    val pending = dashboard.timeDelayRequests.filter {
        it.status == AccountabilityRequestStatus.PENDING ||
            it.status == AccountabilityRequestStatus.READY_TO_CONFIRM
    }

    EmberCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.testTag("time_delay_section_card")
    ) {
        Text(
            text = "Time Delay Requests (${dashboard.config.timeDelayHours}h)",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Pending requests are persisted locally in Room and survive app restarts and device reboots. Protection remains active during the countdown.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (pending.isEmpty()) {
            Text(
                text = "No pending delay requests.",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.MutedText
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                pending.forEach { req ->
                    val eval = TimeDelayCalculator.evaluate(req, dashboard.nowMs)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmberColors.SecondaryBackground,
                        border = BorderStroke(
                            1.dp,
                            if (eval.isReadyToConfirm) EmberColors.SuccessTeal.copy(alpha = 0.6f) else EmberColors.Border
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (req.isEmergencyRecovery) {
                                    "Emergency Recovery (Reset Accountability)"
                                } else {
                                    req.feature.title
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = eval.formattedRemaining,
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = if (eval.isReadyToConfirm) EmberColors.SuccessTeal else EmberColors.MilestoneAmber
                            )
                            LinearProgressIndicator(
                                progress = { eval.progressFraction },
                                color = if (eval.isReadyToConfirm) EmberColors.SuccessTeal else EmberColors.Primary,
                                trackColor = EmberColors.Card,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (eval.isReadyToConfirm) {
                                    EmberPrimaryButton(
                                        text = "Confirm Disable",
                                        onClick = { onConfirmRequest(req.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                EmberSecondaryButton(
                                    text = "Cancel",
                                    onClick = { onCancelRequest(req.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProtectedFeaturesCard(
    selectedFeatures: Set<ProtectedFeature>,
    onToggleFeature: (ProtectedFeature, Boolean) -> Unit
) {
    EmberCard(contentPadding = PaddingValues(16.dp)) {
        Text(
            text = "Protected Features",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Choose which protection controls require your accountability step before they can be turned off or lowered.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(8.dp))
        ProtectedFeature.entries.forEach { feature ->
            val checked = feature in selectedFeatures
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggleFeature(feature, it) },
                    colors = CheckboxDefaults.colors(
                        checkedColor = EmberColors.Primary,
                        checkmarkColor = EmberColors.Background,
                        uncheckedColor = EmberColors.MutedText
                    )
                )
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = feature.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = feature.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
            }
        }
    }
}
