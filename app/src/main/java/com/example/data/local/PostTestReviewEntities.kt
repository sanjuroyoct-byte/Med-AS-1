package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "evaluation_versions",
    indices = [
        Index("submission_id"),
        Index("version_number"),
        Index("timestamp_epoch_ms")
    ]
)
data class EvaluationVersionEntity(
    @PrimaryKey
    @ColumnInfo(name = "version_id") val versionId: String,
    @ColumnInfo(name = "submission_id") val submissionId: String,
    @ColumnInfo(name = "version_number") val versionNumber: Int,
    val action: String,
    @ColumnInfo(name = "actor_uid") val actorUid: String,
    @ColumnInfo(name = "actor_name") val actorName: String = "",
    @ColumnInfo(name = "actor_role") val actorRole: String = "ADMIN",
    @ColumnInfo(name = "ai_provisional_marks") val aiProvisionalMarks: Double? = null,
    @ColumnInfo(name = "final_approved_marks") val finalApprovedMarks: Double? = null,
    @ColumnInfo(name = "max_marks") val maxMarks: Double = 0.0,
    @ColumnInfo(name = "is_published") val isPublished: Boolean = false,
    val reason: String = "",
    @ColumnInfo(name = "overall_remarks") val overallRemarks: String = "",
    @ColumnInfo(name = "question_overrides_json") val questionOverridesJson: String = "[]",
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "mistake_notebook_entries",
    indices = [
        Index("student_uid"),
        Index("submission_id"),
        Index("subject_name"),
        Index("mastery_status"),
        Index(value = ["student_uid", "submission_id", "question_id"], unique = true)
    ]
)
data class MistakeNotebookEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "entry_id") val entryId: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "submission_id") val submissionId: String,
    @ColumnInfo(name = "assessment_kind") val assessmentKind: String,
    @ColumnInfo(name = "assessment_title") val assessmentTitle: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String = "",
    @ColumnInfo(name = "topic_title") val topicTitle: String = "",
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "question_text") val questionText: String,
    @ColumnInfo(name = "max_marks") val maxMarks: Double,
    @ColumnInfo(name = "awarded_marks") val awardedMarks: Double,
    @ColumnInfo(name = "original_submitted_answer") val originalSubmittedAnswer: String = "",
    @ColumnInfo(name = "correct_points_json") val correctPointsJson: String = "[]",
    @ColumnInfo(name = "missing_points_json") val missingPointsJson: String = "[]",
    @ColumnInfo(name = "incorrect_statements_json") val incorrectStatementsJson: String = "[]",
    @ColumnInfo(name = "contradictions_json") val contradictionsJson: String = "[]",
    @ColumnInfo(name = "detailed_explanation") val detailedExplanation: String = "",
    @ColumnInfo(name = "model_answer") val modelAnswer: String = "",
    @ColumnInfo(name = "textbook_reference") val textbookReference: String = "",
    @ColumnInfo(name = "improvement_suggestions_json") val improvementSuggestionsJson: String = "[]",
    @ColumnInfo(name = "mastery_status") val masteryStatus: String = "NEEDS_REVISION",
    @ColumnInfo(name = "revision_count") val revisionCount: Int = 0,
    @ColumnInfo(name = "retry_attempts_json") val retryAttemptsJson: String = "[]",
    @ColumnInfo(name = "personal_revision_notes") val personalRevisionNotes: String = "",
    @ColumnInfo(name = "last_revised_at_epoch_ms") val lastRevisedAtEpochMs: Long? = null,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
    val synced: Boolean = false
)
