package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmberColors
import com.example.ui.theme.WillguardHomeTokens
import kotlinx.coroutines.launch

@Composable
internal fun SetPinDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    val mismatch = confirmPin.length == 4 && pin.length == 4 && pin != confirmPin
    val canSave = pin.length == 4 && confirmPin == pin

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.ObsidianSurface,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        title = { Text("Set 4-Digit In-App PIN") },
        text = {
            Column(
                modifier = Modifier.width(264.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Stored securely on this device using salted PBKDF2 hashing. Protects mode downgrades and streak resets inside WILLGUARD.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextSecondary
                )
                Text(
                    text = "4-digit PIN",
                    style = MaterialTheme.typography.labelMedium,
                    color = WillguardHomeTokens.TextSecondary
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) pin = it },
                    placeholder = { Text("Enter 4 digits") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = pinTextFieldColors(),
                    modifier = Modifier
                        .width(264.dp)
                        .testTag("protect_set_pin_input")
                )
                Text(
                    text = "Confirm 4-digit PIN",
                    style = MaterialTheme.typography.labelMedium,
                    color = WillguardHomeTokens.TextSecondary
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 4 && it.all { ch -> ch.isDigit() }) confirmPin = it },
                    placeholder = { Text("Re-enter 4 digits") },
                    isError = mismatch,
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = pinTextFieldColors(),
                    modifier = Modifier
                        .width(264.dp)
                        .testTag("protect_confirm_pin_input")
                )
                if (mismatch) {
                    Text(
                        text = "PIN entries do not match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerText
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(pin) },
                enabled = canSave,
                modifier = Modifier.testTag("protect_save_pin_confirm")
            ) {
                Text(
                    "Save PIN",
                    color = if (canSave) WillguardHomeTokens.Cyan else WillguardHomeTokens.TextMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = WillguardHomeTokens.TextSecondary)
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
        containerColor = WillguardHomeTokens.ObsidianSurface,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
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
                    colors = pinTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = if (isVerifying) "Checking..." else "Unlock",
                    color = WillguardHomeTokens.Cyan
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isVerifying) {
                Text("Cancel", color = WillguardHomeTokens.TextSecondary)
            }
        }
    )
}

@Composable
internal fun PrivateDnsSetupDialog(
    statusLabel: String,
    statusDetail: String,
    onDismiss: () -> Unit,
    onOpenNetworkSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.ObsidianSurface,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Outlined.Dns,
                contentDescription = null,
                tint = Color(0xFFE2AA54)
            )
        },
        title = { Text("Private DNS Setup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Current status: $statusLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = WillguardHomeTokens.TextPrimary
                )
                Text(
                    text = statusDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextSecondary
                )
                Text(
                    text = "1. Open Android Settings > Network & internet > Private DNS.\n2. Choose \"Private DNS provider hostname\".\n3. Enter a family-filtering DNS-over-TLS hostname you trust and save.\n\nWILLGUARD does not automatically mark Private DNS as active when these instructions are opened.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onOpenNetworkSettings()
                    onDismiss()
                },
                modifier = Modifier.testTag("protect_dns_open_settings_confirm")
            ) {
                Text("Open Network Settings", color = WillguardHomeTokens.Cyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = WillguardHomeTokens.TextSecondary)
            }
        }
    )
}

@Composable
internal fun DigitalWellbeingDialog(
    onDismiss: () -> Unit,
    onOpenWellbeing: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.ObsidianSurface,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        icon = {
            Icon(
                imageVector = Icons.Outlined.HourglassEmpty,
                contentDescription = null,
                tint = WillguardHomeTokens.BlueGlow
            )
        },
        title = { Text("Android Digital Wellbeing") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "App timers, Focus mode, and Bedtime schedules are managed by Android Digital Wellbeing—not directly controlled by WILLGUARD.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextSecondary
                )
                Text(
                    text = "Opening Digital Wellbeing launches your device's system controls on supported Android devices.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onOpenWellbeing()
                    onDismiss()
                },
                modifier = Modifier.testTag("protect_wellbeing_open_confirm")
            ) {
                Text("Open System App", color = WillguardHomeTokens.Cyan)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = WillguardHomeTokens.TextSecondary)
            }
        }
    )
}

