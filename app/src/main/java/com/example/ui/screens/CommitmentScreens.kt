package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CommitmentCalculator
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentDuration
import com.example.data.model.CommitmentStatus
import com.example.data.model.PermissionHealthState
import com.example.data.model.PermissionInterruptionRecord
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.ProtectionReadiness
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular

/**
 * Screen A: Voluntary Commitment Setup
 * Users select a duration (3, 7, 15, 30, 90 days), review required/optional permissions,
 * accept prominent Accessibility disclosure if selected, and confirm activation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommitmentSetupScreen(
    snapshot: CommitmentDashboardSnapshot,
    isBusy: Boolean,
    onActivate: (CommitmentDuration, Set<ProtectionPermissionType>, Boolean) -> Unit,
    onOpenPermissionSettings: (ProtectionPermissionType) -> Unit,
    onAcceptDisclosureForSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedDuration by remember {
        mutableStateOf(CommitmentDuration.fromDays(snapshot.config.durationDays))
    }
    var selectedPermissions by remember {
        mutableStateOf(
            snapshot.config.enabledPermissions.ifEmpty {
                ProtectionPermissionType.entries.toSet()
            }
        )
    }
    var disclosureAccepted by remember {
        mutableStateOf(snapshot.config.accessibilityDisclosureAcceptedAtMs > 0L)
    }
    var showDisclosureDialog by remember { mutableStateOf(false) }
    var openAccessibilityAfterDisclosure by remember { mutableStateOf(false) }
    var showConfirmActivationDialog by remember { mutableStateOf(false) }

    val statusByType = remember(snapshot.permissionStatuses) {
        snapshot.permissionStatuses.associateBy { it.type }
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
            EmberCard(
                containerColor = EmberColors.ElevatedCard,
                borderColor = EmberColors.Primary.copy(alpha = 0.45f),
                contentPadding = PaddingValues(18.dp)
            ) {
                Text(
                    text = "Voluntary Commitment",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmberColors.PrimaryBright
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose how long you want WILLGUARD to check your protection readiness.",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Remaining time is calculated from saved timestamps, so it survives app restarts and device reboots without running a continuous background timer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }

            // 1. Duration Selection (5 options)
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "1. Commitment Duration",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommitmentDuration.entries.forEach { duration ->
                        val isSelected = duration == selectedDuration
                        Surface(
                            onClick = { selectedDuration = duration },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) EmberColors.PrimaryContainer else EmberColors.SecondaryBackground,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) EmberColors.PrimaryBright else EmberColors.Border
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("commitment_duration_${duration.days}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = duration.label,
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    color = if (isSelected) EmberColors.PrimaryBright else EmberColors.SecondaryText
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${selectedDuration.label}: ${selectedDuration.subtitle}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
            }

            // 2. Permissions Checklist
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "2. Permissions to Monitor",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Review each system permission before starting. WILLGUARD never silently enables permissions or blocks you from changing Android Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(12.dp))

                ProtectionPermissionType.entries.forEachIndexed { index, type ->
                    val checked = type in selectedPermissions
                    val currentState = statusByType[type]?.state ?: PermissionHealthState.UNABLE_TO_VERIFY
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(EmberColors.SecondaryBackground)
                            .clickable {
                                if (type == ProtectionPermissionType.ACCESSIBILITY && !checked && !disclosureAccepted) {
                                    openAccessibilityAfterDisclosure = false
                                    showDisclosureDialog = true
                                } else {
                                    selectedPermissions = if (checked) {
                                        selectedPermissions - type
                                    } else {
                                        selectedPermissions + type
                                    }
                                }
                            }
                            .padding(12.dp)
                            .testTag("setup_permission_row_${type.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { wantChecked ->
                                    if (type == ProtectionPermissionType.ACCESSIBILITY && wantChecked && !disclosureAccepted) {
                                        openAccessibilityAfterDisclosure = false
                                        showDisclosureDialog = true
                                    } else {
                                        selectedPermissions = if (wantChecked) {
                                            selectedPermissions + type
                                        } else {
                                            selectedPermissions - type
                                        }
                                    }
                                },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = EmberColors.Primary,
                                    uncheckedColor = EmberColors.MutedText,
                                    checkmarkColor = EmberColors.OnPrimaryDark
                                ),
                                modifier = Modifier.size(48.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = type.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                PermissionStateBadge(state = currentState)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = type.purposeDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = type.limitationNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.MutedText
                        )
                        if (checked && !currentState.isHealthy) {
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    if (type == ProtectionPermissionType.ACCESSIBILITY && !disclosureAccepted) {
                                        openAccessibilityAfterDisclosure = true
                                        showDisclosureDialog = true
                                    } else {
                                        onOpenPermissionSettings(type)
                                    }
                                },
                                modifier = Modifier.testTag("setup_open_settings_${type.name.lowercase()}")
                            ) {
                                Text(type.settingsActionHint, color = EmberColors.PrimaryBright)
                            }
                        }
                    }
                    if (index < ProtectionPermissionType.entries.lastIndex) {
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }

            // Honest Android limitations note
            EmberCard(
                containerColor = EmberColors.Card,
                borderColor = EmberColors.Border,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = EmberColors.SecondaryBlue,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Android limits: Ordinary Device Admin cannot prevent app uninstall. Battery optimization on some phones may delay background checks or pause Accessibility. WILLGUARD cannot guarantee 90 days of uninterrupted monitoring without OS cooperation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
            }

            EmberPrimaryButton(
                text = "Review & Start ${selectedDuration.label} Commitment",
                enabled = !isBusy,
                onClick = { showConfirmActivationDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("commitment_start_button")
            )

            EmberSecondaryButton(
                text = "Back",
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("commitment_setup_back")
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDisclosureDialog) {
        AccessibilityDisclosureDialog(
            onAccept = {
                disclosureAccepted = true
                selectedPermissions = selectedPermissions + ProtectionPermissionType.ACCESSIBILITY
                showDisclosureDialog = false
                onAcceptDisclosureForSettings()
                if (openAccessibilityAfterDisclosure) {
                    openAccessibilityAfterDisclosure = false
                    onOpenPermissionSettings(ProtectionPermissionType.ACCESSIBILITY)
                }
            },
            onDismiss = {
                showDisclosureDialog = false
                openAccessibilityAfterDisclosure = false
            }
        )
    }

    if (showConfirmActivationDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmActivationDialog = false },
            containerColor = EmberColors.ElevatedCard,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("Activate ${selectedDuration.label} Commitment?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Monitoring ${selectedPermissions.size} permission(s) until the commitment timer completes.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Any inactive permission will be highlighted on your dashboard right away. You can restore permissions or end this voluntary commitment at any time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.MutedText
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmActivationDialog = false
                        onActivate(selectedDuration, selectedPermissions, disclosureAccepted)
                    },
                    modifier = Modifier.testTag("commitment_confirm_activate")
                ) {
                    Text("Activate", color = EmberColors.PrimaryBright)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmActivationDialog = false }) {
                    Text("Cancel", color = EmberColors.SecondaryText)
                }
            }
        )
    }
}

/**
 * Screen B: Active Commitment Protection Status Dashboard
 */
