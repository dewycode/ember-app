package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityMode
import com.example.data.model.ChallengeAttemptOutcome
import com.example.data.model.ChallengeCheckResult
import com.example.data.model.MyselfChallengeState
import com.example.data.model.ProtectedFeature
import com.example.data.model.TimeDelayCalculator
import com.example.data.telegram.TelegramPackageCatalog
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular

@Composable
fun MyselfChallengeDialog(
    featureTitle: String,
    challenge: MyselfChallengeState,
    nowMs: Long,
    onSubmit: (String) -> ChallengeCheckResult?,
    onRegenerate: () -> Unit,
    onPassed: () -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember(challenge.challengeText) { mutableStateOf("") }
    var feedback by remember(challenge.challengeText) { mutableStateOf<String?>(null) }
    val remainingMs = (challenge.expiresAtMs - nowMs).coerceAtLeast(0L)
    val isExpired = remainingMs == 0L
    val outOfAttempts = challenge.attemptsRemaining == 0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Text(
                text = "Pause & Verify Challenge",
                style = MaterialTheme.typography.titleLarge,
                color = EmberColors.PrimaryText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Type the text below to continue disabling $featureTitle. Spaces and letter case are ignored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmberColors.SecondaryBackground)
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = challenge.challengeText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.5.sp
                        ),
                        color = EmberColors.PrimaryBright,
                        textAlign = TextAlign.Center
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isExpired) "Time expired" else TimeDelayCalculator.formatDuration(remainingMs),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = if (isExpired) EmberColors.DangerCoral else EmberColors.MilestoneAmber
                    )
                    Text(
                        text = "Attempts left: ${challenge.attemptsRemaining}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = if (outOfAttempts) EmberColors.DangerCoral else EmberColors.SecondaryText
                    )
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Type challenge text") },
                    singleLine = true,
                    enabled = !isExpired && !outOfAttempts,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText,
                        focusedLabelColor = EmberColors.PrimaryBright,
                        unfocusedLabelColor = EmberColors.SecondaryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("myself_challenge_input")
                )
                if (!feedback.isNullOrBlank()) {
                    Text(
                        text = feedback!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerText
                    )
                }
            }
        },
        confirmButton = {
            if (isExpired || outOfAttempts) {
                TextButton(onClick = onRegenerate) {
                    Text("New Challenge", color = EmberColors.PrimaryBright)
                }
            } else {
                TextButton(
                    onClick = {
                        val res = onSubmit(input) ?: return@TextButton
                        if (res.outcome == ChallengeAttemptOutcome.PASSED) {
                            onPassed()
                        } else {
                            feedback = res.message
                        }
                    },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.testTag("myself_challenge_submit")
                ) {
                    Text("Verify", color = EmberColors.PrimaryBright)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun TimeDelayRequestDialog(
    feature: ProtectedFeature,
    delayHours: Int,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Text("Start ${delayHours}h Time Delay", color = EmberColors.PrimaryText)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "A waiting period keeps ${feature.title} active for $delayHours hours before you can confirm disabling it. This request survives restarts and device reboots.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 200) reason = it },
                    label = { Text("Optional note (why now?)") },
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(reason) },
                modifier = Modifier.testTag("time_delay_confirm_create")
            ) {
                Text("Start Delay", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Keep Protected", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun FriendApprovalRequestDialog(
    feature: ProtectedFeature,
    partnerName: String,
    approvedRequest: AccountabilityApprovalRequest?,
    onSendRequest: (String) -> Unit,
    onUseApproved: (AccountabilityApprovalRequest) -> Unit,
    onEmergencyRecovery: () -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Text(
                text = if (approvedRequest != null) "Approval Granted" else "Partner Approval Required",
                color = EmberColors.PrimaryText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (approvedRequest != null) {
                    Text(
                        text = "${partnerName.ifBlank { "Your partner" }} approved your one-time request for ${feature.title}. Confirm to apply the change now.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                } else {
                    Text(
                        text = "Changing ${feature.title} requires approval from ${partnerName.ifBlank { "your accountability partner" }}. Only the feature name and your optional note are shared, never browsing or message data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { if (it.length <= 200) reason = it },
                        label = { Text("Optional brief note") },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmberColors.FocusRing,
                            unfocusedBorderColor = EmberColors.ControlBorder,
                            focusedTextColor = EmberColors.PrimaryText,
                            unfocusedTextColor = EmberColors.PrimaryText
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(onClick = onEmergencyRecovery) {
                        Text(
                            text = "Partner unavailable? Start 24h Emergency Recovery",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.WarnText
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (approvedRequest != null) {
                TextButton(onClick = { onUseApproved(approvedRequest) }) {
                    Text("Apply Change", color = EmberColors.SuccessTeal)
                }
            } else {
                TextButton(onClick = { onSendRequest(reason) }) {
                    Text("Send Request", color = EmberColors.PrimaryBright)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun EmergencyRecoveryDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = EmberColors.MilestoneAmber,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Emergency Recovery", color = EmberColors.PrimaryText)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "If your accountability partner is unreachable, you can start a 24-hour waiting period to reset Accountability Mode to Off. Protection stays active during the wait, and you can cancel anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 200) reason = it },
                    label = { Text("Reason (optional)") },
                    maxLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(reason.ifBlank { "Emergency recovery: partner unavailable" }) },
                modifier = Modifier.testTag("emergency_recovery_confirm")
            ) {
                Text("Start 24h Recovery", color = EmberColors.WarnText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun AccountabilityEnableWarningDialog(
    mode: AccountabilityMode,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Text("Enable ${mode.title}?", color = EmberColors.PrimaryText)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = mode.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = mode.limitations,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Text(
                    text = "WILLGUARD cannot make itself impossible to uninstall on standard Android devices. If you ever get stuck in Friend Mode, a 24-hour Emergency Recovery option prevents permanent lockout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.WarnText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Enable ${mode.title}", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun TelegramSearchDisclosureDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Text("Accessibility Disclosure", color = EmberColors.PrimaryText)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "To restrict Telegram Search while leaving chats, calls, and channels usable, WILLGUARD's Accessibility Service checks only structural metadata in supported Telegram apps (window class, focused search input ID, and search hint labels).",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "WILLGUARD NEVER reads chat message contents, contacts, screenshots, or search queries, and stores nothing remotely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SuccessTeal
                )
                Text(
                    text = "You can turn this off anytime in WILLGUARD or in Android Accessibility Settings. Telegram UI updates may affect detection reliability.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onAccept,
                modifier = Modifier.testTag("telegram_disclosure_accept")
            ) {
                Text("I Understand & Enable", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}

@Composable
fun TelegramSearchInfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = EmberColors.PrimaryBright,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("About Telegram Search Blocking", color = EmberColors.PrimaryText)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Uses WILLGUARD's existing Accessibility Service to detect Telegram's search screen using multiple structural signals and multi-language search labels while explicitly excluding normal chats, calls, and profile screens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Supported packages (best-effort):",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.PrimaryBright
                        )
                        TelegramPackageCatalog.supported.forEach { spec ->
                            Text(
                                text = "• ${spec.displayName} (${spec.packageName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                    }
                }
                Text(
                    text = "Zero message contents, contacts, screenshots, or search queries are read or stored. Telegram updates may change UI structure and affect detection reliability.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = EmberColors.PrimaryBright)
            }
        }
    )
}
