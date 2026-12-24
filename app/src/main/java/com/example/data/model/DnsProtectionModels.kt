package com.example.data.model

/**
 * Three mutually exclusive DNS protection approaches.
 * Keyword Shield operates independently from all three DNS modes.
 */
enum class DnsProtectionMethod(
    val title: String,
    val badge: String,
    val summary: String,
    val advantages: String,
    val limitations: String
) {
    ANDROID_PRIVATE_DNS(
        title = "Android Private DNS",
        badge = "Recommended default",
        summary = "Uses Android's built-in DNS-over-TLS setting with a family-filtering provider such as Cloudflare 1.1.1.1 for Families.",
        advantages = "Battery-efficient, OS-managed encrypted DNS, works alongside another VPN in most cases, and requires no foreground service.",
        limitations = "Must be configured manually in Android Settings. WILLGUARD cannot silently change it, verify the active resolver, or upload custom domain rules."
    ),
    CUSTOM_DNS_PROVIDER(
        title = "Custom DNS Provider",
        badge = "User-configured",
        summary = "Select a verified DNS-over-TLS preset or enter your own compatible provider hostname to configure in Android Private DNS.",
        advantages = "Flexible choice of third-party filtering resolver with encrypted DNS-over-TLS managed by Android.",
        limitations = "Filtering depends strictly on the chosen provider. WILLGUARD cannot install arbitrary hostnames silently or push custom block/allow lists to external resolvers."
    ),
    EMBER_LOCAL_VPN(
        title = "WILLGUARD Local VPN",
        badge = "Advanced optional",
        summary = "Runs an on-device DNS-only VpnService to apply built-in category rules and your custom blocklist/allowlist locally.",
        advantages = "Supports custom per-domain block and allow rules locally without routing general web traffic through an external tunnel.",
        limitations = "Android allows only one active VPN per user profile. May be bypassed by browser DoH/DoT, cached DNS, direct IPs, or another VPN."
    );

    companion object {
        fun fromName(raw: String?): DnsProtectionMethod =
            entries.firstOrNull { it.name == raw } ?: ANDROID_PRIVATE_DNS
    }
}

/**
 * Conservative, honest status vocabulary for every independent protection component.
 * Never emit ACTIVE when only a user preference is persisted.
 */
enum class ProtectionStatusState(
    val label: String
) {
    ACTIVE("Active"),
    USER_CONFIGURED("User configured"),
    USER_CONFIRMED("User confirmed"),
    NEEDS_ATTENTION("Needs attention"),
    PERMISSION_REQUIRED("Permission required"),
    VPN_CONFLICT("VPN conflict"),
    UNSUPPORTED("Unsupported"),
    UNABLE_TO_VERIFY("Unable to verify"),
    DISABLED("Disabled"),
    ERROR("Error");
}

enum class DnsRuleType(val label: String) {
    BLOCK("Block"),
    ALLOW("Allow");

    companion object {
        fun fromName(raw: String?): DnsRuleType =
            entries.firstOrNull { it.name == raw } ?: BLOCK
    }
}

enum class BuiltInDomainCategory(
    val label: String,
    val description: String
) {
    ADULT_CONTENT(
        label = "Adult content",
        description = "Baseline local domain list for well-known adult content platforms."
    ),
    GAMBLING(
        label = "Gambling",
        description = "Baseline local domain list for common online gambling platforms."
    ),
    MALWARE_PHISHING(
        label = "Malware & phishing",
        description = "Baseline local test/known-risk entries; pair with a filtering upstream resolver for live threat feeds."
    )
}

enum class KeywordMatchMode(val label: String) {
    WHOLE_WORD("Whole word"),
    CONTAINS("Contains");

    companion object {
        fun fromName(raw: String?): KeywordMatchMode =
            entries.firstOrNull { it.name == raw } ?: WHOLE_WORD
    }
}

data class DnsProviderPreset(
    val id: String,
    val name: String,
    val hostname: String,
    val filteringSummary: String,
    val documentationNote: String,
    val isDefaultRecommended: Boolean = false
)

object VerifiedDnsProviders {
    const val CLOUDFLARE_FAMILY_ID = "cloudflare_families"
    const val CLOUDFLARE_FAMILY_HOSTNAME = "family.cloudflare-dns.com"

