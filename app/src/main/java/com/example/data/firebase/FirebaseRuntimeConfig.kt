package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.data.model.Challenge
import com.example.data.model.HabitDay
import com.example.data.model.JournalEntry
import com.example.data.model.StreakRun
import com.example.data.model.SupportSession
import com.example.data.model.UserProfile
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Runtime detection and safe lazy access for optional Firebase & Google Sign-In.
 * Never references generated Firebase string resources (such as default_web_client_id)
 * directly at compile time so the app compiles and runs in Guest Mode without
 * app/google-services.json.
 */
object FirebaseRuntimeConfig {
    private const val TAG = "FirebaseRuntimeConfig"
    private const val RES_WEB_CLIENT_ID = "default_web_client_id"
    private const val RES_FIRESTORE_DATABASE_ID = "firestore_database_id"

    fun getStringResourceOrNull(context: Context, name: String): String? {
        return try {
            val resId = context.resources.getIdentifier(name, "string", context.packageName)
            if (resId == 0) {
                null
            } else {
                context.getString(resId).trim().takeIf { it.isNotEmpty() }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to read optional string resource '$name': ${e.message}")
            null
        }
    }

    fun getWebClientIdOrNull(context: Context): String? =
        getStringResourceOrNull(context, RES_WEB_CLIENT_ID)

    fun getFirestoreDatabaseIdOrNull(context: Context): String? =
        getStringResourceOrNull(context, RES_FIRESTORE_DATABASE_ID)

    /**
     * Safely checks whether a FirebaseApp instance is already initialized or can be
     * initialized from Android resources without throwing or crashing.
     */
    fun isFirebaseConfigured(context: Context): Boolean {
        return try {
            val appContext = context.applicationContext ?: context
            if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                true
            } else {
                FirebaseApp.initializeApp(appContext) != null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase is not configured in this build: ${e.message}")
            false
        }
    }

    fun isGoogleSignInAvailable(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        return isFirebaseConfigured(appContext) && getWebClientIdOrNull(appContext) != null
    }

    fun getFirebaseAuthOrNull(context: Context): FirebaseAuth? {
        val appContext = context.applicationContext ?: context
        if (!isFirebaseConfigured(appContext)) return null
        return try {
            FirebaseAuth.getInstance()
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseAuth unavailable: ${e.message}")
            null
        }
    }

    fun getFirestoreOrNull(context: Context): FirebaseFirestore? {
        val appContext = context.applicationContext ?: context
        if (!isFirebaseConfigured(appContext)) return null
        return try {
            val databaseId = getFirestoreDatabaseIdOrNull(appContext)
            if (databaseId != null) {
                FirebaseFirestore.getInstance(databaseId)
            } else {
                FirebaseFirestore.getInstance()
            }
        } catch (e: Exception) {
            Log.w(TAG, "FirebaseFirestore unavailable: ${e.message}")
            null
        }
    }

    fun createCloudGatewayOrUnavailable(context: Context): EmberCloudGateway {
        val appContext = context.applicationContext ?: context
        val auth = getFirebaseAuthOrNull(appContext)
        val firestore = if (auth != null) getFirestoreOrNull(appContext) else null
        return if (auth != null && firestore != null) {
            FirestoreCloudGateway(firestore, auth)
        } else {
            UnavailableEmberCloudGateway
        }
    }
}

/**
 * Safe no-op [EmberCloudGateway] used when Firebase is absent or deferred in Guest Mode.
 * Reads return empty offline batches; cloud-only writes fail explicitly instead of
 * pretending to synchronize.
 */
object UnavailableEmberCloudGateway : EmberCloudGateway {
    private const val UNAVAILABLE_MSG =
        "Cloud sync is unavailable because Firebase is not configured in this build."

    override fun currentUserId(): String? = null

    private fun <T> emptyBatchFlow(): Flow<RemoteSnapshotBatch<T>> =
        flowOf(RemoteSnapshotBatch(items = emptyList(), hasPendingWrites = false, isFromCache = true))

    override fun observeProfile(uid: String): Flow<RemoteSnapshotBatch<UserProfile>> = emptyBatchFlow()
    override fun observeHabitDays(uid: String): Flow<RemoteSnapshotBatch<HabitDay>> = emptyBatchFlow()
    override fun observeStreakRuns(uid: String): Flow<RemoteSnapshotBatch<StreakRun>> = emptyBatchFlow()
    override fun observeJournalEntries(uid: String): Flow<RemoteSnapshotBatch<JournalEntry>> = emptyBatchFlow()
    override fun observeSupportSessions(uid: String): Flow<RemoteSnapshotBatch<SupportSession>> = emptyBatchFlow()
    override fun observeChallenges(uid: String): Flow<RemoteSnapshotBatch<Challenge>> = emptyBatchFlow()

    override suspend fun fetchCloudSnapshot(uid: String, fromServer: Boolean): CloudAccountSnapshot =
        CloudAccountSnapshot()

    override suspend fun ensureProfileCleanAndCheckLegacyPin(uid: String, defaultDisplayName: String): Boolean =
        false

    override suspend fun upsertProfile(uid: String, profile: UserProfile, createdAtMs: Long) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun upsertHabitDay(uid: String, day: HabitDay, createdAtMs: Long) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun upsertStreakRun(uid: String, run: StreakRun, createdAtMs: Long) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun upsertJournalEntry(uid: String, entry: JournalEntry, createdAtMs: Long) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun deleteJournalEntry(uid: String, entryId: String) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun upsertSupportSession(uid: String, session: SupportSession, createdAtMs: Long) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun upsertChallenge(uid: String, challenge: Challenge, createdAtMs: Long) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }

    override suspend fun deleteAllCloudUserData(uid: String) {
        throw IllegalStateException(UNAVAILABLE_MSG)
    }
}
