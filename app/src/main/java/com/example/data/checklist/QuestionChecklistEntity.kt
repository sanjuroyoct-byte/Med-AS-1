package com.example.data.checklist

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "question_checklist_progress",
    primaryKeys = ["student_uid", "question_id"],
    indices = [
        Index(value = ["student_uid"]),
        Index(value = ["student_uid", "is_completed"])
    ]
)
data class QuestionChecklistProgressEntity(
    @ColumnInfo(name = "student_uid")
    val studentUid: String,
    @ColumnInfo(name = "question_id")
    val questionId: String,
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
    @ColumnInfo(name = "synced")
    val synced: Boolean = false
)

@Dao
interface QuestionChecklistDao {
    @Query("SELECT * FROM question_checklist_progress WHERE student_uid = :studentUid")
    fun observeProgressForStudent(studentUid: String): Flow<List<QuestionChecklistProgressEntity>>

    @Query("SELECT * FROM question_checklist_progress WHERE student_uid = :studentUid")
    suspend fun getProgressForStudentSync(studentUid: String): List<QuestionChecklistProgressEntity>

    @Query("SELECT * FROM question_checklist_progress WHERE student_uid = :studentUid AND question_id = :questionId LIMIT 1")
    suspend fun getItemSync(studentUid: String, questionId: String): QuestionChecklistProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: QuestionChecklistProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<QuestionChecklistProgressEntity>)

    @Query("UPDATE question_checklist_progress SET synced = 1 WHERE student_uid = :studentUid")
    suspend fun markAllSynced(studentUid: String)
}