@Composable
fun CommitmentDashboardScreen(
    snapshot: CommitmentDashboardSnapshot,
    isBusy: Boolean,
    onRefreshPermissions: () -> Unit,
    onOpenPermissionSettings: (ProtectionPermissionType) -> Unit,
    onAcceptDisclosureForSettings: () -> Unit,
    onEndEarly: () -> Unit,
    onStartNewCommitment: () -> Unit,
    onOpenCompletion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = snapshot.config
    val timer = snapshot.timer
    val statusByType = remember(snapshot.permissionStatuses) {
        snapshot.permissionStatuses.associateBy { it.type }
    }
    var showEndEarlyDialog by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    val readinessColor = when (snapshot.readiness) {
        ProtectionReadiness.READY -> EmberColors.SuccessTeal
        ProtectionReadiness.INTERRUPTED -> EmberColors.DangerCoral
        ProtectionReadiness.ATTENTION_NEEDED -> EmberColors.MilestoneAmber
        ProtectionReadiness.NOT_MONITORED -> EmberColors.PrimaryBright
        ProtectionReadiness.INACTIVE -> EmberColors.MutedText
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
            if (config.status == CommitmentStatus.COMPLETED) {
                CommitmentCompletionBanner(
                    durationDays = config.durationDays,
                    onViewCompletion = onOpenCompletion
                )
            }

            if (snapshot.shouldShowWarningBanner) {
                PermissionWarningBanner(
                    interruptedPermissions = snapshot.interruptedMonitoredPermissions,
                    onOpenStatus = onRefreshPermissions,
                    onRestorePermission = { type ->
                        if (type == ProtectionPermissionType.ACCESSIBILITY &&
                            config.accessibilityDisclosureAcceptedAtMs <= 0L
                        ) {
                            showAccessibilityDisclosure = true
                        } else {
                            onOpenPermissionSettings(type)
                        }
                    }
                )
            }

            // Active Timer & Readiness Card
            EmberCard(
                containerColor = EmberColors.ElevatedCard,
                borderColor = readinessColor.copy(alpha = 0.55f),
                cornerRadius = 22.dp,
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (config.status == CommitmentStatus.ACTIVE) {
                                "${config.durationDays}-Day Commitment Active"
                            } else {
                                "Commitment Status: ${config.status.name.lowercase().replaceFirstChar { it.uppercase() }}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = EmberColors.SecondaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = CommitmentCalculator.formatRemainingLabel(timer),
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            color = EmberColors.PrimaryText
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = EmberColors.Background,
                        border = BorderStroke(1.dp, readinessColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = snapshot.readiness.displayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = readinessColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                LinearProgressIndicator(
                    progress = { timer.progressFraction },
                    color = readinessColor,
                    trackColor = EmberColors.Background,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Started: ${formatCommitmentTimestamp(config.startAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.MutedText
                    )
                    Text(
                        text = "Ends: ${formatCommitmentTimestamp(config.endAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.MutedText
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Last checked: ${formatCommitmentTimestamp(snapshot.lastEvaluationAtMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.SecondaryText
                    )
                    TextButton(
                        onClick = onRefreshPermissions,
                        modifier = Modifier.testTag("commitment_recheck_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = EmberColors.PrimaryBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Recheck", color = EmberColors.PrimaryBright)
                    }
                }
            }

            // Individual Permission Monitoring Cards
            Text(
                text = "Monitored Android Permissions",
                style = MaterialTheme.typography.titleMedium,
                color = EmberColors.PrimaryText
            )

            ProtectionPermissionType.entries.forEach { type ->
                val record = statusByType[type]
                val state = record?.state ?: PermissionHealthState.UNABLE_TO_VERIFY
                val isMonitored = type in config.enabledPermissions
                EmberCard(
                    containerColor = EmberColors.Card,
                    borderColor = if (isMonitored && state.requiresAttention) {
                        EmberColors.DangerCoral.copy(alpha = 0.5f)
                    } else {
                        EmberColors.Border
                    },
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.testTag("permission_card_${type.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = type.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = if (isMonitored) "Monitored for this commitment" else "Optional (not required)",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmberColors.MutedText
                            )
                        }
                        PermissionStateBadge(state = state)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = record?.detail ?: "Permission status has not been checked yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Affected: ${type.affectedFeatures}.",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.MutedText
                    )
                    if (type == ProtectionPermissionType.DEVICE_ADMIN) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (record?.isDeviceOwnerSupported == true) {
                                "Device owner mode detected on this managed device."
                            } else {
                                "Ordinary Device Admin only: adds a deactivation step and does NOT prevent uninstall."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.WarnText
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Updated ${formatCommitmentTimestamp(record?.lastCheckedAtMs ?: 0L)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.MutedText
                        )
                        EmberSecondaryButton(
                            text = if (state.isHealthy) "Settings" else "Restore Access",
                            onClick = {
                                if (type == ProtectionPermissionType.ACCESSIBILITY &&
                                    config.accessibilityDisclosureAcceptedAtMs <= 0L
                                ) {
                                    showAccessibilityDisclosure = true
                                } else {
                                    onOpenPermissionSettings(type)
                                }
                            },
                            borderColor = if (state.isHealthy) EmberColors.Border else EmberColors.Primary.copy(alpha = 0.6f),
                            contentColor = if (state.isHealthy) EmberColors.SecondaryText else EmberColors.PrimaryBright,
                            modifier = Modifier.testTag("restore_permission_${type.name.lowercase()}")
                        )
                    }
                }
            }

            // Interruption History
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = EmberColors.SecondaryBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Interruption History",
                        style = MaterialTheme.typography.titleMedium,
                        color = EmberColors.PrimaryText
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (snapshot.interruptions.isEmpty()) {
                    Text(
                        text = "No permission interruptions have been recorded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                } else {
                    snapshot.interruptions.take(15).forEachIndexed { idx, entry ->
                        InterruptionHistoryRow(entry)
                        if (idx < minOf(snapshot.interruptions.size, 15) - 1) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = EmberColors.Border,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Conservative monitoring disclosure
            EmberCard(
                containerColor = EmberColors.Card,
                borderColor = EmberColors.Border,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = EmberColors.SecondaryBlue,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Background checks run conservatively via Android WorkManager (best-effort every ~30 minutes) plus on app resume, boot, and system callbacks. Android Doze and OEM battery policies may delay checks. Local interruption alerts are rate-limited to once every 6 hours per permission until restored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
            }

            if (config.status == CommitmentStatus.ACTIVE) {
                EmberSecondaryButton(
                    text = "End Commitment Early",
                    enabled = !isBusy,
                    onClick = { showEndEarlyDialog = true },
                    borderColor = EmberColors.DangerCoral.copy(alpha = 0.5f),
                    contentColor = EmberColors.DangerCoral,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("commitment_end_early_button")
                )
            } else {
                EmberPrimaryButton(
                    text = "Start Another Commitment",
                    enabled = !isBusy,
                    onClick = onStartNewCommitment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("commitment_start_another_button")
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showEndEarlyDialog) {
        AlertDialog(
            onDismissRequest = { showEndEarlyDialog = false },
            containerColor = EmberColors.ElevatedCard,
            titleContentColor = EmberColors.PrimaryText,
            textContentColor = EmberColors.SecondaryText,
            title = { Text("End Commitment Early?") },
            text = {
                Text(
                    "This ends your voluntary commitment timer now and clears active interruption warnings. Your history remains preserved.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEndEarlyDialog = false
                        onEndEarly()
                    },
                    modifier = Modifier.testTag("commitment_confirm_end_early")
                ) {
                    Text("End Commitment", color = EmberColors.DangerText)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndEarlyDialog = false }) {
                    Text("Keep Going", color = EmberColors.PrimaryBright)
                }
            }
        )
    }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onAccept = {
                showAccessibilityDisclosure = false
                onAcceptDisclosureForSettings()
                onOpenPermissionSettings(ProtectionPermissionType.ACCESSIBILITY)
            },
            onDismiss = { showAccessibilityDisclosure = false }
        )
    }
}

@Composable
private fun InterruptionHistoryRow(entry: PermissionInterruptionRecord) {
    val iconColor = if (entry.isOpen) EmberColors.DangerCoral else EmberColors.SuccessTeal
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = if (entry.isOpen) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${entry.permissionType.displayName} → ${entry.detectedState.displayLabel}",
                style = MaterialTheme.typography.labelLarge,
                color = EmberColors.PrimaryText
            )
            Text(
                text = entry.reason,
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
            val statusLine = if (entry.restoredAtMs != null) {
                "Detected ${formatCommitmentTimestamp(entry.detectedAtMs)} · Restored ${formatCommitmentTimestamp(entry.restoredAtMs)}"
            } else {
                "Detected ${formatCommitmentTimestamp(entry.detectedAtMs)} · Still needs attention"
            }
            Text(
                text = statusLine,
                style = MaterialTheme.typography.labelSmall,
                color = EmberColors.MutedText
            )
        }
    }
}

/**
 * Screen D: Commitment Completion Screen
 */
@Composable
fun CommitmentCompletionScreen(
    snapshot: CommitmentDashboardSnapshot,
    onStartAnotherCommitment: () -> Unit,
    onBackToToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = snapshot.config
    val totalInterruptions = snapshot.interruptions.count {
        it.detectedAtMs >= config.startAtMs && config.startAtMs > 0L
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
                .padding(horizontal = 16.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(EmberColors.TealContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Verified,
                    contentDescription = "Commitment complete",
                    tint = EmberColors.SuccessTeal,
                    modifier = Modifier.size(36.dp)
                )
            }

            Text(
                text = "Commitment Complete",
                style = MaterialTheme.typography.headlineMedium,
                color = EmberColors.PrimaryText,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "You completed your ${config.durationDays}-day voluntary WILLGUARD commitment period.",
                style = MaterialTheme.typography.bodyMedium,
                color = EmberColors.SecondaryText
            )

            EmberCard(
                containerColor = EmberColors.ElevatedCard,
                borderColor = EmberColors.SuccessTeal.copy(alpha = 0.55f),
                contentPadding = PaddingValues(18.dp)
            ) {
                CompletionStatRow("Duration Completed", "${config.durationDays} days")
                HorizontalDivider(
                    thickness = 1.dp,
                    color = EmberColors.Border,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
                CompletionStatRow("Started", formatCommitmentTimestamp(config.startAtMs))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = EmberColors.Border,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
                CompletionStatRow("Completed", formatCommitmentTimestamp(config.completedAtMs.ifZero(config.endAtMs)))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = EmberColors.Border,
                    modifier = Modifier.padding(vertical = 10.dp)
                )
                CompletionStatRow("Interruptions Logged", totalInterruptions.toString())
            }

            EmberPrimaryButton(
                text = "Start Another Commitment",
                onClick = onStartAnotherCommitment,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("completion_start_another")
            )

            EmberSecondaryButton(
                text = "Return to Today",
                onClick = onBackToToday,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("completion_back_to_today")
            )
        }
    }
}

@Composable
private fun CompletionStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = EmberColors.PrimaryText
        )
    }
}

private fun Long.ifZero(fallback: Long): Long = if (this > 0L) this else fallback
