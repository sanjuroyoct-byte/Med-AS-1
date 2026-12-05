package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "daily_schedule_topics",
    indices = [
        Index("scheduled_date_epoch_day"),
        Index("subject_id"),
        Index("status")
    ]
)
data class DailyScheduleTopicEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "scheduled_date_epoch_day") val scheduledDateEpochDay: Long,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "topic_title") val topicTitle: String,
    @ColumnInfo(name = "subtopics_json") val subtopicsJson: String = "[]",
    @ColumnInfo(name = "expected_minutes") val expectedMinutes: Int = 45,
    @ColumnInfo(name = "is_mandatory") val isMandatory: Boolean = true,
    val status: String = "NOT_STARTED",
    @ColumnInfo(name = "completed_at_epoch_ms") val completedAtEpochMs: Long? = null,
    @ColumnInfo(name = "completed_by_uid") val completedByUid: String? = null,
    @ColumnInfo(name = "last_modified_at_epoch_ms") val lastModifiedAtEpochMs: Long,
    @ColumnInfo(name = "last_modified_by_uid") val lastModifiedByUid: String = "",
    @ColumnInfo(name = "last_modification_reason") val lastModificationReason: String = "",
    @ColumnInfo(name = "reminder_enabled") val reminderEnabled: Boolean = false,
    @ColumnInfo(name = "reminder_hour") val reminderHour: Int = 19,
    @ColumnInfo(name = "reminder_minute") val reminderMinute: Int = 0,
    @ColumnInfo(name = "order_index") val orderIndex: Int = 0,
    @ColumnInfo(name = "assigned_student_uid") val assignedStudentUid: String = "ALL",
    @ColumnInfo(name = "created_by_admin_uid") val createdByAdminUid: String = "",
    val synced: Boolean = false
)

@Entity(
    tableName = "daily_theory_tests",
    indices = [
        Index(value = ["scheduled_date_epoch_day"], unique = true)
    ]
)
data class DailyTheoryTestEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "scheduled_date_epoch_day") val scheduledDateEpochDay: Long,
    val title: String,
    @ColumnInfo(name = "subject_names_json") val subjectNamesJson: String = "[]",
    @ColumnInfo(name = "topic_ids_json") val topicIdsJson: String = "[]",
    @ColumnInfo(name = "topic_titles_json") val topicTitlesJson: String = "[]",
    @ColumnInfo(name = "total_marks") val totalMarks: Int = 25,
    @ColumnInfo(name = "passing_marks") val passingMarks: Int = 13,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int = 45,
    @ColumnInfo(name = "question_count") val questionCount: Int = 4,
    val instructions: String = "",
    @ColumnInfo(name = "questions_json") val questionsJson: String = "[]",
    @ColumnInfo(name = "configured_by_admin_uid") val configuredByAdminUid: String = "",
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "formal_examinations",
    indices = [
        Index("exam_date_epoch_day"),
        Index("lifecycle_state"),
        Index("subject_id")
    ]
)
data class FormalExaminationEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "exam_date_epoch_day") val examDateEpochDay: Long,
    @ColumnInfo(name = "window_start_epoch_ms") val windowStartEpochMs: Long,
    @ColumnInfo(name = "window_end_epoch_ms") val windowEndEpochMs: Long,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int = 180,
    @ColumnInfo(name = "max_marks") val maxMarks: Int = 100,
    @ColumnInfo(name = "passing_marks") val passingMarks: Int = 50,
    val instructions: String = "",
    @ColumnInfo(name = "questions_json") val questionsJson: String = "[]",
    @ColumnInfo(name = "lifecycle_state") val lifecycleState: String = "DRAFT",
    @ColumnInfo(name = "status_reason") val statusReason: String = "",
    @ColumnInfo(name = "allow_retake_uids_json") val allowRetakeUidsJson: String = "[]",
    @ColumnInfo(name = "created_by_admin_uid") val createdByAdminUid: String = "",
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "assessment_submissions",
    indices = [
        Index("assessment_kind"),
        Index("assessment_id"),
        Index("student_uid"),
        Index("status"),
        Index("scheduled_date_epoch_day")
    ]
)
data class AssessmentSubmissionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "assessment_kind") val assessmentKind: String,
    @ColumnInfo(name = "assessment_id") val assessmentId: String,
    @ColumnInfo(name = "assessment_title") val assessmentTitle: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "scheduled_date_epoch_day") val scheduledDateEpochDay: Long,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "student_name") val studentName: String,
    @ColumnInfo(name = "attempt_number") val attemptNumber: Int = 1,
    val status: String = "IN_PROGRESS",
    @ColumnInfo(name = "started_at_epoch_ms") val startedAtEpochMs: Long,
    @ColumnInfo(name = "submitted_at_epoch_ms") val submittedAtEpochMs: Long? = null,
    @ColumnInfo(name = "receipt_code") val receiptCode: String = "",
    @ColumnInfo(name = "answers_json") val answersJson: String = "[]",
    @ColumnInfo(name = "uploaded_sheets_json") val uploadedSheetsJson: String = "[]",
    @ColumnInfo(name = "ai_evaluation_json") val aiEvaluationJson: String? = null,
    @ColumnInfo(name = "admin_review_json") val adminReviewJson: String? = null,
    @ColumnInfo(name = "max_marks") val maxMarks: Int = 25,
    @ColumnInfo(name = "ai_provisional_marks") val aiProvisionalMarks: Double? = null,
    @ColumnInfo(name = "final_approved_marks") val finalApprovedMarks: Double? = null,
    @ColumnInfo(name = "is_published_to_student") val isPublishedToStudent: Boolean = false,
    @ColumnInfo(name = "original_submission_checksum") val originalSubmissionChecksum: String = "",
    @ColumnInfo(name = "evaluation_version") val evaluationVersion: Int = 0,
    @ColumnInfo(name = "published_at_epoch_ms") val publishedAtEpochMs: Long? = null,
    val synced: Boolean = false
)

@Entity(
    tableName = "academic_audit_logs",
    indices = [
        Index("entity_type"),
        Index("entity_id"),
        Index("timestamp_epoch_ms")
    ]
)
data class AcademicAuditLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val action: String,
    @ColumnInfo(name = "actor_uid") val actorUid: String,
    @ColumnInfo(name = "actor_role") val actorRole: String,
    @ColumnInfo(name = "previous_value") val previousValue: String = "",
    @ColumnInfo(name = "new_value") val newValue: String = "",
    val reason: String = "",
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val synced: Boolean = false
)
