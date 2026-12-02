package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class SubjectWithCountsRow(
    val id: String,
    @ColumnInfo(name = "year_id") val yearId: String,
    val name: String,
    @ColumnInfo(name = "short_code") val shortCode: String,
    val description: String,
    @ColumnInfo(name = "is_tm_supported") val isTmSupported: Boolean,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "chapter_count") val chapterCount: Int,
    @ColumnInfo(name = "topic_count") val topicCount: Int,
    @ColumnInfo(name = "question_count") val questionCount: Int,
    @ColumnInfo(name = "completed_count") val completedCount: Int,
    @ColumnInfo(name = "high_yield_count") val highYieldCount: Int
)

data class ChapterWithCountsRow(
    val id: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    val title: String,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean,
    @ColumnInfo(name = "topic_count") val topicCount: Int,
    @ColumnInfo(name = "question_count") val questionCount: Int,
    @ColumnInfo(name = "completed_count") val completedCount: Int,
    @ColumnInfo(name = "high_yield_count") val highYieldCount: Int
)

data class QuestionWithLinkCountRow(
    val id: String,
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
    @ColumnInfo(name = "is_bookmarked") val isBookmarked: Boolean,
    @ColumnInfo(name = "is_asram_first_internal") val isAsramFirstInternal: Boolean,
    @ColumnInfo(name = "linked_count") val linkedCount: Int,
    @ColumnInfo(name = "has_cached_note") val hasCachedNote: Boolean
)

data class LinkedQuestionRow(
    @ColumnInfo(name = "link_id") val linkId: String,
    @ColumnInfo(name = "link_type") val linkType: String,
    @ColumnInfo(name = "similarity_score") val similarityScore: Float,
    val note: String,
    @ColumnInfo(name = "related_chapter_title") val relatedChapterTitle: String,
    @ColumnInfo(name = "related_subject_name") val relatedSubjectName: String,
    val id: String,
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
    @ColumnInfo(name = "is_bookmarked") val isBookmarked: Boolean,
    @ColumnInfo(name = "is_asram_first_internal") val isAsramFirstInternal: Boolean
)

data class CoverageStatsRow(
    @ColumnInfo(name = "total_tm") val totalTm: Int,
    @ColumnInfo(name = "completed_tm") val completedTm: Int,
    @ColumnInfo(name = "pending_tm") val pendingTm: Int,
    @ColumnInfo(name = "awaiting_tm") val awaitingTm: Int,
    @ColumnInfo(name = "high_yield_total") val highYieldTotal: Int,
    @ColumnInfo(name = "high_yield_completed") val highYieldCompleted: Int,
    @ColumnInfo(name = "additional_count") val additionalCount: Int
)

data class NotePrepQueueSummaryRow(
    @ColumnInfo(name = "total_count") val totalCount: Int,
    @ColumnInfo(name = "queued_count") val queuedCount: Int,
    @ColumnInfo(name = "in_progress_count") val inProgressCount: Int,
    @ColumnInfo(name = "completed_count") val completedCount: Int,
    @ColumnInfo(name = "failed_count") val failedCount: Int,
    @ColumnInfo(name = "tier1_pending") val tier1Pending: Int,
    @ColumnInfo(name = "tier2_pending") val tier2Pending: Int,
    @ColumnInfo(name = "tier3_pending") val tier3Pending: Int,
    @ColumnInfo(name = "tier4_pending") val tier4Pending: Int
)

@Dao
interface MedAsDao {
    @Query("SELECT * FROM academic_years ORDER BY order_index ASC")
    fun observeAcademicYears(): Flow<List<AcademicYearEntity>>

    @Query("SELECT * FROM academic_years WHERE id = :yearId LIMIT 1")
    fun observeAcademicYearById(yearId: String): Flow<AcademicYearEntity?>

