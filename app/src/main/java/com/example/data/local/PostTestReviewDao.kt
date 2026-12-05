package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PostTestReviewDao {

    // --- Immutable Evaluation Versions ---
    @Query("SELECT * FROM evaluation_versions WHERE submission_id = :submissionId ORDER BY version_number DESC, timestamp_epoch_ms DESC")
    fun observeVersionsForSubmission(submissionId: String): Flow<List<EvaluationVersionEntity>>

    @Query("SELECT * FROM evaluation_versions WHERE submission_id = :submissionId ORDER BY version_number DESC, timestamp_epoch_ms DESC")
    suspend fun getVersionsForSubmissionSync(submissionId: String): List<EvaluationVersionEntity>

    @Query("SELECT COALESCE(MAX(version_number), 0) FROM evaluation_versions WHERE submission_id = :submissionId")
    suspend fun getLatestVersionNumberSync(submissionId: String): Int

    @Query("SELECT * FROM evaluation_versions WHERE synced = 0")
    suspend fun getUnsyncedVersionsSync(): List<EvaluationVersionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvaluationVersion(version: EvaluationVersionEntity)

    @Query("UPDATE evaluation_versions SET synced = 1 WHERE version_id = :versionId")
    suspend fun markVersionSynced(versionId: String)

    // --- Student Mistake Notebook ---
    @Query("SELECT * FROM mistake_notebook_entries WHERE student_uid = :studentUid ORDER BY updated_at_epoch_ms DESC")
    fun observeMistakesForStudent(studentUid: String): Flow<List<MistakeNotebookEntryEntity>>

    @Query("SELECT * FROM mistake_notebook_entries WHERE student_uid = :studentUid AND submission_id = :submissionId ORDER BY awarded_marks ASC")
    fun observeMistakesForSubmission(studentUid: String, submissionId: String): Flow<List<MistakeNotebookEntryEntity>>

    @Query("SELECT * FROM mistake_notebook_entries WHERE student_uid = :studentUid ORDER BY updated_at_epoch_ms DESC")
    suspend fun getMistakesForStudentSync(studentUid: String): List<MistakeNotebookEntryEntity>

    @Query("SELECT * FROM mistake_notebook_entries WHERE student_uid = :studentUid AND submission_id = :submissionId AND question_id = :questionId LIMIT 1")
    suspend fun getMistakeByKeySync(studentUid: String, submissionId: String, questionId: String): MistakeNotebookEntryEntity?

    @Query("SELECT * FROM mistake_notebook_entries WHERE entry_id = :entryId LIMIT 1")
    suspend fun getMistakeByIdSync(entryId: String): MistakeNotebookEntryEntity?

    @Query("SELECT * FROM mistake_notebook_entries WHERE synced = 0")
    suspend fun getUnsyncedMistakesSync(): List<MistakeNotebookEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMistakeEntry(entry: MistakeNotebookEntryEntity)

    @Query("DELETE FROM mistake_notebook_entries WHERE submission_id = :submissionId")
    suspend fun deleteMistakesForSubmission(submissionId: String)

    @Query("UPDATE mistake_notebook_entries SET synced = 1 WHERE entry_id = :entryId")
    suspend fun markMistakeSynced(entryId: String)
}
