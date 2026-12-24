package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.dns.PrivateDnsIntents
import com.example.data.model.BuiltInDomainCategory
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleType
import com.example.data.model.KeywordMatchMode
import com.example.ui.theme.EmberColors

@Composable
fun DnsProtectionScreen(
    dashboard: DnsProtectionDashboard,
    onBack: () -> Unit,
    onSelectMethod: (DnsProtectionMethod) -> Unit,
    onConfirmPrivateDns: (Boolean) -> Unit,
    onSelectVerifiedPreset: (String) -> Unit,
    onSaveCustomProvider: (String, String) -> Unit,
    onConfirmCustomDns: (Boolean) -> Unit,
    onRequestStartLocalVpn: () -> Unit,
    onStopLocalVpn: () -> Unit,
    onSaveUpstream: (String, String) -> Unit,
    onToggleBuiltInCategory: (BuiltInDomainCategory, Boolean) -> Unit,
    onAddCustomDnsRule: (String, DnsRuleType) -> Unit,
    onToggleCustomDnsRule: (String, Boolean) -> Unit,
    onDeleteCustomDnsRule: (String) -> Unit,
    onSetKeywordShieldEnabled: (enabled: Boolean, disclosureAccepted: Boolean) -> Unit,
    onAddKeywordRule: (String, KeywordMatchMode) -> Unit,
    onToggleKeywordRule: (String, Boolean) -> Unit,
    onDeleteKeywordRule: (String) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    var showVpnConflictDialog by remember { mutableStateOf(false) }
    var showVpnConsentDialog by remember { mutableStateOf(false) }
    var showKeywordDisclosureDialog by remember { mutableStateOf(false) }

    fun copyHostname(hostname: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("DNS Hostname", hostname))
        onNotify("Copied \"$hostname\" to clipboard.")
    }

    fun openPrivateDns() {
        val opened = PrivateDnsIntents.openPrivateDnsSettings(context)
        if (!opened) {
            onNotify("Open Android Settings → Network & internet → Private DNS manually.")
        }
    }

    fun openAccessibility() {
        val opened = PrivateDnsIntents.openAccessibilitySettings(context)
        if (!opened) {
            onNotify("Open Android Settings → Accessibility → WILLGUARD Commitment Check.")
        }
    }

    fun handleStartVpnClick() {
        when {
            !dashboard.isVpnSupported -> onNotify("Android VpnService is unavailable on this device.")
            dashboard.vpnConflict.anotherVpnActive -> showVpnConflictDialog = true
            else -> showVpnConsentDialog = true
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
            Text(
                text = "DNS Protection & Keyword Shield",
                style = MaterialTheme.typography.headlineSmall,
                color = EmberColors.PrimaryText
            )
            Text(
                text = "Choose one DNS protection mode at a time. Keyword Shield runs independently using Accessibility Service for supported browsers.",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )

            // F. Independent Protection Status
            IndependentProtectionStatusCard(dashboard = dashboard)

            // E. Protection Mode Selection (mutually exclusive DNS modes)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Choose One DNS Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
                Text(
                    text = "These three DNS modes do not operate simultaneously.",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.MutedText
                )
                DnsProtectionMethod.entries.forEach { method ->
                    DnsMethodOptionCard(
                        method = method,
                        selected = dashboard.config.method == method,
                        onSelect = { onSelectMethod(method) }
                    )
                }
            }

            // Active mode configuration panel
            when (dashboard.config.method) {
                DnsProtectionMethod.ANDROID_PRIVATE_DNS -> AndroidPrivateDnsSection(
                    dashboard = dashboard,
                    onCopyHostname = ::copyHostname,
                    onOpenSettings = ::openPrivateDns,
                    onToggleConfirmed = onConfirmPrivateDns
                )

                DnsProtectionMethod.CUSTOM_DNS_PROVIDER -> CustomDnsProviderSection(
                    dashboard = dashboard,
                    onSelectPreset = onSelectVerifiedPreset,
                    onSaveCustom = onSaveCustomProvider,
                    onCopyHostname = ::copyHostname,
                    onOpenSettings = ::openPrivateDns,
                    onToggleConfirmed = onConfirmCustomDns
                )

                DnsProtectionMethod.EMBER_LOCAL_VPN -> LocalVpnSection(
                    dashboard = dashboard,
                    onRequestStartVpn = ::handleStartVpnClick,
                    onStopVpn = onStopLocalVpn,
                    onSaveUpstream = onSaveUpstream,
                    onToggleCategory = onToggleBuiltInCategory,
                    onAddRule = onAddCustomDnsRule,
                    onToggleRule = onToggleCustomDnsRule,
                    onDeleteRule = onDeleteCustomDnsRule
                )
            }

            // D. Independent Keyword Shield
            KeywordShieldSection(
                dashboard = dashboard,
                onRequestToggleKeywordShield = { enable ->
                    if (enable && dashboard.config.keywordDisclosureAcceptedAtMs <= 0L) {
                        showKeywordDisclosureDialog = true
                    } else {
                        onSetKeywordShieldEnabled(enable, false)
                    }
                },
                onOpenAccessibilitySettings = ::openAccessibility,
                onAddKeyword = onAddKeywordRule,
                onToggleKeyword = onToggleKeywordRule,
                onDeleteKeyword = onDeleteKeywordRule
            )
        }
    }

    if (showVpnConflictDialog) {
        VpnConflictDialog(
            onKeepExistingVpn = {
                showVpnConflictDialog = false
                onNotify("Existing VPN left untouched. WILLGUARD DNS Shield remains unavailable.")
            },
            onConfirmReplaceVpn = {
                showVpnConflictDialog = false
                showVpnConsentDialog = true
            }
        )
    }

    if (showVpnConsentDialog) {
        LocalVpnConsentDialog(
            onDismiss = { showVpnConsentDialog = false },
            onAccept = {
                showVpnConsentDialog = false
                onRequestStartLocalVpn()
            }
        )
    }

    if (showKeywordDisclosureDialog) {
        KeywordShieldDisclosureDialog(
            onDismiss = { showKeywordDisclosureDialog = false },
            onAccept = {
                showKeywordDisclosureDialog = false
                onSetKeywordShieldEnabled(true, true)
            }
        )
    }
}
