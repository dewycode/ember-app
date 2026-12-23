package com.example.data.dns

import com.example.data.model.KeywordMatchMode
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.SupportedBrowserSpec

/**
 * Known Android browsers and their publicly documented URL/address-bar view IDs.
 * EMBER inspects ONLY these address-bar view IDs and window title hints — never full page text.
 */
object SupportedBrowserCatalog {
    val browsers: List<SupportedBrowserSpec> = listOf(
        SupportedBrowserSpec(
            packageName = "com.android.chrome",
            displayName = "Google Chrome",
            addressBarViewIds = listOf("com.android.chrome:id/url_bar"),
            compatibilityNote = "Supported via address-bar view ID and window title."
        ),
        SupportedBrowserSpec(
            packageName = "com.brave.browser",
            displayName = "Brave Browser",
            addressBarViewIds = listOf("com.brave.browser:id/url_bar"),
            compatibilityNote = "Supported via address-bar view ID and window title."
        ),
        SupportedBrowserSpec(
            packageName = "com.microsoft.emmx",
            displayName = "Microsoft Edge",
            addressBarViewIds = listOf("com.microsoft.emmx:id/url_bar"),
            compatibilityNote = "Supported via address-bar view ID and window title."
        ),
        SupportedBrowserSpec(
            packageName = "com.sec.android.app.sbrowser",
            displayName = "Samsung Internet",
            addressBarViewIds = listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
            compatibilityNote = "Supported via address-bar view ID; view IDs can vary across One UI updates."
        ),
        SupportedBrowserSpec(
            packageName = "org.mozilla.firefox",
            displayName = "Firefox",
            addressBarViewIds = listOf(
                "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
                "org.mozilla.firefox:id/toolbar_wrapper"
            ),
            compatibilityNote = "Best-effort via toolbar view ID; may vary across Firefox releases."
        ),
        SupportedBrowserSpec(
            packageName = "com.duckduckgo.mobile.android",
            displayName = "DuckDuckGo",
            addressBarViewIds = listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
            compatibilityNote = "Best-effort via omnibar view ID."
        ),
        SupportedBrowserSpec(
            packageName = "com.opera.browser",
            displayName = "Opera",
            addressBarViewIds = listOf("com.opera.browser:id/url_field"),
            compatibilityNote = "Best-effort via URL field view ID."
        ),
        SupportedBrowserSpec(
            packageName = "com.vivaldi.browser",
            displayName = "Vivaldi",
            addressBarViewIds = listOf("com.vivaldi.browser:id/url_bar"),
            compatibilityNote = "Supported via address-bar view ID."
        )
    )

    private val byPackage: Map<String, SupportedBrowserSpec> = browsers.associateBy { it.packageName }

    fun find(packageName: String?): SupportedBrowserSpec? =
        if (packageName.isNullOrBlank()) null else byPackage[packageName]

    val supportedPackageNames: Set<String> get() = byPackage.keys
}

data class KeywordMatchResult(
    val matched: Boolean,
    val matchedRuleLabel: String? = null,
    val matchedField: String? = null
)

/**
 * Pure-JVM privacy-preserving keyword matcher for browser URLs and page titles only.
 * Never persists or returns the raw inspected URL or page title.
 */
object KeywordShieldEngine {

    private val nonWordSplitRegex = Regex("[^a-z0-9]+")

    fun normalizeKeyword(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ").take(80)

    fun evaluate(
        browserPackage: String?,
        addressBarText: String?,
        pageTitle: String?,
        rules: List<KeywordRuleRecord>
    ): KeywordMatchResult {
        if (SupportedBrowserCatalog.find(browserPackage) == null) {
            return KeywordMatchResult(matched = false)
        }
        val activeRules = rules.filter { it.enabled && it.keyword.isNotBlank() }
        if (activeRules.isEmpty()) {
            return KeywordMatchResult(matched = false)
        }

        val urlCandidate = sanitizeBounded(addressBarText, 512)
        val titleCandidate = sanitizeBounded(pageTitle, 256)

        if (urlCandidate.isEmpty() && titleCandidate.isEmpty()) {
            return KeywordMatchResult(matched = false)
        }

        for (rule in activeRules) {
            val kw = normalizeKeyword(rule.keyword)
            if (kw.isEmpty()) continue
            if (urlCandidate.isNotEmpty() && matches(urlCandidate, kw, rule.matchMode)) {
                return KeywordMatchResult(
                    matched = true,
                    matchedRuleLabel = rule.keyword,
                    matchedField = "address_bar"
                )
            }
            if (titleCandidate.isNotEmpty() && matches(titleCandidate, kw, rule.matchMode)) {
                return KeywordMatchResult(
                    matched = true,
                    matchedRuleLabel = rule.keyword,
                    matchedField = "page_title"
                )
            }
        }
        return KeywordMatchResult(matched = false)
    }

    private fun sanitizeBounded(raw: String?, maxLen: Int): String {
        if (raw.isNullOrBlank()) return ""
        return raw.trim().take(maxLen).lowercase()
    }

    private fun matches(text: String, keyword: String, mode: KeywordMatchMode): Boolean {
        return when (mode) {
            KeywordMatchMode.CONTAINS -> text.contains(keyword)
            KeywordMatchMode.WHOLE_WORD -> {
                if (keyword.contains(' ')) {
                    val escaped = Regex.escape(keyword)
                    Regex("(^|[^a-z0-9])$escaped([^a-z0-9]|$)").containsMatchIn(text)
                } else {
                    text.split(nonWordSplitRegex).any { token -> token == keyword }
                }
            }
        }
    }
}
