package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

interface EmberLocalStore {
    fun profileDao(): LocalProfileDao
    fun habitDayDao(): LocalHabitDayDao
    fun streakRunDao(): LocalStreakRunDao
    fun journalDao(): LocalJournalDao
    fun supportSessionDao(): LocalSupportSessionDao
    fun challengeDao(): LocalChallengeDao
    fun pendingSyncOpDao(): PendingSyncOpDao
    fun migrationStateDao(): MigrationStateDao
}

@Database(
    entities = [
        LocalProfileEntity::class,
        LocalHabitDayEntity::class,
        LocalStreakRunEntity::class,
        LocalJournalEntryEntity::class,
        LocalSupportSessionEntity::class,
        LocalChallengeEntity::class,
        PendingSyncOpEntity::class,
        MigrationStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class EmberDatabase : RoomDatabase(), EmberLocalStore {
    abstract override fun profileDao(): LocalProfileDao
    abstract override fun habitDayDao(): LocalHabitDayDao
    abstract override fun streakRunDao(): LocalStreakRunDao
    abstract override fun journalDao(): LocalJournalDao
    abstract override fun supportSessionDao(): LocalSupportSessionDao
    abstract override fun challengeDao(): LocalChallengeDao
    abstract override fun pendingSyncOpDao(): PendingSyncOpDao
    abstract override fun migrationStateDao(): MigrationStateDao

    companion object {
        const val DATABASE_NAME = "ember_local.db"

        @Volatile
        private var INSTANCE: EmberDatabase? = null

        fun getInstance(context: Context): EmberDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EmberDatabase::class.java,
                    DATABASE_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
