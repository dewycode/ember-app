package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalProfileDao {
    @Query("SELECT * FROM local_profiles WHERE ownerKey = :ownerKey LIMIT 1")
    fun observeProfile(ownerKey: String): Flow<LocalProfileEntity?>

    @Query("SELECT * FROM local_profiles WHERE ownerKey = :ownerKey LIMIT 1")
    suspend fun getProfile(ownerKey: String): LocalProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: LocalProfileEntity)

    @Query("DELETE FROM local_profiles WHERE ownerKey = :ownerKey")
    suspend fun deleteByOwner(ownerKey: String)
}

@Dao
interface LocalHabitDayDao {
    @Query("SELECT * FROM local_habit_days WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY dateKey DESC LIMIT 180")
    fun observeHabitDays(ownerKey: String): Flow<List<LocalHabitDayEntity>>

    @Query("SELECT * FROM local_habit_days WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY dateKey DESC")
    suspend fun getAllForOwner(ownerKey: String): List<LocalHabitDayEntity>

    @Query("SELECT * FROM local_habit_days WHERE ownerKey = :ownerKey AND dateKey = :dateKey LIMIT 1")
    suspend fun getByDateKey(ownerKey: String, dateKey: String): LocalHabitDayEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(day: LocalHabitDayEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(days: List<LocalHabitDayEntity>)

    @Query("DELETE FROM local_habit_days WHERE ownerKey = :ownerKey")
    suspend fun deleteAllForOwner(ownerKey: String)
}

@Dao
interface LocalStreakRunDao {
    @Query("SELECT * FROM local_streak_runs WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY endedAtMs DESC LIMIT 50")
    fun observeStreakRuns(ownerKey: String): Flow<List<LocalStreakRunEntity>>

    @Query("SELECT * FROM local_streak_runs WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY endedAtMs DESC")
    suspend fun getAllForOwner(ownerKey: String): List<LocalStreakRunEntity>

    @Query("SELECT * FROM local_streak_runs WHERE id = :id AND ownerKey = :ownerKey LIMIT 1")
    suspend fun getById(ownerKey: String, id: String): LocalStreakRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(run: LocalStreakRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(runs: List<LocalStreakRunEntity>)

    @Query("DELETE FROM local_streak_runs WHERE ownerKey = :ownerKey")
    suspend fun deleteAllForOwner(ownerKey: String)
}

@Dao
interface LocalJournalDao {
    @Query("SELECT * FROM local_journal_entries WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY createdAtMs DESC")
    fun observeEntries(ownerKey: String): Flow<List<LocalJournalEntryEntity>>

    @Query("SELECT * FROM local_journal_entries WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY createdAtMs DESC")
    suspend fun getAllForOwner(ownerKey: String): List<LocalJournalEntryEntity>

    @Query("SELECT COUNT(*) FROM local_journal_entries WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE'")
    suspend fun countActiveForOwner(ownerKey: String): Int

    @Query("SELECT * FROM local_journal_entries WHERE id = :id AND ownerKey = :ownerKey LIMIT 1")
    suspend fun getById(ownerKey: String, id: String): LocalJournalEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: LocalJournalEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<LocalJournalEntryEntity>)

    @Query("DELETE FROM local_journal_entries WHERE id = :id AND ownerKey = :ownerKey")
    suspend fun deleteById(ownerKey: String, id: String)

    @Query("DELETE FROM local_journal_entries WHERE ownerKey = :ownerKey AND localOnly = 0 AND syncStatus = 'SYNCED' AND id NOT IN (:remoteIds)")
    suspend fun deleteSyncedAbsentFromRemote(ownerKey: String, remoteIds: List<String>)

    @Query("DELETE FROM local_journal_entries WHERE ownerKey = :ownerKey AND localOnly = 0 AND syncStatus = 'SYNCED'")
    suspend fun deleteAllSyncedNonLocalOnly(ownerKey: String)

    @Query("DELETE FROM local_journal_entries WHERE ownerKey = :ownerKey")
    suspend fun deleteAllForOwner(ownerKey: String)
}

@Dao
interface LocalSupportSessionDao {
    @Query("SELECT * FROM local_support_sessions WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY createdAtMs DESC")
    fun observeSessions(ownerKey: String): Flow<List<LocalSupportSessionEntity>>

    @Query("SELECT * FROM local_support_sessions WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY createdAtMs DESC")
    suspend fun getAllForOwner(ownerKey: String): List<LocalSupportSessionEntity>

