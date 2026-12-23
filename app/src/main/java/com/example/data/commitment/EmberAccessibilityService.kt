package com.example.data.commitment

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.accountability.AccountabilityRepository
import com.example.data.accountability.TelegramSearchRuntimeCache
import com.example.data.dns.DnsProtectionRepository
import com.example.data.dns.KeywordShieldEngine
import com.example.data.dns.KeywordShieldNotifier
import com.example.data.dns.KeywordShieldRuntimeCache
import com.example.data.dns.SupportedBrowserCatalog
import com.example.data.local.EmberDatabase
import com.example.data.local.toDomain
import com.example.data.telegram.TelegramPackageCatalog
import com.example.data.telegram.TelegramSearchDetector
import com.example.data.telegram.TelegramUiSnapshot
import com.example.ui.screens.TelegramSearchBlockActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

/**
 * Play-policy-compliant Accessibility Service shared by:
 * 1. Voluntary Commitment Protection status monitoring.
 * 2. Optional opt-in Keyword Shield (disabled by default): inspects ONLY known address-bar
 *    view IDs and window titles of supported browsers in memory.
 * 3. Optional opt-in Telegram Search Blocking (disabled by default): inspects ONLY window class,
 *    focused input metadata (viewId, hint/contentDescription), and toolbar search node presence.
 *
 * Privacy guarantees:
 * - Does NOT scan entire webpage text or chat message bodies.
 * - Does NOT capture keystrokes, contacts, or screenshots.
 * - Does NOT collect or store browsing history or Telegram queries.
 * - Does NOT perform gestures, automate settings, or block uninstall.
 */
class EmberAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onServiceConnected() {
        super.onServiceConnected()
        isConnected = true
        activeInstanceRef = WeakReference(this)
        primeCachesAsync()
        notifyRepositoryAsync(connected = true, source = "accessibility_connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return

        // 1. Optional Telegram Search Blocking (independent of Keyword Shield)
        if (TelegramSearchRuntimeCache.enabled && TelegramPackageCatalog.isTelegramPackage(packageName)) {
            handleTelegramEvent(event, packageName)
            return
        }

        // 2. Optional Browser Keyword Shield
        if (!KeywordShieldRuntimeCache.enabled) return
        val rules = KeywordShieldRuntimeCache.rules
        if (rules.isEmpty()) return

        val browserSpec = SupportedBrowserCatalog.find(packageName) ?: return
        val pageTitle = if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.text?.firstOrNull()?.toString()
        } else {
            null
        }
        val addressBarText = readSupportedBrowserAddressBar(browserSpec.addressBarViewIds)

