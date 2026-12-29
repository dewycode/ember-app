package com.example

import com.example.data.accountability.AccountabilityRemoteGateway
import com.example.data.accountability.AccountabilityRepository
import com.example.data.accountability.InviteCodeCodec
import com.example.data.accountability.TelegramSearchRuntimeCache
import com.example.data.local.AccountabilityConfigDao
import com.example.data.local.AccountabilityConfigEntity
import com.example.data.local.AccountabilityLocalStore
import com.example.data.local.TimeDelayRequestDao
import com.example.data.local.TimeDelayRequestEntity
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityConfig
import com.example.data.model.AccountabilityMode
import com.example.data.model.AccountabilityPartnerLink
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.ChallengeAttemptOutcome
import com.example.data.model.MyselfChallengeEngine
import com.example.data.model.PartnerLinkStatus
import com.example.data.model.PendingPartnerInvite
import com.example.data.model.ProtectedFeature
import com.example.data.model.ProtectionStatusState
import com.example.data.model.TimeDelayCalculator
import com.example.data.telegram.DetectionConfidence
import com.example.data.telegram.TelegramSearchDetector
import com.example.data.telegram.TelegramUiSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountabilityAndTelegramUnitTest {

    // -------------------------------------------------------------------------
    // 1. InviteCodeCodec (Friend Mode invitation security)
    // -------------------------------------------------------------------------

    @Test
    fun inviteCodeCodec_generatesHashesAndParsesShareTokens() {
        val code1 = InviteCodeCodec.generateFormattedCode()
        val code2 = InviteCodeCodec.generateFormattedCode()
        assertNotEquals(code1, code2)
        assertTrue(code1.matches(Regex("^[A-Z0-9]{4}-[A-Z0-9]{4}-[A-Z0-9]{4}$")))

        val hash1 = InviteCodeCodec.sha256Hex(code1)
        val hashNoDash = InviteCodeCodec.sha256Hex(code1.replace("-", "").lowercase())
        assertEquals(64, hash1.length)
        assertEquals(hash1, hashNoDash)

        val token = InviteCodeCodec.formatShareString("lnk_abc123456789", code1)
        val parsed = InviteCodeCodec.parseShareString(token)
        assertNotNull(parsed)
        assertEquals("lnk_abc123456789", parsed!!.linkId)
        assertEquals(hash1, parsed.codeHash)

        assertNull(InviteCodeCodec.parseShareString("bad-token"))
        assertNull(InviteCodeCodec.parseShareString("EMBER:bad:1234"))
    }

    // -------------------------------------------------------------------------
    // 2. MyselfChallengeEngine
    // -------------------------------------------------------------------------

    @Test
    fun myselfChallenge_validatesCaseSpaceInsensitiveAttemptsAndExpiry() {
        val state = MyselfChallengeEngine.generate(
            length = 12,
            timeLimitSeconds = 60,
            maxAttempts = 2,
            nowMs = 1_000L
        )
        // Unambiguous alphabet excludes 0, O, 1, I, l
        val compact = MyselfChallengeEngine.normalizeForComparison(state.challengeText)
        assertEquals(12, compact.length)
        assertFalse(compact.any { it in setOf('0', 'O', '1', 'I') })
        assertFalse(state.challengeText.contains('l'))

        // Wrong attempt consumes 1 try
        val wrong1 = MyselfChallengeEngine.checkAttempt(state, "ZZZZZZZZZZZZ", nowMs = 5_000L)
        assertEquals(ChallengeAttemptOutcome.WRONG_TEXT, wrong1.outcome)
        assertEquals(1, wrong1.updatedState.attemptsRemaining)

        // Matching attempt (lowercase, no spaces) succeeds
        val pass = MyselfChallengeEngine.checkAttempt(
            wrong1.updatedState,
            compact.lowercase(),
            nowMs = 6_000L
        )
        assertEquals(ChallengeAttemptOutcome.PASSED, pass.outcome)

        // Two wrong attempts exhaust limit
        val wrong2 = MyselfChallengeEngine.checkAttempt(wrong1.updatedState, "YYYYYYYYYYYY", nowMs = 7_000L)
        assertEquals(ChallengeAttemptOutcome.NO_ATTEMPTS_LEFT, wrong2.outcome)
        assertEquals(0, wrong2.updatedState.attemptsRemaining)

        // Expired attempt rejected even with right text
        val expired = MyselfChallengeEngine.checkAttempt(state, state.challengeText, nowMs = 62_000L)
        assertEquals(ChallengeAttemptOutcome.EXPIRED, expired.outcome)
    }

    // -------------------------------------------------------------------------
    // 3. TimeDelayCalculator & Persistence Across Restart
    // -------------------------------------------------------------------------

    @Test
    fun timeDelay_persistsAcrossRestartHandlesClockRollbackAndCancellation() = runBlocking {
        val store = FakeAccountabilityLocalStore()
        var now = 1_000_000L

        val repo1 = AccountabilityRepository(
            localStore = store,
            remoteGateway = null,
            accessibilityProbeProvider = { ProtectionStatusState.PERMISSION_REQUIRED to "Off" },
            clockMs = { now }
        )

        repo1.updateMode(AccountabilityMode.TIME_DELAY)
        val req = repo1.createTimeDelayRequest(ProtectedFeature.TELEGRAM_SEARCH_BLOCK, "Need a break")
        assertEquals(AccountabilityRequestStatus.PENDING, req.status)
        assertEquals(now + 24L * TimeDelayCalculator.HOUR_MS, req.unlockAtMs)

        // Cannot confirm early
        assertTrue(repo1.confirmTimeDelayRequestIfReady(req.id).isFailure)

        // Simulate clock rollback (backwards by 2 hours) -> flagged and NOT ready
        val rollbackEval = TimeDelayCalculator.evaluate(req, now - 2 * TimeDelayCalculator.HOUR_MS)
        assertTrue(rollbackEval.clockRollbackDetected)
        assertFalse(rollbackEval.isReadyToConfirm)

        // Simulate process death / device reboot after 12 hours
        now += 12L * TimeDelayCalculator.HOUR_MS
        val repo2 = AccountabilityRepository(
            localStore = store,
            remoteGateway = null,
            accessibilityProbeProvider = { ProtectionStatusState.ACTIVE to "Connected" },
            clockMs = { now }
        )
        val midDash = repo2.observeDashboard().first()
        val midEval = TimeDelayCalculator.evaluate(midDash.timeDelayRequests.first(), now)
        assertEquals(AccountabilityRequestStatus.PENDING, midEval.status)
        assertFalse(midEval.isReadyToConfirm)
        assertTrue(midEval.formattedRemaining.contains("12h"))

        // Advance past 24 hours -> ready to confirm and mark CONSUMED (one-time)
        now += 12L * TimeDelayCalculator.HOUR_MS + 1_000L
        assertTrue(repo2.findReadyTimeDelayRequests().any { it.id == req.id })
        val confirmed = repo2.confirmTimeDelayRequestIfReady(req.id)
        assertTrue(confirmed.isSuccess)
        assertEquals(AccountabilityRequestStatus.CONSUMED, confirmed.getOrNull()?.status)
        // Re-confirming consumed request fails
        assertTrue(repo2.confirmTimeDelayRequestIfReady(req.id).isFailure)

        // Cancellation test
        val req2 = repo2.createTimeDelayRequest(ProtectedFeature.ACCOUNTABILITY_SETTINGS, "Cancel me", isEmergencyRecovery = true)
        repo2.cancelTimeDelayRequest(req2.id)
        val cancelled = repo2.observeDashboard().first().timeDelayRequests.first { it.id == req2.id }
        assertEquals(AccountabilityRequestStatus.CANCELLED, cancelled.status)
    }

    // -------------------------------------------------------------------------
    // 4. Guest Mode & Friend Mode Flows
    // -------------------------------------------------------------------------

    @Test
    fun guestMode_supportsMyselfAndTimeDelayWithoutSignInAndBlocksFriendMutations() = runBlocking {
        val store = FakeAccountabilityLocalStore()
        val repo = AccountabilityRepository(
            localStore = store,
            remoteGateway = null,
            accessibilityProbeProvider = { ProtectionStatusState.ACTIVE to "Connected" }
        )
        val dash = repo.observeDashboard().first()
        assertFalse(dash.isSignedIn)

        repo.updateMode(AccountabilityMode.MYSELF)
        assertEquals(AccountabilityMode.MYSELF, repo.observeDashboard().first().config.mode)
        assertTrue(repo.createPartnerInvite("Guest").isFailure)
        assertTrue(repo.acceptPartnerInvite("EMBER:lnk_12345678:ABCD-EFGH-JKLM", "Guest").isFailure)
    }

    @Test
    fun friendMode_approveRejectCancelExpireConsumeFlow() = runBlocking {
        val store = FakeAccountabilityLocalStore()
        val fakeGw = FakeRemoteGateway("alice_uid")
        val repo = AccountabilityRepository(
            localStore = store,
            remoteGateway = fakeGw,
            accessibilityProbeProvider = { ProtectionStatusState.ACTIVE to "Connected" }
        )

        val invite = repo.createPartnerInvite("Alice").getOrThrow()
        assertTrue(invite.shareString.startsWith("EMBER:${invite.linkId}:"))

        // Partner connects
        assertTrue(repo.acceptPartnerInvite(invite.shareString, "Bob").isSuccess)
        val link = fakeGw.ownerLinks.value.first()
        assertEquals(PartnerLinkStatus.ACTIVE, link.statusEnum)

        // Request -> Approve -> Consume
        val reqId = repo.createFriendApprovalRequest(link, "Alice", ProtectedFeature.DNS_PROTECTION, "Check").getOrThrow()
        assertTrue(repo.decidePartnerRequest(reqId, approve = true).isSuccess)
        assertEquals(AccountabilityRequestStatus.APPROVED, fakeGw.outgoing.value.first { it.id == reqId }.statusEnum)
        assertTrue(repo.consumeApprovedFriendRequest(reqId).isSuccess)
        assertEquals(AccountabilityRequestStatus.CONSUMED, fakeGw.outgoing.value.first { it.id == reqId }.statusEnum)

        // Request -> Reject
        val req2 = repo.createFriendApprovalRequest(link, "Alice", ProtectedFeature.PROTECT_MODE, "").getOrThrow()
        assertTrue(repo.decidePartnerRequest(req2, approve = false).isSuccess)
        assertEquals(AccountabilityRequestStatus.REJECTED, fakeGw.outgoing.value.first { it.id == req2 }.statusEnum)

        // Request -> Cancel
        val req3 = repo.createFriendApprovalRequest(link, "Alice", ProtectedFeature.TELEGRAM_SEARCH_BLOCK, "").getOrThrow()
        assertTrue(repo.cancelFriendRequest(req3).isSuccess)
        assertEquals(AccountabilityRequestStatus.CANCELLED, fakeGw.outgoing.value.first { it.id == req3 }.statusEnum)

        // Request -> Expire
        val req4 = repo.createFriendApprovalRequest(link, "Alice", ProtectedFeature.COMMITMENT_PROTECTION, "").getOrThrow()
        assertTrue(repo.markFriendRequestExpired(req4).isSuccess)
        assertEquals(AccountabilityRequestStatus.EXPIRED, fakeGw.outgoing.value.first { it.id == req4 }.statusEnum)
    }

    // -------------------------------------------------------------------------
    // 5. Telegram Search Blocking & False-Positive Protection
    // -------------------------------------------------------------------------

    @Test
    fun telegramSearchDetector_detectsSearchSignalsAcrossLanguagesAndVersions() {
        // Explicit search view ID
        val byViewId = TelegramSearchDetector.evaluate(
            TelegramUiSnapshot(
                packageName = "org.telegram.messenger",
                focusedInputViewId = "org.telegram.messenger:id/search_field",
                isFocusedInputEditable = true
            )
        )
        assertTrue(byViewId.isSearchDetected)
        assertEquals(DetectionConfidence.HIGH, byViewId.confidence)

        // Corroborating multi-language search hint + clear/back button (resilient to renamed IDs)
        val byMultiLang = TelegramSearchDetector.evaluate(
            TelegramUiSnapshot(
                packageName = "org.telegram.messenger.beta",
                focusedInputViewId = "renamed_input_99",
                focusedInputHintOrDescription = "Поиск",
                isFocusedInputEditable = true,
                hasSearchBackOrClearButton = true
            )
        )
        assertTrue(byMultiLang.isSearchDetected)
        assertEquals(DetectionConfidence.HIGH, byMultiLang.confidence)

        // Search overlay class on Telegram X
        val byClass = TelegramSearchDetector.evaluate(
            TelegramUiSnapshot(
                packageName = "org.thunderdog.challegram",
                windowClassName = "org.thunderdog.challegram.ui.DialogsSearchOverlay"
            )
        )
        assertTrue(byClass.isSearchDetected)
    }

    @Test
    fun telegramSearchDetector_avoidsFalsePositivesOnNormalNavigationAndChats() {
        // Package name alone must NEVER block Telegram
        assertFalse(
            TelegramSearchDetector.evaluate(
                TelegramUiSnapshot(packageName = "org.telegram.messenger")
            ).isSearchDetected
        )

        // Normal chat composer focused acts as hard veto
        assertFalse(
            TelegramSearchDetector.evaluate(
                TelegramUiSnapshot(
                    packageName = "org.telegram.messenger",
                    windowClassName = "org.telegram.ui.ChatActivity",
                    focusedInputHintOrDescription = "Message",
                    isFocusedInputEditable = true,
                    isChatComposerFocused = true,
                    hasSearchViewIdInToolbar = true
                )
            ).isSearchDetected
        )

        // Call / Profile screens vetoed
        assertFalse(
            TelegramSearchDetector.evaluate(
                TelegramUiSnapshot(
                    packageName = "org.telegram.messenger",
                    windowClassName = "org.telegram.ui.VoIPActivity"
                )
            ).isSearchDetected
        )
        assertFalse(
            TelegramSearchDetector.evaluate(
                TelegramUiSnapshot(
                    packageName = "org.telegram.messenger",
                    windowClassName = "org.telegram.ui.ProfileActivity"
                )
            ).isSearchDetected
        )

        // Single ambiguous text hint without corroborating signal does NOT trigger block
        val singleSignal = TelegramSearchDetector.evaluate(
            TelegramUiSnapshot(
                packageName = "org.telegram.messenger",
                focusedInputHintOrDescription = "Search",
                isFocusedInputEditable = true,
                hasSearchBackOrClearButton = false
            )
        )
        assertFalse(singleSignal.isSearchDetected)
        assertEquals(DetectionConfidence.LOW, singleSignal.confidence)

        // Non-Telegram app ignored
        assertFalse(
            TelegramSearchDetector.evaluate(
                TelegramUiSnapshot(
                    packageName = "com.android.chrome",
                    focusedInputViewId = "search_field",
                    isFocusedInputEditable = true
                )
            ).isSearchDetected
        )
    }

    @Test
    fun telegramStatusAndAccessibilityRevocation_areHonest() = runBlocking {
        val disabledCfg = AccountabilityConfig(blockTelegramSearch = false)
        assertEquals(
            ProtectionStatusState.DISABLED,
            AccountabilityRepository.evaluateTelegramBlockStatus(disabledCfg, ProtectionStatusState.ACTIVE).first
        )

        val noDisclosure = AccountabilityConfig(blockTelegramSearch = true, telegramDisclosureAcceptedAtMs = 0L)
        assertEquals(
            ProtectionStatusState.PERMISSION_REQUIRED,
            AccountabilityRepository.evaluateTelegramBlockStatus(noDisclosure, ProtectionStatusState.ACTIVE).first
        )

        val a11yRevoked = AccountabilityConfig(blockTelegramSearch = true, telegramDisclosureAcceptedAtMs = 100L)
        assertEquals(
            ProtectionStatusState.PERMISSION_REQUIRED,
            AccountabilityRepository.evaluateTelegramBlockStatus(a11yRevoked, ProtectionStatusState.PERMISSION_REQUIRED).first
        )

        // When enabled + disclosure accepted + Accessibility active, reports USER_CONFIGURED (honest best-effort, never fake guarantee)
        assertEquals(
            ProtectionStatusState.USER_CONFIGURED,
            AccountabilityRepository.evaluateTelegramBlockStatus(a11yRevoked, ProtectionStatusState.ACTIVE).first
        )

        // Cooldown prevents repeated blocking loops
        TelegramSearchRuntimeCache.markBlocked("org.telegram.messenger", 10_000L)
        assertTrue(TelegramSearchRuntimeCache.shouldSuppressReblock(11_000L))
        assertFalse(TelegramSearchRuntimeCache.shouldSuppressReblock(13_000L))
    }

    // -------------------------------------------------------------------------
    // Fakes
    // -------------------------------------------------------------------------

    private class FakeAccountabilityLocalStore : AccountabilityLocalStore {
        private val configFlow = MutableStateFlow<AccountabilityConfigEntity?>(null)
        private val requestsFlow = MutableStateFlow<List<TimeDelayRequestEntity>>(emptyList())

        override fun accountabilityConfigDao(): AccountabilityConfigDao = object : AccountabilityConfigDao {
            override fun observeConfig(id: String): Flow<AccountabilityConfigEntity?> = configFlow
            override suspend fun getConfig(id: String): AccountabilityConfigEntity? = configFlow.value
            override suspend fun upsert(entity: AccountabilityConfigEntity) {
                configFlow.value = entity
            }
            override suspend fun deleteAll() {
                configFlow.value = null
            }
        }

        override fun timeDelayRequestDao(): TimeDelayRequestDao = object : TimeDelayRequestDao {
            override fun observeAll(): Flow<List<TimeDelayRequestEntity>> =
                requestsFlow.map { it.sortedByDescending { r -> r.requestedAtMs } }
            override suspend fun getAll(): List<TimeDelayRequestEntity> = requestsFlow.value
            override suspend fun getById(id: String): TimeDelayRequestEntity? =
                requestsFlow.value.firstOrNull { it.id == id }
            override suspend fun upsert(entity: TimeDelayRequestEntity) {
                requestsFlow.value = requestsFlow.value.filterNot { it.id == entity.id } + entity
            }
            override suspend fun upsertAll(entities: List<TimeDelayRequestEntity>) {
                entities.forEach { upsert(it) }
            }
            override suspend fun updateStatus(id: String, status: String, resolvedAtMs: Long) {
                requestsFlow.value = requestsFlow.value.map {
                    if (it.id == id) it.copy(status = status, resolvedAtMs = resolvedAtMs) else it
                }
            }
            override suspend fun deleteAll() {
                requestsFlow.value = emptyList()
            }
        }
    }

    private class FakeRemoteGateway(override val currentUid: String) : AccountabilityRemoteGateway {
        val ownerLinks = MutableStateFlow<List<AccountabilityPartnerLink>>(emptyList())
        val outgoing = MutableStateFlow<List<AccountabilityApprovalRequest>>(emptyList())
        private var seq = 1

        override fun observeOwnerLinks(uid: String): Flow<List<AccountabilityPartnerLink>> = ownerLinks
        override fun observePartnerLinks(uid: String): Flow<List<AccountabilityPartnerLink>> = flowOf(emptyList())
        override fun observeOutgoingRequests(uid: String): Flow<List<AccountabilityApprovalRequest>> = outgoing
        override fun observeIncomingRequests(uid: String): Flow<List<AccountabilityApprovalRequest>> = flowOf(emptyList())

        override suspend fun createInvite(ownerDisplayName: String, ttlHours: Int): Result<PendingPartnerInvite> {
            val linkId = "lnk_test_${seq++}"
            val code = InviteCodeCodec.generateFormattedCode()
            val link = AccountabilityPartnerLink(
                id = linkId,
                ownerUid = currentUid,
                ownerDisplayName = ownerDisplayName,
                inviteCodeHash = InviteCodeCodec.sha256Hex(code),
                status = PartnerLinkStatus.INVITED.name,
                expiresAtMs = System.currentTimeMillis() + 3_600_000L
            )
            ownerLinks.value = listOf(link)
            return Result.success(
                PendingPartnerInvite(linkId, code, InviteCodeCodec.formatShareString(linkId, code), link.expiresAtMs)
            )
        }

        override suspend fun acceptInvite(shareToken: String, partnerDisplayName: String): Result<String> {
            val parsed = InviteCodeCodec.parseShareString(shareToken)
                ?: return Result.failure(IllegalArgumentException("Bad token"))
            ownerLinks.value = ownerLinks.value.map {
                if (it.id == parsed.linkId && it.inviteCodeHash == parsed.codeHash) {
                    it.copy(partnerUid = "bob_uid", partnerDisplayName = partnerDisplayName, status = PartnerLinkStatus.ACTIVE.name)
                } else it
            }
            return Result.success(parsed.linkId)
        }

        override suspend fun revokeLink(linkId: String): Result<Unit> {
            ownerLinks.value = ownerLinks.value.map {
                if (it.id == linkId) it.copy(status = PartnerLinkStatus.REVOKED.name) else it
            }
            return Result.success(Unit)
        }

        override suspend fun createApprovalRequest(
            link: AccountabilityPartnerLink,
            ownerDisplayName: String,
            feature: ProtectedFeature,
            reason: String,
            ttlHours: Int
        ): Result<String> {
            val id = "req_test_${seq++}"
            val req = AccountabilityApprovalRequest(
                id = id,
                linkId = link.id,
                ownerUid = currentUid,
                ownerDisplayName = ownerDisplayName,
                partnerUid = link.partnerUid,
                featureKey = feature.name,
                featureLabel = feature.title,
                reason = reason,
                status = AccountabilityRequestStatus.PENDING.name,
                expiresAtMs = System.currentTimeMillis() + 3_600_000L
            )
            outgoing.value = outgoing.value + req
            return Result.success(id)
        }

        override suspend fun decideRequest(requestId: String, approve: Boolean): Result<Unit> {
            outgoing.value = outgoing.value.map {
                if (it.id == requestId) it.copy(
                    status = if (approve) AccountabilityRequestStatus.APPROVED.name else AccountabilityRequestStatus.REJECTED.name,
                    decidedByUid = "bob_uid",
                    decidedAtMs = System.currentTimeMillis()
                ) else it
            }
            return Result.success(Unit)
        }

        override suspend fun cancelRequest(requestId: String): Result<Unit> =
            setStatus(requestId, AccountabilityRequestStatus.CANCELLED)

        override suspend fun markRequestExpired(requestId: String): Result<Unit> =
            setStatus(requestId, AccountabilityRequestStatus.EXPIRED)

        override suspend fun consumeApprovedRequest(requestId: String): Result<Unit> =
            setStatus(requestId, AccountabilityRequestStatus.CONSUMED)

        private fun setStatus(id: String, st: AccountabilityRequestStatus): Result<Unit> {
            outgoing.value = outgoing.value.map { if (it.id == id) it.copy(status = st.name) else it }
            return Result.success(Unit)
        }
    }
}