    @Query("SELECT COUNT(*) FROM local_support_sessions WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE'")
    suspend fun countActiveForOwner(ownerKey: String): Int

    @Query("SELECT * FROM local_support_sessions WHERE id = :id AND ownerKey = :ownerKey LIMIT 1")
    suspend fun getById(ownerKey: String, id: String): LocalSupportSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: LocalSupportSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sessions: List<LocalSupportSessionEntity>)

    @Query("DELETE FROM local_support_sessions WHERE ownerKey = :ownerKey AND localOnly = 0 AND syncStatus = 'SYNCED' AND id NOT IN (:remoteIds)")
    suspend fun deleteSyncedAbsentFromRemote(ownerKey: String, remoteIds: List<String>)

    @Query("DELETE FROM local_support_sessions WHERE ownerKey = :ownerKey AND localOnly = 0 AND syncStatus = 'SYNCED'")
    suspend fun deleteAllSyncedNonLocalOnly(ownerKey: String)

    @Query("DELETE FROM local_support_sessions WHERE ownerKey = :ownerKey")
    suspend fun deleteAllForOwner(ownerKey: String)
}

@Dao
interface LocalChallengeDao {
    @Query("SELECT * FROM local_challenges WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY createdAtMs DESC")
    fun observeChallenges(ownerKey: String): Flow<List<LocalChallengeEntity>>

    @Query("SELECT * FROM local_challenges WHERE ownerKey = :ownerKey AND syncStatus != 'PENDING_DELETE' ORDER BY createdAtMs DESC")
    suspend fun getAllForOwner(ownerKey: String): List<LocalChallengeEntity>

    @Query("SELECT * FROM local_challenges WHERE id = :id AND ownerKey = :ownerKey LIMIT 1")
    suspend fun getById(ownerKey: String, id: String): LocalChallengeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(challenge: LocalChallengeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(challenges: List<LocalChallengeEntity>)

    @Query("DELETE FROM local_challenges WHERE ownerKey = :ownerKey AND localOnly = 0 AND syncStatus = 'SYNCED' AND id NOT IN (:remoteIds)")
    suspend fun deleteSyncedAbsentFromRemote(ownerKey: String, remoteIds: List<String>)

    @Query("DELETE FROM local_challenges WHERE ownerKey = :ownerKey AND localOnly = 0 AND syncStatus = 'SYNCED'")
    suspend fun deleteAllSyncedNonLocalOnly(ownerKey: String)

    @Query("DELETE FROM local_challenges WHERE ownerKey = :ownerKey")
    suspend fun deleteAllForOwner(ownerKey: String)
}

@Dao
interface PendingSyncOpDao {
    @Query("SELECT * FROM pending_sync_ops WHERE ownerKey = :ownerKey ORDER BY queuedAtMs ASC")
    fun observeForOwner(ownerKey: String): Flow<List<PendingSyncOpEntity>>

    @Query("SELECT * FROM pending_sync_ops WHERE ownerKey = :ownerKey ORDER BY queuedAtMs ASC")
    suspend fun getAllForOwner(ownerKey: String): List<PendingSyncOpEntity>

    @Query("SELECT * FROM pending_sync_ops WHERE opKey = :opKey LIMIT 1")
    suspend fun getByOpKey(opKey: String): PendingSyncOpEntity?

    @Query("SELECT COUNT(*) FROM pending_sync_ops WHERE ownerKey = :ownerKey")
    fun observeCountForOwner(ownerKey: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE opKey = :opKey")
    suspend fun deleteByOpKey(opKey: String)

    @Query("DELETE FROM pending_sync_ops WHERE ownerKey = :ownerKey")
    suspend fun deleteAllForOwner(ownerKey: String)
}

@Dao
interface MigrationStateDao {
    @Query("SELECT * FROM migration_states WHERE targetUid = :targetUid LIMIT 1")
    suspend fun getByTargetUid(targetUid: String): MigrationStateEntity?

    @Query("SELECT * FROM migration_states WHERE phase IN ('UPLOADING', 'VERIFYING', 'FINALIZING', 'FAILED') ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getLatestResumable(): MigrationStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: MigrationStateEntity)

    @Query("DELETE FROM migration_states WHERE targetUid = :targetUid")
    suspend fun deleteByTargetUid(targetUid: String)

    @Query("DELETE FROM migration_states")
    suspend fun clearAll()
}