    @Query(
        """
        SELECT s.*,
            (SELECT COUNT(*) FROM chapters c WHERE c.subject_id = s.id) AS chapter_count,
            (SELECT COUNT(*) FROM topics t INNER JOIN chapters c ON t.chapter_id = c.id WHERE c.subject_id = s.id) AS topic_count,
            (SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id) AS question_count,
            (SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id AND q.answer_status = 'COMPLETED') AS completed_count,
            (SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id AND q.star_count >= 5) AS high_yield_count
        FROM subjects s
        WHERE s.year_id = :yearId
        ORDER BY s.order_index ASC, s.name ASC
        """
    )
    fun observeSubjectsByYear(yearId: String): Flow<List<SubjectWithCountsRow>>

    @Query(
        """
        SELECT s.*,
            (SELECT COUNT(*) FROM chapters c WHERE c.subject_id = s.id) AS chapter_count,
            (SELECT COUNT(*) FROM topics t INNER JOIN chapters c ON t.chapter_id = c.id WHERE c.subject_id = s.id) AS topic_count,
            (SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id) AS question_count,
            (SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id AND q.answer_status = 'COMPLETED') AS completed_count,
            (SELECT COUNT(*) FROM questions q WHERE q.subject_id = s.id AND q.star_count >= 5) AS high_yield_count
        FROM subjects s
        WHERE s.id = :subjectId
        LIMIT 1
        """
    )
    fun observeSubjectById(subjectId: String): Flow<SubjectWithCountsRow?>

    @Query(
        """
        SELECT c.*,
            (SELECT COUNT(*) FROM topics t WHERE t.chapter_id = c.id) AS topic_count,
            (SELECT COUNT(*) FROM questions q WHERE q.chapter_id = c.id) AS question_count,
            (SELECT COUNT(*) FROM questions q WHERE q.chapter_id = c.id AND q.answer_status = 'COMPLETED') AS completed_count,
            (SELECT COUNT(*) FROM questions q WHERE q.chapter_id = c.id AND q.star_count >= 5) AS high_yield_count
        FROM chapters c
        WHERE c.subject_id = :subjectId
        ORDER BY c.order_index ASC, c.title ASC
        """
    )
    fun observeChaptersBySubject(subjectId: String): Flow<List<ChapterWithCountsRow>>

    @Query(
        """
        SELECT c.*,
            (SELECT COUNT(*) FROM topics t WHERE t.chapter_id = c.id) AS topic_count,
            (SELECT COUNT(*) FROM questions q WHERE q.chapter_id = c.id) AS question_count,
            (SELECT COUNT(*) FROM questions q WHERE q.chapter_id = c.id AND q.answer_status = 'COMPLETED') AS completed_count,
            (SELECT COUNT(*) FROM questions q WHERE q.chapter_id = c.id AND q.star_count >= 5) AS high_yield_count
        FROM chapters c
        WHERE c.id = :chapterId
        LIMIT 1
        """
    )
    fun observeChapterById(chapterId: String): Flow<ChapterWithCountsRow?>

    @Query("SELECT * FROM topics WHERE chapter_id = :chapterId ORDER BY order_index ASC, title ASC")
    fun observeTopicsByChapter(chapterId: String): Flow<List<TopicEntity>>

    @Query(
        """
        SELECT q.*,
            (SELECT COUNT(*) FROM question_links ql WHERE ql.question_id = q.id) AS linked_count,
            EXISTS(
                SELECT 1 FROM smart_exam_notes n
                WHERE n.question_id = q.id
                AND n.generation_status IN ('READY_COMPLETE', 'BASIC_PREPARED')
            ) AS has_cached_note
        FROM questions q
        WHERE q.chapter_id = :chapterId
        ORDER BY q.source_type DESC, q.order_index ASC
        """
    )
    fun observeQuestionsByChapter(chapterId: String): Flow<List<QuestionWithLinkCountRow>>

    @Query(
        """
        SELECT q.*,
            (SELECT COUNT(*) FROM question_links ql WHERE ql.question_id = q.id) AS linked_count,
            EXISTS(
                SELECT 1 FROM smart_exam_notes n
                WHERE n.question_id = q.id
                AND n.generation_status IN ('READY_COMPLETE', 'BASIC_PREPARED')
            ) AS has_cached_note
        FROM questions q
        WHERE q.subject_id = :subjectId
        ORDER BY q.source_page ASC, q.order_index ASC
        """
    )
    fun observeQuestionsBySubject(subjectId: String): Flow<List<QuestionWithLinkCountRow>>

