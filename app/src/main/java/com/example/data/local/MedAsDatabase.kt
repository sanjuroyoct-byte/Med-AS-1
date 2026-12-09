package com.example.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        AcademicYearEntity::class,
        SubjectEntity::class,
        ChapterEntity::class,
        TopicEntity::class,
        TmImportBatchEntity::class,
        QuestionEntity::class,
        QuestionLinkEntity::class,
        SmartExamNoteEntity::class,
        NotePrepQueueEntity::class,
        StudyPlanTaskEntity::class,
        FlashcardEntity::class,
        RevisionBookEntryEntity::class,
        PracticalVivaStationEntity::class,
        TimedExamAttemptEntity::class,
        NeetPgQuestionAttemptEntity::class,
        NeetPgMockAttemptEntity::class,
        ClinicalCaseProgressEntity::class,
        SpotterAttemptEntity::class,
        PharmaMasteryEntity::class,
        StudySessionLogEntity::class,
        OfflineDownloadPackEntity::class,
        DailyScheduleTopicEntity::class,
        DailyTheoryTestEntity::class,
        FormalExaminationEntity::class,
        AssessmentSubmissionEntity::class,
        AcademicAuditLogEntity::class,
        ParentProfileEntity::class,
        StudentProfileEntity::class,
        ParentInvitationEntity::class,
        ParentLinkRequestEntity::class,
        ParentStudentLinkEntity::class,
        AccessAuditLogEntity::class,
        ParentAdminMessageEntity::class,
        ParentNotificationPrefsEntity::class,
        ParentDailyReviewEntity::class,
        DailyScheduleUnlockControlEntity::class,
        ParentReviewConfigEntity::class,
        StudyMaterialPackageEntity::class,
        StudyMaterialVersionEntity::class,
        StudioFlashcardEntity::class,
        StudentTopicMaterialProgressEntity::class,
        EvaluationVersionEntity::class,
        MistakeNotebookEntryEntity::class,
        com.example.data.visualstudio.VisualStudioPackageEntity::class,
        com.example.data.visualstudio.VisualStudioProgressEntity::class,
        com.example.data.checklist.QuestionChecklistProgressEntity::class
    ],
    version = 16,
    exportSchema = false
)
abstract class MedAsDatabase : RoomDatabase() {
    abstract fun medAsDao(): MedAsDao
    abstract fun learningDao(): MedAsLearningDao
    abstract fun academicAssessmentDao(): AcademicAssessmentDao
    abstract fun parentLinkingDao(): ParentLinkingDao
    abstract fun aiNotesStudioDao(): AiNotesStudioDao
    abstract fun postTestReviewDao(): PostTestReviewDao
    abstract fun visualStudioDao(): com.example.data.visualstudio.VisualStudioDao
    abstract fun questionChecklistDao(): com.example.data.checklist.QuestionChecklistDao

