package com.example.data.telegram

/**
 * Known Android Telegram client package names and compatibility metadata.
 * Official Telegram is supported best-effort; forks and future UI redesigns may change node IDs.
 */
data class TelegramPackageSpec(
    val packageName: String,
    val displayName: String,
    val compatibilityNote: String
)

object TelegramPackageCatalog {
    val supported: List<TelegramPackageSpec> = listOf(
        TelegramPackageSpec(
            packageName = "org.telegram.messenger",
            displayName = "Telegram",
            compatibilityNote = "Official Google Play release (best-effort structural + multi-language detection)."
        ),
        TelegramPackageSpec(
            packageName = "org.telegram.messenger.web",
            displayName = "Telegram (Direct APK)",
            compatibilityNote = "Official direct-download release."
        ),
        TelegramPackageSpec(
            packageName = "org.telegram.messenger.beta",
            displayName = "Telegram Beta",
            compatibilityNote = "Beta UI layouts may change ahead of stable releases."
        ),
        TelegramPackageSpec(
            packageName = "org.thunderdog.challegram",
            displayName = "Telegram X",
            compatibilityNote = "Best-effort detection; Telegram X uses a different UI architecture."
        ),
        TelegramPackageSpec(
            packageName = "org.telegram.plus",
            displayName = "Plus Messenger",
            compatibilityNote = "Third-party fork; detection may vary by version."
        ),
        TelegramPackageSpec(
            packageName = "tw.nekomimi.nekogram",
            displayName = "Nekogram",
            compatibilityNote = "Third-party fork; detection may vary by version."
        )
    )

    private val byPackage = supported.associateBy { it.packageName }

    fun find(packageName: String?): TelegramPackageSpec? =
        if (packageName.isNullOrBlank()) null else byPackage[packageName]

    fun isTelegramPackage(packageName: String?): Boolean = find(packageName) != null
}

enum class DetectionConfidence {
    NONE,
    LOW,
    HIGH
}

/**
 * Pure-JVM snapshot extracted from Accessibility UI metadata ONLY.
 * Never contains chat message contents, contacts, usernames, or screenshots.
 */
data class TelegramUiSnapshot(
    val packageName: String?,
    val windowClassName: String? = null,
    val focusedInputViewId: String? = null,
    val focusedInputHintOrDescription: String? = null,
    val isFocusedInputEditable: Boolean = false,
    val hasSearchViewIdInToolbar: Boolean = false,
    val hasSearchBackOrClearButton: Boolean = false,
    val isChatComposerFocused: Boolean = false,
    val isInCallOrProfileScreen: Boolean = false
)

data class TelegramDetectionResult(
    val isSearchDetected: Boolean,
    val confidence: DetectionConfidence,
    val signals: List<String>,
    val reason: String
)

/**
 * Multi-signal, privacy-preserving detector for Telegram Search.
 *
 * Design guarantees:
 * - Never blocks Telegram based on package name alone.
 * - Never relies on a single hardcoded English text label.
 * - Explicitly vetoes normal chat composer focus, calls, and profile screens.
 * - Triggers blocking ONLY on HIGH confidence (structural search signal OR >= 2 corroborating signals).
 */
object TelegramSearchDetector {

    private val searchViewIdTokens = listOf(
        "search_field",
        "search_src_text",
        "search_edit_text",
        "search_plate",
        "search_bar",
        "search_input",
        "filtered_search",
        "global_search",
        "menu_search_field"
    )

    private val searchClassTokens = listOf(
        "searchactivity",
        "searchview",
        "dialogssearch",
        "filteredsearch",
        "globalsearch",
        "searchfragment",
        "searchoverlay"
    )

    private val nonSearchScreenTokens = listOf(
        "chatactivity",
        "callactivity",
        "voipactivity",
        "profileactivity",
        "settingsactivity",
        "camera",
        "photoviewer",
        "gallery",
        "contactadd",
        "loginactivity",
        "passcode"
    )

    // Multi-language search hint/accessibility-description tokens (never checked on message bodies).
    private val searchLabelTokens = listOf(
        "search",
        "buscar",
        "rechercher",
        "suche",
        "cerca",
        "pesquisar",
        "zoeken",
        "szukaj",
        "поиск",
        "بحث",
        "खोज",
        "অনুসন্ধান",
        "搜索",
        "搜尋",
        "検索",
        "검색",
        "cari",
        "ara",
        "tìm kiếm",
        "ค้นหา",
        "пошук"
    )

