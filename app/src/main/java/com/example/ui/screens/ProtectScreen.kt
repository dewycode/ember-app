package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Adjust
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.CommitmentCalculator
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentStatus
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.ProtectMode
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.ProtectionStatusState
import com.example.data.model.WebsiteProtectionStatus
import com.example.data.security.DeviceAuthCapability
import com.example.data.security.DeviceAuthHelper
import com.example.data.security.LockPolicy
import com.example.ui.theme.EmberColors
import com.example.ui.theme.HarborGlassCard
import com.example.ui.theme.HarborGlassLevel
import com.example.ui.theme.WillguardHomeTokens
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import java.text.SimpleDateFormat
import java.util.Locale

internal enum class SafeguardBadgeTone {
    ACTIVE,
    WARN_MANUAL,
    SYSTEM,
    PERMISSION,
    OFF
}

internal data class SafeguardBadgeSpec(
    val label: String,
    val tone: SafeguardBadgeTone
)

internal fun resolvePrivateDnsBadge(
    dnsDashboard: DnsProtectionDashboard?,
    @Suppress("UNUSED_PARAMETER") websiteStatus: WebsiteProtectionStatus
): SafeguardBadgeSpec {
    val state = dnsDashboard?.dnsMethodStatus?.state
    return when (state) {
        ProtectionStatusState.ACTIVE -> SafeguardBadgeSpec("Active", SafeguardBadgeTone.ACTIVE)
        ProtectionStatusState.USER_CONFIRMED -> SafeguardBadgeSpec("Confirmed", SafeguardBadgeTone.ACTIVE)
        ProtectionStatusState.PERMISSION_REQUIRED -> SafeguardBadgeSpec("Permission", SafeguardBadgeTone.PERMISSION)
        ProtectionStatusState.ERROR,
        ProtectionStatusState.VPN_CONFLICT,
        ProtectionStatusState.NEEDS_ATTENTION -> SafeguardBadgeSpec("Attention", SafeguardBadgeTone.WARN_MANUAL)
        ProtectionStatusState.DISABLED -> SafeguardBadgeSpec("Off", SafeguardBadgeTone.OFF)
        else -> SafeguardBadgeSpec("Manual", SafeguardBadgeTone.WARN_MANUAL)
    }
}

internal fun resolveKeywordShieldBadge(
    dnsDashboard: DnsProtectionDashboard?
): SafeguardBadgeSpec {
    val state = dnsDashboard?.keywordShieldStatus?.state
    return when (state) {
        ProtectionStatusState.ACTIVE -> SafeguardBadgeSpec("Active", SafeguardBadgeTone.ACTIVE)
        ProtectionStatusState.PERMISSION_REQUIRED -> SafeguardBadgeSpec("Permission", SafeguardBadgeTone.PERMISSION)
        ProtectionStatusState.USER_CONFIGURED,
        ProtectionStatusState.NEEDS_ATTENTION -> SafeguardBadgeSpec("Setup", SafeguardBadgeTone.WARN_MANUAL)
        ProtectionStatusState.UNSUPPORTED -> SafeguardBadgeSpec("Unavailable", SafeguardBadgeTone.OFF)
        ProtectionStatusState.ERROR -> SafeguardBadgeSpec("Error", SafeguardBadgeTone.PERMISSION)
        ProtectionStatusState.DISABLED -> SafeguardBadgeSpec("Off", SafeguardBadgeTone.OFF)
        else -> SafeguardBadgeSpec("Permission", SafeguardBadgeTone.PERMISSION)
    }
}