    /**
     * Only officially documented DNS-over-TLS hostnames are included.
     */
    val presets: List<DnsProviderPreset> = listOf(
        DnsProviderPreset(
            id = CLOUDFLARE_FAMILY_ID,
            name = "Cloudflare 1.1.1.1 for Families",
            hostname = CLOUDFLARE_FAMILY_HOSTNAME,
            filteringSummary = "Blocks malware and adult content via Cloudflare's public DNS-over-TLS endpoint.",
            documentationNote = "Official Cloudflare for Families (malware + adult content) DoT hostname.",
            isDefaultRecommended = true
        ),
        DnsProviderPreset(
            id = "cloudflare_security",
            name = "Cloudflare Security Only",
            hostname = "security.cloudflare-dns.com",
            filteringSummary = "Blocks malware only. Does not filter adult content.",
            documentationNote = "Official Cloudflare for Families (malware blocking only) DoT hostname."
        ),
        DnsProviderPreset(
            id = "quad9_malware",
            name = "Quad9 Filtered",
            hostname = "dns.quad9.net",
            filteringSummary = "Blocks known malicious domains. Does not filter adult content.",
            documentationNote = "Official Quad9 DNS-over-TLS endpoint with threat blocking."
        )
    )

    fun findById(id: String?): DnsProviderPreset? = presets.firstOrNull { it.id == id }
    fun defaultPreset(): DnsProviderPreset = presets.first()
}

data class DnsUpstreamPreset(
    val id: String,
    val label: String,
    val ipv4: String,
    val ipv6: String,
    val description: String
)

object VerifiedUpstreamResolvers {
    val presets: List<DnsUpstreamPreset> = listOf(
        DnsUpstreamPreset(
            id = "cf_families",
            label = "Cloudflare Families",
            ipv4 = "1.1.1.3",
            ipv6 = "2606:4700:4700::1113",
            description = "Malware & adult content filtering upstream."
        ),
        DnsUpstreamPreset(
            id = "cf_standard",
            label = "Cloudflare Standard",
            ipv4 = "1.1.1.1",
            ipv6 = "2606:4700:4700::1111",
            description = "Fast unfiltered upstream (rely on WILLGUARD local rules only)."
        ),
        DnsUpstreamPreset(
            id = "quad9",
            label = "Quad9",
            ipv4 = "9.9.9.9",
            ipv6 = "2620:fe::fe",
            description = "Malware-blocking upstream resolver."
        ),
        DnsUpstreamPreset(
            id = "google",
            label = "Google Public DNS",
            ipv4 = "8.8.8.8",
            ipv6 = "2001:4860:4860::8888",
            description = "Standard unfiltered upstream resolver."
        )
    )

    const val DEFAULT_IPV4 = "1.1.1.3"
    const val DEFAULT_IPV6 = "2606:4700:4700::1113"
}

data class DnsRuleRecord(
    val id: String,
    val domain: String,
    val ruleType: DnsRuleType,
    val note: String = "",
    val enabled: Boolean = true,
    val createdAtMs: Long = 0L
)

data class KeywordRuleRecord(
    val id: String,
    val keyword: String,
    val matchMode: KeywordMatchMode = KeywordMatchMode.WHOLE_WORD,
    val enabled: Boolean = true,
    val createdAtMs: Long = 0L
)

