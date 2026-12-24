package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.ProtectMode
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.WebsiteProtectionStatus
import com.example.data.security.DeviceAuthHelper
import com.example.data.security.LockPolicy
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.components.WeeklyActivityStrip
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import com.example.ui.viewmodel.EmberViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun ProtectScreen(
    data: EmberDashboardData,
    nowMs: Long,
    hasLocalPin: Boolean,
    canUseDeviceAuth: Boolean,
    onUpdateProtectMode: (ProtectMode) -> Unit,
    onToggleSettingsLock: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onClearPin: () -> Unit,
    onVerifyLocalPin: suspend (String) -> Boolean,
    onUpdateWebsiteStatus: (WebsiteProtectionStatus) -> Unit,
    onNotify: (String) -> Unit,
    commitmentSnapshot: CommitmentDashboardSnapshot? = null,
    onOpenCommitmentSetup: () -> Unit = {},
    onOpenCommitmentStatus: () -> Unit = {},
    onRestorePermission: (ProtectionPermissionType) -> Unit = {},
    onOpenUrgeSupport: () -> Unit = {},
    onOpenMeditation: () -> Unit = {},
    dnsDashboard: DnsProtectionDashboard? = null,
    onOpenDnsProtection: () -> Unit = {},
    accountabilityDashboard: AccountabilityDashboard? = null,
    onOpenAccountability: () -> Unit = {},
    bottomContentPadding: androidx.compose.ui.unit.Dp = 104.dp,
    drawStandaloneBackground: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profile = data.profile
    val currentMode = profile.protectModeEnum
    val hasActiveLock = LockPolicy.hasActiveLock(
        inAppSettingsLock = profile.inAppSettingsLock,
        biometricLockEnabled = profile.biometricLockEnabled,
        hasLocalPin = hasLocalPin,
        canUseDeviceAuth = canUseDeviceAuth
    )

    var showSetPinDialog by remember { mutableStateOf(false) }
    var pendingUnlockedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val last7 = remember(nowMs / 60_000L) { EmberViewModel.last7DateKeys(nowMs) }
    val habitMap = remember(data.habitDays) { data.habitDays.associateBy { it.dateKey } }

    fun guardWithLockIfNeeded(action: () -> Unit) {
        if (!hasActiveLock) {
            action()
            return
        }
        if (LockPolicy.shouldUseDeviceCredentialFirst(profile.biometricLockEnabled, canUseDeviceAuth)) {
            DeviceAuthHelper.authenticateWithDeviceCredential(
                context = context,
                title = "Verify WILLGUARD Safeguard",
                subtitle = "Confirm your device lock to modify safeguards.",
                onSuccess = action,
                onFallbackToPin = {
                    if (hasLocalPin) {
                        pendingUnlockedAction = action
                    } else {
                        onNotify("Device lock unavailable.")
                    }
                },
                onError = { msg -> onNotify(msg) }
            )
        } else if (hasLocalPin) {
            pendingUnlockedAction = action
        } else {
            action()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (drawStandaloneBackground) Modifier.background(EmberColors.Background) else Modifier),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = bottomContentPadding
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (commitmentSnapshot != null) {
                if (commitmentSnapshot.shouldShowWarningBanner) {
                    PermissionWarningBanner(
                        interruptedPermissions = commitmentSnapshot.interruptedMonitoredPermissions,
                        onOpenStatus = onOpenCommitmentStatus,
                        onRestorePermission = onRestorePermission
                    )
                }
                CommitmentProtectionSummaryCard(
                    snapshot = commitmentSnapshot,
                    onOpenSetup = onOpenCommitmentSetup,
                    onOpenStatus = onOpenCommitmentStatus
                )
            }

            // Commitment Status Header Card
            EmberCard(
                containerColor = if (currentMode == ProtectMode.OFF) EmberColors.Card else EmberColors.ElevatedCard,
                borderColor = when (currentMode) {
                    ProtectMode.OFF -> EmberColors.Border
                    ProtectMode.ON -> EmberColors.Primary.copy(alpha = 0.55f)
                    ProtectMode.STRICT -> EmberColors.SuccessTeal.copy(alpha = 0.65f)
                },
                contentPadding = PaddingValues(18.dp)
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
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = when (currentMode) {
                                ProtectMode.OFF -> EmberColors.MutedText
                                ProtectMode.ON -> EmberColors.PrimaryBright
                                ProtectMode.STRICT -> EmberColors.SuccessTeal
                            }
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Commitment Status",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmberColors.SecondaryText
                        )
                        Text(
                            text = "Protection ${currentMode.label}",
                            style = MaterialTheme.typography.titleLarge,
                            color = EmberColors.PrimaryText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = currentMode.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }

            // Off / On / Strict Mode Selector
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Protection Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProtectMode.entries.forEach { mode ->
                        val selected = mode == currentMode
                        Surface(
                            onClick = {
                                if (mode != currentMode) {
                                    val isDowngrade = mode.ordinal < currentMode.ordinal
                                    if (isDowngrade) {
                                        guardWithLockIfNeeded { onUpdateProtectMode(mode) }
                                    } else {
                                        onUpdateProtectMode(mode)
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) EmberColors.PrimaryContainer else EmberColors.SecondaryBackground,
                            border = BorderStroke(
                                1.dp,
                                if (selected) EmberColors.PrimaryBright else EmberColors.Border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("protect_mode_${mode.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) EmberColors.PrimaryBright else EmberColors.SecondaryText
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                ProtectMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${mode.label}:",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (mode == currentMode) EmberColors.PrimaryBright else EmberColors.PrimaryText,
                            modifier = Modifier.width(56.dp)
                        )
                        Text(
                            text = mode.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                }
            }

            // In-App Settings Protection & Optional PIN/Biometric Preference
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Access & Safeguards",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))

                ProtectToggleRow(
                    icon = Icons.Outlined.Lock,
                    title = "In-app settings lock",
                    subtitle = when {
                        hasActiveLock -> "Requires verification before downgrading Protect mode or resetting streak."
                        canUseDeviceAuth -> "Enable PIN / Biometric protection below or set a local 4-digit PIN."
                        else -> "Set a device-local 4-digit PIN below to enforce lock before sensitive edits."
                    },
                    checked = profile.inAppSettingsLock,
                    tag = "protect_settings_lock_switch",
                    onCheckedChange = { checked ->
                        if (!checked && hasActiveLock) {
                            guardWithLockIfNeeded { onToggleSettingsLock(false) }
                        } else {
                            onToggleSettingsLock(checked)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                ProtectToggleRow(
                    icon = Icons.Outlined.Fingerprint,
                    title = "PIN / Biometric protection",
                    subtitle = when {
                        profile.biometricLockEnabled && canUseDeviceAuth ->
                            "System biometric or device screen lock active on this device."
                        hasLocalPin ->
                            "Device-local 4-digit PIN active on this device."
                        canUseDeviceAuth ->
                            "Uses your Android biometric or screen lock locally on this device."
                        else ->
                            "No local PIN set yet. Configure a device-local 4-digit PIN."
                    },
                    checked = profile.biometricLockEnabled,
                    tag = "protect_pin_lock_switch",
                    onCheckedChange = { checked ->
                        if (checked) {
                            if (canUseDeviceAuth || hasLocalPin) {
                                onToggleBiometricLock(true)
                            } else {
                                showSetPinDialog = true
                            }
                        } else if (hasActiveLock) {
                            guardWithLockIfNeeded { onToggleBiometricLock(false) }
                        } else {
                            onToggleBiometricLock(false)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EmberSecondaryButton(
                        text = if (hasLocalPin) "Change PIN" else "Set 4-Digit PIN",
                        onClick = {
                            if (hasLocalPin) {
                                guardWithLockIfNeeded { showSetPinDialog = true }
                            } else {
                                showSetPinDialog = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (hasLocalPin) {
                        EmberSecondaryButton(
                            text = "Remove PIN",
                            borderColor = EmberColors.DangerCoral.copy(alpha = 0.5f),
                            contentColor = EmberColors.DangerCoral,
                            onClick = { guardWithLockIfNeeded { onClearPin() } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Digital Wellbeing Shortcut & Website Protection Honest Availability Status
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Device & Web Safeguards",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    onClick = {
                        val opened = runCatching {
                            val wellbeingIntent = context.packageManager
                                .getLaunchIntentForPackage("com.google.android.apps.wellbeing")
                            if (wellbeingIntent != null) {
                                context.startActivity(wellbeingIntent)
                                true
                            } else {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                true
                            }
                        }.getOrDefault(false)
                        if (!opened) {
                            onNotify("Digital Wellbeing settings unavailable on this emulator.")
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protect_digital_wellbeing_button")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.HourglassTop,
                            contentDescription = null,
                            tint = EmberColors.Primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Android Digital Wellbeing",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = "Open system app timers & bedtime mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = EmberColors.SecondaryText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Dns,
                                    contentDescription = null,
                                    tint = EmberColors.Primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "DNS & Keyword Protection",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText
                                )
                            }
                            if (dnsDashboard != null) {
                                ProtectionStatusBadge(state = dnsDashboard.dnsMethodStatus.state)
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmberColors.AmberContainer,
                                    border = BorderStroke(1.dp, EmberColors.MilestoneAmber.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = profile.websiteStatusEnum.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmberColors.WarnText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (dnsDashboard != null) {
                            Text(
                                text = "Mode: ${dnsDashboard.config.method.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmberColors.PrimaryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = dnsDashboard.dnsMethodStatus.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Keyword Shield (Browser URL/Title)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmberColors.SecondaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                ProtectionStatusBadge(state = dnsDashboard.keywordShieldStatus.state)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            EmberSecondaryButton(
                                text = "Configure DNS & Keyword Shield",
                                onClick = onOpenDnsProtection,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("protect_open_dns_protection")
                            )
                        } else {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = EmberColors.MutedText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Configure Android Private DNS, a custom DoT provider, optional DNS-only local VPN, or Browser Keyword Shield.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmberColors.SecondaryText
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            EmberSecondaryButton(
                                text = "Open Network & Private DNS Settings",
                                onClick = {
                                    val opened = runCatching {
                                        context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                                        true
                                    }.getOrDefault(false)
                                    if (opened) {
                                        onUpdateWebsiteStatus(WebsiteProtectionStatus.SYSTEM_DNS_READY)
                                    } else {
                                        onNotify("Open Android Settings > Network & internet > Private DNS.")
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("protect_open_dns_protection")
                            )
                        }
                    }
                }
            }

            if (accountabilityDashboard != null) {
                EmberCard(
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.testTag("protect_accountability_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Accountability & Telegram Search",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = "Mode: ${accountabilityDashboard.config.mode.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.PrimaryBright
                            )
                        }
                        ProtectionStatusBadge(state = accountabilityDashboard.telegramBlockStatus)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = accountabilityDashboard.telegramBlockDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    EmberSecondaryButton(
                        text = "Manage Accountability & Telegram Search",
                        onClick = onOpenAccountability,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("protect_open_accountability")
                    )
                }
            }

            // Coping Library & Recent Support Session History
            EmberCard(
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.testTag("protect_support_history_card")
            ) {
                Text(
                    text = "Coping Library & Support History",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Use breathing, grounding, focus resets, or meditation when urges rise.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onOpenUrgeSupport,
                        shape = RoundedCornerShape(12.dp),
                        color = EmberColors.PrimaryContainer,
                        border = BorderStroke(1.dp, EmberColors.Primary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("protect_open_urge_support")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Spa,
                                contentDescription = null,
                                tint = EmberColors.PrimaryBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Urge Support",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmberColors.PrimaryBright
                            )
                        }
                    }
                    Surface(
                        onClick = onOpenMeditation,
                        shape = RoundedCornerShape(12.dp),
                        color = EmberColors.TealContainer,
                        border = BorderStroke(1.dp, EmberColors.SuccessTeal.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("protect_open_meditation")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SelfImprovement,
                                contentDescription = null,
                                tint = EmberColors.SuccessTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Meditation",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmberColors.SuccessTeal
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = EmberColors.MutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recent Support Sessions",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmberColors.PrimaryText
                        )
                    }
                    Text(
                        text = "${data.supportSessions.size} logged",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = EmberColors.MutedText
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                if (data.supportSessions.isEmpty()) {
                    Text(
                        text = "No support sessions logged yet. Completed exercises record your urge intensity shift and triggers here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.MutedText
                    )
                } else {
                    val sessionFmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.US) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.supportSessions.take(5).forEach { session ->
                            val dateLabel = session.createdAt?.toDate()?.let { sessionFmt.format(it) } ?: "Saved on device"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = EmberColors.SecondaryBackground,
                                border = BorderStroke(1.dp, EmberColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = session.exerciseEnum.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = EmberColors.PrimaryText
                                        )
                                        Text(
                                            text = "${session.urgeIntensityBefore} → ${session.urgeIntensityAfter}/10",
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = if (session.urgeIntensityAfter <= session.urgeIntensityBefore) {
                                                EmberColors.SuccessTeal
                                            } else {
                                                EmberColors.MilestoneAmber
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "$dateLabel • ${session.durationSeconds}s",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmberColors.MutedText
                                    )
                                    if (session.outcomeNote.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = session.outcomeNote,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmberColors.SecondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Weekly Activity Tracker
            EmberCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Weekly Activity Tracker",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                WeeklyActivityStrip(
                    last7Days = last7,
                    habitMap = habitMap,
                    streakStartedAtMs = profile.streakStartedAtMs,
                    nowMs = nowMs
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showSetPinDialog) {
        SetPinDialog(
            onDismiss = { showSetPinDialog = false },
            onConfirm = { pin ->
                showSetPinDialog = false
                onSavePin(pin)
            }
        )
    }

    val pendingAction = pendingUnlockedAction
    if (pendingAction != null) {
        VerifyPinDialog(
            onVerifyPin = onVerifyLocalPin,
            onDismiss = { pendingUnlockedAction = null },
            onVerified = {
                pendingUnlockedAction = null
                pendingAction()
            }
        )
    }
}

@Composable
private fun ProtectToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) EmberColors.PrimaryBright else EmberColors.MutedText,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = EmberColors.PrimaryText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = EmberColors.OnPrimaryDark,
                checkedTrackColor = EmberColors.SecondaryBlue,
                uncheckedThumbColor = EmberColors.SecondaryText,
                uncheckedTrackColor = EmberColors.ElevatedCard,
                uncheckedBorderColor = EmberColors.ControlBorder
            )
        )
    }
}

@Composable
private fun SetPinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Set 4-Digit In-App PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("This PIN protects mode downgrades and streak resets inside WILLGUARD.")
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pin = it },
                    label = { Text("4-digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    )
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pin) },
                enabled = pin.length == 4
            ) {
                Text("Save PIN", color = EmberColors.PrimaryBright)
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
fun VerifyPinDialog(
    onVerifyPin: suspend (String) -> Boolean,
    onDismiss: () -> Unit,
    onVerified: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!isVerifying) onDismiss() },
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Verify In-App PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter your 4-digit PIN to continue.")
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (!isVerifying && it.length <= 4 && it.all { ch -> ch.isDigit() }) {
                            pin = it
                            error = false
                        }
                    },
                    label = { Text("PIN") },
                    isError = error,
                    enabled = !isVerifying,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmberColors.FocusRing,
                        unfocusedBorderColor = EmberColors.ControlBorder,
                        focusedTextColor = EmberColors.PrimaryText,
                        unfocusedTextColor = EmberColors.PrimaryText
                    )
                )
                if (error) {
                    Text(
                        text = "Incorrect PIN. Please try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerText
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    isVerifying = true
                    scope.launch {
                        val valid = onVerifyPin(pin)
                        isVerifying = false
                        if (valid) {
                            onVerified()
                        } else {
                            error = true
                        }
                    }
                },
                enabled = pin.length == 4 && !isVerifying
            ) {
                Text(if (isVerifying) "Checking..." else "Unlock", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isVerifying) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}
