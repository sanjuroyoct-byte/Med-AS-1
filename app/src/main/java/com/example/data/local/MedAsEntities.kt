package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "academic_years")
data class AcademicYearEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "short_label") val shortLabel: String,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "is_tm_prioritized") val isTmPrioritized: Boolean,
    val description: String
)

@Entity(
    tableName = "subjects",
    foreignKeys = [
        ForeignKey(
            entity = AcademicYearEntity::class,
            parentColumns = ["id"],
            childColumns = ["year_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("year_id")]
)
data class SubjectEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "year_id") val yearId: String,
    val name: String,
    @ColumnInfo(name = "short_code") val shortCode: String,
    val description: String,
    @ColumnInfo(name = "is_tm_supported") val isTmSupported: Boolean,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean,
    @ColumnInfo(name = "order_index") val orderIndex: Int
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subject_id")]
)
data class ChapterEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    val title: String,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean
)

@Entity(
    tableName = "topics",
    foreignKeys = [
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapter_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chapter_id")]
)
data class TopicEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "chapter_id") val chapterId: String,
    val title: String,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "is_high_yield_focus") val isHighYieldFocus: Boolean = false
)

@Entity(
    tableName = "tm_import_batches",
    indices = [Index("subject_id")]
)
data class TmImportBatchEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "source_title") val sourceTitle: String,
    val edition: String,
    @ColumnInfo(name = "total_questions_parsed") val totalQuestionsParsed: Int,
    @ColumnInfo(name = "imported_at_epoch_ms") val importedAtEpochMs: Long,
    @ColumnInfo(name = "is_bundled_official") val isBundledOfficial: Boolean
)

@Entity(
    tableName = "questions",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ChapterEntity::class,
            parentColumns = ["id"],
            childColumns = ["chapter_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("subject_id"),
        Index("chapter_id"),
        Index("topic_id"),
        Index("import_batch_id"),
        Index("normalized_key")
    ]
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "chapter_id") val chapterId: String,
    @ColumnInfo(name = "topic_id") val topicId: String?,
    @ColumnInfo(name = "import_batch_id") val importBatchId: String?,
    @ColumnInfo(name = "source_type") val sourceType: String,
    @ColumnInfo(name = "original_text") val originalText: String,
    @ColumnInfo(name = "normalized_key") val normalizedKey: String,
    @ColumnInfo(name = "question_type") val questionType: String,
    @ColumnInfo(name = "star_count") val starCount: Int,
    @ColumnInfo(name = "original_star_mark") val originalStarMark: String,
    @ColumnInfo(name = "importance_label") val importanceLabel: String,
    @ColumnInfo(name = "marks_hint") val marksHint: String?,
    val remarks: String?,
    @ColumnInfo(name = "category_tags") val categoryTags: String,
    @ColumnInfo(name = "source_page") val sourcePage: Int,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "answer_status") val answerStatus: String,
    @ColumnInfo(name = "is_bookmarked") val isBookmarked: Boolean = false,
    @ColumnInfo(name = "is_asram_first_internal") val isAsramFirstInternal: Boolean = false
)

@Entity(
    tableName = "question_links",
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["question_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["related_question_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("question_id"),
        Index("related_question_id")
    ]
)
data class QuestionLinkEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "related_question_id") val relatedQuestionId: String,
    @ColumnInfo(name = "link_type") val linkType: String,
    @ColumnInfo(name = "similarity_score") val similarityScore: Float,
    val note: String
)

@Entity(
    tableName = "smart_exam_notes",
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["question_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("question_id"),
        Index(value = ["question_id", "marks"], unique = true)
    ]
)
data class SmartExamNoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "question_id") val questionId: String,
    val marks: Int,
    @ColumnInfo(name = "level1_understand") val level1Understand: String,
    @ColumnInfo(name = "level2_learn") val level2Learn: String,
    @ColumnInfo(name = "sections_json") val sectionsJson: String,
    @ColumnInfo(name = "comparison_tables_json") val comparisonTablesJson: String,
    @ColumnInfo(name = "flowchart_json") val flowchartJson: String?,
    @ColumnInfo(name = "diagrams_json") val diagramsJson: String,
    @ColumnInfo(name = "viva_pearls_json") val vivaPearlsJson: String,
    @ColumnInfo(name = "is_verified") val isVerified: Boolean = false,
    @ColumnInfo(name = "generated_at_epoch_ms") val generatedAtEpochMs: Long,
    @ColumnInfo(name = "original_question") val originalQuestion: String = "",
    @ColumnInfo(name = "subject_name") val subjectName: String = "",
    @ColumnInfo(name = "chapter_title") val chapterTitle: String = "",
    @ColumnInfo(name = "diagram_refs_json") val diagramRefsJson: String = "[]",
    @ColumnInfo(name = "content_version") val contentVersion: Int = 1,
    @ColumnInfo(name = "generation_status") val generationStatus: String = "READY_COMPLETE",
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "verified_backup_json") val verifiedBackupJson: String? = null,
    @ColumnInfo(name = "subject_id") val subjectId: String = "",
    @ColumnInfo(name = "syllabus_version") val syllabusVersion: String = "syllabus_v1",
    @ColumnInfo(name = "question_fingerprint") val questionFingerprint: String = "",
    @ColumnInfo(name = "relevance_status") val relevanceStatus: String = "VERIFIED",
    @ColumnInfo(name = "validation_note") val validationNote: String? = null
)