        val result = KeywordShieldEngine.evaluate(
            browserPackage = packageName,
            addressBarText = addressBarText,
            pageTitle = pageTitle,
            rules = rules
        )
        if (result.matched) {
            KeywordShieldNotifier.notifyMatchIfAllowed(
                context = applicationContext,
                matchedRuleLabel = result.matchedRuleLabel
            )
        }
    }

    private fun handleTelegramEvent(event: AccessibilityEvent, packageName: String) {
        val nowMs = System.currentTimeMillis()
        if (TelegramSearchRuntimeCache.shouldSuppressReblock(nowMs)) return

        val snapshot = extractTelegramSnapshot(event, packageName) ?: return
        val detection = TelegramSearchDetector.evaluate(snapshot)
        if (!detection.isSearchDetected) {
            TelegramSearchRuntimeCache.clearWhenLeftSearch()
            return
        }

        TelegramSearchRuntimeCache.markBlocked(packageName, nowMs)
        // Attempt a single best-effort back navigation to close the search overlay when reliable.
        val backDispatched = runCatching {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }.getOrDefault(false)

        runCatching {
            val intent = Intent(applicationContext, TelegramSearchBlockActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
                putExtra(TelegramSearchBlockActivity.EXTRA_BACK_ACTION_ATTEMPTED, backDispatched)
            }
            startActivity(intent)
        }
    }

    /**
     * Reads ONLY structural metadata (window class, focused EditText viewId/hint/description,
     * bounded search-node scan in the top toolbar region). NEVER reads chat message body text.
     */
    private fun extractTelegramSnapshot(event: AccessibilityEvent, packageName: String): TelegramUiSnapshot? {
        val root = runCatching { rootInActiveWindow }.getOrNull()
        val windowClass = event.className?.toString()
        if (root == null) {
            return TelegramUiSnapshot(
                packageName = packageName,
                windowClassName = windowClass
            )
        }

        val focused = runCatching { root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()
        return try {
            val focusedViewId = focused?.viewIdResourceName
            val focusedEditable = focused?.isEditable == true
            val focusedHintOrDesc = buildString {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focused?.hintText?.let { append(it).append(' ') }
                }
                focused?.contentDescription?.let { append(it) }
            }.trim().take(120)

            val isComposerFocused = focusedEditable &&
                TelegramSearchDetector.isComposerHintOrDescription(focusedHintOrDesc)

            val hasToolbarSearchViewId = scanTopToolbarForSearchSignal(root, maxVisited = 28)
            val hasBackOrClear = hasSearchCloseOrBackControl(root, maxVisited = 20)

            TelegramUiSnapshot(
                packageName = packageName,
                windowClassName = windowClass,
                focusedInputViewId = focusedViewId,
                focusedInputHintOrDescription = focusedHintOrDesc.ifBlank { null },
                isFocusedInputEditable = focusedEditable,
                hasSearchViewIdInToolbar = hasToolbarSearchViewId,
                hasSearchBackOrClearButton = hasBackOrClear,
                isChatComposerFocused = isComposerFocused
            )
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                focused?.let { runCatching { @Suppress("DEPRECATION") it.recycle() } }
                runCatching { @Suppress("DEPRECATION") root.recycle() }
            }
        }
    }

    /**
     * Bounded breadth-first check of top-level nodes for known search view IDs ONLY.
     * Never inspects message text or contacts.
     */
    private fun scanTopToolbarForSearchSignal(root: AccessibilityNodeInfo, maxVisited: Int): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxVisited) {
            val node = queue.removeFirst()
            visited++
            val viewId = node.viewIdResourceName
            if (node.isEditable && TelegramSearchDetector.isSearchViewId(viewId)) {
                if (node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching { @Suppress("DEPRECATION") node.recycle() }
                }
                drainAndRecycle(queue, root)
                return true
            }
            val childCount = node.childCount.coerceAtMost(8)
            for (i in 0 until childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                queue.add(child)
            }
            if (node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { @Suppress("DEPRECATION") node.recycle() }
            }
        }
        drainAndRecycle(queue, root)
        return false
    }

    private fun hasSearchCloseOrBackControl(root: AccessibilityNodeInfo, maxVisited: Int): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxVisited) {
            val node = queue.removeFirst()
            visited++
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            if (id.contains("clear_search") || id.contains("search_close") ||
                desc.contains("clear search") || desc.contains("close search") ||
                desc.contains("clear query")
            ) {
                if (node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    runCatching { @Suppress("DEPRECATION") node.recycle() }
                }
                drainAndRecycle(queue, root)
                return true
            }
            val childCount = node.childCount.coerceAtMost(6)
            for (i in 0 until childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                queue.add(child)
            }
            if (node !== root && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { @Suppress("DEPRECATION") node.recycle() }
            }
        }
        drainAndRecycle(queue, root)
        return false
    }

    private fun drainAndRecycle(queue: ArrayDeque<AccessibilityNodeInfo>, root: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            while (queue.isNotEmpty()) {
                val node = queue.removeFirst()
                if (node !== root) {
                    runCatching { @Suppress("DEPRECATION") node.recycle() }
                }
            }
        } else {
            queue.clear()
        }
    }

    /**
     * Queries ONLY the known address-bar view IDs for a supported browser.
     * Never walks the full accessibility tree or reads webpage body content.
     */
    private fun readSupportedBrowserAddressBar(viewIds: List<String>): String? {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return null
        return try {
            for (viewId in viewIds) {
                val nodes: List<AccessibilityNodeInfo> = runCatching {
                    root.findAccessibilityNodeInfosByViewId(viewId)
                }.getOrDefault(emptyList())
                try {
                    val found = nodes.firstOrNull { !it.text.isNullOrBlank() }?.text?.toString()
                    if (!found.isNullOrBlank()) {
                        return found
                    }
                } finally {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        nodes.forEach { node -> runCatching { @Suppress("DEPRECATION") node.recycle() } }
                    }
                }
            }
            null
        } finally {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching { @Suppress("DEPRECATION") root.recycle() }
            }
        }
    }

    private fun primeCachesAsync() {
        val appContext = applicationContext
        serviceScope.launch {
            runCatching {
                val db = EmberDatabase.getInstance(appContext)
                val dnsCfg = db.dnsProtectionConfigDao().getConfig()?.toDomain()
                val rules = db.keywordRuleDao().getAll().map { it.toDomain() }
                KeywordShieldRuntimeCache.enabled =
                    dnsCfg?.keywordShieldEnabled == true && (dnsCfg.keywordDisclosureAcceptedAtMs > 0L)
                KeywordShieldRuntimeCache.rules = rules
                DnsProtectionRepository.getInstance(appContext).triggerRefresh()

                val accCfg = db.accountabilityConfigDao().getConfig()?.toDomain()
                TelegramSearchRuntimeCache.enabled =
                    accCfg?.blockTelegramSearch == true && (accCfg.telegramDisclosureAcceptedAtMs > 0L)
                AccountabilityRepository.getInstance(appContext).triggerRefresh()
            }
        }
    }

    override fun onInterrupt() {
        // No continuous feedback or speech output to interrupt.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        isConnected = false
        activeInstanceRef = null
        notifyRepositoryAsync(connected = false, source = "accessibility_unbound")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        isConnected = false
        activeInstanceRef = null
        val appContext = applicationContext
        serviceScope.launch {
            try {
                CommitmentProtectionRepository.getInstance(appContext)
                    .onSystemComponentChanged(
                        type = com.example.data.model.ProtectionPermissionType.ACCESSIBILITY,
                        source = "accessibility_destroyed"
                    )
            } catch (_: RuntimeException) {
                // Swallow lifecycle errors so Android never enters a crash/restart loop.
            } finally {
                serviceScope.cancel()
            }
        }
        super.onDestroy()
    }

    private fun notifyRepositoryAsync(connected: Boolean, source: String) {
        val appContext = applicationContext
        serviceScope.launch {
            try {
                val repo = CommitmentProtectionRepository.getInstance(appContext)
                if (connected) {
                    repo.onSystemComponentChanged(
                        type = com.example.data.model.ProtectionPermissionType.ACCESSIBILITY,
                        overrideResult = com.example.data.model.PermissionProbeResult(
                            state = com.example.data.model.PermissionHealthState.ACTIVE,
                            detail = "Enabled in Android Settings and actively connected."
                        ),
                        source = source
                    )
                } else {
                    repo.onSystemComponentChanged(
                        type = com.example.data.model.ProtectionPermissionType.ACCESSIBILITY,
                        source = source
                    )
                }
            } catch (_: RuntimeException) {
                // Keep service lightweight and crash-free.
            }
        }
    }

    companion object {
        @Volatile
        var isConnected: Boolean = false
            internal set

        @Volatile
        private var activeInstanceRef: WeakReference<EmberAccessibilityService>? = null

        fun requestBestEffortBack(): Boolean {
            val svc = activeInstanceRef?.get() ?: return false
            return runCatching { svc.performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)
        }
    }
}