    @Query(
        """
        SELECT q.*,
            (SELECT COUNT(*) FROM question_links ql WHERE ql.question_id = q.id) AS linked_count,
            EXISTS(
                SELECT 1 FROM smart_exam_notes n
                WHERE n.question_id = q.id
                AND n.generation_status IN ('READY_COMPLETE', 'BASIC_PREPARED')
            ) AS has_cached_note
        FROM questions q
        ORDER BY q.subject_id ASC, q.order_index ASC
        """
    )
    fun observeAllQuestions(): Flow<List<QuestionWithLinkCountRow>>

    @Query(
        """
        SELECT q.*,
            (SELECT COUNT(*) FROM question_links ql WHERE ql.question_id = q.id) AS linked_count,
            EXISTS(
                SELECT 1 FROM smart_exam_notes n
                WHERE n.question_id = q.id
                AND n.generation_status IN ('READY_COMPLETE', 'BASIC_PREPARED')
            ) AS has_cached_note
        FROM questions q
        WHERE q.id = :questionId
        LIMIT 1
        """
    )
    fun observeQuestionById(questionId: String): Flow<QuestionWithLinkCountRow?>

    @Query(
        """
        SELECT ql.id AS link_id, ql.link_type, ql.similarity_score, ql.note,
               c.title AS related_chapter_title, s.name AS related_subject_name,
               q.*
        FROM question_links ql
        INNER JOIN questions q ON ql.related_question_id = q.id
        INNER JOIN chapters c ON q.chapter_id = c.id
        INNER JOIN subjects s ON q.subject_id = s.id
        WHERE ql.question_id = :questionId
        ORDER BY ql.similarity_score DESC
        """
    )
    fun observeLinkedQuestions(questionId: String): Flow<List<LinkedQuestionRow>>

    @Query("SELECT * FROM tm_import_batches ORDER BY imported_at_epoch_ms DESC")
    fun observeImportBatches(): Flow<List<TmImportBatchEntity>>