data class DnsProtectionConfig(
    val method: DnsProtectionMethod = DnsProtectionMethod.ANDROID_PRIVATE_DNS,
    val selectedPresetId: String = VerifiedDnsProviders.CLOUDFLARE_FAMILY_ID,
    val customProviderName: String = "",
    val customProviderHostname: String = "",
    val privateDnsConfirmedAtMs: Long = 0L,
    val customDnsConfirmedAtMs: Long = 0L,
    val vpnConsentAcceptedAtMs: Long = 0L,
    val vpnUpstreamIpv4: String = VerifiedUpstreamResolvers.DEFAULT_IPV4,
    val vpnUpstreamIpv6: String = VerifiedUpstreamResolvers.DEFAULT_IPV6,
    val blockAdultCategory: Boolean = true,
    val blockGamblingCategory: Boolean = true,
    val blockMalwareCategory: Boolean = true,
    val keywordShieldEnabled: Boolean = false,
    val keywordDisclosureAcceptedAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    val activeProviderName: String
        get() = when (method) {
            DnsProtectionMethod.ANDROID_PRIVATE_DNS -> VerifiedDnsProviders.defaultPreset().name
            DnsProtectionMethod.CUSTOM_DNS_PROVIDER -> {
                if (customProviderHostname.isNotBlank()) {
                    customProviderName.ifBlank { "Custom DNS Provider" }
                } else {
                    VerifiedDnsProviders.findById(selectedPresetId)?.name ?: "Not selected"
                }
            }
            DnsProtectionMethod.EMBER_LOCAL_VPN -> {
                VerifiedUpstreamResolvers.presets.firstOrNull { it.ipv4 == vpnUpstreamIpv4 }?.label
                    ?: "Upstream $vpnUpstreamIpv4"
            }
        }

    val activeProviderHostname: String
        get() = when (method) {
            DnsProtectionMethod.ANDROID_PRIVATE_DNS -> VerifiedDnsProviders.CLOUDFLARE_FAMILY_HOSTNAME
            DnsProtectionMethod.CUSTOM_DNS_PROVIDER -> {
                customProviderHostname.ifBlank {
                    VerifiedDnsProviders.findById(selectedPresetId)?.hostname.orEmpty()
                }
            }
            DnsProtectionMethod.EMBER_LOCAL_VPN -> vpnUpstreamIpv4
        }

    val enabledBuiltInCategories: Set<BuiltInDomainCategory>
        get() = buildSet {
            if (blockAdultCategory) add(BuiltInDomainCategory.ADULT_CONTENT)
            if (blockGamblingCategory) add(BuiltInDomainCategory.GAMBLING)
            if (blockMalwareCategory) add(BuiltInDomainCategory.MALWARE_PHISHING)
        }
}

enum class VpnRuntimePhase {
    STOPPED,
    STARTING,
    RUNNING,
    REVOKED,
    ERROR
}

data class VpnRuntimeStatus(
    val phase: VpnRuntimePhase = VpnRuntimePhase.STOPPED,
    val message: String = "Local VPN is not running.",
    val queriesProcessed: Long = 0L,
    val queriesBlocked: Long = 0L,
    val lastError: String? = null
)

data class VpnConflictCheckResult(
    val anotherVpnActive: Boolean,
    val canVerify: Boolean,
    val detail: String
)

data class ComponentStatusItem(
    val key: String,
    val title: String,
    val state: ProtectionStatusState,
    val detail: String
)

data class DnsProtectionDashboard(
    val config: DnsProtectionConfig = DnsProtectionConfig(),
    val customRules: List<DnsRuleRecord> = emptyList(),
    val keywordRules: List<KeywordRuleRecord> = emptyList(),
    val vpnRuntime: VpnRuntimeStatus = VpnRuntimeStatus(),
    val vpnConflict: VpnConflictCheckResult = VpnConflictCheckResult(false, false, "Not checked yet."),
    val isVpnSupported: Boolean = true,
    val isPrivateDnsSupported: Boolean = true,
    val accessibilityState: ProtectionStatusState = ProtectionStatusState.PERMISSION_REQUIRED,
    val accessibilityDetail: String = "Accessibility Service status has not been checked yet.",
    val dnsMethodStatus: ComponentStatusItem = ComponentStatusItem("dns_method", "DNS method", ProtectionStatusState.USER_CONFIGURED, ""),
    val providerStatus: ComponentStatusItem = ComponentStatusItem("provider", "Provider selection", ProtectionStatusState.USER_CONFIGURED, ""),
    val vpnConnectionStatus: ComponentStatusItem = ComponentStatusItem("vpn", "VPN connection", ProtectionStatusState.DISABLED, ""),
    val accessibilityStatus: ComponentStatusItem = ComponentStatusItem("accessibility", "Accessibility Service", ProtectionStatusState.PERMISSION_REQUIRED, ""),
    val keywordShieldStatus: ComponentStatusItem = ComponentStatusItem("keyword", "Keyword Shield", ProtectionStatusState.DISABLED, ""),
    val builtInCategoriesStatus: ComponentStatusItem = ComponentStatusItem("built_in", "Built-in categories", ProtectionStatusState.DISABLED, ""),
    val customRulesStatus: ComponentStatusItem = ComponentStatusItem("custom_rules", "Custom rules", ProtectionStatusState.DISABLED, "")
) {
    val allStatusItems: List<ComponentStatusItem>
        get() = listOf(
            dnsMethodStatus,
            providerStatus,
            vpnConnectionStatus,
            accessibilityStatus,
            keywordShieldStatus,
            builtInCategoriesStatus,
            customRulesStatus
        )
}

data class SupportedBrowserSpec(
    val packageName: String,
    val displayName: String,
    val addressBarViewIds: List<String>,
    val compatibilityNote: String
)
