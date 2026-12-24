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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.example.data.model.ComponentStatusItem
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.ProtectionStatusState
import com.example.ui.components.EmberCard
import com.example.ui.theme.EmberColors

@Composable
fun ProtectionStatusBadge(
    state: ProtectionStatusState,
    modifier: Modifier = Modifier
) {
    val (bg, fg, border) = when (state) {
        ProtectionStatusState.ACTIVE -> Triple(
            EmberColors.TealContainer,
            EmberColors.SuccessTeal,
            EmberColors.SuccessTeal.copy(alpha = 0.55f)
        )
        ProtectionStatusState.USER_CONFIRMED -> Triple(
            EmberColors.PrimaryContainer,
            EmberColors.PrimaryBright,
            EmberColors.Primary.copy(alpha = 0.55f)
        )
        ProtectionStatusState.USER_CONFIGURED -> Triple(
            EmberColors.ElevatedCard,
            EmberColors.SecondaryText,
            EmberColors.Border
        )
        ProtectionStatusState.NEEDS_ATTENTION,
        ProtectionStatusState.PERMISSION_REQUIRED,
        ProtectionStatusState.UNABLE_TO_VERIFY -> Triple(
            EmberColors.AmberContainer,
            EmberColors.MilestoneAmber,
            EmberColors.MilestoneAmber.copy(alpha = 0.55f)
        )
        ProtectionStatusState.VPN_CONFLICT,
        ProtectionStatusState.ERROR -> Triple(
            EmberColors.DangerCoral.copy(alpha = 0.14f),
            EmberColors.DangerCoral,
            EmberColors.DangerCoral.copy(alpha = 0.55f)
        )
        ProtectionStatusState.UNSUPPORTED,
        ProtectionStatusState.DISABLED -> Triple(
            EmberColors.SecondaryBackground,
            EmberColors.MutedText,
            EmberColors.Border
        )
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Text(
            text = state.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun IndependentProtectionStatusCard(
    dashboard: DnsProtectionDashboard,
    modifier: Modifier = Modifier
) {
    EmberCard(
        modifier = modifier.testTag("dns_status_dashboard_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Text(
            text = "Protection Status",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Each component reports its actual state independently. Saved preferences are never shown as verified active.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            dashboard.allStatusItems.forEach { item ->
                StatusRow(item = item)
            }
        }
    }
}

@Composable
private fun StatusRow(item: ComponentStatusItem) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmberColors.SecondaryBackground,
        border = BorderStroke(1.dp, EmberColors.Border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dns_status_row_${item.key}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryText,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                ProtectionStatusBadge(state = item.state)
            }
            if (item.detail.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
        }
    }
}

@Composable
fun DnsMethodOptionCard(
    method: DnsProtectionMethod,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    EmberCard(
        modifier = modifier.testTag("dns_method_${method.name.lowercase()}"),
        onClick = onSelect,
        containerColor = if (selected) EmberColors.ElevatedCard else EmberColors.Card,
        borderColor = if (selected) EmberColors.PrimaryBright else EmberColors.Border,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "${method.title} selected" else "Select ${method.title}",
                tint = if (selected) EmberColors.PrimaryBright else EmberColors.MutedText,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = method.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = EmberColors.PrimaryText,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (method == DnsProtectionMethod.ANDROID_PRIVATE_DNS) {
                                    EmberColors.TealContainer
                                } else {
                                    EmberColors.SecondaryBackground
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = method.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (method == DnsProtectionMethod.ANDROID_PRIVATE_DNS) {
                                EmberColors.SuccessTeal
                            } else {
                                EmberColors.SecondaryText
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = method.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Advantages: ${method.advantages}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.SuccessTeal
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Limits: ${method.limitations}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.MutedText
                )
            }
        }
    }
}

@Composable
fun LocalVpnConsentDialog(
    onDismiss: () -> Unit,
    onAccept: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Enable WILLGUARD Local DNS VPN?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "WILLGUARD creates an optional, on-device Android VpnService that intercepts only DNS requests (not general web/app traffic) to apply built-in category and custom block/allow domain rules locally.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
                Text(
                    text = "Privacy: WILLGUARD does not log DNS queries, route web browsing through an external VPN server, or store browsing history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "Limitations: Cannot guarantee universal blocking against browser DNS-over-HTTPS (DoH), DNS-over-TLS (DoT), cached DNS, direct IP connections, or other VPN apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onAccept,
                modifier = Modifier.testTag("vpn_consent_confirm")
            ) {
                Text("I Understand & Continue", color = EmberColors.PrimaryBright)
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
fun VpnConflictDialog(
    onKeepExistingVpn: () -> Unit,
    onConfirmReplaceVpn: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onKeepExistingVpn,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        icon = {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = EmberColors.DangerCoral
            )
        },
        title = { Text("Another VPN Is Active") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Android allows only one active VPN per user profile at a time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "Activating WILLGUARD Local DNS Shield may disconnect your existing VPN. If you decline, your current VPN stays untouched and WILLGUARD DNS Shield remains unavailable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SecondaryText
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmReplaceVpn,
                modifier = Modifier.testTag("vpn_conflict_replace")
            ) {
                Text("Replace Existing VPN", color = EmberColors.DangerText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onKeepExistingVpn,
                modifier = Modifier.testTag("vpn_conflict_decline")
            ) {
                Text("Keep Existing VPN", color = EmberColors.PrimaryBright)
            }
        }
    )
}

@Composable
fun KeywordShieldDisclosureDialog(
    onDismiss: () -> Unit,
    onAccept: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = EmberColors.Card,
        titleContentColor = EmberColors.PrimaryText,
        textContentColor = EmberColors.SecondaryText,
        title = { Text("Keyword Shield Disclosure") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "When enabled, Keyword Shield reuses WILLGUARD's Accessibility Service strictly to check supported browser address-bar URLs and page titles in memory against your local keyword rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "WILLGUARD does NOT scan entire webpage text, capture keystrokes, transmit URLs off-device, or store browsing history or page content.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.SuccessTeal
                )
                Text(
                    text = "Browser support varies across browser versions and OEM updates. Keyword Shield operates independently from DNS filtering.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onAccept,
                modifier = Modifier.testTag("keyword_disclosure_accept")
            ) {
                Text("Enable Keyword Shield", color = EmberColors.PrimaryBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = EmberColors.SecondaryText)
            }
        }
    )
}
