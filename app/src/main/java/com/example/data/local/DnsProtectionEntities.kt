package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.DnsProtectionConfig
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleRecord
import com.example.data.model.DnsRuleType
import com.example.data.model.KeywordMatchMode
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.VerifiedDnsProviders
import com.example.data.model.VerifiedUpstreamResolvers

/**
 * Local-only Room table for DNS protection and Keyword Shield configuration.
 * Never synchronized to Firebase. Never stores browsing history or page content.
 */
@Entity(tableName = "dns_protection_config")
data class DnsProtectionConfigEntity(
    @PrimaryKey val id: String = DEFAULT_ID,
    val method: String = DnsProtectionMethod.ANDROID_PRIVATE_DNS.name,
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
    companion object {
        const val DEFAULT_ID = "default"
    }
}

@Entity(
    tableName = "dns_custom_rules",
    indices = [Index(value = ["domain", "ruleType"], unique = true)]
)
data class DnsCustomRuleEntity(
    @PrimaryKey val id: String,
    val domain: String,
    val ruleType: String,
    val note: String,
    val enabled: Boolean,
    val createdAtMs: Long
)

@Entity(
    tableName = "keyword_rules",
    indices = [Index(value = ["keyword"], unique = true)]
)
data class KeywordRuleEntity(
    @PrimaryKey val id: String,
    val keyword: String,
    val matchMode: String,
    val enabled: Boolean,
    val createdAtMs: Long
)

fun DnsProtectionConfigEntity.toDomain(): DnsProtectionConfig = DnsProtectionConfig(
    method = DnsProtectionMethod.fromName(method),
    selectedPresetId = selectedPresetId,
    customProviderName = customProviderName,
    customProviderHostname = customProviderHostname,
    privateDnsConfirmedAtMs = privateDnsConfirmedAtMs,
    customDnsConfirmedAtMs = customDnsConfirmedAtMs,
    vpnConsentAcceptedAtMs = vpnConsentAcceptedAtMs,
    vpnUpstreamIpv4 = vpnUpstreamIpv4,
    vpnUpstreamIpv6 = vpnUpstreamIpv6,
    blockAdultCategory = blockAdultCategory,
    blockGamblingCategory = blockGamblingCategory,
    blockMalwareCategory = blockMalwareCategory,
    keywordShieldEnabled = keywordShieldEnabled,
    keywordDisclosureAcceptedAtMs = keywordDisclosureAcceptedAtMs,
    updatedAtMs = updatedAtMs
)

fun DnsProtectionConfig.toEntity(): DnsProtectionConfigEntity = DnsProtectionConfigEntity(
    id = DnsProtectionConfigEntity.DEFAULT_ID,
    method = method.name,
    selectedPresetId = selectedPresetId,
    customProviderName = customProviderName,
    customProviderHostname = customProviderHostname,
    privateDnsConfirmedAtMs = privateDnsConfirmedAtMs,
    customDnsConfirmedAtMs = customDnsConfirmedAtMs,
    vpnConsentAcceptedAtMs = vpnConsentAcceptedAtMs,
    vpnUpstreamIpv4 = vpnUpstreamIpv4,
    vpnUpstreamIpv6 = vpnUpstreamIpv6,
    blockAdultCategory = blockAdultCategory,
    blockGamblingCategory = blockGamblingCategory,
    blockMalwareCategory = blockMalwareCategory,
    keywordShieldEnabled = keywordShieldEnabled,
    keywordDisclosureAcceptedAtMs = keywordDisclosureAcceptedAtMs,
    updatedAtMs = updatedAtMs
)

fun DnsCustomRuleEntity.toDomain(): DnsRuleRecord = DnsRuleRecord(
    id = id,
    domain = domain,
    ruleType = DnsRuleType.fromName(ruleType),
    note = note,
    enabled = enabled,
    createdAtMs = createdAtMs
)

fun DnsRuleRecord.toEntity(): DnsCustomRuleEntity = DnsCustomRuleEntity(
    id = id,
    domain = domain,
    ruleType = ruleType.name,
    note = note,
    enabled = enabled,
    createdAtMs = createdAtMs
)

fun KeywordRuleEntity.toDomain(): KeywordRuleRecord = KeywordRuleRecord(
    id = id,
    keyword = keyword,
    matchMode = KeywordMatchMode.fromName(matchMode),
    enabled = enabled,
    createdAtMs = createdAtMs
)

fun KeywordRuleRecord.toEntity(): KeywordRuleEntity = KeywordRuleEntity(
    id = id,
    keyword = keyword,
    matchMode = matchMode.name,
    enabled = enabled,
    createdAtMs = createdAtMs
)
