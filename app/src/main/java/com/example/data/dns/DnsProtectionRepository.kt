package com.example.data.dns

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import com.example.data.commitment.AndroidPermissionProbe
import com.example.data.commitment.EmberAccessibilityService
import com.example.data.local.DnsProtectionLocalStore
import com.example.data.local.EmberDatabase
import com.example.data.local.toDomain
import com.example.data.local.toEntity
import com.example.data.model.ComponentStatusItem
import com.example.data.model.DnsProtectionConfig
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleRecord
import com.example.data.model.DnsRuleType
import com.example.data.model.KeywordMatchMode
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.PermissionHealthState
import com.example.data.model.ProtectionPermissionType
import com.example.data.model.ProtectionStatusState
import com.example.data.model.VpnConflictCheckResult
import com.example.data.model.VpnRuntimePhase
import com.example.data.model.VpnRuntimeStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.util.UUID

/**
 * In-memory snapshot consumed by EmberAccessibilityService so Keyword Shield never hits disk
 * on the main thread when inspecting supported browser address-bar IDs or window titles.
 */
object KeywordShieldRuntimeCache {
    @Volatile
    var enabled: Boolean = false

    @Volatile
    var rules: List<KeywordRuleRecord> = emptyList()
}

/**
 * Local-only repository for EMBER DNS Protection & Keyword Shield.
 * Room is the single source of truth. Zero Firebase synchronization. Zero browsing history stored.
 */
