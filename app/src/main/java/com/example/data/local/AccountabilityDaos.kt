package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

interface AccountabilityLocalStore {
    fun accountabilityConfigDao(): AccountabilityConfigDao
    fun timeDelayRequestDao(): TimeDelayRequestDao
}

@Dao
interface AccountabilityConfigDao {
    @Query("SELECT * FROM accountability_config WHERE id = :id LIMIT 1")
    fun observeConfig(id: String = AccountabilityConfigEntity.DEFAULT_ID): Flow<AccountabilityConfigEntity?>

    @Query("SELECT * FROM accountability_config WHERE id = :id LIMIT 1")
    suspend fun getConfig(id: String = AccountabilityConfigEntity.DEFAULT_ID): AccountabilityConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccountabilityConfigEntity)

    @Query("DELETE FROM accountability_config")
    suspend fun deleteAll()
}

@Dao
interface TimeDelayRequestDao {
    @Query("SELECT * FROM time_delay_requests ORDER BY requestedAtMs DESC")
    fun observeAll(): Flow<List<TimeDelayRequestEntity>>

    @Query("SELECT * FROM time_delay_requests ORDER BY requestedAtMs DESC")
    suspend fun getAll(): List<TimeDelayRequestEntity>

    @Query("SELECT * FROM time_delay_requests WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TimeDelayRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TimeDelayRequestEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<TimeDelayRequestEntity>)

    @Query("UPDATE time_delay_requests SET status = :status, resolvedAtMs = :resolvedAtMs WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, resolvedAtMs: Long)

    @Query("DELETE FROM time_delay_requests")
    suspend fun deleteAll()
}