    @Query("SELECT * FROM tm_import_batches WHERE id = :batchId LIMIT 1")
    suspend fun getImportBatchById(batchId: String): TmImportBatchEntity?

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN source_type = 'TM_ORIGINAL' THEN 1 ELSE 0 END), 0) AS total_tm,
            COALESCE(SUM(CASE WHEN source_type = 'TM_ORIGINAL' AND answer_status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_tm,
            COALESCE(SUM(CASE WHEN source_type = 'TM_ORIGINAL' AND answer_status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_tm,
            COALESCE(SUM(CASE WHEN source_type = 'TM_ORIGINAL' AND answer_status = 'AWAITING_VERIFICATION' THEN 1 ELSE 0 END), 0) AS awaiting_tm,
            COALESCE(SUM(CASE WHEN source_type = 'TM_ORIGINAL' AND star_count >= 5 THEN 1 ELSE 0 END), 0) AS high_yield_total,
            COALESCE(SUM(CASE WHEN source_type = 'TM_ORIGINAL' AND star_count >= 5 AND answer_status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS high_yield_completed,
            COALESCE(SUM(CASE WHEN source_type = 'ADDITIONAL_SYLLABUS' THEN 1 ELSE 0 END), 0) AS additional_count
        FROM questions
        """
    )
    fun observeCoverageStats(): Flow<CoverageStatsRow>

    @Query("SELECT COUNT(*) FROM question_links")
    fun observeTotalLinkCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tm_import_batches")
    fun observeImportBatchCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM chapters")
    fun observeTotalChapterCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM topics")
    fun observeTotalTopicCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM subjects")
    fun observeTotalSubjectCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM questions WHERE import_batch_id = :batchId")
    suspend fun countQuestionsByBatch(batchId: String): Int

    @Query("SELECT COUNT(*) FROM question_links")
    suspend fun getTotalLinkCountSync(): Int

    @Query("SELECT * FROM questions")
    suspend fun getAllQuestionsSync(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE subject_id = :subjectId")
    suspend fun getQuestionsBySubjectSync(subjectId: String): List<QuestionEntity>

    @Query("SELECT * FROM chapters WHERE subject_id = :subjectId")
    suspend fun getChaptersBySubjectSync(subjectId: String): List<ChapterEntity>

    @Query("SELECT COUNT(*) FROM subjects WHERE year_id = :yearId AND LOWER(TRIM(name)) = LOWER(TRIM(:name))")
    suspend fun countSubjectsWithName(yearId: String, name: String): Int

    @Query("SELECT COUNT(*) FROM chapters WHERE subject_id = :subjectId AND LOWER(TRIM(title)) = LOWER(TRIM(:title))")
    suspend fun countChaptersWithTitle(subjectId: String, title: String): Int

    @Query("SELECT COUNT(*) FROM topics WHERE chapter_id = :chapterId AND LOWER(TRIM(title)) = LOWER(TRIM(:title))")
    suspend fun countTopicsWithTitle(chapterId: String, title: String): Int

    @Query("SELECT COALESCE(MAX(order_index), 0) FROM subjects WHERE year_id = :yearId")
    suspend fun maxSubjectOrder(yearId: String): Int

    @Query("SELECT COALESCE(MAX(order_index), 0) FROM chapters WHERE subject_id = :subjectId")
    suspend fun maxChapterOrder(subjectId: String): Int

    @Query("SELECT COALESCE(MAX(order_index), 0) FROM topics WHERE chapter_id = :chapterId")
    suspend fun maxTopicOrder(chapterId: String): Int

    @Query("SELECT COALESCE(MAX(order_index), 0) FROM questions WHERE chapter_id = :chapterId")
    suspend fun maxQuestionOrder(chapterId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAcademicYearsIgnore(years: List<AcademicYearEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSubjectsIgnore(subjects: List<SubjectEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChaptersIgnore(chapters: List<ChapterEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionsIgnore(questions: List<QuestionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestionLinksIgnore(links: List<QuestionLinkEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportBatchIgnore(batch: TmImportBatchEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSubject(subject: SubjectEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertChapter(chapter: ChapterEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTopic(topic: TopicEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertQuestion(question: QuestionEntity)

    @Query("UPDATE questions SET answer_status = :status WHERE id = :questionId")
    suspend fun updateQuestionAnswerStatus(questionId: String, status: String)

    @Query("UPDATE questions SET is_bookmarked = :isBookmarked WHERE id = :questionId")
    suspend fun updateQuestionBookmark(questionId: String, isBookmarked: Boolean)

    @Query("UPDATE questions SET is_asram_first_internal = :isAsram WHERE id = :questionId")
    suspend fun updateQuestionAsramTag(questionId: String, isAsram: Boolean)

    @Query("SELECT * FROM questions WHERE id = :questionId LIMIT 1")
    suspend fun getQuestionByIdSync(questionId: String): QuestionEntity?

    @Query("SELECT * FROM subjects WHERE id = :subjectId LIMIT 1")
    suspend fun getSubjectByIdSync(subjectId: String): SubjectEntity?

    @Query("SELECT * FROM chapters WHERE id = :chapterId LIMIT 1")
    suspend fun getChapterByIdSync(chapterId: String): ChapterEntity?

    @Query("DELETE FROM chapters WHERE id = :chapterId AND is_custom = 1")
    suspend fun deleteCustomChapter(chapterId: String)

    @Query("DELETE FROM topics WHERE id = :topicId")
    suspend fun deleteTopic(topicId: String)

    @Query("SELECT * FROM smart_exam_notes WHERE question_id = :questionId ORDER BY marks ASC")
    fun observeSmartNotesForQuestion(questionId: String): Flow<List<SmartExamNoteEntity>>

    @Query("SELECT * FROM smart_exam_notes WHERE question_id = :questionId AND marks = :marks LIMIT 1")
    fun observeSmartNote(questionId: String, marks: Int): Flow<SmartExamNoteEntity?>

    @Query("SELECT * FROM smart_exam_notes WHERE question_id = :questionId AND marks = :marks LIMIT 1")
    suspend fun getSmartNoteSync(questionId: String, marks: Int): SmartExamNoteEntity?

    @Query("SELECT question_id || '_' || marks FROM smart_exam_notes WHERE generation_status = 'READY_COMPLETE'")
    suspend fun getReadySmartNoteKeysSync(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSmartNote(note: SmartExamNoteEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSmartNotesIgnore(notes: List<SmartExamNoteEntity>)

    @Query("UPDATE smart_exam_notes SET diagrams_json = :diagramsJson WHERE id = :noteId")
    suspend fun updateSmartNoteDiagrams(noteId: String, diagramsJson: String)

    @Query("UPDATE smart_exam_notes SET is_verified = :isVerified WHERE id = :noteId")
    suspend fun updateSmartNoteVerified(noteId: String, isVerified: Boolean)

    @Query(
        """
        SELECT
            COUNT(*) AS total_count,
            COALESCE(SUM(CASE WHEN status = 'QUEUED' THEN 1 ELSE 0 END), 0) AS queued_count,
            COALESCE(SUM(CASE WHEN status = 'IN_PROGRESS' THEN 1 ELSE 0 END), 0) AS in_progress_count,
            COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END), 0) AS completed_count,
            COALESCE(SUM(CASE WHEN status = 'FAILED' THEN 1 ELSE 0 END), 0) AS failed_count,
            COALESCE(SUM(CASE WHEN priority_tier = 1 AND status IN ('QUEUED', 'IN_PROGRESS', 'FAILED') THEN 1 ELSE 0 END), 0) AS tier1_pending,
            COALESCE(SUM(CASE WHEN priority_tier = 2 AND status IN ('QUEUED', 'IN_PROGRESS', 'FAILED') THEN 1 ELSE 0 END), 0) AS tier2_pending,
            COALESCE(SUM(CASE WHEN priority_tier = 3 AND status IN ('QUEUED', 'IN_PROGRESS', 'FAILED') THEN 1 ELSE 0 END), 0) AS tier3_pending,
            COALESCE(SUM(CASE WHEN priority_tier = 4 AND status IN ('QUEUED', 'IN_PROGRESS', 'FAILED') THEN 1 ELSE 0 END), 0) AS tier4_pending
        FROM note_prep_queue
        """
    )
    fun observeQueueSummary(): Flow<NotePrepQueueSummaryRow>

    @Query(
        """
        SELECT * FROM note_prep_queue
        WHERE status = 'QUEUED'
        ORDER BY priority_tier ASC, priority_score DESC, updated_at_epoch_ms ASC
        LIMIT :limit
        """
    )
    suspend fun getNextQueuedBatch(limit: Int): List<NotePrepQueueEntity>

    @Query("SELECT * FROM note_prep_queue WHERE question_id = :questionId AND marks = :marks LIMIT 1")
    suspend fun getQueueItemSync(questionId: String, marks: Int): NotePrepQueueEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQueueItemsIgnore(items: List<NotePrepQueueEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQueueItem(item: NotePrepQueueEntity)

    @Query(
        """
        UPDATE note_prep_queue
        SET status = :status, attempt_count = :attemptCount, last_error = :lastError, updated_at_epoch_ms = :updatedAtEpochMs
        WHERE id = :id
        """
    )
    suspend fun updateQueueItemStatus(
        id: String,
        status: String,
        attemptCount: Int,
        lastError: String?,
        updatedAtEpochMs: Long
    )

    @Query(
        """
        UPDATE note_prep_queue
        SET priority_tier = :priorityTier, priority_score = :priorityScore, updated_at_epoch_ms = :updatedAtEpochMs
        WHERE question_id = :questionId
        """
    )
    suspend fun updateQueuePriorityForQuestion(
        questionId: String,
        priorityTier: Int,
        priorityScore: Int,
        updatedAtEpochMs: Long
    )

    @Query(
        """
        UPDATE note_prep_queue
        SET status = 'COMPLETED', last_error = NULL, updated_at_epoch_ms = :updatedAtEpochMs
        WHERE question_id = :questionId AND marks = :marks
        """
    )
    suspend fun markQueueCompletedIfExists(questionId: String, marks: Int, updatedAtEpochMs: Long)

    @Query(
        """
        UPDATE note_prep_queue
        SET status = 'QUEUED', updated_at_epoch_ms = :updatedAtEpochMs
        WHERE status = 'FAILED'
        """
    )
    suspend fun resetFailedQueueItems(updatedAtEpochMs: Long)

    @Query(
        """
        UPDATE note_prep_queue
        SET status = 'QUEUED', updated_at_epoch_ms = :updatedAtEpochMs
        WHERE status = 'IN_PROGRESS'
        """
    )
    suspend fun resetStuckInProgressQueueItems(updatedAtEpochMs: Long)

    // --- Stage 4: Study Planner ---
    @Query("SELECT * FROM study_plan_tasks ORDER BY is_completed ASC, scheduled_date_epoch_day ASC, created_at_epoch_ms DESC")
    fun observeStudyPlanTasks(): Flow<List<StudyPlanTaskEntity>>

    @Query("SELECT * FROM study_plan_tasks")
    suspend fun getAllStudyPlanTasksSync(): List<StudyPlanTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStudyPlanTask(task: StudyPlanTaskEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertStudyPlanTasksIgnore(tasks: List<StudyPlanTaskEntity>)

    @Query("UPDATE study_plan_tasks SET is_completed = :isCompleted, completed_at_epoch_ms = :completedAtEpochMs WHERE id = :taskId")
    suspend fun updateStudyPlanTaskCompleted(taskId: String, isCompleted: Boolean, completedAtEpochMs: Long?)

    @Query("DELETE FROM study_plan_tasks WHERE id = :taskId")
    suspend fun deleteStudyPlanTask(taskId: String)

    // --- Stage 4: Flashcards & Spaced Repetition ---
    @Query("SELECT * FROM flashcards ORDER BY next_review_at_epoch_ms ASC, created_at_epoch_ms DESC")
    fun observeFlashcards(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards")
    suspend fun getAllFlashcardsSync(): List<FlashcardEntity>

    @Query("SELECT * FROM flashcards WHERE id = :cardId LIMIT 1")
    suspend fun getFlashcardByIdSync(cardId: String): FlashcardEntity?

    @Query("SELECT * FROM flashcards WHERE question_id = :questionId LIMIT 1")
    suspend fun getFlashcardByQuestionIdSync(questionId: String): FlashcardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcard(card: FlashcardEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFlashcardsIgnore(cards: List<FlashcardEntity>)

    @Query("UPDATE flashcards SET is_difficult = :isDifficult WHERE id = :cardId")
    suspend fun updateFlashcardDifficult(cardId: String, isDifficult: Boolean)

    @Query("DELETE FROM flashcards WHERE id = :cardId")
    suspend fun deleteFlashcard(cardId: String)

    // --- Stage 4: Revision Book ---
    @Query(
        """
        SELECT r.*,
            q.star_count,
            q.original_star_mark,
            q.is_bookmarked,
            EXISTS(
                SELECT 1 FROM smart_exam_notes n
                WHERE n.question_id = r.question_id
                AND n.generation_status IN ('READY_COMPLETE', 'BASIC_PREPARED')
            ) AS has_cached_note,
            EXISTS(
                SELECT 1 FROM smart_exam_notes n
                WHERE n.question_id = r.question_id
                AND n.diagrams_json != '[]'
            ) AS has_diagrams
        FROM revision_book_entries r
        INNER JOIN questions q ON q.id = r.question_id
        ORDER BY r.updated_at_epoch_ms DESC
        """
    )
    fun observeRevisionBookEntries(): Flow<List<RevisionBookEntryRow>>

    @Query("SELECT * FROM revision_book_entries")
    suspend fun getAllRevisionBookEntriesSync(): List<RevisionBookEntryEntity>

    @Query("SELECT * FROM revision_book_entries WHERE question_id = :questionId LIMIT 1")
    suspend fun getRevisionBookEntryByQuestionIdSync(questionId: String): RevisionBookEntryEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM revision_book_entries WHERE question_id = :questionId)")
    fun observeIsInRevisionBook(questionId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRevisionBookEntry(entry: RevisionBookEntryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRevisionBookEntriesIgnore(entries: List<RevisionBookEntryEntity>)

    @Query("UPDATE revision_book_entries SET personal_notes = :notes, updated_at_epoch_ms = :updatedAtEpochMs WHERE question_id = :questionId")
    suspend fun updateRevisionPersonalNotes(questionId: String, notes: String, updatedAtEpochMs: Long)

    @Query("DELETE FROM revision_book_entries WHERE question_id = :questionId")
    suspend fun deleteRevisionBookEntryByQuestionId(questionId: String)

    @Query("SELECT * FROM smart_exam_notes")
    suspend fun getAllSmartNotesSync(): List<SmartExamNoteEntity>

    @Query("SELECT * FROM chapters")
    suspend fun getAllChaptersSync(): List<ChapterEntity>

    @Query("SELECT * FROM topics")
    suspend fun getAllTopicsSync(): List<TopicEntity>

    // --- Stage 5: Practical, Viva & Timed Mock Exam ---
    @Query("SELECT * FROM practical_viva_stations ORDER BY is_mastered ASC, is_custom_or_ai DESC, created_at_epoch_ms DESC")
    fun observePracticalVivaStations(): Flow<List<PracticalVivaStationEntity>>

    @Query("SELECT * FROM practical_viva_stations")
    suspend fun getAllPracticalVivaStationsSync(): List<PracticalVivaStationEntity>

    @Query("SELECT COUNT(*) FROM practical_viva_stations")
    suspend fun countPracticalVivaStationsSync(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPracticalVivaStationsIgnore(stations: List<PracticalVivaStationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPracticalVivaStation(station: PracticalVivaStationEntity)

    @Query("UPDATE practical_viva_stations SET is_mastered = :isMastered WHERE id = :stationId")
    suspend fun updatePracticalVivaMastered(stationId: String, isMastered: Boolean)

    @Query("SELECT * FROM timed_exam_attempts ORDER BY completed_at_epoch_ms DESC")
    fun observeTimedExamAttempts(): Flow<List<TimedExamAttemptEntity>>

    @Query("SELECT * FROM timed_exam_attempts")
    suspend fun getAllTimedExamAttemptsSync(): List<TimedExamAttemptEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimedExamAttempt(attempt: TimedExamAttemptEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTimedExamAttemptsIgnore(attempts: List<TimedExamAttemptEntity>)
}

data class RevisionBookEntryRow(
    val id: String,
    @ColumnInfo(name = "question_id") val questionId: String,
    @ColumnInfo(name = "subject_id") val subjectId: String,
    @ColumnInfo(name = "subject_name") val subjectName: String,
    @ColumnInfo(name = "chapter_title") val chapterTitle: String,
    @ColumnInfo(name = "original_question") val originalQuestion: String,
    val marks: Int,
    @ColumnInfo(name = "personal_notes") val personalNotes: String,
    @ColumnInfo(name = "saved_at_epoch_ms") val savedAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
    @ColumnInfo(name = "star_count") val starCount: Int,
    @ColumnInfo(name = "original_star_mark") val originalStarMark: String,
    @ColumnInfo(name = "is_bookmarked") val isBookmarked: Boolean,
    @ColumnInfo(name = "has_cached_note") val hasCachedNote: Boolean,
    @ColumnInfo(name = "has_diagrams") val hasDiagrams: Boolean
)
