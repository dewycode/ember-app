package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

interface DnsProtectionLocalStore {
    fun dnsProtectionConfigDao(): DnsProtectionConfigDao
    fun dnsCustomRuleDao(): DnsCustomRuleDao
    fun keywordRuleDao(): KeywordRuleDao
}

@Dao
interface DnsProtectionConfigDao {
    @Query("SELECT * FROM dns_protection_config WHERE id = :id LIMIT 1")
    fun observeConfig(id: String = DnsProtectionConfigEntity.DEFAULT_ID): Flow<DnsProtectionConfigEntity?>

    @Query("SELECT * FROM dns_protection_config WHERE id = :id LIMIT 1")
    suspend fun getConfig(id: String = DnsProtectionConfigEntity.DEFAULT_ID): DnsProtectionConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DnsProtectionConfigEntity)

    @Query("DELETE FROM dns_protection_config")
    suspend fun deleteAll()
}

@Dao
interface DnsCustomRuleDao {
    @Query("SELECT * FROM dns_custom_rules ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<DnsCustomRuleEntity>>

    @Query("SELECT * FROM dns_custom_rules ORDER BY createdAtMs DESC")
    suspend fun getAll(): List<DnsCustomRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DnsCustomRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DnsCustomRuleEntity>)

    @Query("UPDATE dns_custom_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM dns_custom_rules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM dns_custom_rules")
    suspend fun deleteAll()
}

@Dao
interface KeywordRuleDao {
    @Query("SELECT * FROM keyword_rules ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<KeywordRuleEntity>>

    @Query("SELECT * FROM keyword_rules ORDER BY createdAtMs DESC")
    suspend fun getAll(): List<KeywordRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: KeywordRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<KeywordRuleEntity>)

    @Query("UPDATE keyword_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM keyword_rules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM keyword_rules")
    suspend fun deleteAll()
}
