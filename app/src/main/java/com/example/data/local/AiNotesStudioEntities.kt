package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ai_study_material_packages",
    indices = [
        Index("subject_id"),
        Index("linked_schedule_topic_id"),
        Index("workflow_status"),
        Index("updated_at_epoch_ms")
    ]
)
data class StudyMaterialPackageEntity(
    @PrimaryKey @ColumnInfo(name = "package_id") val packageId: String,
    @ColumnInfo(name = "mbbs_year_id") val mbbsYearId: String,
    @ColumnInfo(name = "mbbs_year_label") val mbbsYearLabel: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "unit_title") val unitTitle: String = "",
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "topic_title") val topicTitle: String,
    @ColumnInfo(name = "subtopic_title") val subtopicTitle: String = "",
    @ColumnInfo(name = "linked_schedule_topic_id") val linkedScheduleTopicId: String? = null,
    @ColumnInfo(name = "linked_syllabus_topic_id") val linkedSyllabusTopicId: String? = null,
    @ColumnInfo(name = "source_type") val sourceType: String = "HANDWRITTEN_NOTES",
    @ColumnInfo(name = "workflow_status") val workflowStatus: String = "UPLOADED",
    @ColumnInfo(name = "version_number") val versionNumber: Int = 1,
    @ColumnInfo(name = "pages_json") val pagesJson: String = "[]",
    @ColumnInfo(name = "ocr_extraction_json") val ocrExtractionJson: String? = null,
    @ColumnInfo(name = "exam_notes_json") val examNotesJson: String? = null,
    @ColumnInfo(name = "configured_mark_patterns_json") val configuredMarkPatternsJson: String = "[2,5,10,15]",
    @ColumnInfo(name = "storage_notice") val storageNotice: String = "",
    @ColumnInfo(name = "created_by_admin_uid") val createdByAdminUid: String,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "approved_by_admin_uid") val approvedByAdminUid: String? = null,
    @ColumnInfo(name = "approved_at_epoch_ms") val approvedAtEpochMs: Long? = null,
    @ColumnInfo(name = "published_at_epoch_ms") val publishedAtEpochMs: Long? = null,
    @ColumnInfo(name = "withdrawn_at_epoch_ms") val withdrawnAtEpochMs: Long? = null,
    @ColumnInfo(name = "withdrawn_reason") val withdrawnReason: String = "",
    val synced: Boolean = false
)

@Entity(
    tableName = "ai_study_material_versions",
    indices = [
        Index("package_id"),
        Index("timestamp_epoch_ms")
    ]
)
data class StudyMaterialVersionEntity(
    @PrimaryKey @ColumnInfo(name = "version_id") val versionId: String,
    @ColumnInfo(name = "package_id") val packageId: String,
    @ColumnInfo(name = "version_number") val versionNumber: Int,
    val action: String,
    @ColumnInfo(name = "actor_uid") val actorUid: String,
    @ColumnInfo(name = "actor_name") val actorName: String,
    val summary: String,
    @ColumnInfo(name = "snapshot_json") val snapshotJson: String = "",
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "ai_studio_flashcards",
    indices = [
        Index("package_id"),
        Index("linked_schedule_topic_id"),
        Index("is_published"),
        Index("next_review_at_epoch_ms")
    ]
)
data class StudioFlashcardEntity(
    @PrimaryKey @ColumnInfo(name = "card_id") val cardId: String,
    @ColumnInfo(name = "package_id") val packageId: String,
    @ColumnInfo(name = "linked_schedule_topic_id") val linkedScheduleTopicId: String? = null,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "topic_title") val topicTitle: String,
    val category: String = "QA_CARD",
    @ColumnInfo(name = "front_question") val frontQuestion: String,
    @ColumnInfo(name = "back_answer") val backAnswer: String,
    @ColumnInfo(name = "source_page_ref") val sourcePageRef: Int? = null,
    @ColumnInfo(name = "uploaded_source_basis") val uploadedSourceBasis: String = "",
    @ColumnInfo(name = "is_ai_supplementary") val isAiSupplementary: Boolean = false,
    @ColumnInfo(name = "is_published") val isPublished: Boolean = false,
    @ColumnInfo(name = "is_difficult") val isDifficult: Boolean = false,
    val repetitions: Int = 0,
    @ColumnInfo(name = "interval_days") val intervalDays: Int = 0,
    @ColumnInfo(name = "ease_factor") val easeFactor: Float = 2.5f,
    @ColumnInfo(name = "lapse_count") val lapseCount: Int = 0,
    @ColumnInfo(name = "next_review_at_epoch_ms") val nextReviewAtEpochMs: Long,
    @ColumnInfo(name = "last_reviewed_at_epoch_ms") val lastReviewedAtEpochMs: Long? = null,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    val synced: Boolean = false
)

@Entity(
    tableName = "student_topic_material_progress",
    indices = [
        Index(value = ["student_uid", "package_id"], unique = true),
        Index("schedule_topic_id")
    ]
)
data class StudentTopicMaterialProgressEntity(
    @PrimaryKey @ColumnInfo(name = "progress_id") val progressId: String,
    @ColumnInfo(name = "student_uid") val studentUid: String,
    @ColumnInfo(name = "package_id") val packageId: String,
    @ColumnInfo(name = "schedule_topic_id") val scheduleTopicId: String? = null,
    @ColumnInfo(name = "notes_revised") val notesRevised: Boolean = false,
    @ColumnInfo(name = "original_notes_viewed") val originalNotesViewed: Boolean = false,
    @ColumnInfo(name = "mark_wise_practiced_count") val markWisePracticedCount: Int = 0,
    @ColumnInfo(name = "recall_questions_answered") val recallQuestionsAnswered: Int = 0,
    @ColumnInfo(name = "flashcards_reviewed_count") val flashcardsReviewedCount: Int = 0,
    @ColumnInfo(name = "revision_count") val revisionCount: Int = 0,
    @ColumnInfo(name = "last_studied_at_epoch_ms") val lastStudiedAtEpochMs: Long,
    val synced: Boolean = false
)
