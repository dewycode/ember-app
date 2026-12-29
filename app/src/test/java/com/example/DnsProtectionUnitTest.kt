package com.example

import com.example.data.dns.BuiltInDomainCatalog
import com.example.data.dns.DnsDomainMatcher
import com.example.data.dns.DnsHostnameValidator
import com.example.data.dns.DnsPacketCodec
import com.example.data.dns.DnsProtectionRepository
import com.example.data.dns.KeywordShieldEngine
import com.example.data.dns.KeywordShieldRuntimeCache
import com.example.data.local.DnsCustomRuleDao
import com.example.data.local.DnsCustomRuleEntity
import com.example.data.local.DnsProtectionConfigDao
import com.example.data.local.DnsProtectionConfigEntity
import com.example.data.local.DnsProtectionLocalStore
import com.example.data.local.KeywordRuleDao
import com.example.data.local.KeywordRuleEntity
import com.example.data.model.BuiltInDomainCategory
import com.example.data.model.DnsProtectionConfig
import com.example.data.model.DnsProtectionMethod
import com.example.data.model.DnsRuleRecord
import com.example.data.model.DnsRuleType
import com.example.data.model.KeywordMatchMode
import com.example.data.model.KeywordRuleRecord
import com.example.data.model.ProtectionStatusState
import com.example.data.model.VerifiedDnsProviders
import com.example.data.model.VpnConflictCheckResult
import com.example.data.model.VpnRuntimePhase
import com.example.data.model.VpnRuntimeStatus
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsProtectionUnitTest {

    // -------------------------------------------------------------------------
    // 1. DnsHostnameValidator
    // -------------------------------------------------------------------------

    @Test
    fun validateDotHostname_acceptsValidHostnamesAndLowercases() {
        val cf = DnsHostnameValidator.validateDotHostname("Family.Cloudflare-DNS.com")
        assertTrue(cf.isValid)
        assertEquals("family.cloudflare-dns.com", cf.normalized)

        assertTrue(DnsHostnameValidator.validateDotHostname("dns.quad9.net").isValid)
        assertTrue(DnsHostnameValidator.validateDotHostname("  security.cloudflare-dns.com  ").isValid)
        assertTrue(DnsHostnameValidator.validateDotHostname("a1-b2.dns.example.org").isValid)
    }

    @Test
    fun validateDotHostname_rejectsInvalidForms() {
        val invalid = listOf(
            "",
            "   ",
            "https://family.cloudflare-dns.com",
            "http://dns.quad9.net",
            "dns.example.com/dns-query",
            "dns.example.com?foo=bar",
            "dns.example.com#frag",
            "dns.example.com:853",
            "dns example.com",
            "1.1.1.3",
            "2606:4700:4700::1113",
            ".dns.example.com",
            "dns.example.com.",
            "localhost",
            "-bad.example.com",
            "bad-.example.com",
            "dns.12345",
            ("a".repeat(60) + ".").repeat(5) + "com" // > 253 chars
        )
        invalid.forEach { sample ->
            assertFalse("Expected invalid hostname: '$sample'", DnsHostnameValidator.validateDotHostname(sample).isValid)
        }
    }

    @Test
    fun normalizeAndValidateRuleDomain_stripsUrlsWildcardsWwwAndTrailingDot() {
        val res1 = DnsHostnameValidator.normalizeAndValidateRuleDomain("https://www.Example.COM/path?a=1#top")
        assertTrue(res1.isValid)
        assertEquals("example.com", res1.normalized)

        val res2 = DnsHostnameValidator.normalizeAndValidateRuleDomain("*.sub.example.org.")
        assertTrue(res2.isValid)
        assertEquals("sub.example.org", res2.normalized)

        assertFalse(DnsHostnameValidator.normalizeAndValidateRuleDomain("not a domain").isValid)
    }

    @Test
    fun upstreamAddressValidation_handlesIpv4AndIpv6() {
        assertTrue(DnsHostnameValidator.isValidIpv4("1.1.1.3"))
        assertTrue(DnsHostnameValidator.isValidIpv4("9.9.9.9"))
        assertFalse(DnsHostnameValidator.isValidIpv4("999.1.1.1"))
        assertFalse(DnsHostnameValidator.isValidIpv4("1.1.1"))

        assertTrue(DnsHostnameValidator.isValidIpv6("2606:4700:4700::1113"))
        assertTrue(DnsHostnameValidator.isValidIpv6("2620:fe::fe"))
        assertFalse(DnsHostnameValidator.isValidIpv6("2606:::1113"))
        assertFalse(DnsHostnameValidator.isValidIpv6("2606::4700::1113"))
        assertFalse(DnsHostnameValidator.isValidIpv6("1.1.1.3"))

        assertTrue(DnsHostnameValidator.validateUpstreamAddress("1.1.1.3", allowIpv6 = false).isValid)
        assertFalse(DnsHostnameValidator.validateUpstreamAddress("2606:4700:4700::1113", allowIpv6 = false).isValid)
        assertTrue(DnsHostnameValidator.validateUpstreamAddress("2606:4700:4700::1113", allowIpv6 = true).isValid)
    }

    // -------------------------------------------------------------------------
    // 2. DnsDomainMatcher
    // -------------------------------------------------------------------------

    @Test
    fun domainMatcher_enforcesCategoryAndSubdomainBoundary() {
        val matcher = DnsDomainMatcher(
            enabledCategories = setOf(BuiltInDomainCategory.ADULT_CONTENT, BuiltInDomainCategory.GAMBLING),
            customRules = emptyList()
        )
        assertTrue(BuiltInDomainCatalog.totalBuiltInCount > 0)
        assertTrue(matcher.evaluate("pornhub.com").shouldBlock)
        assertTrue(matcher.evaluate("www.sub.pornhub.com.").shouldBlock)
        assertTrue(matcher.evaluate("m.bet365.com").shouldBlock)
        // Non-boundary suffix must NOT match
        assertFalse(matcher.evaluate("notpornhub.com").shouldBlock)
        // Disabled category must NOT match
        assertFalse(matcher.evaluate("malware-filter-test.ember.invalid").shouldBlock)
    }

    @Test
    fun domainMatcher_precedenceCustomAllowOverBlockOverBuiltInAndIgnoresDisabled() {
        val rules = listOf(
            DnsRuleRecord("1", "pornhub.com", DnsRuleType.ALLOW, "", enabled = true, createdAtMs = 1L),
            DnsRuleRecord("2", "sub.pornhub.com", DnsRuleType.BLOCK, "", enabled = true, createdAtMs = 2L),
            DnsRuleRecord("3", "example.com", DnsRuleType.BLOCK, "", enabled = true, createdAtMs = 3L),
            DnsRuleRecord("4", "safe.example.com", DnsRuleType.ALLOW, "", enabled = true, createdAtMs = 4L),
            DnsRuleRecord("5", "ignored.org", DnsRuleType.BLOCK, "", enabled = false, createdAtMs = 5L)
        )
        val matcher = DnsDomainMatcher(setOf(BuiltInDomainCategory.ADULT_CONTENT), rules)

        // Custom ALLOW beats built-in BLOCK
        val allowBuiltIn = matcher.evaluate("pornhub.com")
        assertFalse(allowBuiltIn.shouldBlock)
        assertEquals("pornhub.com", allowBuiltIn.matchedRule)

        // Custom ALLOW on parent beats custom BLOCK on subdomain (ALLOW evaluated first)
        assertFalse(matcher.evaluate("sub.pornhub.com").shouldBlock)

        // Custom BLOCK blocks domain and subdomains
        assertTrue(matcher.evaluate("example.com").shouldBlock)
        assertTrue(matcher.evaluate("tracker.example.com").shouldBlock)

        // Custom ALLOW carves out subdomain exception
        assertFalse(matcher.evaluate("safe.example.com").shouldBlock)

        // Disabled custom rule is ignored
        assertFalse(matcher.evaluate("ignored.org").shouldBlock)
    }

    // -------------------------------------------------------------------------
    // 3. DnsPacketCodec
    // -------------------------------------------------------------------------

    @Test
    fun dnsPacketCodec_queryParseAndNxdomainBuild() {
        val query = DnsPacketCodec.buildQueryPacket(transactionId = 0x4A2B, domain = "Example.COM", qType = 1)
        val q = DnsPacketCodec.parseDnsQuestion(query)
        assertNotNull(q)
        assertEquals(0x4A2B, q!!.transactionId)
        assertEquals("example.com", q.queryName)
        assertEquals(1, q.queryType)
        assertEquals(1, q.queryClass)

        val nx = DnsPacketCodec.buildErrorResponse(query, q, DnsPacketCodec.RCODE_NXDOMAIN)
        // Response should NOT parse as a query (QR == 1)
        assertNull(DnsPacketCodec.parseDnsQuestion(nx))
        val txId = ((nx[0].toInt() and 0xFF) shl 8) or (nx[1].toInt() and 0xFF)
        val flags = ((nx[2].toInt() and 0xFF) shl 8) or (nx[3].toInt() and 0xFF)
        assertEquals(0x4A2B, txId)
        assertTrue("QR flag must be set", (flags and 0x8000) != 0)
        assertTrue("RA flag must be set", (flags and 0x0080) != 0)
        assertEquals(DnsPacketCodec.RCODE_NXDOMAIN, flags and 0x0F)
        assertEquals(0, ((nx[6].toInt() and 0xFF) shl 8) or (nx[7].toInt() and 0xFF)) // ANCOUNT = 0
    }

    @Test
    fun dnsPacketCodec_ipv4AndIpv6UdpRoundtrip() {
        val dnsQuery = DnsPacketCodec.buildQueryPacket(transactionId = 0x1234, domain = "family.cloudflare-dns.com", qType = 28)

        // IPv4 + UDP
        val srcV4 = InetAddress.getByName("10.111.222.2").address
        val dstV4 = InetAddress.getByName("10.111.222.1").address
        val pktV4 = DnsPacketCodec.buildIpv4UdpPacket(srcV4, dstV4, srcPort = 54321, dstPort = 53, payload = dnsQuery)
        val parsedV4 = DnsPacketCodec.parseUdpDnsPacket(pktV4)
        assertNotNull(parsedV4)
        assertEquals(4, parsedV4!!.ipVersion)
        assertEquals(54321, parsedV4.srcPort)
        assertEquals(53, parsedV4.dstPort)
        assertEquals("family.cloudflare-dns.com", parsedV4.question?.queryName)

        val nx = DnsPacketCodec.buildErrorResponse(parsedV4.dnsPayload, parsedV4.question!!)
        val replyV4 = DnsPacketCodec.buildUdpDnsResponsePacket(parsedV4, nx)
        assertEquals(53, ((replyV4[20].toInt() and 0xFF) shl 8) or (replyV4[21].toInt() and 0xFF))
        assertEquals(54321, ((replyV4[22].toInt() and 0xFF) shl 8) or (replyV4[23].toInt() and 0xFF))
        // Non-zero IPv4 header checksum
        val ipSum = ((replyV4[10].toInt() and 0xFF) shl 8) or (replyV4[11].toInt() and 0xFF)
        assertTrue(ipSum != 0)

        // IPv6 + UDP
        val srcV6 = InetAddress.getByName("fd11:2222:3333::2").address
        val dstV6 = InetAddress.getByName("fd11:2222:3333::1").address
        val pktV6 = DnsPacketCodec.buildIpv6UdpPacket(srcV6, dstV6, srcPort = 49152, dstPort = 53, payload = dnsQuery)
        val parsedV6 = DnsPacketCodec.parseUdpDnsPacket(pktV6)
        assertNotNull(parsedV6)
        assertEquals(6, parsedV6!!.ipVersion)
        assertEquals(49152, parsedV6.srcPort)
        assertEquals("family.cloudflare-dns.com", parsedV6.question?.queryName)

        val replyV6 = DnsPacketCodec.buildUdpDnsResponsePacket(parsedV6, nx)
        assertEquals(6, (replyV6[0].toInt() ushr 4) and 0x0F)
        assertEquals(53, ((replyV6[40].toInt() and 0xFF) shl 8) or (replyV6[41].toInt() and 0xFF))
        assertEquals(49152, ((replyV6[42].toInt() and 0xFF) shl 8) or (replyV6[43].toInt() and 0xFF))
    }

    @Test
    fun dnsPacketCodec_tcpFramingAndTruncationDetection() {
        val dnsQuery = DnsPacketCodec.buildQueryPacket(transactionId = 0x7777, domain = "dns.quad9.net")
        val baos = ByteArrayOutputStream()
        DnsPacketCodec.writeTcpDnsMessage(baos, dnsQuery)
        val bytes = baos.toByteArray()
        assertEquals(dnsQuery.size + 2, bytes.size)

        val readBack = DnsPacketCodec.readTcpDnsMessage(ByteArrayInputStream(bytes))
        assertNotNull(readBack)
        assertTrue(dnsQuery.contentEquals(readBack!!))

        val truncated = dnsQuery.copyOf()
        truncated[2] = (truncated[2].toInt() or 0x02).toByte() // TC = 1
        assertTrue(DnsPacketCodec.isTruncatedResponse(truncated))
        assertFalse(DnsPacketCodec.isTruncatedResponse(dnsQuery))
    }

    @Test
    fun dnsPacketCodec_truncatedResponseAndFragmentFilterAndLeadingZeroIpv4() {
        val dnsQuery = DnsPacketCodec.buildQueryPacket(transactionId = 0x55AA, domain = "example.org")
        val question = DnsPacketCodec.parseDnsQuestion(dnsQuery)!!
        val tcResp = DnsPacketCodec.buildTruncatedResponse(dnsQuery, question)
        assertTrue(DnsPacketCodec.isTruncatedResponse(tcResp))
        val flags = ((tcResp[2].toInt() and 0xFF) shl 8) or (tcResp[3].toInt() and 0xFF)
        assertTrue((flags and 0x8000) != 0) // QR=1
        assertEquals(0, flags and 0x0F) // NOERROR

        val srcV4 = InetAddress.getByName("10.111.222.2").address
        val dstV4 = InetAddress.getByName("10.111.222.1").address
        val pktV4 = DnsPacketCodec.buildIpv4UdpPacket(srcV4, dstV4, srcPort = 51000, dstPort = 53, payload = dnsQuery)
        assertNotNull(DnsPacketCodec.parseUdpDnsPacket(pktV4))
        // Mark non-zero IPv4 fragment offset (bytes 6-7)
        val fragmented = pktV4.copyOf()
        fragmented[6] = 0x00
        fragmented[7] = 0x10
        assertNull(DnsPacketCodec.parseUdpDnsPacket(fragmented))

        // Leading zeros rejected in IPv4 octets
        assertFalse(DnsHostnameValidator.isValidIpv4("01.02.03.04"))
        assertFalse(DnsHostnameValidator.isValidIpv4("1.1.1.03"))
        assertTrue(DnsHostnameValidator.isValidIpv4("1.1.1.3"))
        assertTrue(DnsHostnameValidator.isValidIpv4("0.0.0.0"))
    }

    // -------------------------------------------------------------------------
    // 4. KeywordShieldEngine
    // -------------------------------------------------------------------------

    @Test
    fun keywordShield_wholeWordVsContainsAndBrowserGating() {
        val rules = listOf(
            KeywordRuleRecord("1", "bet", KeywordMatchMode.WHOLE_WORD, enabled = true, createdAtMs = 1L),
            KeywordRuleRecord("2", "casino", KeywordMatchMode.CONTAINS, enabled = true, createdAtMs = 2L),
            KeywordRuleRecord("3", "disabledword", KeywordMatchMode.CONTAINS, enabled = false, createdAtMs = 3L),
            KeywordRuleRecord("4", "adult site", KeywordMatchMode.WHOLE_WORD, enabled = true, createdAtMs = 4L)
        )

        // WHOLE_WORD does not trigger inside "better"
        assertFalse(
            KeywordShieldEngine.evaluate(
                browserPackage = "com.android.chrome",
                addressBarText = "https://better-habits.example.com",
                pageTitle = "Build better focus",
                rules = rules
            ).matched
        )

        // WHOLE_WORD triggers on standalone token
        val wordMatch = KeywordShieldEngine.evaluate(
            browserPackage = "com.brave.browser",
            addressBarText = "https://sports.example.com/bet/today",
            pageTitle = null,
            rules = rules
        )
        assertTrue(wordMatch.matched)
        assertEquals("bet", wordMatch.matchedRuleLabel)
        assertEquals("address_bar", wordMatch.matchedField)

        // CONTAINS triggers inside substring in page title
        val containsMatch = KeywordShieldEngine.evaluate(
            browserPackage = "org.mozilla.firefox",
            addressBarText = "https://example.org",
            pageTitle = "Online MyCasino Portal",
            rules = rules
        )
        assertTrue(containsMatch.matched)
        assertEquals("casino", containsMatch.matchedRuleLabel)
        assertEquals("page_title", containsMatch.matchedField)

        // Multi-word WHOLE_WORD phrase matches
        assertTrue(
            KeywordShieldEngine.evaluate(
                browserPackage = "com.microsoft.emmx",
                addressBarText = null,
                pageTitle = "Welcome to an adult site directory",
                rules = rules
            ).matched
        )

        // Disabled rule ignored
        assertFalse(
            KeywordShieldEngine.evaluate(
                browserPackage = "com.android.chrome",
                addressBarText = "https://disabledword.example.com",
                pageTitle = null,
                rules = rules
            ).matched
        )

        // Unsupported app/browser returns false even if text matches
        assertFalse(
            KeywordShieldEngine.evaluate(
                browserPackage = "com.unsupported.app",
                addressBarText = "https://casino.example.com",
                pageTitle = "casino",
                rules = rules
            ).matched
        )
    }

    // -------------------------------------------------------------------------
    // 5. DnsProtectionRepository.buildDashboard (All 10 Honest States)
    // -------------------------------------------------------------------------

    @Test
    fun buildDashboard_privateDnsNeverShowsActiveFromPreferenceOrConfirmation() {
        val unconfirmed = DnsProtectionRepository.buildDashboard(
            config = DnsProtectionConfig(method = DnsProtectionMethod.ANDROID_PRIVATE_DNS, privateDnsConfirmedAtMs = 0L),
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(),
            vpnConflict = VpnConflictCheckResult(false, true, "No other VPN."),
            accessibilityState = ProtectionStatusState.PERMISSION_REQUIRED,
            accessibilityDetail = "Off",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.USER_CONFIGURED, unconfirmed.dnsMethodStatus.state)

        val confirmed = DnsProtectionRepository.buildDashboard(
            config = DnsProtectionConfig(method = DnsProtectionMethod.ANDROID_PRIVATE_DNS, privateDnsConfirmedAtMs = 1000L),
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(),
            vpnConflict = VpnConflictCheckResult(false, true, "No other VPN."),
            accessibilityState = ProtectionStatusState.PERMISSION_REQUIRED,
            accessibilityDetail = "Off",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.USER_CONFIRMED, confirmed.dnsMethodStatus.state)

        val unsupported = DnsProtectionRepository.buildDashboard(
            config = DnsProtectionConfig(method = DnsProtectionMethod.ANDROID_PRIVATE_DNS),
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(),
            vpnConflict = VpnConflictCheckResult(false, true, "No other VPN."),
            accessibilityState = ProtectionStatusState.UNABLE_TO_VERIFY,
            accessibilityDetail = "Unknown",
            isPrivateDnsSupported = false,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.UNSUPPORTED, unsupported.dnsMethodStatus.state)
    }

    @Test
    fun buildDashboard_localVpnAndKeywordShieldReportExactStates() {
        val baseConfig = DnsProtectionConfig(method = DnsProtectionMethod.EMBER_LOCAL_VPN)

        val conflict = DnsProtectionRepository.buildDashboard(
            config = baseConfig,
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(phase = VpnRuntimePhase.STOPPED),
            vpnConflict = VpnConflictCheckResult(true, true, "Another VPN active"),
            accessibilityState = ProtectionStatusState.PERMISSION_REQUIRED,
            accessibilityDetail = "Disabled",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.VPN_CONFLICT, conflict.dnsMethodStatus.state)
        assertEquals(ProtectionStatusState.VPN_CONFLICT, conflict.vpnConnectionStatus.state)

        val revoked = DnsProtectionRepository.buildDashboard(
            config = baseConfig,
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(phase = VpnRuntimePhase.REVOKED, message = "Revoked"),
            vpnConflict = VpnConflictCheckResult(false, true, "No conflict"),
            accessibilityState = ProtectionStatusState.PERMISSION_REQUIRED,
            accessibilityDetail = "Disabled",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.PERMISSION_REQUIRED, revoked.dnsMethodStatus.state)

        val error = DnsProtectionRepository.buildDashboard(
            config = baseConfig,
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(phase = VpnRuntimePhase.ERROR, lastError = "TUN failed"),
            vpnConflict = VpnConflictCheckResult(false, true, "No conflict"),
            accessibilityState = ProtectionStatusState.PERMISSION_REQUIRED,
            accessibilityDetail = "Disabled",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.ERROR, error.dnsMethodStatus.state)

        val running = DnsProtectionRepository.buildDashboard(
            config = baseConfig.copy(keywordShieldEnabled = true, keywordDisclosureAcceptedAtMs = 500L),
            rules = listOf(DnsRuleRecord("1", "example.com", DnsRuleType.BLOCK, "", true, 10L)),
            keywords = listOf(KeywordRuleRecord("k1", "poker", KeywordMatchMode.WHOLE_WORD, true, 10L)),
            vpnRuntime = VpnRuntimeStatus(phase = VpnRuntimePhase.RUNNING, queriesProcessed = 12, queriesBlocked = 2),
            vpnConflict = VpnConflictCheckResult(false, true, "No conflict"),
            accessibilityState = ProtectionStatusState.ACTIVE,
            accessibilityDetail = "Connected",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.ACTIVE, running.dnsMethodStatus.state)
        assertEquals(ProtectionStatusState.ACTIVE, running.vpnConnectionStatus.state)
        assertEquals(ProtectionStatusState.ACTIVE, running.keywordShieldStatus.state)
        assertEquals(ProtectionStatusState.ACTIVE, running.builtInCategoriesStatus.state)
        assertEquals(ProtectionStatusState.ACTIVE, running.customRulesStatus.state)

        val keywordNeedsRules = DnsProtectionRepository.buildDashboard(
            config = baseConfig.copy(keywordShieldEnabled = true, keywordDisclosureAcceptedAtMs = 500L),
            rules = emptyList(),
            keywords = emptyList(),
            vpnRuntime = VpnRuntimeStatus(),
            vpnConflict = VpnConflictCheckResult(false, false, "Unknown"),
            accessibilityState = ProtectionStatusState.ACTIVE,
            accessibilityDetail = "Connected",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.NEEDS_ATTENTION, keywordNeedsRules.keywordShieldStatus.state)
        assertEquals(ProtectionStatusState.UNABLE_TO_VERIFY, keywordNeedsRules.vpnConnectionStatus.state)

        val keywordNoDisclosure = DnsProtectionRepository.buildDashboard(
            config = baseConfig.copy(keywordShieldEnabled = true, keywordDisclosureAcceptedAtMs = 0L),
            rules = emptyList(),
            keywords = listOf(KeywordRuleRecord("k1", "poker", KeywordMatchMode.WHOLE_WORD, true, 10L)),
            vpnRuntime = VpnRuntimeStatus(),
            vpnConflict = VpnConflictCheckResult(false, true, "No conflict"),
            accessibilityState = ProtectionStatusState.ACTIVE,
            accessibilityDetail = "Connected",
            isPrivateDnsSupported = true,
            isVpnSupported = true
        )
        assertEquals(ProtectionStatusState.PERMISSION_REQUIRED, keywordNoDisclosure.keywordShieldStatus.state)
    }

    // -------------------------------------------------------------------------
    // 6. Repository Persistence & Restart Reload (In-Memory Fake Store)
    // -------------------------------------------------------------------------

    @Test
    fun repository_persistsConfigRulesKeywordsAcrossRecreations() = runBlocking {
        val fakeStore = FakeDnsProtectionLocalStore()
        var now = 10_000L

        val repo1 = DnsProtectionRepository(
            localStore = fakeStore,
            vpnConflictProvider = { VpnConflictCheckResult(false, true, "No conflict") },
            accessibilityProbeProvider = { ProtectionStatusState.ACTIVE to "Connected" },
            vpnRuntimeFlow = MutableStateFlow(VpnRuntimeStatus()),
            isPrivateDnsSupported = true,
            isVpnSupported = true,
            clockMs = { now }
        )

        // Default is Cloudflare Family on Android Private DNS
        val initial = repo1.observeDashboard().first()
        assertEquals(DnsProtectionMethod.ANDROID_PRIVATE_DNS, initial.config.method)
        assertEquals(VerifiedDnsProviders.CLOUDFLARE_FAMILY_HOSTNAME, initial.config.activeProviderHostname)
        assertEquals(ProtectionStatusState.USER_CONFIGURED, initial.dnsMethodStatus.state)

        // Confirm Private DNS
        repo1.confirmPrivateDnsSetup(true)
        assertEquals(ProtectionStatusState.USER_CONFIRMED, repo1.observeDashboard().first().dnsMethodStatus.state)

        // Invalid custom DNS hostname is rejected
        assertTrue(repo1.saveCustomDnsProvider("Bad", "https://1.1.1.3/dns").isFailure)

        // Valid custom DNS hostname saves locally
        now = 20_000L
        assertTrue(repo1.saveCustomDnsProvider("Quad9 Family", "dns.quad9.net").isSuccess)

        // Add custom block/allow rule and keyword rule
        assertTrue(repo1.addCustomDnsRule("https://www.Tracker.Example/", DnsRuleType.BLOCK, "test").isSuccess)
        assertTrue(repo1.addKeywordRule("  Roulette  ", KeywordMatchMode.WHOLE_WORD).isSuccess)
        repo1.setKeywordShieldEnabled(enabled = true, disclosureAccepted = true)
        repo1.recordVpnConsentAccepted()

        // Simulate app restart with a brand-new repository instance backed by same store
        val repo2 = DnsProtectionRepository(
            localStore = fakeStore,
            vpnConflictProvider = { VpnConflictCheckResult(false, true, "No conflict") },
            accessibilityProbeProvider = { ProtectionStatusState.ACTIVE to "Connected" },
            vpnRuntimeFlow = MutableStateFlow(VpnRuntimeStatus()),
            isPrivateDnsSupported = true,
            isVpnSupported = true,
            clockMs = { now }
        )
        val reloaded = repo2.observeDashboard().first()
        assertEquals(DnsProtectionMethod.CUSTOM_DNS_PROVIDER, reloaded.config.method)
        assertEquals("dns.quad9.net", reloaded.config.activeProviderHostname)
        assertEquals("Quad9 Family", reloaded.config.activeProviderName)
        assertEquals(1, reloaded.customRules.size)
        assertEquals("tracker.example", reloaded.customRules.first().domain)
        assertEquals(1, reloaded.keywordRules.size)
        assertEquals("roulette", reloaded.keywordRules.first().keyword)
        assertTrue(reloaded.config.vpnConsentAcceptedAtMs > 0L)
        assertTrue(KeywordShieldRuntimeCache.enabled)
        assertEquals(1, KeywordShieldRuntimeCache.rules.size)
    }

    private class FakeDnsProtectionLocalStore : DnsProtectionLocalStore {
        private val configFlow = MutableStateFlow<DnsProtectionConfigEntity?>(null)
        private val rulesFlow = MutableStateFlow<List<DnsCustomRuleEntity>>(emptyList())
        private val keywordsFlow = MutableStateFlow<List<KeywordRuleEntity>>(emptyList())

        override fun dnsProtectionConfigDao(): DnsProtectionConfigDao = object : DnsProtectionConfigDao {
            override fun observeConfig(id: String): Flow<DnsProtectionConfigEntity?> = configFlow
            override suspend fun getConfig(id: String): DnsProtectionConfigEntity? = configFlow.value
            override suspend fun upsert(entity: DnsProtectionConfigEntity) {
                configFlow.value = entity
            }
            override suspend fun deleteAll() {
                configFlow.value = null
            }
        }

        override fun dnsCustomRuleDao(): DnsCustomRuleDao = object : DnsCustomRuleDao {
            override fun observeAll(): Flow<List<DnsCustomRuleEntity>> =
                rulesFlow.map { it.sortedByDescending { r -> r.createdAtMs } }
            override suspend fun getAll(): List<DnsCustomRuleEntity> = rulesFlow.value
            override suspend fun upsert(entity: DnsCustomRuleEntity) {
                rulesFlow.value = rulesFlow.value.filterNot {
                    it.id == entity.id || (it.domain == entity.domain && it.ruleType == entity.ruleType)
                } + entity
            }
            override suspend fun upsertAll(entities: List<DnsCustomRuleEntity>) {
                entities.forEach { upsert(it) }
            }
            override suspend fun setEnabled(id: String, enabled: Boolean) {
                rulesFlow.value = rulesFlow.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            }
            override suspend fun deleteById(id: String) {
                rulesFlow.value = rulesFlow.value.filterNot { it.id == id }
            }
            override suspend fun deleteAll() {
                rulesFlow.value = emptyList()
            }
        }

        override fun keywordRuleDao(): KeywordRuleDao = object : KeywordRuleDao {
            override fun observeAll(): Flow<List<KeywordRuleEntity>> =
                keywordsFlow.map { it.sortedByDescending { k -> k.createdAtMs } }
            override suspend fun getAll(): List<KeywordRuleEntity> = keywordsFlow.value
            override suspend fun upsert(entity: KeywordRuleEntity) {
                keywordsFlow.value = keywordsFlow.value.filterNot {
                    it.id == entity.id || it.keyword == entity.keyword
                } + entity
            }
            override suspend fun upsertAll(entities: List<KeywordRuleEntity>) {
                entities.forEach { upsert(it) }
            }
            override suspend fun setEnabled(id: String, enabled: Boolean) {
                keywordsFlow.value = keywordsFlow.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
            }
            override suspend fun deleteById(id: String) {
                keywordsFlow.value = keywordsFlow.value.filterNot { it.id == id }
            }
            override suspend fun deleteAll() {
                keywordsFlow.value = emptyList()
            }
        }
    }
}
