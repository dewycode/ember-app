package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

interface StudyLocalStore {
    fun studySubjectDao(): StudySubjectDao
    fun studyPaperDao(): StudyPaperDao
    fun studyChapterDao(): StudyChapterDao
    fun studyCheckpointDao(): StudyCheckpointDao
    fun studySessionDao(): StudySessionDao
}

@Dao
interface StudySubjectDao {
    @Query("SELECT * FROM study_subjects ORDER BY isArchived ASC, sortOrder ASC, createdAtMs ASC")
    fun observeAll(): Flow<List<StudySubjectEntity>>

    @Query("SELECT * FROM study_subjects ORDER BY isArchived ASC, sortOrder ASC, createdAtMs ASC")
    suspend fun getAll(): List<StudySubjectEntity>

    @Query("SELECT * FROM study_subjects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudySubjectEntity?

    @Query("SELECT MAX(sortOrder) FROM study_subjects")
    suspend fun getMaxSortOrder(): Int?

    @Upsert
    suspend fun upsert(entity: StudySubjectEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StudySubjectEntity>)

    @Query("DELETE FROM study_subjects WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM study_subjects")
    suspend fun deleteAll()
}

@Dao
interface StudyPaperDao {
    @Query("SELECT * FROM study_papers ORDER BY isArchived ASC, sortOrder ASC, createdAtMs ASC")
    fun observeAll(): Flow<List<StudyPaperEntity>>

    @Query("SELECT * FROM study_papers ORDER BY isArchived ASC, sortOrder ASC, createdAtMs ASC")
    suspend fun getAll(): List<StudyPaperEntity>

    @Query("SELECT * FROM study_papers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudyPaperEntity?

    @Query("SELECT MAX(sortOrder) FROM study_papers WHERE subjectId = :subjectId")
    suspend fun getMaxSortOrderForSubject(subjectId: String): Int?

    @Upsert
    suspend fun upsert(entity: StudyPaperEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StudyPaperEntity>)

    @Query("DELETE FROM study_papers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM study_papers")
    suspend fun deleteAll()
}

@Dao
interface StudyChapterDao {
    @Query("SELECT * FROM study_chapters ORDER BY isArchived ASC, sortOrder ASC, chapterNumber ASC, createdAtMs ASC")
    fun observeAll(): Flow<List<StudyChapterEntity>>

    @Query("SELECT * FROM study_chapters ORDER BY isArchived ASC, sortOrder ASC, chapterNumber ASC, createdAtMs ASC")
    suspend fun getAll(): List<StudyChapterEntity>

    @Query("SELECT * FROM study_chapters WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudyChapterEntity?

    @Query("SELECT MAX(chapterNumber) FROM study_chapters WHERE subjectId = :subjectId AND ((:paperId IS NULL AND paperId IS NULL) OR paperId = :paperId)")
    suspend fun getMaxChapterNumber(subjectId: String, paperId: String?): Int?

    @Query("SELECT MAX(sortOrder) FROM study_chapters WHERE subjectId = :subjectId AND ((:paperId IS NULL AND paperId IS NULL) OR paperId = :paperId)")
    suspend fun getMaxSortOrder(subjectId: String, paperId: String?): Int?

    @Upsert
    suspend fun upsert(entity: StudyChapterEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StudyChapterEntity>)

    @Query("DELETE FROM study_chapters WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM study_chapters")
    suspend fun deleteAll()
}

@Dao
interface StudyCheckpointDao {
    @Query("SELECT * FROM study_checkpoints ORDER BY sortOrder ASC, createdAtMs ASC")
    fun observeAll(): Flow<List<StudyCheckpointEntity>>

    @Query("SELECT * FROM study_checkpoints WHERE chapterId = :chapterId ORDER BY sortOrder ASC, createdAtMs ASC")
    suspend fun getForChapter(chapterId: String): List<StudyCheckpointEntity>

    @Query("SELECT * FROM study_checkpoints ORDER BY sortOrder ASC, createdAtMs ASC")
    suspend fun getAll(): List<StudyCheckpointEntity>

    @Query("SELECT * FROM study_checkpoints WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudyCheckpointEntity?

    @Query("SELECT MAX(sortOrder) FROM study_checkpoints WHERE chapterId = :chapterId")
    suspend fun getMaxSortOrderForChapter(chapterId: String): Int?

    @Upsert
    suspend fun upsert(entity: StudyCheckpointEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StudyCheckpointEntity>)

    @Query("DELETE FROM study_checkpoints WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM study_checkpoints")
    suspend fun deleteAll()
}

@Dao
interface StudySessionDao {
    @Query("SELECT * FROM study_sessions WHERE activeLockSlot = 1 LIMIT 1")
    fun observeActiveSession(): Flow<StudySessionEntity?>

    @Query("SELECT * FROM study_sessions WHERE activeLockSlot = 1 LIMIT 1")
    suspend fun getActiveSession(): StudySessionEntity?

    @Query("SELECT * FROM study_sessions WHERE localDateKey = :dateKey ORDER BY startedAtMs DESC")
    fun observeForDate(dateKey: String): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions ORDER BY startedAtMs DESC")
    fun observeAll(): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions ORDER BY startedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<StudySessionEntity>>

    @Query("SELECT * FROM study_sessions ORDER BY startedAtMs DESC")
    suspend fun getAll(): List<StudySessionEntity>

    @Query("SELECT * FROM study_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudySessionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStrict(entity: StudySessionEntity)

    @Upsert
    suspend fun upsert(entity: StudySessionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<StudySessionEntity>)

    @Query("DELETE FROM study_sessions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM study_sessions")
    suspend fun deleteAll()
}