@Composable
internal fun SafeguardDetailDialog(
    title: String,
    statusLabel: String,
    detail: String,
    isTelegram: Boolean,
    primaryActionLabel: String?,
    onPrimaryAction: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.ObsidianSurface,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        icon = {
            Icon(
                imageVector = if (isTelegram) Icons.AutoMirrored.Outlined.Send else Icons.Outlined.Shield,
                contentDescription = null,
                tint = WillguardHomeTokens.BlueGlow
            )
        },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Status: $statusLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = WillguardHomeTokens.TextPrimary
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextSecondary
                )
            }
        },
        confirmButton = {
            if (primaryActionLabel != null && onPrimaryAction != null) {
                TextButton(
                    onClick = {
                        onPrimaryAction()
                        onDismiss()
                    }
                ) {
                    Text(primaryActionLabel, color = WillguardHomeTokens.Cyan)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = WillguardHomeTokens.Cyan)
                }
            }
        },
        dismissButton = if (primaryActionLabel != null && onPrimaryAction != null) {
            {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = WillguardHomeTokens.TextSecondary)
                }
            }
        } else null
    )
}

@Composable
internal fun ManageSafeguardsDialog(
    settingsLockChecked: Boolean,
    settingsLockSubtitle: String,
    dnsStatus: SafeguardBadgeSpec,
    keywordStatus: SafeguardBadgeSpec,
    telegramStatus: SafeguardBadgeSpec,
    hasDnsScreen: Boolean,
    hasAccountabilityScreen: Boolean,
    onToggleSettingsLock: (Boolean) -> Unit,
    onOpenDnsProtection: () -> Unit,
    onOpenAccountability: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.ObsidianSurface,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        title = { Text("Manage Safeguards") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (settingsLockChecked) WillguardHomeTokens.Cyan else WillguardHomeTokens.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "In-app settings lock",
                            style = MaterialTheme.typography.titleSmall,
                            color = WillguardHomeTokens.TextPrimary
                        )
                        Text(
                            text = settingsLockSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = WillguardHomeTokens.TextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = settingsLockChecked,
                        onCheckedChange = onToggleSettingsLock,
                        modifier = Modifier.testTag("protect_settings_lock_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = WillguardHomeTokens.TextPrimary,
                            checkedTrackColor = WillguardHomeTokens.BlueBright,
                            uncheckedThumbColor = WillguardHomeTokens.TextSecondary,
                            uncheckedTrackColor = WillguardHomeTokens.HomeSurface3,
                            uncheckedBorderColor = WillguardHomeTokens.HomeBorder
                        )
                    )
                }

                HorizontalDivider(color = WillguardHomeTokens.HairlineDivider)

                SafeguardStatusSummaryLine("Private DNS", dnsStatus.label)
                SafeguardStatusSummaryLine("Keyword Shield", keywordStatus.label)
                SafeguardStatusSummaryLine("Telegram Search", telegramStatus.label)

                if (hasDnsScreen) {
                    Surface(
                        onClick = {
                            onDismiss()
                            onOpenDnsProtection()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = WillguardHomeTokens.HomeSurface2,
                        border = BorderStroke(1.dp, WillguardHomeTokens.GlassBorderCool),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Dns,
                                contentDescription = null,
                                tint = WillguardHomeTokens.BlueGlow,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Configure DNS & Keyword Shield",
                                style = MaterialTheme.typography.labelLarge,
                                color = WillguardHomeTokens.TextPrimary
                            )
                        }
                    }
                }

                if (hasAccountabilityScreen) {
                    Surface(
                        onClick = {
                            onDismiss()
                            onOpenAccountability()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = WillguardHomeTokens.HomeSurface2,
                        border = BorderStroke(1.dp, WillguardHomeTokens.GlassBorderCool),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("protect_open_accountability")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = WillguardHomeTokens.BlueGlow,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Accountability & Telegram Search",
                                style = MaterialTheme.typography.labelLarge,
                                color = WillguardHomeTokens.TextPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = WillguardHomeTokens.Cyan)
            }
        }
    )
}

@Composable
private fun SafeguardStatusSummaryLine(label: String, status: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = WillguardHomeTokens.TextSecondary
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = WillguardHomeTokens.TextPrimary
        )
    }
}

@Composable
private fun pinTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = WillguardHomeTokens.Cyan,
    unfocusedBorderColor = WillguardHomeTokens.HomeBorder,
    focusedTextColor = WillguardHomeTokens.TextPrimary,
    unfocusedTextColor = WillguardHomeTokens.TextPrimary,
    focusedLabelColor = WillguardHomeTokens.IceBlue,
    unfocusedLabelColor = WillguardHomeTokens.TextMuted
)
