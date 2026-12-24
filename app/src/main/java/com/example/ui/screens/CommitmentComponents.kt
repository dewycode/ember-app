package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CommitmentCalculator
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentStatus
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionStatusRecord
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.ProtectionReadiness
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatCommitmentTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return "Not checked yet"
    return SimpleDateFormat("MMM d, h:mm a", Locale.US).format(Date(timestampMs))
}

@Composable
fun PermissionStateBadge(
    state: PermissionHealthState,
    modifier: Modifier = Modifier
) {
    val (bg, border, fg, icon) = when (state) {
        PermissionHealthState.ACTIVE ->
            Quadruple(EmberColors.TealContainer, EmberColors.SuccessTeal.copy(alpha = 0.55f), EmberColors.SuccessTeal, Icons.Outlined.CheckCircle)
        PermissionHealthState.DISABLED ->
            Quadruple(EmberColors.CoralContainer, EmberColors.DangerCoral.copy(alpha = 0.6f), EmberColors.DangerCoral, Icons.Outlined.ErrorOutline)
        PermissionHealthState.NEEDS_ATTENTION ->
            Quadruple(EmberColors.AmberContainer, EmberColors.MilestoneAmber.copy(alpha = 0.6f), EmberColors.MilestoneAmber, Icons.Outlined.WarningAmber)
        PermissionHealthState.NOT_SUPPORTED ->
            Quadruple(EmberColors.ElevatedCard, EmberColors.Border, EmberColors.MutedText, Icons.Outlined.Info)
        PermissionHealthState.UNABLE_TO_VERIFY ->
            Quadruple(EmberColors.AmberContainer, EmberColors.MilestoneAmber.copy(alpha = 0.45f), EmberColors.MilestoneAmber, Icons.Outlined.HelpOutline)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = state.displayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun PermissionWarningBanner(
    interruptedPermissions: List<PermissionStatusRecord>,
    onOpenStatus: () -> Unit,
    onRestorePermission: (ProtectionPermissionType) -> Unit,
    modifier: Modifier = Modifier
) {
    if (interruptedPermissions.isEmpty()) return
    val primary = interruptedPermissions.first()
    val extraCount = interruptedPermissions.size - 1

    EmberCard(
        containerColor = EmberColors.CoralContainer,
        borderColor = EmberColors.DangerCoral.copy(alpha = 0.65f),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        modifier = modifier.testTag("permission_warning_banner")
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "Protection interruption warning",
                tint = EmberColors.DangerCoral,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (extraCount > 0) {
                        "${primary.type.displayName} ${primary.state.displayLabel} (+$extraCount more)"
                    } else {
                        "${primary.type.displayName}: ${primary.state.displayLabel}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Affected: ${primary.type.affectedFeatures}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Detected ${formatCommitmentTimestamp(primary.lastChangedAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.MutedText
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EmberSecondaryButton(
                text = "View Status",
                onClick = onOpenStatus,
                borderColor = EmberColors.DangerCoral.copy(alpha = 0.5f),
                contentColor = EmberColors.PrimaryText,
                modifier = Modifier
                    .weight(1f)
                    .testTag("warning_banner_view_status")
            )
            EmberPrimaryButton(
                text = "Restore",
                onClick = { onRestorePermission(primary.type) },
                containerColor = EmberColors.DangerCoral,
                contentColor = EmberColors.OnPrimaryDark,
                modifier = Modifier
                    .weight(1f)
                    .testTag("warning_banner_restore")
            )
        }
    }
}

@Composable
fun CommitmentCompletionBanner(
    durationDays: Int,
    onViewCompletion: () -> Unit,
    modifier: Modifier = Modifier
) {
    EmberCard(
        containerColor = EmberColors.TealContainer,
        borderColor = EmberColors.SuccessTeal.copy(alpha = 0.65f),
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onViewCompletion,
        modifier = modifier.testTag("commitment_completion_banner")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Verified,
                contentDescription = "Commitment completed",
                tint = EmberColors.SuccessTeal,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$durationDays-Day Commitment Complete",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap to view your summary and start another period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = EmberColors.SuccessTeal
            )
        }
    }
}

@Composable
fun CommitmentProtectionSummaryCard(
    snapshot: CommitmentDashboardSnapshot,
    onOpenSetup: () -> Unit,
    onOpenStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = snapshot.config
    val isActive = config.status == CommitmentStatus.ACTIVE
    val isCompleted = config.status == CommitmentStatus.COMPLETED
    val accentColor = when {
        isCompleted -> EmberColors.SuccessTeal
        !isActive -> EmberColors.Primary
        snapshot.readiness == ProtectionReadiness.INTERRUPTED -> EmberColors.DangerCoral
        snapshot.readiness == ProtectionReadiness.ATTENTION_NEEDED -> EmberColors.MilestoneAmber
        snapshot.readiness == ProtectionReadiness.READY -> EmberColors.SuccessTeal
        else -> EmberColors.PrimaryBright
    }

    EmberCard(
        containerColor = EmberColors.ElevatedCard,
        borderColor = accentColor.copy(alpha = if (isActive || isCompleted) 0.55f else 0.35f),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(16.dp),
        onClick = { if (isActive || isCompleted) onOpenStatus() else onOpenSetup() },
        modifier = modifier.testTag("protect_commitment_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(EmberColors.Background),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCompleted) Icons.Outlined.Verified else Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = accentColor
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Commitment Protection",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmberColors.SecondaryText
                )
                Text(
                    text = when {
                        isCompleted -> "${config.durationDays}-Day Period Completed"
                        isActive -> CommitmentCalculator.formatRemainingLabel(snapshot.timer)
                        else -> "Start a voluntary commitment"
                    },
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = EmberColors.PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open commitment protection",
                tint = EmberColors.MutedText
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (isActive) {
            LinearProgressIndicator(
                progress = { snapshot.timer.progressFraction },
                color = accentColor,
                trackColor = EmberColors.Background,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${snapshot.readiness.displayLabel} · ${config.durationDays}-day plan",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
        } else if (isCompleted) {
            Text(
                text = "Your voluntary commitment has finished. Review your status or start a new one.",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
        } else {
            Text(
                text = "Choose 3, 7, 15, 30, or 90 days and monitor Accessibility, Usage Access, Device Admin, and Notifications honestly.",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
        }
    }
}

@Composable
fun AccessibilityDisclosureDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.ElevatedCard,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = {
            Text(
                text = "Accessibility Service Disclosure",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "WILLGUARD uses its optional Accessibility Service solely to detect whether WILLGUARD's own commitment service remains enabled and connected during your voluntary commitment.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = "What WILLGUARD does NOT do:\n• Does not read screen content or window text\n• Does not capture keystrokes or personal messages\n• Does not automate settings or prevent uninstall\n• Does not collect or transmit Accessibility data",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "Android or device makers may stop Accessibility services under battery saving rules. You can disable it anytime in Android Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onAccept,
                modifier = Modifier.testTag("accessibility_disclosure_accept")
            ) {
                Text("I Understand & Consent", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("accessibility_disclosure_cancel")
            ) {
                Text("Not Now", color = EmberColors.SecondaryText)
            }
        }
    )
}
