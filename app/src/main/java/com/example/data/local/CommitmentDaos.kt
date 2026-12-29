package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

interface CommitmentLocalStore {
    fun commitmentRecordDao(): CommitmentRecordDao
    fun permissionStatusDao(): PermissionStatusDao
    fun permissionInterruptionDao(): PermissionInterruptionDao
}

@Dao
interface CommitmentRecordDao {
    @Query("SELECT * FROM commitment_records WHERE id = :id LIMIT 1")
    fun observe(id: String = CommitmentRecordEntity.DEVICE_RECORD_ID): Flow<CommitmentRecordEntity?>

    @Query("SELECT * FROM commitment_records WHERE id = :id LIMIT 1")
    suspend fun get(id: String = CommitmentRecordEntity.DEVICE_RECORD_ID): CommitmentRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CommitmentRecordEntity)

    @Query("DELETE FROM commitment_records")
    suspend fun deleteAll()
}

@Dao
interface PermissionStatusDao {
    @Query("SELECT * FROM permission_statuses")
    fun observeAll(): Flow<List<PermissionStatusEntity>>

    @Query("SELECT * FROM permission_statuses")
    suspend fun getAll(): List<PermissionStatusEntity>

    @Query("SELECT * FROM permission_statuses WHERE permissionType = :type LIMIT 1")
    suspend fun get(type: String): PermissionStatusEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PermissionStatusEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PermissionStatusEntity>)

    @Query("DELETE FROM permission_statuses")
    suspend fun deleteAll()
}

@Dao
interface PermissionInterruptionDao {
    @Query("SELECT * FROM permission_interruptions ORDER BY detectedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<PermissionInterruptionEntity>>

    @Query("SELECT * FROM permission_interruptions WHERE permissionType = :type AND restoredAtMs IS NULL LIMIT 1")
    suspend fun getOpenForPermission(type: String): PermissionInterruptionEntity?

    @Query("SELECT * FROM permission_interruptions WHERE restoredAtMs IS NULL")
    suspend fun getAllOpen(): List<PermissionInterruptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PermissionInterruptionEntity)

    @Query("UPDATE permission_interruptions SET restoredAtMs = :restoredAtMs WHERE permissionType = :type AND restoredAtMs IS NULL")
    suspend fun resolveOpenForPermission(type: String, restoredAtMs: Long)

    @Query("DELETE FROM permission_interruptions WHERE id NOT IN (SELECT id FROM permission_interruptions ORDER BY detectedAtMs DESC LIMIT :keepCount)")
    suspend fun trimOldEntries(keepCount: Int = 100)

    @Query("DELETE FROM permission_interruptions")
    suspend fun deleteAll()
}
