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
        OfflineDownloadPackEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class MedAsDatabase : RoomDatabase() {
    abstract fun medAsDao(): MedAsDao
    abstract fun learningDao(): MedAsLearningDao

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
                    MIGRATION_6_7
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