@Entity(
    tableName = "note_prep_queue",
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["question_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("question_id"),
        Index(value = ["question_id", "marks"], unique = true),
        Index(value = ["priority_tier", "status"])
    ]
)
data class NotePrepQueueEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "question_id") val questionId: String,
    val marks: Int,
    @ColumnInfo(name = "priority_tier") val priorityTier: Int,
    @ColumnInfo(name = "priority_score") val priorityScore: Int,
    val status: String,
    @ColumnInfo(name = "attempt_count") val attemptCount: Int = 0,
    @ColumnInfo(name = "last_error") val lastError: String? = null,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long
)

@Entity(
    tableName = "study_plan_tasks",
    indices = [
        Index("scheduled_date_epoch_day"),
        Index("subject_id"),
        Index("question_id")
    ]
)
data class StudyPlanTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "subject_id") val subjectId: String? = null,
    @ColumnInfo(name = "subject_name") val subjectName: String = "",
    @ColumnInfo(name = "question_id") val questionId: String? = null,
    @ColumnInfo(name = "plan_period") val planPeriod: String = "DAILY",
    @ColumnInfo(name = "scheduled_date_epoch_day") val scheduledDateEpochDay: Long,
    @ColumnInfo(name = "target_minutes") val targetMinutes: Int = 30,
    @ColumnInfo(name = "is_completed") val isCompleted: Boolean = false,
    @ColumnInfo(name = "reminder_enabled") val reminderEnabled: Boolean = false,
    @ColumnInfo(name = "reminder_hour") val reminderHour: Int = 19,
    @ColumnInfo(name = "reminder_minute") val reminderMinute: Int = 0,
    val notes: String = "",
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "completed_at_epoch_ms") val completedAtEpochMs: Long? = null
)

@Entity(
    tableName = "flashcards",
    indices = [
        Index("next_review_at_epoch_ms"),
        Index("subject_id"),
        Index("question_id")
    ]
)
data class FlashcardEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "question_id") val questionId: String? = null,
    @ColumnInfo(name = "subject_id") val subjectId: String? = null,
    @ColumnInfo(name = "subject_name") val subjectName: String = "",
    @ColumnInfo(name = "chapter_title") val chapterTitle: String = "",
    @ColumnInfo(name = "front_prompt") val frontPrompt: String,
    @ColumnInfo(name = "back_answer") val backAnswer: String,
    @ColumnInfo(name = "diagram_json") val diagramJson: String? = null,
    @ColumnInfo(name = "is_difficult") val isDifficult: Boolean = false,
    val repetitions: Int = 0,
    @ColumnInfo(name = "interval_days") val intervalDays: Int = 0,
    @ColumnInfo(name = "ease_factor") val easeFactor: Float = 2.5f,
    @ColumnInfo(name = "next_review_at_epoch_ms") val nextReviewAtEpochMs: Long,
    @ColumnInfo(name = "last_reviewed_at_epoch_ms") val lastReviewedAtEpochMs: Long? = null,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long
)

@Entity(
    tableName = "revision_book_entries",
    foreignKeys = [
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["question_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["question_id"], unique = true),
        Index("subject_id")
    ]
)
data class RevisionBookEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "original_question") val originalQuestion: String,
    val marks: Int = 5,
    @ColumnInfo(name = "personal_notes") val personalNotes: String = "",
    @ColumnInfo(name = "saved_at_epoch_ms") val savedAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long
)

@Entity(
    tableName = "practical_viva_stations",
    indices = [
        Index("subject_id"),
        Index("category")
    ]
)
data class PracticalVivaStationEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    val category: String,
    val title: String,
    @ColumnInfo(name = "scenario_summary") val scenarioSummary: String,
    @ColumnInfo(name = "identification_clues_json") val identificationCluesJson: String,
    @ColumnInfo(name = "questions_json") val questionsJson: String,
    @ColumnInfo(name = "diagram_json") val diagramJson: String? = null,
    @ColumnInfo(name = "is_mastered") val isMastered: Boolean = false,
    @ColumnInfo(name = "is_custom_or_ai") val isCustomOrAi: Boolean = false,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long
)

@Entity(
    tableName = "timed_exam_attempts",
    indices = [
        Index("subject_id"),
        Index("completed_at_epoch_ms")
    ]
)
data class TimedExamAttemptEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "subject_id") val subjectId: String? = null,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "total_marks") val totalMarks: Int,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int,
    @ColumnInfo(name = "scored_marks") val scoredMarks: Int,
    @ColumnInfo(name = "completed_at_epoch_ms") val completedAtEpochMs: Long,
    @ColumnInfo(name = "items_json") val itemsJson: String
)