internal fun resolveTelegramSearchBadge(
    accountabilityDashboard: AccountabilityDashboard?
): SafeguardBadgeSpec {
    val state = accountabilityDashboard?.telegramBlockStatus
    return when (state) {
        ProtectionStatusState.ACTIVE -> SafeguardBadgeSpec("Active", SafeguardBadgeTone.ACTIVE)
        ProtectionStatusState.PERMISSION_REQUIRED -> SafeguardBadgeSpec("Permission", SafeguardBadgeTone.PERMISSION)
        ProtectionStatusState.NEEDS_ATTENTION -> SafeguardBadgeSpec("Setup", SafeguardBadgeTone.WARN_MANUAL)
        ProtectionStatusState.UNSUPPORTED -> SafeguardBadgeSpec("Unavailable", SafeguardBadgeTone.OFF)
        ProtectionStatusState.ERROR -> SafeguardBadgeSpec("Error", SafeguardBadgeTone.PERMISSION)
        else -> SafeguardBadgeSpec("Off", SafeguardBadgeTone.OFF)
    }
}

internal fun resolveBiometricBadge(
    canUseDeviceAuth: Boolean,
    enabled: Boolean
): SafeguardBadgeSpec = when {
    canUseDeviceAuth && enabled -> SafeguardBadgeSpec("Active", SafeguardBadgeTone.ACTIVE)
    canUseDeviceAuth -> SafeguardBadgeSpec("Native", SafeguardBadgeTone.SYSTEM)
    else -> SafeguardBadgeSpec("Native", SafeguardBadgeTone.OFF)
}

internal fun resolveBiometricBadge(
    capability: DeviceAuthCapability,
    enabled: Boolean
): SafeguardBadgeSpec = when (capability) {
    DeviceAuthCapability.BIOMETRIC_READY ->
        if (enabled) SafeguardBadgeSpec("Active", SafeguardBadgeTone.ACTIVE)
        else SafeguardBadgeSpec("Biometric", SafeguardBadgeTone.SYSTEM)
    DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY ->
        if (enabled) SafeguardBadgeSpec("Device Lock", SafeguardBadgeTone.ACTIVE)
        else SafeguardBadgeSpec("Device PIN", SafeguardBadgeTone.SYSTEM)
    DeviceAuthCapability.BIOMETRIC_UNENROLLED ->
        SafeguardBadgeSpec("Unenrolled", SafeguardBadgeTone.WARN_MANUAL)
    DeviceAuthCapability.UNAVAILABLE ->
        SafeguardBadgeSpec("Unavailable", SafeguardBadgeTone.OFF)
}

