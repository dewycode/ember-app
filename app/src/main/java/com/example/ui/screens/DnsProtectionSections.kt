package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.dns.BuiltInDomainCatalog
import com.example.data.dns.DnsHostnameValidator
import com.example.data.dns.SupportedBrowserCatalog
import com.example.data.model.BuiltInDomainCategory
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.DnsRuleType
import com.example.data.model.KeywordMatchMode
import com.example.data.model.VerifiedDnsProviders
import com.example.data.model.VerifiedUpstreamResolvers
import com.example.data.model.VpnRuntimePhase
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.tabular

@Composable
fun AndroidPrivateDnsSection(
    dashboard: DnsProtectionDashboard,
    onCopyHostname: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleConfirmed: (Boolean) -> Unit
) {
    val preset = VerifiedDnsProviders.defaultPreset()
    val confirmed = dashboard.config.privateDnsConfirmedAtMs > 0L

    EmberCard(
        modifier = Modifier.testTag("private_dns_guide_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Text(
            text = "Android Private DNS Setup",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Android Private DNS encrypts system DNS lookups using DNS-over-TLS. It does not require a VPN slot and is recommended as WILLGUARD's default.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(12.dp))

        HostnameDisplayBox(
            label = "Recommended provider: ${preset.name}",
            hostname = preset.hostname,
            onCopy = { onCopyHostname(preset.hostname) }
        )
        Spacer(modifier = Modifier.height(10.dp))

        SetupStepsList(
            steps = listOf(
                "Copy \"${preset.hostname}\" above.",
                "Tap Open Android Private DNS Settings below.",
                "Go to Network & internet → Private DNS (location varies by Android brand).",
                "Choose \"Private DNS provider hostname\", paste the hostname, and tap Save."
            )
        )
        Spacer(modifier = Modifier.height(12.dp))

        EmberPrimaryButton(
            text = "Open Android Private DNS Settings",
            onClick = onOpenSettings,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_private_dns_settings_button")
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = confirmed,
                onCheckedChange = onToggleConfirmed,
                modifier = Modifier.testTag("private_dns_confirm_checkbox"),
                colors = CheckboxDefaults.colors(
                    checkedColor = EmberColors.PrimaryBright,
                    uncheckedColor = EmberColors.MutedText
                )
            )
            Text(
                text = "I have completed Private DNS setup in Android Settings",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.PrimaryText
            )
        }
        HonestLimitationNote(
            "WILLGUARD cannot silently configure Android Private DNS, universally verify which resolver is active, or guarantee all DNS traffic uses it. Confirming marks this step as \"User confirmed\" only."
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomDnsProviderSection(
    dashboard: DnsProtectionDashboard,
    onSelectPreset: (String) -> Unit,
    onSaveCustom: (name: String, hostname: String) -> Unit,
    onCopyHostname: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleConfirmed: (Boolean) -> Unit
) {
    val cfg = dashboard.config
    var customName by remember(cfg.customProviderName) { mutableStateOf(cfg.customProviderName) }
    var customHost by remember(cfg.customProviderHostname) { mutableStateOf(cfg.customProviderHostname) }
    val liveValidation = remember(customHost) {
        if (customHost.isBlank()) null else DnsHostnameValidator.validateDotHostname(customHost)
    }
    val confirmed = cfg.customDnsConfirmedAtMs > 0L

    EmberCard(
        modifier = Modifier.testTag("custom_dns_section_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Text(
            text = "Custom DNS Provider (DNS-over-TLS)",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Choose an officially verified provider preset or enter your own DNS-over-TLS hostname to configure manually in Android Private DNS.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Verified Presets",
            style = MaterialTheme.typography.labelMedium,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VerifiedDnsProviders.presets.forEach { preset ->
                val selected = cfg.customProviderHostname.isBlank() && cfg.selectedPresetId == preset.id
                Surface(
                    onClick = { onSelectPreset(preset.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) EmberColors.PrimaryContainer else EmberColors.SecondaryBackground,
                    border = BorderStroke(
                        1.dp,
                        if (selected) EmberColors.PrimaryBright else EmberColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) EmberColors.PrimaryBright else EmberColors.PrimaryText
                        )
                        Text(
                            text = preset.hostname,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.PrimaryBright
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = preset.filteringSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Or enter a custom DoT provider",
            style = MaterialTheme.typography.labelMedium,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = customName,
            onValueChange = { if (it.length <= 60) customName = it },
            label = { Text("Provider name (optional)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = emberFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_dns_name_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = customHost,
            onValueChange = { if (it.length <= 253) customHost = it },
            label = { Text("DNS-over-TLS hostname (e.g. dns.example.com)") },
            singleLine = true,
            isError = liveValidation != null && !liveValidation.isValid,
            supportingText = {
                if (liveValidation != null && !liveValidation.isValid) {
                    Text(liveValidation.errorMessage.orEmpty(), color = EmberColors.DangerText)
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = emberFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_dns_host_input")
        )
        Spacer(modifier = Modifier.height(6.dp))
        EmberSecondaryButton(
            text = "Save Custom Provider",
            onClick = { onSaveCustom(customName, customHost) },
            enabled = liveValidation?.isValid == true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_dns_save_button")
        )

        if (cfg.activeProviderHostname.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            HostnameDisplayBox(
                label = "Active selection: ${cfg.activeProviderName}",
                hostname = cfg.activeProviderHostname,
                onCopy = { onCopyHostname(cfg.activeProviderHostname) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            EmberPrimaryButton(
                text = "Open Android Private DNS Settings",
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = confirmed,
                    onCheckedChange = onToggleConfirmed,
                    colors = CheckboxDefaults.colors(
                        checkedColor = EmberColors.PrimaryBright,
                        uncheckedColor = EmberColors.MutedText
                    )
                )
                Text(
                    text = "I have entered this hostname in Android Private DNS",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmberColors.PrimaryText
                )
            }
        }

        HonestLimitationNote(
            "Filtering capabilities depend solely on your selected provider. WILLGUARD cannot silently install arbitrary hostnames into Android Private DNS or upload custom block/allow rules to third-party resolvers."
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalVpnSection(
    dashboard: DnsProtectionDashboard,
    onRequestStartVpn: () -> Unit,
    onStopVpn: () -> Unit,
    onSaveUpstream: (ipv4: String, ipv6: String) -> Unit,
    onToggleCategory: (BuiltInDomainCategory, Boolean) -> Unit,
    onAddRule: (domain: String, ruleType: DnsRuleType) -> Unit,
    onToggleRule: (id: String, enabled: Boolean) -> Unit,
    onDeleteRule: (id: String) -> Unit
) {
    val cfg = dashboard.config
    val isRunning = dashboard.vpnRuntime.phase == VpnRuntimePhase.RUNNING ||
        dashboard.vpnRuntime.phase == VpnRuntimePhase.STARTING
    var upstreamV4 by remember(cfg.vpnUpstreamIpv4) { mutableStateOf(cfg.vpnUpstreamIpv4) }
    var upstreamV6 by remember(cfg.vpnUpstreamIpv6) { mutableStateOf(cfg.vpnUpstreamIpv6) }
    var newDomain by remember { mutableStateOf("") }
    var newRuleType by remember { mutableStateOf(DnsRuleType.BLOCK) }
    val domainValidation = remember(newDomain) {
        if (newDomain.isBlank()) null else DnsHostnameValidator.normalizeAndValidateRuleDomain(newDomain)
    }

    EmberCard(
        modifier = Modifier.testTag("local_vpn_section_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "WILLGUARD Local VPN (DNS-Only)",
                style = MaterialTheme.typography.titleMedium,
                color = EmberColors.PrimaryText,
                modifier = Modifier.weight(1f)
            )
            ProtectionStatusBadge(state = dashboard.vpnConnectionStatus.state)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Routes only DNS packets through a local Android VpnService so WILLGUARD can enforce built-in categories and custom block/allow rules on-device. General web traffic is never tunneled externally. Non-blocked DNS lookups are forwarded to your selected upstream IP using standard unencrypted UDP/TCP (port 53), so use Android Private DNS if you prefer encrypted DNS-over-TLS.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (isRunning) {
            Text(
                text = "Checked: ${dashboard.vpnRuntime.queriesProcessed} • Blocked: ${dashboard.vpnRuntime.queriesBlocked}",
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = EmberColors.SuccessTeal
            )
            Spacer(modifier = Modifier.height(8.dp))
            EmberSecondaryButton(
                text = "Stop Local DNS VPN",
                borderColor = EmberColors.DangerCoral.copy(alpha = 0.55f),
                contentColor = EmberColors.DangerCoral,
                onClick = onStopVpn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("local_vpn_stop_button")
            )
        } else {
            EmberPrimaryButton(
                text = "Start Local DNS VPN",
                onClick = onRequestStartVpn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("local_vpn_start_button")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Built-in Domain Categories (${BuiltInDomainCatalog.totalBuiltInCount} baseline domains)",
            style = MaterialTheme.typography.labelMedium,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(4.dp))
        CategoryToggleRow(
            title = BuiltInDomainCategory.ADULT_CONTENT.label,
            subtitle = BuiltInDomainCategory.ADULT_CONTENT.description,
            checked = cfg.blockAdultCategory,
            onCheckedChange = { onToggleCategory(BuiltInDomainCategory.ADULT_CONTENT, it) }
        )
        CategoryToggleRow(
            title = BuiltInDomainCategory.GAMBLING.label,
            subtitle = BuiltInDomainCategory.GAMBLING.description,
            checked = cfg.blockGamblingCategory,
            onCheckedChange = { onToggleCategory(BuiltInDomainCategory.GAMBLING, it) }
        )
        CategoryToggleRow(
            title = BuiltInDomainCategory.MALWARE_PHISHING.label,
            subtitle = BuiltInDomainCategory.MALWARE_PHISHING.description,
            checked = cfg.blockMalwareCategory,
            onCheckedChange = { onToggleCategory(BuiltInDomainCategory.MALWARE_PHISHING, it) }
        )

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Upstream DNS Resolver (IPv4 / IPv6)",
            style = MaterialTheme.typography.labelMedium,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            VerifiedUpstreamResolvers.presets.forEach { preset ->
                FilterChip(
                    selected = upstreamV4 == preset.ipv4,
                    onClick = {
                        upstreamV4 = preset.ipv4
                        upstreamV6 = preset.ipv6
                        onSaveUpstream(preset.ipv4, preset.ipv6)
                    },
                    label = { Text(preset.label) },
                    colors = emberChipColors()
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = upstreamV4,
                onValueChange = { upstreamV4 = it },
                label = { Text("IPv4") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = emberFieldColors(),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = upstreamV6,
                onValueChange = { upstreamV6 = it },
                label = { Text("IPv6 (opt)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = emberFieldColors(),
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        EmberSecondaryButton(
            text = "Save Upstream Resolver",
            onClick = { onSaveUpstream(upstreamV4, upstreamV6) },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Custom Blocklist & Allowlist (ALLOW overrides BLOCK)",
            style = MaterialTheme.typography.labelMedium,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DnsRuleType.entries.forEach { type ->
                FilterChip(
                    selected = newRuleType == type,
                    onClick = { newRuleType = type },
                    label = { Text(type.label) },
                    colors = emberChipColors()
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = newDomain,
            onValueChange = { newDomain = it },
            label = { Text("Domain (e.g. example.com)") },
            singleLine = true,
            isError = domainValidation != null && !domainValidation.isValid,
            supportingText = {
                if (domainValidation != null && !domainValidation.isValid) {
                    Text(domainValidation.errorMessage.orEmpty(), color = EmberColors.DangerText)
                }
            },
            shape = RoundedCornerShape(12.dp),
            colors = emberFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_rule_domain_input")
        )
        EmberSecondaryButton(
            text = "Add ${newRuleType.label} Rule",
            onClick = {
                onAddRule(newDomain, newRuleType)
                newDomain = ""
            },
            enabled = domainValidation?.isValid == true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("custom_rule_add_button")
        )

        if (dashboard.customRules.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dashboard.customRules.forEach { rule ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmberColors.SecondaryBackground,
                        border = BorderStroke(1.dp, EmberColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.domain,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText
                                )
                                Text(
                                    text = rule.ruleType.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rule.ruleType == DnsRuleType.ALLOW) EmberColors.SuccessTeal else EmberColors.DangerCoral
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleRule(rule.id, it) },
                                colors = emberSwitchColors()
                            )
                            IconButton(
                                onClick = { onDeleteRule(rule.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete rule ${rule.domain}",
                                    tint = EmberColors.MutedText
                                )
                            }
                        }
                    }
                }
            }
        }

        HonestLimitationNote(
            "Android allows only one VPN per user profile. Local DNS filtering cannot universally block browser DoH/DoT, cached DNS records, direct IP connections, or other bypass methods."
        )
    }
}

@Composable
fun KeywordShieldSection(
    dashboard: DnsProtectionDashboard,
    onRequestToggleKeywordShield: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onAddKeyword: (keyword: String, mode: KeywordMatchMode) -> Unit,
    onToggleKeyword: (id: String, enabled: Boolean) -> Unit,
    onDeleteKeyword: (id: String) -> Unit
) {
    var newKeyword by remember { mutableStateOf("") }
    var matchMode by remember { mutableStateOf(KeywordMatchMode.WHOLE_WORD) }
    var showBrowsers by remember { mutableStateOf(false) }

    EmberCard(
        modifier = Modifier.testTag("keyword_shield_section_card"),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Keyword Shield (Independent)",
                style = MaterialTheme.typography.titleMedium,
                color = EmberColors.PrimaryText,
                modifier = Modifier.weight(1f)
            )
            ProtectionStatusBadge(state = dashboard.keywordShieldStatus.state)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Separate from DNS filtering. Reuses WILLGUARD's Accessibility Service to check supported browser address-bar URLs and page titles in memory only.",
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Enable Keyword Shield reminders",
                style = MaterialTheme.typography.titleSmall,
                color = EmberColors.PrimaryText,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = dashboard.config.keywordShieldEnabled,
                onCheckedChange = onRequestToggleKeywordShield,
                modifier = Modifier.testTag("keyword_shield_switch"),
                colors = emberSwitchColors()
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        EmberSecondaryButton(
            text = "Open Accessibility Settings",
            onClick = onOpenAccessibilitySettings,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeywordMatchMode.entries.forEach { mode ->
                FilterChip(
                    selected = matchMode == mode,
                    onClick = { matchMode = mode },
                    label = { Text(mode.label) },
                    colors = emberChipColors()
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = newKeyword,
            onValueChange = { if (it.length <= 80) newKeyword = it },
            label = { Text("Keyword or phrase") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = emberFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("keyword_rule_input")
        )
        Spacer(modifier = Modifier.height(6.dp))
        EmberSecondaryButton(
            text = "Add Keyword Rule",
            onClick = {
                onAddKeyword(newKeyword, matchMode)
                newKeyword = ""
            },
            enabled = newKeyword.trim().length >= 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("keyword_rule_add_button")
        )

        if (dashboard.keywordRules.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dashboard.keywordRules.forEach { rule ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmberColors.SecondaryBackground,
                        border = BorderStroke(1.dp, EmberColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.keyword,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = EmberColors.PrimaryText
                                )
                                Text(
                                    text = rule.matchMode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmberColors.MutedText
                                )
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { onToggleKeyword(rule.id, it) },
                                colors = emberSwitchColors()
                            )
                            IconButton(
                                onClick = { onDeleteKeyword(rule.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete keyword ${rule.keyword}",
                                    tint = EmberColors.MutedText
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        EmberSecondaryButton(
            text = if (showBrowsers) "Hide Browser Compatibility" else "View Supported Browsers (${SupportedBrowserCatalog.browsers.size})",
            onClick = { showBrowsers = !showBrowsers },
            modifier = Modifier.fillMaxWidth()
        )
        if (showBrowsers) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SupportedBrowserCatalog.browsers.forEach { browser ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = EmberColors.SecondaryBackground,
                        border = BorderStroke(1.dp, EmberColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = browser.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryText
                            )
                            Text(
                                text = browser.compatibilityNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = EmberColors.SecondaryText
                            )
                        }
                    }
                }
            }
        }

        HonestLimitationNote(
            "WILLGUARD does not scan entire webpage text, store browsing history, or save page content. Unlisted browsers or updated browser toolbar IDs may not trigger reminders."
        )
    }
}

@Composable
private fun HostnameDisplayBox(
    label: String,
    hostname: String,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = EmberColors.SecondaryBackground,
        border = BorderStroke(1.dp, EmberColors.Primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.SecondaryText
                )
                Text(
                    text = hostname,
                    style = MaterialTheme.typography.titleSmall,
                    color = EmberColors.PrimaryBright
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("copy_dns_hostname_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = "Copy DNS hostname",
                    tint = EmberColors.PrimaryBright
                )
            }
        }
    }
}

@Composable
private fun SetupStepsList(steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { idx, step ->
            Text(
                text = "${idx + 1}. $step",
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
        }
    }
}

@Composable
private fun CategoryToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = EmberColors.PrimaryText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.MutedText
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = emberSwitchColors()
        )
    }
}

@Composable
private fun HonestLimitationNote(text: String) {
    Spacer(modifier = Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = EmberColors.MutedText,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.MutedText
        )
    }
}

@Composable
private fun emberFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = EmberColors.FocusRing,
    unfocusedBorderColor = EmberColors.ControlBorder,
    focusedTextColor = EmberColors.PrimaryText,
    unfocusedTextColor = EmberColors.PrimaryText
)

@Composable
private fun emberChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = EmberColors.PrimaryContainer,
    selectedLabelColor = EmberColors.PrimaryBright,
    containerColor = EmberColors.SecondaryBackground,
    labelColor = EmberColors.SecondaryText
)

@Composable
private fun emberSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = EmberColors.OnPrimaryDark,
    checkedTrackColor = EmberColors.SecondaryBlue,
    uncheckedThumbColor = EmberColors.SecondaryText,
    uncheckedTrackColor = EmberColors.ElevatedCard,
    uncheckedBorderColor = EmberColors.ControlBorder
)