class DnsProtectionRepository(
    private val localStore: DnsProtectionLocalStore,
    private val vpnConflictProvider: () -> VpnConflictCheckResult = {
        VpnConflictCheckResult(false, false, "Unable to verify active VPNs.")
    },
    private val accessibilityProbeProvider: () -> Pair<ProtectionStatusState, String> = {
        ProtectionStatusState.UNABLE_TO_VERIFY to "Accessibility Service status unavailable."
    },
    private val vpnRuntimeFlow: Flow<VpnRuntimeStatus> = EmberDnsVpnService.runtimeState,
    private val isPrivateDnsSupported: Boolean = PrivateDnsIntents.isPrivateDnsOsSupported(),
    private val isVpnSupported: Boolean = true,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val refreshNonce = MutableStateFlow(0)

    fun triggerRefresh() {
        refreshNonce.value += 1
    }

    fun observeDashboard(): Flow<DnsProtectionDashboard> {
        return combine(
            localStore.dnsProtectionConfigDao().observeConfig(),
            localStore.dnsCustomRuleDao().observeAll(),
            localStore.keywordRuleDao().observeAll(),
            vpnRuntimeFlow,
            refreshNonce
        ) { configEntity, ruleEntities, keywordEntities, vpnRuntime, _ ->
            val config = configEntity?.toDomain() ?: DnsProtectionConfig()
            val rules = ruleEntities.map { it.toDomain() }
            val keywords = keywordEntities.map { it.toDomain() }

            // Keep Accessibility Service runtime cache in sync with Room.
            KeywordShieldRuntimeCache.enabled = config.keywordShieldEnabled && config.keywordDisclosureAcceptedAtMs > 0L
            KeywordShieldRuntimeCache.rules = keywords

            val conflict = vpnConflictProvider()
            val (a11yState, a11yDetail) = accessibilityProbeProvider()

            buildDashboard(
                config = config,
                rules = rules,
                keywords = keywords,
                vpnRuntime = vpnRuntime,
                vpnConflict = conflict,
                accessibilityState = a11yState,
                accessibilityDetail = a11yDetail,
                isPrivateDnsSupported = isPrivateDnsSupported,
                isVpnSupported = isVpnSupported
            )
        }
    }

    suspend fun getConfig(): DnsProtectionConfig =
        localStore.dnsProtectionConfigDao().getConfig()?.toDomain() ?: DnsProtectionConfig()

    suspend fun selectMethod(method: DnsProtectionMethod) {
        val current = getConfig()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                method = method,
                updatedAtMs = clockMs()
            ).toEntity()
        )
        triggerRefresh()
    }

    suspend fun confirmPrivateDnsSetup(confirmed: Boolean) {
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                privateDnsConfirmedAtMs = if (confirmed) now else 0L,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
    }

    suspend fun selectVerifiedPreset(presetId: String) {
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                method = DnsProtectionMethod.CUSTOM_DNS_PROVIDER,
                selectedPresetId = presetId,
                customProviderName = "",
                customProviderHostname = "",
                customDnsConfirmedAtMs = 0L,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
    }

    suspend fun saveCustomDnsProvider(name: String, rawHostname: String): Result<Unit> {
        val validation = DnsHostnameValidator.validateDotHostname(rawHostname)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.errorMessage ?: "Invalid DNS hostname."))
        }
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                method = DnsProtectionMethod.CUSTOM_DNS_PROVIDER,
                customProviderName = name.trim().take(60),
                customProviderHostname = validation.normalized,
                customDnsConfirmedAtMs = 0L,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
        return Result.success(Unit)
    }

    suspend fun confirmCustomDnsSetup(confirmed: Boolean) {
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                customDnsConfirmedAtMs = if (confirmed) now else 0L,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
    }

    suspend fun recordVpnConsentAccepted() {
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                vpnConsentAcceptedAtMs = now,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
    }

    suspend fun updateVpnUpstream(ipv4: String, ipv6: String): Result<Unit> {
        val v4 = DnsHostnameValidator.validateUpstreamAddress(ipv4, allowIpv6 = false)
        if (!v4.isValid) {
            return Result.failure(IllegalArgumentException(v4.errorMessage ?: "Invalid IPv4 upstream."))
        }
        val v6 = if (ipv6.isBlank()) {
            DnsHostnameValidator.ValidationResult(true, normalized = "")
        } else {
            val check = DnsHostnameValidator.validateUpstreamAddress(ipv6, allowIpv6 = true)
            if (!check.isValid || DnsHostnameValidator.isValidIpv4(check.normalized)) {
                return Result.failure(IllegalArgumentException("Enter a valid IPv6 DNS server address or leave blank."))
            }
            check
        }
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                vpnUpstreamIpv4 = v4.normalized,
                vpnUpstreamIpv6 = v6.normalized,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
        return Result.success(Unit)
    }

    suspend fun setBuiltInCategory(adult: Boolean? = null, gambling: Boolean? = null, malware: Boolean? = null) {
        val current = getConfig()
        val now = clockMs()
        localStore.dnsProtectionConfigDao().upsert(
            current.copy(
                blockAdultCategory = adult ?: current.blockAdultCategory,
                blockGamblingCategory = gambling ?: current.blockGamblingCategory,
                blockMalwareCategory = malware ?: current.blockMalwareCategory,
                updatedAtMs = now
            ).toEntity()
        )
        triggerRefresh()
    }

    suspend fun addCustomDnsRule(rawDomain: String, ruleType: DnsRuleType, note: String = ""): Result<Unit> {
        val check = DnsHostnameValidator.normalizeAndValidateRuleDomain(rawDomain)
        if (!check.isValid) {
            return Result.failure(IllegalArgumentException(check.errorMessage ?: "Invalid domain."))
        }
        val record = DnsRuleRecord(
            id = UUID.randomUUID().toString(),
            domain = check.normalized,
            ruleType = ruleType,
            note = note.trim().take(120),
            enabled = true,
            createdAtMs = clockMs()
        )
        localStore.dnsCustomRuleDao().upsert(record.toEntity())
        triggerRefresh()
        return Result.success(Unit)
    }

    suspend fun toggleCustomDnsRule(id: String, enabled: Boolean) {
        localStore.dnsCustomRuleDao().setEnabled(id, enabled)
        triggerRefresh()
    }

    suspend fun deleteCustomDnsRule(id: String) {
        localStore.dnsCustomRuleDao().deleteById(id)
        triggerRefresh()
    }

    suspend fun setKeywordShieldEnabled(enabled: Boolean, disclosureAccepted: Boolean = false) {
        val current = getConfig()
        val now = clockMs()
        val acceptedAt = when {
            disclosureAccepted -> now
            else -> current.keywordDisclosureAcceptedAtMs
        }
        val updated = current.copy(
            keywordShieldEnabled = enabled,
            keywordDisclosureAcceptedAtMs = acceptedAt,
            updatedAtMs = now
        )
        localStore.dnsProtectionConfigDao().upsert(updated.toEntity())
        KeywordShieldRuntimeCache.enabled = updated.keywordShieldEnabled && updated.keywordDisclosureAcceptedAtMs > 0L
        triggerRefresh()
    }

    suspend fun addKeywordRule(rawKeyword: String, matchMode: KeywordMatchMode): Result<Unit> {
        val normalized = KeywordShieldEngine.normalizeKeyword(rawKeyword)
        if (normalized.length < 2) {
            return Result.failure(IllegalArgumentException("Enter a keyword of at least 2 characters."))
        }
        val record = KeywordRuleRecord(
            id = UUID.randomUUID().toString(),
            keyword = normalized,
            matchMode = matchMode,
            enabled = true,
            createdAtMs = clockMs()
        )
        localStore.keywordRuleDao().upsert(record.toEntity())
        triggerRefresh()
        return Result.success(Unit)
    }

    suspend fun toggleKeywordRule(id: String, enabled: Boolean) {
        localStore.keywordRuleDao().setEnabled(id, enabled)
        triggerRefresh()
    }

    suspend fun deleteKeywordRule(id: String) {
        localStore.keywordRuleDao().deleteById(id)
        triggerRefresh()
    }

    fun startLocalVpnService(context: Context): Result<Unit> {
        return runCatching {
            val intent = Intent(context, EmberDnsVpnService::class.java).apply {
                action = EmberDnsVpnService.ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    fun stopLocalVpnService(context: Context) {
        runCatching {
            val intent = Intent(context, EmberDnsVpnService::class.java).apply {
                action = EmberDnsVpnService.ACTION_STOP
            }
            context.startService(intent)
        }
    }

    fun prepareVpnIntent(context: Context): Intent? =
        runCatching { VpnService.prepare(context) }.getOrNull()

    companion object {
        @Volatile
        private var INSTANCE: DnsProtectionRepository? = null

        fun getInstance(context: Context): DnsProtectionRepository {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                INSTANCE ?: DnsProtectionRepository(
                    localStore = EmberDatabase.getInstance(appContext),
                    vpnConflictProvider = {
                        VpnConflictDetector.checkForOtherActiveVpn(
                            context = appContext,
                            isEmberVpnRunning = EmberDnsVpnService.isRunning
                        )
                    },
                    accessibilityProbeProvider = {
                        val result = AndroidPermissionProbe(appContext).check(ProtectionPermissionType.ACCESSIBILITY)
                        val mapped = when (result.state) {
                            PermissionHealthState.ACTIVE ->
                                if (EmberAccessibilityService.isConnected) ProtectionStatusState.ACTIVE
                                else ProtectionStatusState.NEEDS_ATTENTION
                            PermissionHealthState.DISABLED -> ProtectionStatusState.PERMISSION_REQUIRED
                            PermissionHealthState.NEEDS_ATTENTION -> ProtectionStatusState.NEEDS_ATTENTION
                            PermissionHealthState.NOT_SUPPORTED -> ProtectionStatusState.UNSUPPORTED
                            PermissionHealthState.UNABLE_TO_VERIFY -> ProtectionStatusState.UNABLE_TO_VERIFY
                        }
                        mapped to result.detail
                    }
                ).also { INSTANCE = it }
            }
        }

        /**
         * Pure-JVM honest status evaluator. Never emits ACTIVE from a saved preference alone.
         */
        fun buildDashboard(
            config: DnsProtectionConfig,
            rules: List<DnsRuleRecord>,
            keywords: List<KeywordRuleRecord>,
            vpnRuntime: VpnRuntimeStatus,
            vpnConflict: VpnConflictCheckResult,
            accessibilityState: ProtectionStatusState,
            accessibilityDetail: String,
            isPrivateDnsSupported: Boolean,
            isVpnSupported: Boolean
        ): DnsProtectionDashboard {
            val dnsMethodStatus = when (config.method) {
                DnsProtectionMethod.ANDROID_PRIVATE_DNS -> when {
                    !isPrivateDnsSupported -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.UNSUPPORTED,
                        "Android Private DNS requires Android 9 (API 28) or newer."
                    )
                    config.privateDnsConfirmedAtMs > 0L -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.USER_CONFIRMED,
                        "Android Private DNS setup confirmed by you. WILLGUARD cannot verify the active OS resolver."
                    )
                    else -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.USER_CONFIGURED,
                        "Android Private DNS selected (recommended default). Complete manual setup in Android Settings."
                    )
                }

                DnsProtectionMethod.CUSTOM_DNS_PROVIDER -> when {
                    !isPrivateDnsSupported -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.UNSUPPORTED,
                        "Android Private DNS requires Android 9 (API 28) or newer."
                    )
                    config.activeProviderHostname.isBlank() -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.NEEDS_ATTENTION,
                        "No valid custom DNS-over-TLS hostname saved yet."
                    )
                    config.customDnsConfirmedAtMs > 0L -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.USER_CONFIRMED,
                        "Custom DNS provider confirmed by you. WILLGUARD cannot verify the active OS resolver."
                    )
                    else -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.USER_CONFIGURED,
                        "Custom provider saved locally. Apply the hostname manually in Android Private DNS."
                    )
                }

                DnsProtectionMethod.EMBER_LOCAL_VPN -> when {
                    !isVpnSupported -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.UNSUPPORTED,
                        "Android VpnService is unavailable on this device."
                    )
                    vpnRuntime.phase == VpnRuntimePhase.RUNNING -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.ACTIVE,
                        "WILLGUARD Local VPN DNS-only service is currently running."
                    )
                    vpnRuntime.phase == VpnRuntimePhase.ERROR -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.ERROR,
                        vpnRuntime.lastError ?: vpnRuntime.message
                    )
                    vpnRuntime.phase == VpnRuntimePhase.REVOKED -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.PERMISSION_REQUIRED,
                        vpnRuntime.message
                    )
                    vpnConflict.anotherVpnActive -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.VPN_CONFLICT,
                        "Another VPN is active. WILLGUARD DNS Shield is unavailable unless you explicitly choose to replace it."
                    )
                    else -> ComponentStatusItem(
                        "dns_method",
                        "DNS method",
                        ProtectionStatusState.DISABLED,
                        "WILLGUARD Local VPN is selected but currently stopped."
                    )
                }
            }

            val providerStatus = when (config.method) {
                DnsProtectionMethod.ANDROID_PRIVATE_DNS -> ComponentStatusItem(
                    "provider",
                    "Provider selection",
                    if (config.privateDnsConfirmedAtMs > 0L) ProtectionStatusState.USER_CONFIRMED else ProtectionStatusState.USER_CONFIGURED,
                    "${config.activeProviderName} (${config.activeProviderHostname})"
                )
                DnsProtectionMethod.CUSTOM_DNS_PROVIDER -> {
                    val hasHost = config.activeProviderHostname.isNotBlank()
                    val confirmed = config.customDnsConfirmedAtMs > 0L
                    ComponentStatusItem(
                        "provider",
                        "Provider selection",
                        when {
                            !hasHost -> ProtectionStatusState.NEEDS_ATTENTION
                            confirmed -> ProtectionStatusState.USER_CONFIRMED
                            else -> ProtectionStatusState.USER_CONFIGURED
                        },
                        if (hasHost) "${config.activeProviderName} (${config.activeProviderHostname})" else "Select a preset or enter a DoT hostname."
                    )
                }
                DnsProtectionMethod.EMBER_LOCAL_VPN -> ComponentStatusItem(
                    "provider",
                    "Provider selection",
                    if (vpnRuntime.phase == VpnRuntimePhase.RUNNING) ProtectionStatusState.ACTIVE else ProtectionStatusState.USER_CONFIGURED,
                    "Upstream: ${config.activeProviderName} (${config.vpnUpstreamIpv4})"
                )
            }

            val vpnConnectionStatus = when {
                config.method != DnsProtectionMethod.EMBER_LOCAL_VPN -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    if (vpnConflict.anotherVpnActive) ProtectionStatusState.VPN_CONFLICT else ProtectionStatusState.DISABLED,
                    if (vpnConflict.anotherVpnActive) {
                        "Another VPN is active. Not used in ${config.method.title} mode."
                    } else {
                        "Not used in ${config.method.title} mode."
                    }
                )
                !isVpnSupported -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.UNSUPPORTED,
                    "VpnService is not supported on this device."
                )
                vpnRuntime.phase == VpnRuntimePhase.RUNNING -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.ACTIVE,
                    "Running DNS-only (${vpnRuntime.queriesProcessed} checked, ${vpnRuntime.queriesBlocked} blocked)."
                )
                vpnRuntime.phase == VpnRuntimePhase.STARTING -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.NEEDS_ATTENTION,
                    "Starting local DNS-only VPN..."
                )
                vpnRuntime.phase == VpnRuntimePhase.REVOKED -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.PERMISSION_REQUIRED,
                    vpnRuntime.message
                )
                vpnRuntime.phase == VpnRuntimePhase.ERROR -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.ERROR,
                    vpnRuntime.lastError ?: vpnRuntime.message
                )
                vpnConflict.anotherVpnActive -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.VPN_CONFLICT,
                    "Another VPN is active. WILLGUARD DNS Shield is unavailable until you confirm replacing it."
                )
                !vpnConflict.canVerify -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.UNABLE_TO_VERIFY,
                    vpnConflict.detail
                )
                else -> ComponentStatusItem(
                    "vpn",
                    "VPN connection",
                    ProtectionStatusState.DISABLED,
                    "Local VPN is stopped."
                )
            }

            val a11yItem = ComponentStatusItem(
                "accessibility",
                "Accessibility Service",
                accessibilityState,
                accessibilityDetail
            )

            val activeKeywordCount = keywords.count { it.enabled }
            val keywordStatus = when {
                !config.keywordShieldEnabled -> ComponentStatusItem(
                    "keyword",
                    "Keyword Shield",
                    ProtectionStatusState.DISABLED,
                    "Independent browser URL/title reminder is turned off."
                )
                config.keywordDisclosureAcceptedAtMs <= 0L -> ComponentStatusItem(
                    "keyword",
                    "Keyword Shield",
                    ProtectionStatusState.PERMISSION_REQUIRED,
                    "Review and accept the Accessibility disclosure to enable Keyword Shield."
                )
                accessibilityState != ProtectionStatusState.ACTIVE -> ComponentStatusItem(
                    "keyword",
                    "Keyword Shield",
                    ProtectionStatusState.PERMISSION_REQUIRED,
                    "Requires WILLGUARD Accessibility Service to be active in Android Settings."
                )
                activeKeywordCount == 0 -> ComponentStatusItem(
                    "keyword",
                    "Keyword Shield",
                    ProtectionStatusState.NEEDS_ATTENTION,
                    "Enabled, but no active keyword rules are configured."
                )
                else -> ComponentStatusItem(
                    "keyword",
                    "Keyword Shield",
                    ProtectionStatusState.ACTIVE,
                    "Active for supported browsers ($activeKeywordCount ${if (activeKeywordCount == 1) "rule" else "rules"}, no history stored)."
                )
            }

            val enabledCats = config.enabledBuiltInCategories.size
            val builtInStatus = when {
                config.method != DnsProtectionMethod.EMBER_LOCAL_VPN -> ComponentStatusItem(
                    "built_in",
                    "Built-in categories",
                    ProtectionStatusState.DISABLED,
                    "Applies only to WILLGUARD Local VPN mode. (${BuiltInDomainCatalog.totalBuiltInCount} baseline entries ready.)"
                )
                enabledCats == 0 -> ComponentStatusItem(
                    "built_in",
                    "Built-in categories",
                    ProtectionStatusState.DISABLED,
                    "All built-in categories are switched off."
                )
                vpnRuntime.phase == VpnRuntimePhase.RUNNING -> ComponentStatusItem(
                    "built_in",
                    "Built-in categories",
                    ProtectionStatusState.ACTIVE,
                    "$enabledCats of 3 baseline categories active in local VPN."
                )
                else -> ComponentStatusItem(
                    "built_in",
                    "Built-in categories",
                    ProtectionStatusState.USER_CONFIGURED,
                    "$enabledCats of 3 baseline categories selected. Start Local VPN to enforce locally."
                )
            }

            val enabledCustomCount = rules.count { it.enabled }
            val customRulesStatus = when {
                config.method != DnsProtectionMethod.EMBER_LOCAL_VPN -> ComponentStatusItem(
                    "custom_rules",
                    "Custom rules",
                    ProtectionStatusState.DISABLED,
                    "Custom block/allow rules apply only in WILLGUARD Local VPN mode ($enabledCustomCount saved locally)."
                )
                enabledCustomCount == 0 -> ComponentStatusItem(
                    "custom_rules",
                    "Custom rules",
                    ProtectionStatusState.DISABLED,
                    "No custom blocklist or allowlist rules enabled."
                )
                vpnRuntime.phase == VpnRuntimePhase.RUNNING -> ComponentStatusItem(
                    "custom_rules",
                    "Custom rules",
                    ProtectionStatusState.ACTIVE,
                    "$enabledCustomCount custom ${if (enabledCustomCount == 1) "rule" else "rules"} active in local VPN."
                )
                else -> ComponentStatusItem(
                    "custom_rules",
                    "Custom rules",
                    ProtectionStatusState.USER_CONFIGURED,
                    "$enabledCustomCount custom ${if (enabledCustomCount == 1) "rule" else "rules"} saved. Start Local VPN to enforce locally."
                )
            }

            return DnsProtectionDashboard(
                config = config,
                customRules = rules,
                keywordRules = keywords,
                vpnRuntime = vpnRuntime,
                vpnConflict = vpnConflict,
                isVpnSupported = isVpnSupported,
                isPrivateDnsSupported = isPrivateDnsSupported,
                accessibilityState = accessibilityState,
                accessibilityDetail = accessibilityDetail,
                dnsMethodStatus = dnsMethodStatus,
                providerStatus = providerStatus,
                vpnConnectionStatus = vpnConnectionStatus,
                accessibilityStatus = a11yItem,
                keywordShieldStatus = keywordStatus,
                builtInCategoriesStatus = builtInStatus,
                customRulesStatus = customRulesStatus
            )
        }
    }
}
