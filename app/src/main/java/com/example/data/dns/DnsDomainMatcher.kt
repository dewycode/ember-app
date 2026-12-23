package com.example.data.dns

import com.example.data.model.BuiltInDomainCategory
import com.example.data.model.DnsRuleRecord
import com.example.data.model.DnsRuleType

/**
 * Compact, deterministic built-in categorized domain list for EMBER Local VPN mode.
 * Clearly labeled as a baseline local list — not an exhaustive live internet feed.
 */
object BuiltInDomainCatalog {
    val domainsByCategory: Map<BuiltInDomainCategory, Set<String>> = mapOf(
        BuiltInDomainCategory.ADULT_CONTENT to setOf(
            "pornhub.com",
            "xvideos.com",
            "xnxx.com",
            "xhamster.com",
            "redtube.com",
            "youporn.com",
            "chaturbate.com",
            "onlyfans.com",
            "stripchat.com",
            "bongacams.com",
            "spankbang.com",
            "adult-filter-test.ember.invalid"
        ),
        BuiltInDomainCategory.GAMBLING to setOf(
            "bet365.com",
            "draftkings.com",
            "fanduel.com",
            "stake.com",
            "pokerstars.com",
            "888casino.com",
            "betway.com",
            "gambling-filter-test.ember.invalid"
        ),
        BuiltInDomainCategory.MALWARE_PHISHING to setOf(
            "malware-filter-test.ember.invalid",
            "phishing-filter-test.ember.invalid",
            "eicar-test.ember.invalid"
        )
    )

    val totalBuiltInCount: Int
        get() = domainsByCategory.values.sumOf { it.size }
}

data class DomainMatchDecision(
    val shouldBlock: Boolean,
    val reason: String,
    val matchedRule: String? = null
)

/**
 * Pure-JVM domain matcher with deterministic precedence:
 * Custom ALLOW > Custom BLOCK > Enabled built-in category BLOCK > ALLOW (forward upstream).
 */
class DnsDomainMatcher(
    private val enabledCategories: Set<BuiltInDomainCategory>,
    customRules: List<DnsRuleRecord>
) {
    private val customAllowDomains: Set<String>
    private val customBlockDomains: Set<String>

    init {
        val allows = HashSet<String>()
        val blocks = HashSet<String>()
        customRules.asSequence().filter { it.enabled }.forEach { rule ->
            val normalized = rule.domain.trim().lowercase().trimEnd('.')
            if (normalized.isNotEmpty()) {
                when (rule.ruleType) {
                    DnsRuleType.ALLOW -> allows.add(normalized)
                    DnsRuleType.BLOCK -> blocks.add(normalized)
                }
            }
        }
        customAllowDomains = allows
        customBlockDomains = blocks
    }

    fun evaluate(rawQueryDomain: String): DomainMatchDecision {
        val domain = rawQueryDomain.trim().lowercase().trimEnd('.')
        if (domain.isEmpty()) {
            return DomainMatchDecision(shouldBlock = false, reason = "Empty query domain")
        }

        findMatchingRule(domain, customAllowDomains)?.let { matched ->
            return DomainMatchDecision(
                shouldBlock = false,
                reason = "Allowed by custom allowlist",
                matchedRule = matched
            )
        }

        findMatchingRule(domain, customBlockDomains)?.let { matched ->
            return DomainMatchDecision(
                shouldBlock = true,
                reason = "Blocked by custom blocklist",
                matchedRule = matched
            )
        }

        for (category in enabledCategories) {
            val categorySet = BuiltInDomainCatalog.domainsByCategory[category] ?: continue
            findMatchingRule(domain, categorySet)?.let { matched ->
                return DomainMatchDecision(
                    shouldBlock = true,
                    reason = "Blocked by built-in category: ${category.label}",
                    matchedRule = matched
                )
            }
        }

        return DomainMatchDecision(shouldBlock = false, reason = "Forwarded to upstream DNS")
    }

    private fun findMatchingRule(query: String, rules: Set<String>): String? {
        if (rules.isEmpty()) return null
        var candidate = query
        while (true) {
            if (candidate in rules) return candidate
            val dotIndex = candidate.indexOf('.')
            if (dotIndex < 0 || dotIndex + 1 >= candidate.length) break
            candidate = candidate.substring(dotIndex + 1)
        }
        return null
    }
}