    // Chat message composer hints/descriptions that must NEVER be mistaken for search.
    private val composerExclusionTokens = listOf(
        "message",
        "mensaje",
        "mensagem",
        "nachricht",
        "messaggio",
        "сообщение",
        "رسالة",
        "comment",
        "caption",
        "reply",
        "broadcast",
        "write a message",
        "send a message"
    )

    fun isComposerHintOrDescription(raw: String?): Boolean {
        val lower = raw?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        return composerExclusionTokens.any { lower.contains(it) }
    }

    fun isSearchViewId(rawViewId: String?): Boolean {
        val lower = rawViewId?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        return searchViewIdTokens.any { lower.contains(it) }
    }

    fun isSearchLabel(raw: String?): Boolean {
        val lower = raw?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        if (isComposerHintOrDescription(lower)) return false
        return searchLabelTokens.any { lower.contains(it) }
    }

    fun evaluate(snapshot: TelegramUiSnapshot): TelegramDetectionResult {
        if (!TelegramPackageCatalog.isTelegramPackage(snapshot.packageName)) {
            return TelegramDetectionResult(
                isSearchDetected = false,
                confidence = DetectionConfidence.NONE,
                signals = emptyList(),
                reason = "Not a supported Telegram package."
            )
        }

        // Strong negative vetoes to prevent disrupting normal chats, calls, or profiles.
        if (snapshot.isChatComposerFocused) {
            return TelegramDetectionResult(
                isSearchDetected = false,
                confidence = DetectionConfidence.NONE,
                signals = listOf("veto:chat_composer_focused"),
                reason = "Chat message composer is focused."
            )
        }
        val windowLower = snapshot.windowClassName?.trim()?.lowercase().orEmpty()
        if (snapshot.isInCallOrProfileScreen ||
            (windowLower.isNotEmpty() && nonSearchScreenTokens.any { windowLower.contains(it) })
        ) {
            return TelegramDetectionResult(
                isSearchDetected = false,
                confidence = DetectionConfidence.NONE,
                signals = listOf("veto:non_search_screen"),
                reason = "Normal Telegram screen (chat/call/profile/settings)."
            )
        }

        val strongSignals = mutableListOf<String>()
        val mediumSignals = mutableListOf<String>()

        if (isSearchViewId(snapshot.focusedInputViewId)) {
            strongSignals += "focused_search_view_id"
        }
        if (snapshot.hasSearchViewIdInToolbar) {
            strongSignals += "toolbar_search_view_id"
        }
        if (windowLower.isNotEmpty() && searchClassTokens.any { windowLower.contains(it) }) {
            strongSignals += "search_window_class"
        }

        if (snapshot.isFocusedInputEditable && isSearchLabel(snapshot.focusedInputHintOrDescription)) {
            mediumSignals += "focused_editable_search_hint"
        }
        if (snapshot.hasSearchBackOrClearButton && snapshot.isFocusedInputEditable) {
            mediumSignals += "editable_with_search_clear_or_back"
        }

        val allSignals = strongSignals + mediumSignals
        return when {
            strongSignals.isNotEmpty() -> TelegramDetectionResult(
                isSearchDetected = true,
                confidence = DetectionConfidence.HIGH,
                signals = allSignals,
                reason = "Telegram search interface detected (${allSignals.joinToString(", ")})."
            )
            mediumSignals.size >= 2 -> TelegramDetectionResult(
                isSearchDetected = true,
                confidence = DetectionConfidence.HIGH,
                signals = allSignals,
                reason = "Multiple Telegram search signals detected (${allSignals.joinToString(", ")})."
            )
            mediumSignals.size == 1 -> TelegramDetectionResult(
                isSearchDetected = false,
                confidence = DetectionConfidence.LOW,
                signals = allSignals,
                reason = "Single ambiguous signal; skipping block to avoid false positives."
            )
            else -> TelegramDetectionResult(
                isSearchDetected = false,
                confidence = DetectionConfidence.NONE,
                signals = emptyList(),
                reason = "Normal Telegram navigation."
            )
        }
    }
}
