package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MedAsLearningDao {

    // --- NEET-PG Question Attempts ---
    @Query("SELECT * FROM neet_pg_question_attempts ORDER BY attempted_at_epoch_ms DESC")
    fun observeNeetPgQuestionAttempts(): Flow<List<NeetPgQuestionAttemptEntity>>

    @Query("SELECT * FROM neet_pg_question_attempts")
    suspend fun getAllNeetPgQuestionAttemptsSync(): List<NeetPgQuestionAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNeetPgQuestionAttempt(attempt: NeetPgQuestionAttemptEntity)

    // --- NEET-PG Mock Attempts ---
    @Query("SELECT * FROM neet_pg_mock_attempts ORDER BY completed_at_epoch_ms DESC")
    fun observeNeetPgMockAttempts(): Flow<List<NeetPgMockAttemptEntity>>

    @Query("SELECT * FROM neet_pg_mock_attempts")
    suspend fun getAllNeetPgMockAttemptsSync(): List<NeetPgMockAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNeetPgMockAttempt(attempt: NeetPgMockAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNeetPgMockAttemptsIgnore(attempts: List<NeetPgMockAttemptEntity>)

    @Query("UPDATE neet_pg_mock_attempts SET synced = 1 WHERE id IN (:ids)")
    suspend fun markNeetPgMocksSynced(ids: List<String>)

    // --- Clinical Case Progress ---
    @Query("SELECT * FROM clinical_case_progress ORDER BY updated_at_epoch_ms DESC")
    fun observeClinicalCaseProgress(): Flow<List<ClinicalCaseProgressEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClinicalCaseProgress(progress: ClinicalCaseProgressEntity)

    // --- Medical Image Spotter Attempts ---
    @Query("SELECT * FROM spotter_attempts ORDER BY attempted_at_epoch_ms DESC")
    fun observeSpotterAttempts(): Flow<List<SpotterAttemptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpotterAttempt(attempt: SpotterAttemptEntity)

    // --- Pharmacology Mastery ---
    @Query("SELECT * FROM pharma_mastery ORDER BY updated_at_epoch_ms DESC")
    fun observePharmaMastery(): Flow<List<PharmaMasteryEntity>>

    @Query("SELECT * FROM pharma_mastery WHERE drug_id = :drugId LIMIT 1")
    suspend fun getPharmaMasteryByIdSync(drugId: String): PharmaMasteryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPharmaMastery(entity: PharmaMasteryEntity)

    // --- Study Session Logs (for Analytics & Daily Hours Tracking) ---
    @Query("SELECT * FROM study_session_logs ORDER BY created_at_epoch_ms DESC")
    fun observeStudySessionLogs(): Flow<List<StudySessionLogEntity>>

    @Query("SELECT * FROM study_session_logs")
    suspend fun getAllStudySessionLogsSync(): List<StudySessionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudySessionLog(log: StudySessionLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStudySessionLogsIgnore(logs: List<StudySessionLogEntity>)

    @Query("UPDATE study_session_logs SET synced = 1 WHERE id IN (:ids)")
    suspend fun markStudySessionLogsSynced(ids: List<String>)

    // --- Offline Download Packs ---
    @Query("SELECT * FROM offline_download_packs ORDER BY downloaded_at_epoch_ms DESC")
    fun observeOfflineDownloadPacks(): Flow<List<OfflineDownloadPackEntity>>

    @Query("SELECT * FROM offline_download_packs")
    suspend fun getAllOfflineDownloadPacksSync(): List<OfflineDownloadPackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOfflineDownloadPack(pack: OfflineDownloadPackEntity)

    @Query("DELETE FROM offline_download_packs WHERE pack_id = :packId")
    suspend fun deleteOfflineDownloadPack(packId: String)

    // --- Recent Notes & Activity Helpers ---
    @Query("SELECT * FROM smart_exam_notes ORDER BY generated_at_epoch_ms DESC LIMIT :limit")
    fun observeRecentSmartNotes(limit: Int = 10): Flow<List<SmartExamNoteEntity>>

    @Query("SELECT COUNT(*) FROM neet_pg_mock_attempts WHERE synced = 0")
    fun observeUnsyncedNeetPgMockCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM study_session_logs WHERE synced = 0")
    fun observeUnsyncedStudyLogCount(): Flow<Int>
}
