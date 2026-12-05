package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AcademicAssessmentDao {

    // --- Daily Academic Schedule Topics ---
    @Query("SELECT * FROM daily_schedule_topics ORDER BY scheduled_date_epoch_day DESC, order_index ASC, subject_name ASC")
    fun observeAllScheduleTopics(): Flow<List<DailyScheduleTopicEntity>>

    @Query("SELECT * FROM daily_schedule_topics WHERE scheduled_date_epoch_day = :epochDay ORDER BY order_index ASC, subject_name ASC")
    fun observeScheduleTopicsForDay(epochDay: Long): Flow<List<DailyScheduleTopicEntity>>

    @Query("SELECT * FROM daily_schedule_topics WHERE scheduled_date_epoch_day = :epochDay ORDER BY order_index ASC")
    suspend fun getScheduleTopicsForDaySync(epochDay: Long): List<DailyScheduleTopicEntity>

    @Query("SELECT * FROM daily_schedule_topics WHERE id = :topicId LIMIT 1")
    suspend fun getScheduleTopicByIdSync(topicId: String): DailyScheduleTopicEntity?

    @Query("SELECT * FROM daily_schedule_topics")
    suspend fun getAllScheduleTopicsSync(): List<DailyScheduleTopicEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScheduleTopic(topic: DailyScheduleTopicEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScheduleTopics(topics: List<DailyScheduleTopicEntity>)

    @Query("DELETE FROM daily_schedule_topics WHERE id = :topicId")
    suspend fun deleteScheduleTopic(topicId: String)

    @Query("UPDATE daily_schedule_topics SET synced = 1 WHERE id IN (:ids)")
    suspend fun markScheduleTopicsSynced(ids: List<String>)

    // --- Daily Theory Tests ---
    @Query("SELECT * FROM daily_theory_tests ORDER BY scheduled_date_epoch_day DESC")
    fun observeAllDailyTests(): Flow<List<DailyTheoryTestEntity>>

    @Query("SELECT * FROM daily_theory_tests WHERE scheduled_date_epoch_day = :epochDay LIMIT 1")
    fun observeDailyTestForDay(epochDay: Long): Flow<DailyTheoryTestEntity?>

    @Query("SELECT * FROM daily_theory_tests WHERE scheduled_date_epoch_day = :epochDay LIMIT 1")
    suspend fun getDailyTestForDaySync(epochDay: Long): DailyTheoryTestEntity?

    @Query("SELECT * FROM daily_theory_tests WHERE id = :testId LIMIT 1")
    suspend fun getDailyTestByIdSync(testId: String): DailyTheoryTestEntity?

    @Query("SELECT * FROM daily_theory_tests")
    suspend fun getAllDailyTestsSync(): List<DailyTheoryTestEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyTest(test: DailyTheoryTestEntity)

    @Query("UPDATE daily_theory_tests SET synced = 1 WHERE id = :testId")
    suspend fun markDailyTestSynced(testId: String)

    // --- Formal Examinations ---
    @Query("SELECT * FROM formal_examinations ORDER BY exam_date_epoch_day ASC, window_start_epoch_ms ASC")
    fun observeAllFormalExams(): Flow<List<FormalExaminationEntity>>

    @Query("SELECT * FROM formal_examinations WHERE id = :examId LIMIT 1")
    fun observeFormalExamById(examId: String): Flow<FormalExaminationEntity?>

    @Query("SELECT * FROM formal_examinations WHERE id = :examId LIMIT 1")
    suspend fun getFormalExamByIdSync(examId: String): FormalExaminationEntity?

    @Query("SELECT * FROM formal_examinations")
    suspend fun getAllFormalExamsSync(): List<FormalExaminationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFormalExam(exam: FormalExaminationEntity)

    @Query("DELETE FROM formal_examinations WHERE id = :examId")
    suspend fun deleteFormalExam(examId: String)

    @Query("UPDATE formal_examinations SET synced = 1 WHERE id = :examId")
    suspend fun markFormalExamSynced(examId: String)

    // --- Assessment Submissions (Daily Tests & Formal Exams) ---
    @Query("SELECT * FROM assessment_submissions ORDER BY started_at_epoch_ms DESC")
    fun observeAllSubmissions(): Flow<List<AssessmentSubmissionEntity>>

    @Query("SELECT * FROM assessment_submissions WHERE student_uid = :studentUid ORDER BY started_at_epoch_ms DESC")
    fun observeSubmissionsForStudent(studentUid: String): Flow<List<AssessmentSubmissionEntity>>

    @Query("SELECT * FROM assessment_submissions WHERE assessment_kind = :kind ORDER BY started_at_epoch_ms DESC")
    fun observeSubmissionsByKind(kind: String): Flow<List<AssessmentSubmissionEntity>>

    @Query("SELECT * FROM assessment_submissions WHERE id = :submissionId LIMIT 1")
    fun observeSubmissionById(submissionId: String): Flow<AssessmentSubmissionEntity?>

    @Query("SELECT * FROM assessment_submissions WHERE id = :submissionId LIMIT 1")
    suspend fun getSubmissionByIdSync(submissionId: String): AssessmentSubmissionEntity?

    @Query("SELECT * FROM assessment_submissions WHERE student_uid = :studentUid ORDER BY started_at_epoch_ms DESC")
    suspend fun getSubmissionsForStudentSync(studentUid: String): List<AssessmentSubmissionEntity>

    @Query("SELECT * FROM assessment_submissions WHERE assessment_id = :assessmentId AND student_uid = :studentUid ORDER BY attempt_number DESC")
    suspend fun getSubmissionsForAssessmentAndStudentSync(
        assessmentId: String,
        studentUid: String
    ): List<AssessmentSubmissionEntity>

    @Query("SELECT * FROM assessment_submissions WHERE synced = 0")
    suspend fun getUnsyncedSubmissionsSync(): List<AssessmentSubmissionEntity>

    @Query("SELECT * FROM assessment_submissions")
    suspend fun getAllSubmissionsSync(): List<AssessmentSubmissionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubmission(submission: AssessmentSubmissionEntity)

    @Query("UPDATE assessment_submissions SET synced = 1 WHERE id = :submissionId")
    suspend fun markSubmissionSynced(submissionId: String)

    // --- Academic Audit Logs ---
    @Query("SELECT * FROM academic_audit_logs ORDER BY timestamp_epoch_ms DESC LIMIT :limit")
    fun observeRecentAuditLogs(limit: Int = 100): Flow<List<AcademicAuditLogEntity>>

    @Query("SELECT * FROM academic_audit_logs WHERE entity_id = :entityId ORDER BY timestamp_epoch_ms DESC")
    fun observeAuditLogsForEntity(entityId: String): Flow<List<AcademicAuditLogEntity>>

    @Query("SELECT * FROM academic_audit_logs WHERE synced = 0")
    suspend fun getUnsyncedAuditLogsSync(): List<AcademicAuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AcademicAuditLogEntity)

    @Query("UPDATE academic_audit_logs SET synced = 1 WHERE id IN (:ids)")
    suspend fun markAuditLogsSynced(ids: List<String>)
}
