package com.example.data.accountability

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccountabilityApprovalRequest
import com.example.data.model.AccountabilityPartnerLink
import com.example.data.model.AccountabilityRequestStatus
import com.example.data.model.PartnerLinkStatus
import com.example.data.model.PendingPartnerInvite
import com.example.data.model.ProtectedFeature
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Authenticated Firestore gateway for Friend Mode Accountability Partner links and requests.
 * Zero browsing activity, URLs, keywords, or Telegram content is ever transmitted here.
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

class FirestoreAccountabilityGateway(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : AccountabilityRemoteGateway {

    private val linksCol get() = firestore.collection(COLLECTION_LINKS)
    private val requestsCol get() = firestore.collection(COLLECTION_REQUESTS)

    override val currentUid: String?
        get() = auth.currentUser?.uid?.takeIf { it.isNotBlank() }

    private fun requireUid(): String =
        currentUid ?: throw IllegalStateException("Sign in with Google to use Friend Mode.")

    override fun observeOwnerLinks(uid: String): Flow<List<AccountabilityPartnerLink>> {
        if (uid.isBlank() || currentUid != uid) return flowOf(emptyList())
        return linksCol
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toPartnerLink() }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.expiresAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, COLLECTION_LINKS)
                emit(emptyList())
            }
    }

    override fun observePartnerLinks(uid: String): Flow<List<AccountabilityPartnerLink>> {
        if (uid.isBlank() || currentUid != uid) return flowOf(emptyList())
        return linksCol
            .whereEqualTo("partnerUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toPartnerLink() }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.expiresAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, COLLECTION_LINKS)
                emit(emptyList())
            }
    }

    override fun observeOutgoingRequests(uid: String): Flow<List<AccountabilityApprovalRequest>> {
        if (uid.isBlank() || currentUid != uid) return flowOf(emptyList())
        return requestsCol
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toApprovalRequest() }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: it.expiresAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, COLLECTION_REQUESTS)
                emit(emptyList())
            }
    }

    override fun observeIncomingRequests(uid: String): Flow<List<AccountabilityApprovalRequest>> {
        if (uid.isBlank() || currentUid != uid) return flowOf(emptyList())
        return requestsCol
            .whereEqualTo("partnerUid", uid)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toApprovalRequest() }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: it.expiresAtMs }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                handleFirestoreError(err, OperationType.LIST, COLLECTION_REQUESTS)
                emit(emptyList())
            }
    }

    override suspend fun createInvite(
        ownerDisplayName: String,
        ttlHours: Int
    ): Result<PendingPartnerInvite> {
        val path = COLLECTION_LINKS
        return try {
            val uid = requireUid()
            val linkId = "lnk_${UUID.randomUUID().toString().replace("-", "").take(24)}"
            val formattedCode = InviteCodeCodec.generateFormattedCode()
            val codeHash = InviteCodeCodec.sha256Hex(formattedCode)
            val safeTtlHours = ttlHours.coerceIn(1, 168)
            val expiresAtMs = clockMs() + safeTtlHours * 3_600_000L
            val safeName = ownerDisplayName.trim().ifBlank { "WILLGUARD Member" }.take(80)

            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "ownerDisplayName" to safeName,
                "partnerUid" to "",
                "partnerDisplayName" to "",
                "inviteCodeHash" to codeHash,
                "status" to PartnerLinkStatus.INVITED.name,
                "expiresAtMs" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            linksCol.document(linkId).set(payload).await()
            Result.success(
                PendingPartnerInvite(
                    linkId = linkId,
                    rawInviteCode = formattedCode,
                    shareString = InviteCodeCodec.formatShareString(linkId, formattedCode),
                    expiresAtMs = expiresAtMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun acceptInvite(
        shareToken: String,
        partnerDisplayName: String
    ): Result<String> {
        val parsed = InviteCodeCodec.parseShareString(shareToken)
            ?: return Result.failure(
                IllegalArgumentException("Enter the full invitation token (EMBER:linkId:XXXX-XXXX-XXXX).")
            )
        val path = "$COLLECTION_LINKS/${parsed.linkId}"
        return try {
            val uid = requireUid()
            val safeName = partnerDisplayName.trim().ifBlank { "Trusted Partner" }.take(80)
            linksCol.document(parsed.linkId).update(
                mapOf(
                    "partnerUid" to uid,
                    "partnerDisplayName" to safeName,
                    "status" to PartnerLinkStatus.ACTIVE.name,
                    "acceptedCodeHash" to parsed.codeHash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(parsed.linkId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(
                if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    IllegalStateException("Invitation could not be accepted. Check the token, make sure it hasn't expired, and ensure you aren't accepting your own invite.")
                } else {
                    e
                }
            )
        }
    }

    override suspend fun revokeLink(linkId: String): Result<Unit> {
        val path = "$COLLECTION_LINKS/$linkId"
        return try {
            requireUid()
            linksCol.document(linkId).update(
                mapOf(
                    "status" to PartnerLinkStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun createApprovalRequest(
        link: AccountabilityPartnerLink,
        ownerDisplayName: String,
        feature: ProtectedFeature,
        reason: String,
        ttlHours: Int
    ): Result<String> {
        val path = COLLECTION_REQUESTS
        return try {
            val uid = requireUid()
            if (link.id.isBlank() || link.statusEnum != PartnerLinkStatus.ACTIVE || link.partnerUid.isBlank()) {
                return Result.failure(IllegalStateException("No active accountability partner is connected."))
            }
            val requestId = "req_${UUID.randomUUID().toString().replace("-", "").take(24)}"
            val safeTtlHours = ttlHours.coerceIn(1, 168)
            val expiresAtMs = clockMs() + safeTtlHours * 3_600_000L
            val safeOwnerName = ownerDisplayName.trim().ifBlank { "WILLGUARD Member" }.take(80)
            val safeReason = reason.trim().take(200)

            val payload = hashMapOf<String, Any>(
                "linkId" to link.id,
                "ownerUid" to uid,
                "ownerDisplayName" to safeOwnerName,
                "partnerUid" to link.partnerUid,
                "featureKey" to feature.name,
                "featureLabel" to feature.title.take(80),
                "reason" to safeReason,
                "status" to AccountabilityRequestStatus.PENDING.name,
                "expiresAtMs" to expiresAtMs,
                "decidedByUid" to "",
                "decidedAtMs" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            requestsCol.document(requestId).set(payload).await()
            Result.success(requestId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun decideRequest(requestId: String, approve: Boolean): Result<Unit> {
        val path = "$COLLECTION_REQUESTS/$requestId"
        return try {
            val uid = requireUid()
            requestsCol.document(requestId).update(
                mapOf(
                    "status" to if (approve) AccountabilityRequestStatus.APPROVED.name else AccountabilityRequestStatus.REJECTED.name,
                    "decidedByUid" to uid,
                    "decidedAtMs" to clockMs(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun cancelRequest(requestId: String): Result<Unit> =
        updateOwnerStatus(requestId, AccountabilityRequestStatus.CANCELLED)

    override suspend fun markRequestExpired(requestId: String): Result<Unit> =
        updateOwnerStatus(requestId, AccountabilityRequestStatus.EXPIRED)

    override suspend fun consumeApprovedRequest(requestId: String): Result<Unit> =
        updateOwnerStatus(requestId, AccountabilityRequestStatus.CONSUMED)

    private suspend fun updateOwnerStatus(
        requestId: String,
        newStatus: AccountabilityRequestStatus
    ): Result<Unit> {
        val path = "$COLLECTION_REQUESTS/$requestId"
        return try {
            requireUid()
            requestsCol.document(requestId).update(
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toPartnerLink(): AccountabilityPartnerLink? {
        return runCatching {
            toObject(AccountabilityPartnerLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull()
    }

    private fun DocumentSnapshot.toApprovalRequest(): AccountabilityApprovalRequest? {
        return runCatching {
            toObject(AccountabilityApprovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull()
    }

    companion object {
        const val COLLECTION_LINKS = "accountability_links"
        const val COLLECTION_REQUESTS = "accountability_requests"
    }
}