@Composable
fun ProtectScreen(
    data: EmberDashboardData,
    @Suppress("UNUSED_PARAMETER") nowMs: Long,
    hasLocalPin: Boolean,
    canUseDeviceAuth: Boolean,
    deviceAuthCapability: DeviceAuthCapability? = null,
    onUpdateProtectMode: (ProtectMode) -> Unit,
    onToggleSettingsLock: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onSavePin: (String) -> Unit,
    onClearPin: () -> Unit,
    onVerifyLocalPin: suspend (String) -> Boolean,
    @Suppress("UNUSED_PARAMETER") onUpdateWebsiteStatus: (WebsiteProtectionStatus) -> Unit,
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
    bottomContentPadding: Dp = 104.dp,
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
    var showPrivateDnsDialog by remember { mutableStateOf(false) }
    var showWellbeingDialog by remember { mutableStateOf(false) }
    var showKeywordDialog by remember { mutableStateOf(false) }
    var showTelegramDialog by remember { mutableStateOf(false) }
    var showManageSafeguardsDialog by remember { mutableStateOf(false) }
    var pendingUnlockedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val dnsBadge = remember(dnsDashboard, profile.websiteStatusEnum) {
        resolvePrivateDnsBadge(dnsDashboard, profile.websiteStatusEnum)
    }
    val keywordBadge = remember(dnsDashboard) {
        resolveKeywordShieldBadge(dnsDashboard)
    }
    val telegramBadge = remember(accountabilityDashboard) {
        resolveTelegramSearchBadge(accountabilityDashboard)
    }
    val effectiveCapability = deviceAuthCapability ?: if (canUseDeviceAuth) {
        DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY
    } else {
        DeviceAuthCapability.UNAVAILABLE
    }
    val effectiveCanUseDeviceAuth = effectiveCapability.canAuthenticate
    val biometricBadge = remember(effectiveCapability, profile.biometricLockEnabled) {
        resolveBiometricBadge(effectiveCapability, profile.biometricLockEnabled)
    }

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
            .then(if (drawStandaloneBackground) Modifier.background(WillguardHomeTokens.ObsidianBg) else Modifier),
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
                    top = 8.dp,
                    bottom = bottomContentPadding
                ),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (commitmentSnapshot != null && commitmentSnapshot.shouldShowWarningBanner) {
                PermissionWarningBanner(
                    interruptedPermissions = commitmentSnapshot.interruptedMonitoredPermissions,
                    onOpenStatus = onOpenCommitmentStatus,
                    onRestorePermission = onRestorePermission
                )
            }

            // Protection Hero Card
            HarborGlassCard(
                level = HarborGlassLevel.MEDIUM,
                cornerRadius = 20.dp,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.testTag("protect_hero_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroModeStatusPill(mode = currentMode)
                    Text(
                        text = "Protection ${currentMode.label}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = WillguardHomeTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("protect_hero_heading")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Off / On / Strict Segmented Control
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF1F2733),
                    border = BorderStroke(1.dp, WillguardHomeTokens.GlassBorderCool),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProtectMode.entries.forEach { mode ->
                            val selected = mode == currentMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(50))
                                    .then(
                                        if (selected) {
                                            Modifier.background(WillguardHomeTokens.PrimaryActionGradient)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable(
                                        role = Role.RadioButton,
                                        onClick = {
                                            if (mode != currentMode) {
                                                val isDowngrade = mode.ordinal < currentMode.ordinal
                                                if (isDowngrade) {
                                                    guardWithLockIfNeeded { onUpdateProtectMode(mode) }
                                                } else {
                                                    onUpdateProtectMode(mode)
                                                }
                                            }
                                        }
                                    )
                                    .testTag("protect_mode_${mode.name.lowercase(Locale.US)}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) {
                                        WillguardHomeTokens.TextPrimary
                                    } else {
                                        WillguardHomeTokens.TextSecondary
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = currentMode.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextSecondary,
                    modifier = Modifier.testTag("protect_mode_summary")
                )

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 1.dp, color = WillguardHomeTokens.HairlineDivider)

                // Voluntary Commitment Entry
                val commitmentConfig = commitmentSnapshot?.config
                val isCommitmentActive = commitmentConfig?.status == CommitmentStatus.ACTIVE
                val isCommitmentCompleted = commitmentConfig?.status == CommitmentStatus.COMPLETED
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = {
                                if (isCommitmentActive || isCommitmentCompleted) {
                                    onOpenCommitmentStatus()
                                } else {
                                    onOpenCommitmentSetup()
                                }
                            }
                        )
                        .padding(top = 12.dp, bottom = 2.dp)
                        .testTag("protect_commitment_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventAvailable,
                            contentDescription = null,
                            tint = if (isCommitmentActive || isCommitmentCompleted) {
                                WillguardHomeTokens.Cyan
                            } else {
                                WillguardHomeTokens.TextSecondary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voluntary Commitment",
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                color = WillguardHomeTokens.TextPrimary
                            )
                            Text(
                                text = when {
                                    isCommitmentActive && commitmentSnapshot != null ->
                                        "${CommitmentCalculator.formatRemainingLabel(commitmentSnapshot.timer)} · ${commitmentConfig.durationDays}-day plan"
                                    isCommitmentCompleted && commitmentConfig != null ->
                                        "${commitmentConfig.durationDays}-Day Period Completed"
                                    else -> "3 to 90 days"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = WillguardHomeTokens.TextMuted
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = "Open voluntary commitment",
                            tint = WillguardHomeTokens.TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (isCommitmentActive && commitmentSnapshot != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { commitmentSnapshot.timer.progressFraction },
                            color = WillguardHomeTokens.Cyan,
                            trackColor = WillguardHomeTokens.HomeSurface3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }

            // Immediate Support
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionMicroHeader("IMMEDIATE SUPPORT")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickSupportActionButton(
                        icon = Icons.Outlined.Shield,
                        label = "Urge Support",
                        tag = "protect_open_urge_support",
                        onClick = onOpenUrgeSupport,
                        modifier = Modifier.weight(1f)
                    )
                    QuickSupportActionButton(
                        icon = Icons.Outlined.Adjust,
                        label = "Meditation",
                        tag = "protect_open_meditation",
                        onClick = onOpenMeditation,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Access & Safeguards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionMicroHeader("ACCESS & SAFEGUARDS")
                HarborGlassCard(
                    level = HarborGlassLevel.SUBTLE,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.testTag("protect_access_card")
                ) {
                    // A. 4-Digit App PIN
                    SafeguardNavigationRow(
                        icon = Icons.Outlined.Lock,
                        title = "4-Digit App PIN",
                        subtitle = if (hasLocalPin) "Hashed PIN active on device" else "Lock sensitive settings",
                        badge = if (hasLocalPin) {
                            SafeguardBadgeSpec("Active", SafeguardBadgeTone.ACTIVE)
                        } else {
                            SafeguardBadgeSpec("Not set", SafeguardBadgeTone.OFF)
                        },
                        showChevron = true,
                        tag = "protect_pin_row",
                        onClick = {
                            if (hasLocalPin) {
                                guardWithLockIfNeeded { showSetPinDialog = true }
                            } else {
                                showSetPinDialog = true
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(thickness = 1.dp, color = WillguardHomeTokens.HairlineDivider)
                    Spacer(modifier = Modifier.height(6.dp))

                    // B. Biometric Unlock (NO chevron beside toggle; honest native availability check)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fingerprint,
                            contentDescription = null,
                            tint = if (effectiveCanUseDeviceAuth && profile.biometricLockEnabled) {
                                WillguardHomeTokens.Cyan
                            } else {
                                WillguardHomeTokens.TextSecondary
                            },
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (effectiveCapability) {
                                    DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY -> "Device Lock Unlock"
                                    else -> "Biometric Unlock"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                                color = WillguardHomeTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when (effectiveCapability) {
                                    DeviceAuthCapability.BIOMETRIC_READY ->
                                        if (profile.biometricLockEnabled) "Biometric prompt active"
                                        else "Uses Android biometric prompt"
                                    DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY ->
                                        if (profile.biometricLockEnabled) "Uses device PIN, pattern, or password"
                                        else "No biometric enrolled; uses screen lock"
                                    DeviceAuthCapability.BIOMETRIC_UNENROLLED ->
                                        "No biometric enrolled in Android Settings"
                                    DeviceAuthCapability.UNAVAILABLE ->
                                        "Device lock hardware unavailable"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = WillguardHomeTokens.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        SafeguardStatusPill(
                            spec = biometricBadge,
                            tag = "protect_biometric_badge"
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = profile.biometricLockEnabled && effectiveCanUseDeviceAuth,
                            enabled = effectiveCanUseDeviceAuth || profile.biometricLockEnabled,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    if (effectiveCanUseDeviceAuth) {
                                        onToggleBiometricLock(true)
                                    } else {
                                        onNotify(
                                            when (effectiveCapability) {
                                                DeviceAuthCapability.BIOMETRIC_UNENROLLED ->
                                                    "Enroll a fingerprint, face unlock, or screen lock in Android Settings first."
                                                else ->
                                                    "Device biometric and screen lock authentication are unavailable."
                                            }
                                        )
                                    }
                                } else if (hasActiveLock) {
                                    guardWithLockIfNeeded { onToggleBiometricLock(false) }
                                } else {
                                    onToggleBiometricLock(false)
                                }
                            },
                            modifier = Modifier.testTag("protect_pin_lock_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = WillguardHomeTokens.TextPrimary,
                                checkedTrackColor = WillguardHomeTokens.BlueBright,
                                uncheckedThumbColor = WillguardHomeTokens.TextPrimary,
                                uncheckedTrackColor = Color(0xFF2B323D),
                                uncheckedBorderColor = Color(0xFF454E5C),
                                disabledUncheckedThumbColor = WillguardHomeTokens.TextMuted,
                                disabledUncheckedTrackColor = Color(0xFF1D222B),
                                disabledUncheckedBorderColor = Color(0xFF2E3540)
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // C. Full-width PIN action button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FullWidthGlassActionButton(
                            icon = Icons.Outlined.Shield,
                            label = if (hasLocalPin) "Change 4-Digit PIN" else "Set 4-Digit PIN",
                            tag = "protect_set_pin_button",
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
                            Surface(
                                onClick = { guardWithLockIfNeeded { onClearPin() } },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF291818),
                                border = BorderStroke(1.dp, EmberColors.DangerCoral.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("protect_remove_pin_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = "Remove",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = EmberColors.DangerText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Device & Web Safeguards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionMicroHeader("DEVICE & WEB SAFEGUARDS")
                HarborGlassCard(
                    level = HarborGlassLevel.SUBTLE,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(16.dp),
                    modifier = Modifier.testTag("protect_device_safeguards_card")
                ) {
                    SafeguardNavigationRow(
                        icon = Icons.Outlined.Language,
                        title = "Private DNS",
                        subtitle = "Android network setup",
                        badge = dnsBadge,
                        showChevron = true,
                        tag = "protect_private_dns_row",
                        onClick = {
                            if (dnsDashboard != null) onOpenDnsProtection() else showPrivateDnsDialog = true
                        }
                    )
                    SafeguardRowDivider()
                    SafeguardNavigationRow(
                        icon = Icons.Outlined.HourglassEmpty,
                        title = "Digital Wellbeing",
                        subtitle = "App timers & bedtime",
                        badge = SafeguardBadgeSpec("System", SafeguardBadgeTone.SYSTEM),
                        showChevron = true,
                        tag = "protect_digital_wellbeing_button",
                        onClick = { showWellbeingDialog = true }
                    )
                    SafeguardRowDivider()
                    SafeguardNavigationRow(
                        icon = Icons.Outlined.GppMaybe,
                        title = "Keyword Shield",
                        subtitle = "Browser URL filter",
                        badge = keywordBadge,
                        showChevron = true,
                        tag = "protect_keyword_shield_row",
                        onClick = {
                            if (dnsDashboard != null) onOpenDnsProtection() else showKeywordDialog = true
                        }
                    )
                    SafeguardRowDivider()
                    SafeguardNavigationRow(
                        icon = Icons.Outlined.Send,
                        title = "Telegram Search",
                        subtitle = "Search restriction",
                        badge = telegramBadge,
                        showChevron = true,
                        tag = "protect_telegram_search_row",
                        onClick = {
                            if (accountabilityDashboard != null) {
                                onOpenAccountability()
                            } else {
                                showTelegramDialog = true
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    FullWidthGlassActionButton(
                        icon = null,
                        label = "Manage Safeguards",
                        tag = "protect_open_dns_protection",
                        onClick = { showManageSafeguardsDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Recent Support Sessions
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionMicroHeader("RECENT SUPPORT SESSIONS")
                    Text(
                        text = "${data.supportSessions.size} logged",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = WillguardHomeTokens.TextMuted,
                        modifier = Modifier.testTag("protect_sessions_count")
                    )
                }

                if (data.supportSessions.isEmpty()) {
                    HarborGlassCard(
                        level = HarborGlassLevel.SUBTLE,
                        cornerRadius = 16.dp,
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.testTag("protect_support_history_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = WillguardHomeTokens.TextMuted,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No support sessions logged yet.",
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.5.sp),
                                    color = WillguardHomeTokens.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Completed resets record intensity shifts and triggers here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WillguardHomeTokens.TextMuted
                                )
                            }
                        }
                    }
                } else {
                    val sessionFmt = remember { SimpleDateFormat("MMM d • h:mm a", Locale.US) }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.testTag("protect_support_history_card")
                    ) {
                        data.supportSessions.take(5).forEach { session ->
                            val dateLabel = session.createdAt?.toDate()?.let { sessionFmt.format(it) }
                                ?: "Saved on device"
                            HarborGlassCard(
                                level = HarborGlassLevel.SUBTLE,
                                cornerRadius = 16.dp,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = session.exerciseEnum.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = WillguardHomeTokens.TextPrimary
                                    )
                                    Text(
                                        text = "${session.urgeIntensityBefore} → ${session.urgeIntensityAfter}/10",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = if (session.urgeIntensityAfter <= session.urgeIntensityBefore) {
                                            WillguardHomeTokens.Cyan
                                        } else {
                                            WillguardHomeTokens.TextSecondary
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "$dateLabel • ${session.durationSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WillguardHomeTokens.TextMuted
                                )
                                if (session.isDecryptionError) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Encrypted note could not be unlocked on this device.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmberColors.WarnText
                                    )
                                } else if (session.outcomeNote.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = session.outcomeNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WillguardHomeTokens.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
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

    if (showPrivateDnsDialog) {
        PrivateDnsSetupDialog(
            statusLabel = dnsBadge.label,
            statusDetail = dnsDashboard?.dnsMethodStatus?.detail
                ?: "Private DNS must be configured manually inside Android network settings. No active DNS filter is claimed by WILLGUARD.",
            onDismiss = { showPrivateDnsDialog = false },
            onOpenNetworkSettings = {
                val opened = runCatching {
                    context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                    true
                }.getOrDefault(false)
                if (!opened) {
                    onNotify("Open Android Settings > Network & internet > Private DNS.")
                }
            }
        )
    }

    if (showWellbeingDialog) {
        DigitalWellbeingDialog(
            onDismiss = { showWellbeingDialog = false },
            onOpenWellbeing = {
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
                    onNotify("Digital Wellbeing settings unavailable on this device.")
                }
            }
        )
    }

    if (showKeywordDialog) {
        SafeguardDetailDialog(
            title = "Keyword Shield",
            statusLabel = keywordBadge.label,
            detail = dnsDashboard?.keywordShieldStatus?.detail
                ?: "Browser URL and title filtering requires enabling WILLGUARD's native Accessibility Service on Android. It is unavailable in browser previews.",
            isTelegram = false,
            primaryActionLabel = if (dnsDashboard != null) "Open Setup" else null,
            onPrimaryAction = if (dnsDashboard != null) onOpenDnsProtection else null,
            onDismiss = { showKeywordDialog = false }
        )
    }

    if (showTelegramDialog) {
        SafeguardDetailDialog(
            title = "Telegram Search",
            statusLabel = telegramBadge.label,
            detail = accountabilityDashboard?.telegramBlockDetail
                ?: "Telegram search restriction is currently turned off. Enforcement requires native Android Accessibility Service permission and active accountability setup.",
            isTelegram = true,
            primaryActionLabel = if (accountabilityDashboard != null) "Open Settings" else null,
            onPrimaryAction = if (accountabilityDashboard != null) onOpenAccountability else null,
            onDismiss = { showTelegramDialog = false }
        )
    }

    if (showManageSafeguardsDialog) {
        ManageSafeguardsDialog(
            settingsLockChecked = profile.inAppSettingsLock,
            settingsLockSubtitle = when {
                hasActiveLock -> "Requires lock before downgrades or resets"
                hasLocalPin -> "Toggle on to enforce your 4-digit PIN"
                effectiveCapability == DeviceAuthCapability.BIOMETRIC_READY -> "Pair with biometric lock or set a PIN"
                effectiveCapability == DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY -> "Pair with device lock or set a PIN"
                else -> "Set a 4-digit PIN to enforce lock"
            },
            dnsStatus = dnsBadge,
            keywordStatus = keywordBadge,
            telegramStatus = telegramBadge,
            hasDnsScreen = dnsDashboard != null,
            hasAccountabilityScreen = accountabilityDashboard != null,
            onToggleSettingsLock = { checked ->
                if (!checked && hasActiveLock) {
                    guardWithLockIfNeeded { onToggleSettingsLock(false) }
                } else {
                    onToggleSettingsLock(checked)
                }
            },
            onOpenDnsProtection = onOpenDnsProtection,
            onOpenAccountability = onOpenAccountability,
            onDismiss = { showManageSafeguardsDialog = false }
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
private fun HeroModeStatusPill(mode: ProtectMode) {
    val bg = when (mode) {
        ProtectMode.OFF -> Color(0xFF1D2430)
        ProtectMode.ON -> Color(0xFF15365B)
        ProtectMode.STRICT -> Color(0xFF113E5E)
    }
    val dot = when (mode) {
        ProtectMode.OFF -> WillguardHomeTokens.TextMuted
        ProtectMode.ON -> WillguardHomeTokens.BlueGlow
        ProtectMode.STRICT -> WillguardHomeTokens.Cyan
    }
    val text = when (mode) {
        ProtectMode.OFF -> "Off"
        ProtectMode.ON -> "Active"
        ProtectMode.STRICT -> "Strict"
    }
    val textColor = when (mode) {
        ProtectMode.OFF -> WillguardHomeTokens.TextSecondary
        ProtectMode.ON -> WillguardHomeTokens.IceBlue
        ProtectMode.STRICT -> Color(0xFF8BE2FF)
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, dot.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SectionMicroHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.9.sp,
            fontSize = 11.5.sp
        ),
        color = WillguardHomeTokens.TextSecondary
    )
}

@Composable
private fun QuickSupportActionButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF10223A),
        border = BorderStroke(1.dp, WillguardHomeTokens.GlassBorderStrong),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = WillguardHomeTokens.IceBlue,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                color = WillguardHomeTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SafeguardNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: SafeguardBadgeSpec,
    showChevron: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = WillguardHomeTokens.TextSecondary,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                color = WillguardHomeTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = WillguardHomeTokens.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        SafeguardStatusPill(spec = badge, tag = "${tag}_badge")
        if (showChevron) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = WillguardHomeTokens.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SafeguardStatusPill(
    spec: SafeguardBadgeSpec,
    tag: String
) {
    val (bg, border, text) = when (spec.tone) {
        SafeguardBadgeTone.ACTIVE -> Triple(
            Color(0xFF133659),
            WillguardHomeTokens.Cyan.copy(alpha = 0.55f),
            WillguardHomeTokens.IceBlue
        )
        SafeguardBadgeTone.WARN_MANUAL -> Triple(
            Color(0xFF332613),
            Color(0xFF9C7228),
            Color(0xFFE7B662)
        )
        SafeguardBadgeTone.SYSTEM -> Triple(
            Color(0xFF1E2A3A),
            Color(0xFF455D7B),
            Color(0xFF9EB9DC)
        )
        SafeguardBadgeTone.PERMISSION -> Triple(
            Color(0xFF381E21),
            Color(0xFF8C4144),
            Color(0xFFE58C8F)
        )
        SafeguardBadgeTone.OFF -> Triple(
            Color(0xFF1E232B),
            Color(0xFF353D4A),
            WillguardHomeTokens.TextSecondary
        )
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.testTag(tag)
    ) {
        Text(
            text = spec.label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = text,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SafeguardRowDivider() {
    Spacer(modifier = Modifier.height(6.dp))
    HorizontalDivider(thickness = 1.dp, color = WillguardHomeTokens.HairlineDivider)
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun FullWidthGlassActionButton(
    icon: ImageVector?,
    label: String,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF172130),
        border = BorderStroke(1.dp, Color(0xFF30435E)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = WillguardHomeTokens.IceBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
                color = WillguardHomeTokens.IceBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
