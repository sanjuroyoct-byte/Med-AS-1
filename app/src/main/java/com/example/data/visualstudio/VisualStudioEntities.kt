package com.example.data.visualstudio

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "visual_studio_packages",
    indices = [
        Index(value = ["subject_id"]),
        Index(value = ["chapter_id"]),
        Index(value = ["workflow_status"]),
        Index(value = ["updated_at_epoch_ms"])
    ]
)
data class VisualStudioPackageEntity(
    @PrimaryKey @ColumnInfo(name = "package_id") val packageId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "chapter_id") val chapterId: String,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "topic_id") val topicId: String,
    @ColumnInfo(name = "topic_title") val topicTitle: String,
    @ColumnInfo(name = "linked_question_id") val linkedQuestionId: String = "",
    @ColumnInfo(name = "linked_question_text") val linkedQuestionText: String = "",
    @ColumnInfo(name = "payload_json") val payloadJson: String,
    @ColumnInfo(name = "workflow_status") val workflowStatus: String = "NEEDS_REVIEW",
    @ColumnInfo(name = "has_unverified_diagrams") val hasUnverifiedDiagrams: Boolean = false,
    @ColumnInfo(name = "is_curated_seed") val isCuratedSeed: Boolean = false,
    @ColumnInfo(name = "version_number") val versionNumber: Int = 1,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long = 0L,
    @ColumnInfo(name = "synced") val synced: Boolean = false
)

@Entity(
    tableName = "visual_studio_progress",
    primaryKeys = ["package_id", "student_uid"],
    indices = [
        Index(value = ["student_uid"])
    ]
)
data class VisualStudioProgressEntity(
    @ColumnInfo(name = "package_id") val packageId: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "mastered_flashcard_ids_json") val masteredFlashcardIdsJson: String = "[]",
    @ColumnInfo(name = "completed_recall_ids_json") val completedRecallIdsJson: String = "[]",
    @ColumnInfo(name = "is_topic_completed") val isTopicCompleted: Boolean = false,
    @ColumnInfo(name = "last_studied_at_epoch_ms") val lastStudiedAtEpochMs: Long = 0L
)

@Dao
interface VisualStudioDao {
    @Query("SELECT * FROM visual_studio_packages ORDER BY is_curated_seed DESC, updated_at_epoch_ms DESC")
    fun observeAllPackages(): Flow<List<VisualStudioPackageEntity>>

    @Query("SELECT * FROM visual_studio_packages WHERE subject_id = :subjectId ORDER BY is_curated_seed DESC, updated_at_epoch_ms DESC")
    fun observePackagesBySubject(subjectId: String): Flow<List<VisualStudioPackageEntity>>

    @Query("SELECT * FROM visual_studio_packages WHERE package_id = :packageId LIMIT 1")
    fun observePackageById(packageId: String): Flow<VisualStudioPackageEntity?>

    @Query("SELECT * FROM visual_studio_packages WHERE package_id = :packageId LIMIT 1")
    suspend fun getPackageById(packageId: String): VisualStudioPackageEntity?

    @Query("SELECT COUNT(*) FROM visual_studio_packages")
    suspend fun getPackageCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPackage(entity: VisualStudioPackageEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPackagesIgnore(entities: List<VisualStudioPackageEntity>)

    @Query("DELETE FROM visual_studio_packages WHERE package_id = :packageId")
    suspend fun deletePackage(packageId: String)

    @Query("SELECT * FROM visual_studio_progress WHERE student_uid = :studentUid")
    fun observeProgressForStudent(studentUid: String): Flow<List<VisualStudioProgressEntity>>

    @Query("SELECT * FROM visual_studio_progress WHERE package_id = :packageId AND student_uid = :studentUid LIMIT 1")
    suspend fun getProgress(packageId: String, studentUid: String): VisualStudioProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: VisualStudioProgressEntity)
}
