package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AiNotesStudioDao {

    // --- Study Material Packages ---
    @Query("SELECT * FROM ai_study_material_packages ORDER BY updated_at_epoch_ms DESC")
    fun observeAllPackages(): Flow<List<StudyMaterialPackageEntity>>

    @Query("SELECT * FROM ai_study_material_packages WHERE workflow_status = 'APPROVED_PUBLISHED' ORDER BY updated_at_epoch_ms DESC")
    fun observePublishedPackages(): Flow<List<StudyMaterialPackageEntity>>

    @Query("SELECT * FROM ai_study_material_packages WHERE workflow_status = 'APPROVED_PUBLISHED' AND linked_schedule_topic_id = :scheduleTopicId ORDER BY updated_at_epoch_ms DESC")
    fun observePublishedPackagesForScheduleTopic(scheduleTopicId: String): Flow<List<StudyMaterialPackageEntity>>

    @Query("SELECT * FROM ai_study_material_packages WHERE package_id = :packageId LIMIT 1")
    fun observePackageById(packageId: String): Flow<StudyMaterialPackageEntity?>

    @Query("SELECT * FROM ai_study_material_packages WHERE package_id = :packageId LIMIT 1")
    suspend fun getPackageByIdSync(packageId: String): StudyMaterialPackageEntity?

    @Query("SELECT * FROM ai_study_material_packages ORDER BY updated_at_epoch_ms DESC")
    suspend fun getAllPackagesSync(): List<StudyMaterialPackageEntity>

    @Query("SELECT * FROM ai_study_material_packages WHERE workflow_status = 'APPROVED_PUBLISHED' ORDER BY updated_at_epoch_ms DESC")
    suspend fun getPublishedPackagesSync(): List<StudyMaterialPackageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPackage(entity: StudyMaterialPackageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPackages(entities: List<StudyMaterialPackageEntity>)

    @Query("DELETE FROM ai_study_material_packages WHERE package_id = :packageId")
    suspend fun deletePackageById(packageId: String)

    // --- Version History ---
    @Query("SELECT * FROM ai_study_material_versions WHERE package_id = :packageId ORDER BY version_number DESC, timestamp_epoch_ms DESC")
    fun observeVersionsForPackage(packageId: String): Flow<List<StudyMaterialVersionEntity>>

    @Query("SELECT * FROM ai_study_material_versions WHERE package_id = :packageId ORDER BY version_number DESC, timestamp_epoch_ms DESC")
    suspend fun getVersionsForPackageSync(packageId: String): List<StudyMaterialVersionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(entity: StudyMaterialVersionEntity)

    // --- Instant AI Flashcards ---
    @Query("SELECT * FROM ai_studio_flashcards WHERE package_id = :packageId ORDER BY created_at_epoch_ms ASC")
    fun observeFlashcardsForPackage(packageId: String): Flow<List<StudioFlashcardEntity>>

    @Query("SELECT * FROM ai_studio_flashcards WHERE is_published = 1 ORDER BY is_difficult DESC, next_review_at_epoch_ms ASC")
    fun observePublishedFlashcards(): Flow<List<StudioFlashcardEntity>>

    @Query("SELECT * FROM ai_studio_flashcards WHERE is_published = 1 AND package_id = :packageId ORDER BY is_difficult DESC, next_review_at_epoch_ms ASC")
    fun observePublishedFlashcardsForPackage(packageId: String): Flow<List<StudioFlashcardEntity>>

    @Query("SELECT * FROM ai_studio_flashcards WHERE package_id = :packageId ORDER BY created_at_epoch_ms ASC")
    suspend fun getFlashcardsForPackageSync(packageId: String): List<StudioFlashcardEntity>

    @Query("SELECT * FROM ai_studio_flashcards WHERE is_published = 1 ORDER BY is_difficult DESC, next_review_at_epoch_ms ASC")
    suspend fun getPublishedFlashcardsSync(): List<StudioFlashcardEntity>

    @Query("SELECT * FROM ai_studio_flashcards WHERE card_id = :cardId LIMIT 1")
    suspend fun getFlashcardByIdSync(cardId: String): StudioFlashcardEntity?

    @Query("UPDATE ai_studio_flashcards SET is_published = :published, synced = 0 WHERE package_id = :packageId")
    suspend fun setFlashcardsPublishedForPackage(packageId: String, published: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcard(entity: StudioFlashcardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcards(entities: List<StudioFlashcardEntity>)

    @Query("DELETE FROM ai_studio_flashcards WHERE package_id = :packageId")
    suspend fun deleteFlashcardsForPackage(packageId: String)

    @Query("DELETE FROM ai_studio_flashcards WHERE card_id = :cardId")
    suspend fun deleteFlashcardById(cardId: String)

    // --- Student Topic Material Revision Progress ---
    @Query("SELECT * FROM student_topic_material_progress WHERE student_uid = :studentUid")
    fun observeProgressForStudent(studentUid: String): Flow<List<StudentTopicMaterialProgressEntity>>

    @Query("SELECT * FROM student_topic_material_progress WHERE student_uid = :studentUid AND package_id = :packageId LIMIT 1")
    suspend fun getProgressSync(studentUid: String, packageId: String): StudentTopicMaterialProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: StudentTopicMaterialProgressEntity)
}
