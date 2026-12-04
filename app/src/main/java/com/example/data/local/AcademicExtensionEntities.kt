package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "neet_pg_question_attempts",
    indices = [
        Index("subject_name"),
        Index("attempted_at_epoch_ms")
    ]
)
data class NeetPgQuestionAttemptEntity(
    @PrimaryKey @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "topic_tag") val topicTag: String = "",
    @ColumnInfo(name = "selected_option") val selectedOption: Int,
    @ColumnInfo(name = "is_correct") val isCorrect: Boolean,
    @ColumnInfo(name = "time_spent_sec") val timeSpentSec: Int = 0,
    @ColumnInfo(name = "attempted_at_epoch_ms") val attemptedAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "neet_pg_mock_attempts",
    indices = [
        Index("completed_at_epoch_ms"),
        Index("subject_filter")
    ]
)
data class NeetPgMockAttemptEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "mode_title") val modeTitle: String,
    @ColumnInfo(name = "subject_filter") val subjectFilter: String,
    @ColumnInfo(name = "total_questions") val totalQuestions: Int,
    @ColumnInfo(name = "correct_count") val correctCount: Int,
    @ColumnInfo(name = "wrong_count") val wrongCount: Int,
    @ColumnInfo(name = "skipped_count") val skippedCount: Int,
    @ColumnInfo(name = "score_marks") val scoreMarks: Int,
    @ColumnInfo(name = "max_marks") val maxMarks: Int,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int,
    @ColumnInfo(name = "completed_at_epoch_ms") val completedAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "clinical_case_progress",
    indices = [
        Index("subject_name"),
        Index("updated_at_epoch_ms")
    ]
)
data class ClinicalCaseProgressEntity(
    @PrimaryKey @ColumnInfo(name = "case_id") val caseId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "current_step") val currentStep: Int = 0,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "score_percent") val scorePercent: Int = 0,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long
)

@Entity(
    tableName = "spotter_attempts",
    indices = [
        Index("category"),
        Index("attempted_at_epoch_ms")
    ]
)
data class SpotterAttemptEntity(
    @PrimaryKey @ColumnInfo(name = "spotter_id") val spotterId: String,
    val category: String,
    @ColumnInfo(name = "is_correct") val isCorrect: Boolean,
    @ColumnInfo(name = "attempted_at_epoch_ms") val attemptedAtEpochMs: Long
)

@Entity(
    tableName = "pharma_mastery",
    indices = [
        Index("drug_class")
    ]
)
data class PharmaMasteryEntity(
    @PrimaryKey @ColumnInfo(name = "drug_id") val drugId: String,
    @ColumnInfo(name = "drug_class") val drugClass: String,
    @ColumnInfo(name = "is_mastered") val isMastered: Boolean = false,
    @ColumnInfo(name = "is_bookmarked") val isBookmarked: Boolean = false,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long
)

@Entity(
    tableName = "study_session_logs",
    indices = [
        Index("logged_date_epoch_day"),
        Index("module_type")
    ]
)
data class StudySessionLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "module_type") val moduleType: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int,
    @ColumnInfo(name = "logged_date_epoch_day") val loggedDateEpochDay: Long,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "offline_download_packs",
    indices = [
        Index("subject_id"),
        Index("pack_type")
    ]
)
data class OfflineDownloadPackEntity(
    @PrimaryKey @ColumnInfo(name = "pack_id") val packId: String,
    @ColumnInfo(name = "pack_type") val packType: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    val title: String,
    @ColumnInfo(name = "item_count") val itemCount: Int,
    @ColumnInfo(name = "cached_bytes_estimate") val cachedBytesEstimate: Long,
    @ColumnInfo(name = "downloaded_at_epoch_ms") val downloadedAtEpochMs: Long,
    @ColumnInfo(name = "is_downloaded") val isDownloaded: Boolean = true
)
