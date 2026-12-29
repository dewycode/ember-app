package com.example.data.accountability

import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityPartnerLink
import com.example.data.model.PendingPartnerInvite
import com.example.data.model.ProtectedFeature
import kotlinx.coroutines.flow.Flow

/**
 * Pure-Kotlin interface for optional partner-sync backends used by Friend Mode.
 *
 * In the local-first build, no cloud backend or account system is configured, so
 * [AccountabilityRepository] runs with `remoteGateway = null` and keeps Myself Mode
 * and 24-hour Time Delay Mode 100% functional on device.
 */
interface AccountabilityRemoteGateway {
    val currentUid: String?
    fun observeOwnerLinks(uid: String): Flow<List<AccountabilityPartnerLink>>
    fun observePartnerLinks(uid: String): Flow<List<AccountabilityPartnerLink>>
    fun observeOutgoingRequests(uid: String): Flow<List<AccountabilityApprovalRequest>>
    fun observeIncomingRequests(uid: String): Flow<List<AccountabilityApprovalRequest>>

    suspend fun createInvite(ownerDisplayName: String, ttlHours: Int = 48): Result<PendingPartnerInvite>
    suspend fun acceptInvite(shareToken: String, partnerDisplayName: String): Result<String>
    suspend fun revokeLink(linkId: String): Result<Unit>
    suspend fun createApprovalRequest(
        link: AccountabilityPartnerLink,
        ownerDisplayName: String,
        feature: ProtectedFeature,
        reason: String,
        ttlHours: Int = 24
    ): Result<String>
    suspend fun decideRequest(requestId: String, approve: Boolean): Result<Unit>
    suspend fun cancelRequest(requestId: String): Result<Unit>
    suspend fun markRequestExpired(requestId: String): Result<Unit>
    suspend fun consumeApprovedRequest(requestId: String): Result<Unit>
}