    companion object {
        private const val TAG = "MedAsDatabase"

        @Volatile
        private var INSTANCE: MedAsDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tm_import_batches` (
                        `id` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `source_title` TEXT NOT NULL,
                        `edition` TEXT NOT NULL,
                        `total_questions_parsed` INTEGER NOT NULL,
                        `imported_at_epoch_ms` INTEGER NOT NULL,
                        `is_bundled_official` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_tm_import_batches_subject_id` ON `tm_import_batches` (`subject_id`)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `questions` (
                        `id` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `chapter_id` TEXT NOT NULL,
                        `topic_id` TEXT,
                        `import_batch_id` TEXT,
                        `source_type` TEXT NOT NULL,
                        `original_text` TEXT NOT NULL,
                        `normalized_key` TEXT NOT NULL,
                        `question_type` TEXT NOT NULL,
                        `star_count` INTEGER NOT NULL,
                        `original_star_mark` TEXT NOT NULL,
                        `importance_label` TEXT NOT NULL,
                        `marks_hint` TEXT,
                        `remarks` TEXT,
                        `category_tags` TEXT NOT NULL,
                        `source_page` INTEGER NOT NULL,
                        `order_index` INTEGER NOT NULL,
                        `answer_status` TEXT NOT NULL,
                        `is_bookmarked` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`subject_id`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`chapter_id`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`topic_id`) REFERENCES `topics`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_subject_id` ON `questions` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_chapter_id` ON `questions` (`chapter_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_topic_id` ON `questions` (`topic_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_import_batch_id` ON `questions` (`import_batch_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_normalized_key` ON `questions` (`normalized_key`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `question_links` (
                        `id` TEXT NOT NULL,
                        `question_id` TEXT NOT NULL,
                        `related_question_id` TEXT NOT NULL,
                        `link_type` TEXT NOT NULL,
                        `similarity_score` REAL NOT NULL,
                        `note` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`question_id`) REFERENCES `questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`related_question_id`) REFERENCES `questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_links_question_id` ON `question_links` (`question_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_links_related_question_id` ON `question_links` (`related_question_id`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `smart_exam_notes` (
                        `id` TEXT NOT NULL,
                        `question_id` TEXT NOT NULL,
                        `marks` INTEGER NOT NULL,
                        `level1_understand` TEXT NOT NULL,
                        `level2_learn` TEXT NOT NULL,
                        `sections_json` TEXT NOT NULL,
                        `comparison_tables_json` TEXT NOT NULL,
                        `flowchart_json` TEXT,
                        `diagrams_json` TEXT NOT NULL,
                        `viva_pearls_json` TEXT NOT NULL,
                        `is_verified` INTEGER NOT NULL DEFAULT 0,
                        `generated_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`question_id`) REFERENCES `questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_smart_exam_notes_question_id` ON `smart_exam_notes` (`question_id`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_smart_exam_notes_question_id_marks` ON `smart_exam_notes` (`question_id`, `marks`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `questions` ADD COLUMN `is_asram_first_internal` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `original_question` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `subject_name` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `chapter_title` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `diagram_refs_json` TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `content_version` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `generation_status` TEXT NOT NULL DEFAULT 'READY_COMPLETE'")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `last_error` TEXT")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `verified_backup_json` TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `note_prep_queue` (
                        `id` TEXT NOT NULL,
                        `question_id` TEXT NOT NULL,
                        `marks` INTEGER NOT NULL,
                        `priority_tier` INTEGER NOT NULL,
                        `priority_score` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `attempt_count` INTEGER NOT NULL DEFAULT 0,
                        `last_error` TEXT,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`question_id`) REFERENCES `questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_note_prep_queue_question_id_marks` ON `note_prep_queue` (`question_id`, `marks`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_note_prep_queue_priority_tier_status` ON `note_prep_queue` (`priority_tier`, `status`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_note_prep_queue_question_id` ON `note_prep_queue` (`question_id`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_plan_tasks` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subject_id` TEXT,
                        `subject_name` TEXT NOT NULL DEFAULT '',
                        `question_id` TEXT,
                        `plan_period` TEXT NOT NULL DEFAULT 'DAILY',
                        `scheduled_date_epoch_day` INTEGER NOT NULL,
                        `target_minutes` INTEGER NOT NULL DEFAULT 30,
                        `is_completed` INTEGER NOT NULL DEFAULT 0,
                        `reminder_enabled` INTEGER NOT NULL DEFAULT 0,
                        `reminder_hour` INTEGER NOT NULL DEFAULT 19,
                        `reminder_minute` INTEGER NOT NULL DEFAULT 0,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `completed_at_epoch_ms` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_scheduled_date_epoch_day` ON `study_plan_tasks` (`scheduled_date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_subject_id` ON `study_plan_tasks` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_plan_tasks_question_id` ON `study_plan_tasks` (`question_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `flashcards` (
                        `id` TEXT NOT NULL,
                        `question_id` TEXT,
                        `subject_id` TEXT,
                        `subject_name` TEXT NOT NULL DEFAULT '',
                        `chapter_title` TEXT NOT NULL DEFAULT '',
                        `front_prompt` TEXT NOT NULL,
                        `back_answer` TEXT NOT NULL,
                        `diagram_json` TEXT,
                        `is_difficult` INTEGER NOT NULL DEFAULT 0,
                        `repetitions` INTEGER NOT NULL DEFAULT 0,
                        `interval_days` INTEGER NOT NULL DEFAULT 0,
                        `ease_factor` REAL NOT NULL DEFAULT 2.5,
                        `next_review_at_epoch_ms` INTEGER NOT NULL,
                        `last_reviewed_at_epoch_ms` INTEGER,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_next_review_at_epoch_ms` ON `flashcards` (`next_review_at_epoch_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_subject_id` ON `flashcards` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_flashcards_question_id` ON `flashcards` (`question_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `revision_book_entries` (
                        `id` TEXT NOT NULL,
                        `question_id` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `chapter_title` TEXT NOT NULL,
                        `original_question` TEXT NOT NULL,
                        `marks` INTEGER NOT NULL DEFAULT 5,
                        `personal_notes` TEXT NOT NULL DEFAULT '',
                        `saved_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`question_id`) REFERENCES `questions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_revision_book_entries_question_id` ON `revision_book_entries` (`question_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_revision_book_entries_subject_id` ON `revision_book_entries` (`subject_id`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `practical_viva_stations` (
                        `id` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `scenario_summary` TEXT NOT NULL,
                        `identification_clues_json` TEXT NOT NULL,
                        `questions_json` TEXT NOT NULL,
                        `diagram_json` TEXT,
                        `is_mastered` INTEGER NOT NULL DEFAULT 0,
                        `is_custom_or_ai` INTEGER NOT NULL DEFAULT 0,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_practical_viva_stations_subject_id` ON `practical_viva_stations` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_practical_viva_stations_category` ON `practical_viva_stations` (`category`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `timed_exam_attempts` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subject_id` TEXT,
                        `subject_name` TEXT NOT NULL,
                        `total_marks` INTEGER NOT NULL,
                        `duration_minutes` INTEGER NOT NULL,
                        `scored_marks` INTEGER NOT NULL,
                        `completed_at_epoch_ms` INTEGER NOT NULL,
                        `items_json` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timed_exam_attempts_subject_id` ON `timed_exam_attempts` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_timed_exam_attempts_completed_at_epoch_ms` ON `timed_exam_attempts` (`completed_at_epoch_ms`)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `neet_pg_question_attempts` (
                        `question_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `topic_tag` TEXT NOT NULL DEFAULT '',
                        `selected_option` INTEGER NOT NULL,
                        `is_correct` INTEGER NOT NULL,
                        `time_spent_sec` INTEGER NOT NULL DEFAULT 0,
                        `attempted_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`question_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_neet_pg_question_attempts_subject_name` ON `neet_pg_question_attempts` (`subject_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_neet_pg_question_attempts_attempted_at_epoch_ms` ON `neet_pg_question_attempts` (`attempted_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `neet_pg_mock_attempts` (
                        `id` TEXT NOT NULL,
                        `mode_title` TEXT NOT NULL,
                        `subject_filter` TEXT NOT NULL,
                        `total_questions` INTEGER NOT NULL,
                        `correct_count` INTEGER NOT NULL,
                        `wrong_count` INTEGER NOT NULL,
                        `skipped_count` INTEGER NOT NULL,
                        `score_marks` INTEGER NOT NULL,
                        `max_marks` INTEGER NOT NULL,
                        `duration_minutes` INTEGER NOT NULL,
                        `completed_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_neet_pg_mock_attempts_completed_at_epoch_ms` ON `neet_pg_mock_attempts` (`completed_at_epoch_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_neet_pg_mock_attempts_subject_filter` ON `neet_pg_mock_attempts` (`subject_filter`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clinical_case_progress` (
                        `case_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `current_step` INTEGER NOT NULL DEFAULT 0,
                        `is_completed` INTEGER NOT NULL DEFAULT 0,
                        `score_percent` INTEGER NOT NULL DEFAULT 0,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`case_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_case_progress_subject_name` ON `clinical_case_progress` (`subject_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_case_progress_updated_at_epoch_ms` ON `clinical_case_progress` (`updated_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `spotter_attempts` (
                        `spotter_id` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `is_correct` INTEGER NOT NULL,
                        `attempted_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`spotter_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_spotter_attempts_category` ON `spotter_attempts` (`category`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_spotter_attempts_attempted_at_epoch_ms` ON `spotter_attempts` (`attempted_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pharma_mastery` (
                        `drug_id` TEXT NOT NULL,
                        `drug_class` TEXT NOT NULL,
                        `is_mastered` INTEGER NOT NULL DEFAULT 0,
                        `is_bookmarked` INTEGER NOT NULL DEFAULT 0,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        PRIMARY KEY(`drug_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pharma_mastery_drug_class` ON `pharma_mastery` (`drug_class`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `study_session_logs` (
                        `id` TEXT NOT NULL,
                        `module_type` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `duration_minutes` INTEGER NOT NULL,
                        `logged_date_epoch_day` INTEGER NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_session_logs_logged_date_epoch_day` ON `study_session_logs` (`logged_date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_study_session_logs_module_type` ON `study_session_logs` (`module_type`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `offline_download_packs` (
                        `pack_id` TEXT NOT NULL,
                        `pack_type` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `item_count` INTEGER NOT NULL,
                        `cached_bytes_estimate` INTEGER NOT NULL,
                        `downloaded_at_epoch_ms` INTEGER NOT NULL,
                        `is_downloaded` INTEGER NOT NULL DEFAULT 1,
                        PRIMARY KEY(`pack_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_download_packs_subject_id` ON `offline_download_packs` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_download_packs_pack_type` ON `offline_download_packs` (`pack_type`)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_schedule_topics` (
                        `id` TEXT NOT NULL,
                        `scheduled_date_epoch_day` INTEGER NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `chapter_title` TEXT NOT NULL,
                        `topic_title` TEXT NOT NULL,
                        `subtopics_json` TEXT NOT NULL DEFAULT '[]',
                        `expected_minutes` INTEGER NOT NULL DEFAULT 45,
                        `is_mandatory` INTEGER NOT NULL DEFAULT 1,
                        `status` TEXT NOT NULL DEFAULT 'NOT_STARTED',
                        `completed_at_epoch_ms` INTEGER,
                        `completed_by_uid` TEXT,
                        `last_modified_at_epoch_ms` INTEGER NOT NULL,
                        `last_modified_by_uid` TEXT NOT NULL DEFAULT '',
                        `last_modification_reason` TEXT NOT NULL DEFAULT '',
                        `reminder_enabled` INTEGER NOT NULL DEFAULT 0,
                        `reminder_hour` INTEGER NOT NULL DEFAULT 19,
                        `reminder_minute` INTEGER NOT NULL DEFAULT 0,
                        `order_index` INTEGER NOT NULL DEFAULT 0,
                        `assigned_student_uid` TEXT NOT NULL DEFAULT 'ALL',
                        `created_by_admin_uid` TEXT NOT NULL DEFAULT '',
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_schedule_topics_scheduled_date_epoch_day` ON `daily_schedule_topics` (`scheduled_date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_schedule_topics_subject_id` ON `daily_schedule_topics` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_schedule_topics_status` ON `daily_schedule_topics` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_theory_tests` (
                        `id` TEXT NOT NULL,
                        `scheduled_date_epoch_day` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `subject_names_json` TEXT NOT NULL DEFAULT '[]',
                        `topic_ids_json` TEXT NOT NULL DEFAULT '[]',
                        `topic_titles_json` TEXT NOT NULL DEFAULT '[]',
                        `total_marks` INTEGER NOT NULL DEFAULT 25,
                        `passing_marks` INTEGER NOT NULL DEFAULT 13,
                        `duration_minutes` INTEGER NOT NULL DEFAULT 45,
                        `question_count` INTEGER NOT NULL DEFAULT 4,
                        `instructions` TEXT NOT NULL DEFAULT '',
                        `questions_json` TEXT NOT NULL DEFAULT '[]',
                        `configured_by_admin_uid` TEXT NOT NULL DEFAULT '',
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_theory_tests_scheduled_date_epoch_day` ON `daily_theory_tests` (`scheduled_date_epoch_day`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `formal_examinations` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `exam_date_epoch_day` INTEGER NOT NULL,
                        `window_start_epoch_ms` INTEGER NOT NULL,
                        `window_end_epoch_ms` INTEGER NOT NULL,
                        `duration_minutes` INTEGER NOT NULL DEFAULT 180,
                        `max_marks` INTEGER NOT NULL DEFAULT 100,
                        `passing_marks` INTEGER NOT NULL DEFAULT 50,
                        `instructions` TEXT NOT NULL DEFAULT '',
                        `questions_json` TEXT NOT NULL DEFAULT '[]',
                        `lifecycle_state` TEXT NOT NULL DEFAULT 'DRAFT',
                        `status_reason` TEXT NOT NULL DEFAULT '',
                        `allow_retake_uids_json` TEXT NOT NULL DEFAULT '[]',
                        `created_by_admin_uid` TEXT NOT NULL DEFAULT '',
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_formal_examinations_exam_date_epoch_day` ON `formal_examinations` (`exam_date_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_formal_examinations_lifecycle_state` ON `formal_examinations` (`lifecycle_state`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_formal_examinations_subject_id` ON `formal_examinations` (`subject_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `assessment_submissions` (
                        `id` TEXT NOT NULL,
                        `assessment_kind` TEXT NOT NULL,
                        `assessment_id` TEXT NOT NULL,
                        `assessment_title` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `scheduled_date_epoch_day` INTEGER NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `attempt_number` INTEGER NOT NULL DEFAULT 1,
                        `status` TEXT NOT NULL DEFAULT 'IN_PROGRESS',
                        `started_at_epoch_ms` INTEGER NOT NULL,
                        `submitted_at_epoch_ms` INTEGER,
                        `receipt_code` TEXT NOT NULL DEFAULT '',
                        `answers_json` TEXT NOT NULL DEFAULT '[]',
                        `uploaded_sheets_json` TEXT NOT NULL DEFAULT '[]',
                        `ai_evaluation_json` TEXT,
                        `admin_review_json` TEXT,
                        `max_marks` INTEGER NOT NULL DEFAULT 25,
                        `ai_provisional_marks` REAL,
                        `final_approved_marks` REAL,
                        `is_published_to_student` INTEGER NOT NULL DEFAULT 0,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_submissions_assessment_kind` ON `assessment_submissions` (`assessment_kind`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_submissions_assessment_id` ON `assessment_submissions` (`assessment_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_submissions_student_uid` ON `assessment_submissions` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_submissions_status` ON `assessment_submissions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_assessment_submissions_scheduled_date_epoch_day` ON `assessment_submissions` (`scheduled_date_epoch_day`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `academic_audit_logs` (
                        `id` TEXT NOT NULL,
                        `entity_type` TEXT NOT NULL,
                        `entity_id` TEXT NOT NULL,
                        `action` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `previous_value` TEXT NOT NULL DEFAULT '',
                        `new_value` TEXT NOT NULL DEFAULT '',
                        `reason` TEXT NOT NULL DEFAULT '',
                        `timestamp_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_academic_audit_logs_entity_type` ON `academic_audit_logs` (`entity_type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_academic_audit_logs_entity_id` ON `academic_audit_logs` (`entity_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_academic_audit_logs_timestamp_epoch_ms` ON `academic_audit_logs` (`timestamp_epoch_ms`)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_profiles` (
                        `parent_uid` TEXT NOT NULL,
                        `full_name` TEXT NOT NULL,
                        `email` TEXT NOT NULL DEFAULT '',
                        `phone_number` TEXT NOT NULL DEFAULT '',
                        `verified_contact` TEXT NOT NULL DEFAULT '',
                        `auth_provider` TEXT NOT NULL DEFAULT 'EMAIL',
                        `is_contact_verified` INTEGER NOT NULL DEFAULT 0,
                        `active_link_count` INTEGER NOT NULL DEFAULT 0,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`parent_uid`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_profiles_verified_contact` ON `parent_profiles` (`verified_contact`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `student_profiles` (
                        `student_uid` TEXT NOT NULL,
                        `student_code` TEXT NOT NULL,
                        `full_name` TEXT NOT NULL,
                        `email` TEXT NOT NULL DEFAULT '',
                        `college_name` TEXT NOT NULL DEFAULT '',
                        `academic_year_label` TEXT NOT NULL DEFAULT '',
                        `batch_label` TEXT NOT NULL DEFAULT '',
                        `is_active` INTEGER NOT NULL DEFAULT 1,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`student_uid`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_student_profiles_student_code` ON `student_profiles` (`student_code`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_student_profiles_email` ON `student_profiles` (`email`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_invitations` (
                        `invitation_id` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_code` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `code_hash` TEXT NOT NULL,
                        `code_hint` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                        `single_use` INTEGER NOT NULL DEFAULT 1,
                        `created_by_admin_uid` TEXT NOT NULL,
                        `created_by_admin_email` TEXT NOT NULL DEFAULT '',
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `expires_at_epoch_ms` INTEGER NOT NULL,
                        `redeemed_by_parent_uid` TEXT,
                        `redeemed_at_epoch_ms` INTEGER,
                        `revoked_by_admin_uid` TEXT,
                        `revoked_at_epoch_ms` INTEGER,
                        `revoke_reason` TEXT NOT NULL DEFAULT '',
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`invitation_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_parent_invitations_code_hash` ON `parent_invitations` (`code_hash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_invitations_student_uid` ON `parent_invitations` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_invitations_status` ON `parent_invitations` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_invitations_expires_at_epoch_ms` ON `parent_invitations` (`expires_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_link_requests` (
                        `request_id` TEXT NOT NULL,
                        `invitation_id` TEXT NOT NULL,
                        `invitation_code_hint` TEXT NOT NULL,
                        `parent_uid` TEXT NOT NULL,
                        `parent_name` TEXT NOT NULL,
                        `parent_verified_contact` TEXT NOT NULL,
                        `parent_auth_provider` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_code` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `relationship` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `requested_at_epoch_ms` INTEGER NOT NULL,
                        `reviewed_at_epoch_ms` INTEGER,
                        `reviewed_by_admin_uid` TEXT,
                        `reviewed_by_admin_email` TEXT NOT NULL DEFAULT '',
                        `review_notes` TEXT NOT NULL DEFAULT '',
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`request_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_link_requests_invitation_id` ON `parent_link_requests` (`invitation_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_link_requests_parent_uid` ON `parent_link_requests` (`parent_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_link_requests_student_uid` ON `parent_link_requests` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_link_requests_status` ON `parent_link_requests` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_link_requests_requested_at_epoch_ms` ON `parent_link_requests` (`requested_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_student_links` (
                        `link_id` TEXT NOT NULL,
                        `parent_uid` TEXT NOT NULL,
                        `parent_name` TEXT NOT NULL,
                        `parent_verified_contact` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_code` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `relationship` TEXT NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'ACTIVE',
                        `approved_by_admin_uid` TEXT NOT NULL,
                        `approved_at_epoch_ms` INTEGER NOT NULL,
                        `source_invitation_id` TEXT NOT NULL,
                        `source_request_id` TEXT NOT NULL,
                        `revoked_by_admin_uid` TEXT,
                        `revoked_at_epoch_ms` INTEGER,
                        `revoke_reason` TEXT NOT NULL DEFAULT '',
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`link_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_student_links_parent_uid` ON `parent_student_links` (`parent_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_student_links_student_uid` ON `parent_student_links` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_student_links_status` ON `parent_student_links` (`status`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_parent_student_links_parent_uid_student_uid` ON `parent_student_links` (`parent_uid`, `student_uid`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `access_audit_logs` (
                        `log_id` TEXT NOT NULL,
                        `action` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_role` TEXT NOT NULL,
                        `target_student_uid` TEXT NOT NULL DEFAULT '',
                        `target_parent_uid` TEXT NOT NULL DEFAULT '',
                        `invitation_id` TEXT NOT NULL DEFAULT '',
                        `request_id` TEXT NOT NULL DEFAULT '',
                        `link_id` TEXT NOT NULL DEFAULT '',
                        `details` TEXT NOT NULL DEFAULT '',
                        `timestamp_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`log_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_access_audit_logs_action` ON `access_audit_logs` (`action`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_access_audit_logs_actor_uid` ON `access_audit_logs` (`actor_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_access_audit_logs_target_student_uid` ON `access_audit_logs` (`target_student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_access_audit_logs_target_parent_uid` ON `access_audit_logs` (`target_parent_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_access_audit_logs_timestamp_epoch_ms` ON `access_audit_logs` (`timestamp_epoch_ms`)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_admin_messages` (
                        `message_id` TEXT NOT NULL,
                        `thread_id` TEXT NOT NULL,
                        `parent_uid` TEXT NOT NULL,
                        `parent_name` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `sender_uid` TEXT NOT NULL,
                        `sender_role` TEXT NOT NULL,
                        `sender_name` TEXT NOT NULL,
                        `subject` TEXT NOT NULL DEFAULT '',
                        `body` TEXT NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `is_read_by_admin` INTEGER NOT NULL DEFAULT 0,
                        `is_read_by_parent` INTEGER NOT NULL DEFAULT 0,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`message_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_admin_messages_thread_id` ON `parent_admin_messages` (`thread_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_admin_messages_parent_uid` ON `parent_admin_messages` (`parent_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_admin_messages_student_uid` ON `parent_admin_messages` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_admin_messages_created_at_epoch_ms` ON `parent_admin_messages` (`created_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_notification_prefs` (
                        `parent_uid` TEXT NOT NULL,
                        `daily_schedule_completed` INTEGER NOT NULL DEFAULT 1,
                        `daily_test_submitted` INTEGER NOT NULL DEFAULT 1,
                        `formal_exam_completed` INTEGER NOT NULL DEFAULT 1,
                        `results_published` INTEGER NOT NULL DEFAULT 1,
                        `missed_tests` INTEGER NOT NULL DEFAULT 1,
                        `overdue_topics` INTEGER NOT NULL DEFAULT 1,
                        `weekly_report_available` INTEGER NOT NULL DEFAULT 1,
                        `updated_at_epoch_ms` INTEGER NOT NULL DEFAULT 0,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`parent_uid`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_daily_reviews` (
                        `review_id` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `student_code` TEXT NOT NULL,
                        `academic_epoch_day` INTEGER NOT NULL,
                        `parent_uid` TEXT NOT NULL,
                        `parent_name` TEXT NOT NULL,
                        `parent_relationship` TEXT NOT NULL,
                        `star_rating` INTEGER NOT NULL,
                        `feedback` TEXT NOT NULL DEFAULT '',
                        `submitted_at_epoch_ms` INTEGER NOT NULL,
                        `is_low_rating` INTEGER NOT NULL DEFAULT 0,
                        `admin_low_rating_reviewed` INTEGER NOT NULL DEFAULT 0,
                        `admin_low_rating_review_note` TEXT NOT NULL DEFAULT '',
                        `admin_reviewed_by_uid` TEXT,
                        `admin_reviewed_at_epoch_ms` INTEGER,
                        `is_admin_corrected` INTEGER NOT NULL DEFAULT 0,
                        `original_star_rating` INTEGER,
                        `original_feedback` TEXT,
                        `correction_reason` TEXT NOT NULL DEFAULT '',
                        `corrected_by_admin_uid` TEXT,
                        `corrected_at_epoch_ms` INTEGER,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`review_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_parent_daily_reviews_student_uid_academic_epoch_day` ON `parent_daily_reviews` (`student_uid`, `academic_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_daily_reviews_parent_uid` ON `parent_daily_reviews` (`parent_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_daily_reviews_student_uid` ON `parent_daily_reviews` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_daily_reviews_academic_epoch_day` ON `parent_daily_reviews` (`academic_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_parent_daily_reviews_is_low_rating` ON `parent_daily_reviews` (`is_low_rating`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_schedule_unlock_controls` (
                        `control_id` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `student_name` TEXT NOT NULL,
                        `previous_academic_epoch_day` INTEGER NOT NULL,
                        `target_epoch_day` INTEGER NOT NULL,
                        `previous_topics_completed` INTEGER NOT NULL DEFAULT 0,
                        `previous_daily_test_submitted` INTEGER NOT NULL DEFAULT 0,
                        `parent_review_submitted` INTEGER NOT NULL DEFAULT 0,
                        `parent_review_id` TEXT,
                        `admin_override_active` INTEGER NOT NULL DEFAULT 0,
                        `override_by_admin_uid` TEXT,
                        `override_by_admin_name` TEXT NOT NULL DEFAULT '',
                        `override_reason` TEXT NOT NULL DEFAULT '',
                        `override_at_epoch_ms` INTEGER,
                        `updated_at_epoch_ms` INTEGER NOT NULL DEFAULT 0,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`control_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_schedule_unlock_controls_student_uid_target_epoch_day` ON `daily_schedule_unlock_controls` (`student_uid`, `target_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_schedule_unlock_controls_student_uid` ON `daily_schedule_unlock_controls` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_schedule_unlock_controls_target_epoch_day` ON `daily_schedule_unlock_controls` (`target_epoch_day`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_daily_schedule_unlock_controls_admin_override_active` ON `daily_schedule_unlock_controls` (`admin_override_active`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `parent_review_settings` (
                        `policy_id` TEXT NOT NULL,
                        `grace_period_hours` INTEGER NOT NULL DEFAULT 12,
                        `low_rating_threshold` INTEGER NOT NULL DEFAULT 2,
                        `updated_by_admin_uid` TEXT NOT NULL DEFAULT '',
                        `updated_at_epoch_ms` INTEGER NOT NULL DEFAULT 0,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`policy_id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_study_material_packages` (
                        `package_id` TEXT NOT NULL,
                        `mbbs_year_id` TEXT NOT NULL,
                        `mbbs_year_label` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `unit_title` TEXT NOT NULL DEFAULT '',
                        `chapter_title` TEXT NOT NULL,
                        `topic_title` TEXT NOT NULL,
                        `subtopic_title` TEXT NOT NULL DEFAULT '',
                        `linked_schedule_topic_id` TEXT,
                        `linked_syllabus_topic_id` TEXT,
                        `source_type` TEXT NOT NULL DEFAULT 'HANDWRITTEN_NOTES',
                        `workflow_status` TEXT NOT NULL DEFAULT 'UPLOADED',
                        `version_number` INTEGER NOT NULL DEFAULT 1,
                        `pages_json` TEXT NOT NULL DEFAULT '[]',
                        `ocr_extraction_json` TEXT,
                        `exam_notes_json` TEXT,
                        `configured_mark_patterns_json` TEXT NOT NULL DEFAULT '[2,5,10,15]',
                        `storage_notice` TEXT NOT NULL DEFAULT '',
                        `created_by_admin_uid` TEXT NOT NULL,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        `approved_by_admin_uid` TEXT,
                        `approved_at_epoch_ms` INTEGER,
                        `published_at_epoch_ms` INTEGER,
                        `withdrawn_at_epoch_ms` INTEGER,
                        `withdrawn_reason` TEXT NOT NULL DEFAULT '',
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`package_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_study_material_packages_subject_id` ON `ai_study_material_packages` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_study_material_packages_linked_schedule_topic_id` ON `ai_study_material_packages` (`linked_schedule_topic_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_study_material_packages_workflow_status` ON `ai_study_material_packages` (`workflow_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_study_material_packages_updated_at_epoch_ms` ON `ai_study_material_packages` (`updated_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_study_material_versions` (
                        `version_id` TEXT NOT NULL,
                        `package_id` TEXT NOT NULL,
                        `version_number` INTEGER NOT NULL,
                        `action` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_name` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `snapshot_json` TEXT NOT NULL DEFAULT '',
                        `timestamp_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`version_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_study_material_versions_package_id` ON `ai_study_material_versions` (`package_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_study_material_versions_timestamp_epoch_ms` ON `ai_study_material_versions` (`timestamp_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_studio_flashcards` (
                        `card_id` TEXT NOT NULL,
                        `package_id` TEXT NOT NULL,
                        `linked_schedule_topic_id` TEXT,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `chapter_title` TEXT NOT NULL,
                        `topic_title` TEXT NOT NULL,
                        `category` TEXT NOT NULL DEFAULT 'QA_CARD',
                        `front_question` TEXT NOT NULL,
                        `back_answer` TEXT NOT NULL,
                        `source_page_ref` INTEGER,
                        `uploaded_source_basis` TEXT NOT NULL DEFAULT '',
                        `is_ai_supplementary` INTEGER NOT NULL DEFAULT 0,
                        `is_published` INTEGER NOT NULL DEFAULT 0,
                        `is_difficult` INTEGER NOT NULL DEFAULT 0,
                        `repetitions` INTEGER NOT NULL DEFAULT 0,
                        `interval_days` INTEGER NOT NULL DEFAULT 0,
                        `ease_factor` REAL NOT NULL DEFAULT 2.5,
                        `lapse_count` INTEGER NOT NULL DEFAULT 0,
                        `next_review_at_epoch_ms` INTEGER NOT NULL,
                        `last_reviewed_at_epoch_ms` INTEGER,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`card_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_studio_flashcards_package_id` ON `ai_studio_flashcards` (`package_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_studio_flashcards_linked_schedule_topic_id` ON `ai_studio_flashcards` (`linked_schedule_topic_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_studio_flashcards_is_published` ON `ai_studio_flashcards` (`is_published`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_studio_flashcards_next_review_at_epoch_ms` ON `ai_studio_flashcards` (`next_review_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `student_topic_material_progress` (
                        `progress_id` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `package_id` TEXT NOT NULL,
                        `schedule_topic_id` TEXT,
                        `notes_revised` INTEGER NOT NULL DEFAULT 0,
                        `original_notes_viewed` INTEGER NOT NULL DEFAULT 0,
                        `mark_wise_practiced_count` INTEGER NOT NULL DEFAULT 0,
                        `recall_questions_answered` INTEGER NOT NULL DEFAULT 0,
                        `flashcards_reviewed_count` INTEGER NOT NULL DEFAULT 0,
                        `revision_count` INTEGER NOT NULL DEFAULT 0,
                        `last_studied_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`progress_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_student_topic_material_progress_student_uid_package_id` ON `student_topic_material_progress` (`student_uid`, `package_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_student_topic_material_progress_schedule_topic_id` ON `student_topic_material_progress` (`schedule_topic_id`)")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `assessment_submissions` ADD COLUMN `original_submission_checksum` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `assessment_submissions` ADD COLUMN `evaluation_version` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `assessment_submissions` ADD COLUMN `published_at_epoch_ms` INTEGER")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `evaluation_versions` (
                        `version_id` TEXT NOT NULL,
                        `submission_id` TEXT NOT NULL,
                        `version_number` INTEGER NOT NULL,
                        `action` TEXT NOT NULL,
                        `actor_uid` TEXT NOT NULL,
                        `actor_name` TEXT NOT NULL DEFAULT '',
                        `actor_role` TEXT NOT NULL DEFAULT 'ADMIN',
                        `ai_provisional_marks` REAL,
                        `final_approved_marks` REAL,
                        `max_marks` REAL NOT NULL DEFAULT 0.0,
                        `is_published` INTEGER NOT NULL DEFAULT 0,
                        `reason` TEXT NOT NULL DEFAULT '',
                        `overall_remarks` TEXT NOT NULL DEFAULT '',
                        `question_overrides_json` TEXT NOT NULL DEFAULT '[]',
                        `timestamp_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`version_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_evaluation_versions_submission_id` ON `evaluation_versions` (`submission_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_evaluation_versions_version_number` ON `evaluation_versions` (`version_number`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_evaluation_versions_timestamp_epoch_ms` ON `evaluation_versions` (`timestamp_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mistake_notebook_entries` (
                        `entry_id` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `submission_id` TEXT NOT NULL,
                        `assessment_kind` TEXT NOT NULL,
                        `assessment_title` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `chapter_title` TEXT NOT NULL DEFAULT '',
                        `topic_title` TEXT NOT NULL DEFAULT '',
                        `question_id` TEXT NOT NULL,
                        `question_text` TEXT NOT NULL,
                        `max_marks` REAL NOT NULL,
                        `awarded_marks` REAL NOT NULL,
                        `original_submitted_answer` TEXT NOT NULL DEFAULT '',
                        `correct_points_json` TEXT NOT NULL DEFAULT '[]',
                        `missing_points_json` TEXT NOT NULL DEFAULT '[]',
                        `incorrect_statements_json` TEXT NOT NULL DEFAULT '[]',
                        `contradictions_json` TEXT NOT NULL DEFAULT '[]',
                        `detailed_explanation` TEXT NOT NULL DEFAULT '',
                        `model_answer` TEXT NOT NULL DEFAULT '',
                        `textbook_reference` TEXT NOT NULL DEFAULT '',
                        `improvement_suggestions_json` TEXT NOT NULL DEFAULT '[]',
                        `mastery_status` TEXT NOT NULL DEFAULT 'NEEDS_REVISION',
                        `revision_count` INTEGER NOT NULL DEFAULT 0,
                        `retry_attempts_json` TEXT NOT NULL DEFAULT '[]',
                        `personal_revision_notes` TEXT NOT NULL DEFAULT '',
                        `last_revised_at_epoch_ms` INTEGER,
                        `created_at_epoch_ms` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`entry_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_notebook_entries_student_uid` ON `mistake_notebook_entries` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_notebook_entries_submission_id` ON `mistake_notebook_entries` (`submission_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_notebook_entries_subject_name` ON `mistake_notebook_entries` (`subject_name`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mistake_notebook_entries_mastery_status` ON `mistake_notebook_entries` (`mastery_status`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mistake_notebook_entries_student_uid_submission_id_question_id` ON `mistake_notebook_entries` (`student_uid`, `submission_id`, `question_id`)")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `subject_id` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `syllabus_version` TEXT NOT NULL DEFAULT 'syllabus_v1'")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `question_fingerprint` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `relevance_status` TEXT NOT NULL DEFAULT 'VERIFIED'")
                db.execSQL("ALTER TABLE `smart_exam_notes` ADD COLUMN `validation_note` TEXT")
                db.execSQL(
                    """
                    UPDATE `smart_exam_notes`
                    SET `subject_id` = COALESCE(
                        (SELECT `subject_id` FROM `questions` WHERE `questions`.`id` = `smart_exam_notes`.`question_id`),
                        ''
                    ),
                    `syllabus_version` = COALESCE(
                        (SELECT `import_batch_id` FROM `questions` WHERE `questions`.`id` = `smart_exam_notes`.`question_id`),
                        'syllabus_v1'
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `visual_studio_packages` (
                        `package_id` TEXT NOT NULL,
                        `subject_id` TEXT NOT NULL,
                        `subject_name` TEXT NOT NULL,
                        `chapter_id` TEXT NOT NULL,
                        `chapter_title` TEXT NOT NULL,
                        `topic_id` TEXT NOT NULL,
                        `topic_title` TEXT NOT NULL,
                        `linked_question_id` TEXT NOT NULL DEFAULT '',
                        `linked_question_text` TEXT NOT NULL DEFAULT '',
                        `payload_json` TEXT NOT NULL,
                        `workflow_status` TEXT NOT NULL DEFAULT 'NEEDS_REVIEW',
                        `has_unverified_diagrams` INTEGER NOT NULL DEFAULT 0,
                        `is_curated_seed` INTEGER NOT NULL DEFAULT 0,
                        `version_number` INTEGER NOT NULL DEFAULT 1,
                        `updated_at_epoch_ms` INTEGER NOT NULL DEFAULT 0,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`package_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_visual_studio_packages_subject_id` ON `visual_studio_packages` (`subject_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_visual_studio_packages_chapter_id` ON `visual_studio_packages` (`chapter_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_visual_studio_packages_workflow_status` ON `visual_studio_packages` (`workflow_status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_visual_studio_packages_updated_at_epoch_ms` ON `visual_studio_packages` (`updated_at_epoch_ms`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `visual_studio_progress` (
                        `package_id` TEXT NOT NULL,
                        `student_uid` TEXT NOT NULL,
                        `mastered_flashcard_ids_json` TEXT NOT NULL DEFAULT '[]',
                        `completed_recall_ids_json` TEXT NOT NULL DEFAULT '[]',
                        `is_topic_completed` INTEGER NOT NULL DEFAULT 0,
                        `last_studied_at_epoch_ms` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`package_id`, `student_uid`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_visual_studio_progress_student_uid` ON `visual_studio_progress` (`student_uid`)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `question_checklist_progress` (
                        `student_uid` TEXT NOT NULL,
                        `question_id` TEXT NOT NULL,
                        `is_completed` INTEGER NOT NULL,
                        `updated_at_epoch_ms` INTEGER NOT NULL,
                        `synced` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`student_uid`, `question_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_checklist_progress_student_uid` ON `question_checklist_progress` (`student_uid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_question_checklist_progress_student_uid_is_completed` ON `question_checklist_progress` (`student_uid`, `is_completed`)")
            }
        }

        fun getInstance(context: Context): MedAsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): MedAsDatabase {
            val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
                Log.e(TAG, "Uncaught exception in MedAsDatabase seeding scope", throwable)
            }
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
            return Room.databaseBuilder(
                appContext,
                MedAsDatabase::class.java,
                "med_as_database.db"
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14,
                    MIGRATION_14_15,
                    MIGRATION_15_16
                )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        scope.launch {
                            try {
                                seedInitialSyllabus(getInstance(appContext).medAsDao())
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Throwable) {
                                Log.e(TAG, "Failed to seed initial syllabus onCreate", t)
                            }
                        }
                    }

                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        scope.launch {
                            try {
                                seedInitialSyllabus(getInstance(appContext).medAsDao())
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Throwable) {
                                Log.e(TAG, "Failed to seed initial syllabus onOpen", t)
                            }
                        }
                    }
                })
                .build()
        }

        suspend fun seedInitialSyllabus(dao: MedAsDao) {
            dao.insertAcademicYearsIgnore(MedAsSeedData.academicYears)
            dao.insertSubjectsIgnore(MedAsSeedData.subjects)
        }
    }
}

object MedAsSeedData {
    val academicYears = listOf(
        AcademicYearEntity(
            id = "year_1",
            title = "First MBBS",
            shortLabel = "1st MBBS",
            orderIndex = 1,
            isTmPrioritized = false,
            description = "Pre-clinical foundations: Anatomy, Physiology & Biochemistry."
        ),
        AcademicYearEntity(
            id = "year_2",
            title = "Second MBBS",
            shortLabel = "2nd MBBS",
            orderIndex = 2,
            isTmPrioritized = false,
            description = "Para-clinical sciences: Pathology, Pharmacology, Microbiology & FMT."
        ),
        AcademicYearEntity(
            id = "year_3",
            title = "Third MBBS",
            shortLabel = "3rd MBBS",
            orderIndex = 3,
            isTmPrioritized = true,
            description = "TM Priority Track: Community Medicine/PSM, ENT, Ophthalmology & FMT."
        ),
        AcademicYearEntity(
            id = "year_4",
            title = "Final MBBS",
            shortLabel = "Final MBBS",
            orderIndex = 4,
            isTmPrioritized = false,
            description = "Clinical specialties: Medicine, Surgery, OBG, Paediatrics & allied subjects."
        )
    )

    val subjects = listOf(
        SubjectEntity(
            id = "subj_anat",
            yearId = "year_1",
            name = "Human Anatomy",
            shortCode = "ANAT",
            description = "Gross anatomy, osteology, histology, embryology & neuroanatomy.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 1
        ),
        SubjectEntity(
            id = "subj_physio",
            yearId = "year_1",
            name = "Physiology",
            shortCode = "PHYS",
            description = "Organ systems, cellular mechanisms, neurophysiology & clinical correlations.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 2
        ),
        SubjectEntity(
            id = "subj_biochem",
            yearId = "year_1",
            name = "Biochemistry",
            shortCode = "BIOC",
            description = "Metabolic pathways, enzymology, molecular biology & clinical nutrition.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 3
        ),
        SubjectEntity(
            id = "subj_patho",
            yearId = "year_2",
            name = "Pathology",
            shortCode = "PATH",
            description = "General pathology, haematology & systemic histopathology.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 1
        ),
        SubjectEntity(
            id = "subj_pharm",
            yearId = "year_2",
            name = "Pharmacology",
            shortCode = "PHAR",
            description = "Pharmacokinetics, pharmacodynamics, autonomic & systemic therapeutics.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 2
        ),
        SubjectEntity(
            id = "subj_micro",
            yearId = "year_2",
            name = "Microbiology",
            shortCode = "MICR",
            description = "Bacteriology, virology, mycology, parasitology & immunology.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 3
        ),
        SubjectEntity(
            id = "subj_fmt_y2",
            yearId = "year_2",
            name = "Forensic Medicine & Toxicology",
            shortCode = "FMT",
            description = "Forensic pathology, medical jurisprudence & clinical toxicology (TM compatible).",
            isTmSupported = true,
            isCustom = false,
            orderIndex = 4
        ),
        SubjectEntity(
            id = "subj_psm",
            yearId = "year_3",
            name = "Community Medicine / PSM",
            shortCode = "PSM",
            description = "Epidemiology, biostatistics, national health programmes & preventive medicine.",
            isTmSupported = true,
            isCustom = false,
            orderIndex = 1
        ),
        SubjectEntity(
            id = "subj_ent",
            yearId = "year_3",
            name = "Otorhinolaryngology (ENT)",
            shortCode = "ENT",
            description = "Diseases of ear, nose, paranasal sinuses, pharynx, larynx & head-neck.",
            isTmSupported = true,
            isCustom = false,
            orderIndex = 2
        ),
        SubjectEntity(
            id = "subj_ophth",
            yearId = "year_3",
            name = "Ophthalmology",
            shortCode = "OPHT",
            description = "Ocular anatomy, optics, anterior/posterior segment disorders & community ophthalmology.",
            isTmSupported = true,
            isCustom = false,
            orderIndex = 3
        ),
        SubjectEntity(
            id = "subj_fmt_y3",
            yearId = "year_3",
            name = "Forensic Medicine & Toxicology (TM)",
            shortCode = "FMT",
            description = "Third MBBS TM FMT question bank track: legal procedures, autopsy & toxicology.",
            isTmSupported = true,
            isCustom = false,
            orderIndex = 4
        ),
        SubjectEntity(
            id = "subj_med",
            yearId = "year_4",
            name = "General Medicine",
            shortCode = "MED",
            description = "Systemic internal medicine, emergencies, dermatology & psychiatry.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 1
        ),
        SubjectEntity(
            id = "subj_surg",
            yearId = "year_4",
            name = "General Surgery",
            shortCode = "SURG",
            description = "General surgical principles, GI, hepatobiliary, trauma & orthopaedics.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 2
        ),
        SubjectEntity(
            id = "subj_obg",
            yearId = "year_4",
            name = "Obstetrics & Gynaecology",
            shortCode = "OBG",
            description = "Antenatal care, labour, obstetric emergencies & clinical gynaecology.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 3
        ),
        SubjectEntity(
            id = "subj_paeds",
            yearId = "year_4",
            name = "Paediatrics",
            shortCode = "PAED",
            description = "Neonatology, growth & development, immunization & paediatric disorders.",
            isTmSupported = false,
            isCustom = false,
            orderIndex = 4
        )
    )
}
