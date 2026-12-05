package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.academic.AcademicDateUtils
import com.example.data.academic.AcademicManagementRepository
import com.example.data.ai.StrictTheoryAiEvaluator
import com.example.data.analytics.AnalyticsAggregator
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.MedAsDatabase
import com.example.domain.model.AdminQuestionMarkOverride
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.CoverageOverview
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.FormalExamDisplayStatus
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.FormalExamination
import com.example.domain.model.QuestionAiEvaluation
import com.example.domain.model.RubricCriterion
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudentPreferences
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TheoryQuestionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class AcademicManagementSystemTest {

    private lateinit var context: Context
    private lateinit var db: MedAsDatabase
    private lateinit var repo: AcademicManagementRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AcademicManagementRepository(
            context = context,
            dao = db.academicAssessmentDao(),
            aiEvaluator = StrictTheoryAiEvaluator(context = null),
            enableCloudSync = false
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun migration7To8_createsAllFiveAcademicTablesCleanly() {
        val dbFile = File(context.cacheDir, "migration_7_8_test.db")
        if (dbFile.exists()) dbFile.delete()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS dummy_v7 (id TEXT PRIMARY KEY NOT NULL)")
                    db.execSQL("INSERT INTO dummy_v7 (id) VALUES ('preserved_row')")
                }

                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqlite = helper.writableDatabase
        MedAsDatabase.MIGRATION_7_8.migrate(sqlite)

        val expectedTables = listOf(
            "daily_schedule_topics",
            "daily_theory_tests",
            "formal_examinations",
            "assessment_submissions",
            "academic_audit_logs",
            "dummy_v7"
        )
        expectedTables.forEach { table ->
            val cursor = sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table))
            assertTrue("Expected table $table to exist after MIGRATION_7_8", cursor.moveToFirst())
            cursor.close()
        }
        helper.close()
        dbFile.delete()
    }

    @Test
    fun dailySchedule_enforcesAdminRbac_auditedReopen_andStrictDailyTestUnlock() = runBlocking {
        val today = AcademicDateUtils.todayEpochDay()

        // 1. Student cannot create a scheduled topic
        val studentAttempt = repo.saveScheduleTopic(
            topic = DailyScheduleTopic(
                id = "t_student",
                scheduledDateEpochDay = today,
                subjectId = "psm",
                subjectName = "PSM",
                chapterTitle = "Epidemiology",
                topicTitle = "Cohort Studies"
            ),
            actorUid = "student_1",
            isAdmin = false,
            reason = "Student self-add"
        )
        assertTrue(studentAttempt.isFailure)

        // 2. Admin assigns 2 mandatory topics for today
        val t1 = repo.saveScheduleTopic(
            topic = DailyScheduleTopic(
                id = "t_1",
                scheduledDateEpochDay = today,
                subjectId = "psm",
                subjectName = "PSM",
                chapterTitle = "Epidemiology",
                topicTitle = "Case-Control vs Cohort Studies",
                subtopics = listOf("Odds Ratio", "Relative Risk", "Bias"),
                isMandatory = true
            ),
            actorUid = "admin_1",
            isAdmin = true,
            reason = "Assigned Day 1"
        ).getOrThrow()

        val t2 = repo.saveScheduleTopic(
            topic = DailyScheduleTopic(
                id = "t_2",
                scheduledDateEpochDay = today,
                subjectId = "fmt",
                subjectName = "FMT",
                chapterTitle = "Medical Jurisprudence",
                topicTitle = "Informed Consent & Professional Negligence",
                isMandatory = true
            ),
            actorUid = "admin_1",
            isAdmin = true,
            reason = "Assigned Day 1"
        ).getOrThrow()

        // 3. Before completing both mandatory topics, Daily Theory Test MUST be locked
        val summaryBefore = repo.observeDaySummary(today, today).first()
        assertFalse(summaryBefore.isDailyTestUnlocked)
        assertEquals(0, summaryBefore.progressPercent)

        val lockedStart = repo.startOrResumeDailyTest(today, "student_1", "MBBS Student")
        assertTrue("Daily theory test must fail to start while mandatory topics are incomplete", lockedStart.isFailure)

        // 4. Complete topic 1 only -> still locked (50%)
        repo.updateTopicStatus(t1.id, ScheduleTopicStatus.COMPLETED, "Finished reading Park", "student_1", false).getOrThrow()
        val summaryHalf = repo.observeDaySummary(today, today).first()
        assertEquals(50, summaryHalf.progressPercent)
        assertFalse(summaryHalf.isDailyTestUnlocked)

        // 5. Complete topic 2 -> NOW Daily Theory Test unlocks (100%)
        repo.updateTopicStatus(t2.id, ScheduleTopicStatus.COMPLETED, "Finished Reddy chapter", "student_1", false).getOrThrow()
        val summaryDone = repo.observeDaySummary(today, today).first()
        assertEquals(100, summaryDone.progressPercent)
        assertTrue(summaryDone.isDailyTestUnlocked)

        // 6. Reopening a completed topic WITHOUT a reason must fail (prevents accidental silent edits)
        val silentReopen = repo.updateTopicStatus(t2.id, ScheduleTopicStatus.IN_PROGRESS, "   ", "admin_1", true)
        assertTrue(silentReopen.isFailure)

        // 7. Reopening WITH explicit reason succeeds and records audit trail
        val auditedReopen = repo.updateTopicStatus(t2.id, ScheduleTopicStatus.IN_PROGRESS, "Needs revision of BNS sections", "admin_1", true)
        assertTrue(auditedReopen.isSuccess)
        val logs = repo.observeRecentAuditLogs(20).first()
        assertTrue(logs.any { it.entityId == t2.id && it.action == "REOPENED" && it.reason.contains("BNS") })

        // 8. Past unfinished topic automatically resolves as OVERDUE
        val pastTopic = DailyScheduleTopic(
            id = "t_past",
            scheduledDateEpochDay = today - 2,
            subjectId = "ent",
            subjectName = "ENT",
            chapterTitle = "Ear",
            topicTitle = "CSOM",
            status = ScheduleTopicStatus.NOT_STARTED
        )
        assertEquals(ScheduleTopicStatus.OVERDUE, pastTopic.effectiveStatus(today))
    }

    @Test
    fun dailyTheoryTest_andAdminReview_enforceSubmissionLock_provisionalGate_andAuditLog() = runBlocking {
        val today = AcademicDateUtils.todayEpochDay()
        repo.saveScheduleTopic(
            topic = DailyScheduleTopic(
                id = "t_ophth",
                scheduledDateEpochDay = today,
                subjectId = "ophth",
                subjectName = "Ophthalmology",
                chapterTitle = "Lens",
                topicTitle = "Senile Cataract Management",
                subtopics = listOf("Phacoemulsification", "SICS", "Complications"),
                isMandatory = true
            ),
            actorUid = "admin_1",
            isAdmin = true,
            reason = "Assigned"
        ).getOrThrow()
        repo.updateTopicStatus("t_ophth", ScheduleTopicStatus.COMPLETED, "Completed", "student_1", false).getOrThrow()

        // Admin generates daily test (uses offline syllabus-grounded fallback in unit tests)
        val dailyTest = repo.generateAndSaveDailyTest(
            epochDay = today,
            totalMarks = 20,
            passingMarks = 10,
            durationMinutes = 30,
            questionCount = 2,
            allowedTypes = listOf(TheoryQuestionType.LONG_ANSWER, TheoryQuestionType.SHORT_ANSWER),
            instructions = "",
            adminUid = "admin_1",
            isAdmin = true
        ).getOrThrow()
        assertEquals(2, dailyTest.questions.size)
        assertEquals(20, dailyTest.totalMarks)
        assertTrue(dailyTest.topicIds.contains("t_ophth"))

        // Student starts test, writes answers (auto-saved), and submits
        val sub = repo.startOrResumeDailyTest(today, "student_1", "MBBS Student").getOrThrow()
        val q1 = dailyTest.questions[0]
        val q2 = dailyTest.questions[1]
        repo.saveDraftAnswer(sub.id, q1.id, "Phacoemulsification with foldable PCIOL is standard of care.").getOrThrow()
        repo.saveDraftAnswer(sub.id, q2.id, "Complications include posterior capsular rent and endophthalmitis.").getOrThrow()

        val submitted = repo.submitAssessmentAndEvaluate(sub.id).getOrThrow()
        assertTrue(submitted.receiptCode.startsWith("MEDAS-DTT-"))
        assertNotNull(submitted.submittedAtEpochMs)
        // Must NOT be published to student automatically before Admin approval!
        assertFalse(submitted.isPublishedToStudent)

        // Post-submission edit must be strictly blocked
        val illegalEdit = repo.saveDraftAnswer(sub.id, q1.id, "Tampered answer after submission")
        assertTrue(illegalEdit.isFailure)

        // Admin overrides marks -> must require audit reason
        val overrides = listOf(
            AdminQuestionMarkOverride(q1.id, aiProvisionalMarks = 0.0, finalApprovedMarks = 8.5, adminRemarks = "Good structure"),
            AdminQuestionMarkOverride(q2.id, aiProvisionalMarks = 0.0, finalApprovedMarks = 7.5, adminRemarks = "Missed vitreous loss")
        )
        val missingReason = repo.saveAdminEvaluationReview(
            submissionId = sub.id,
            overrides = overrides,
            overallRemarks = "Solid effort",
            publishToStudent = true,
            actorUid = "admin_1",
            actorName = "Dr. Admin",
            isAdmin = true,
            modificationReason = ""
        )
        assertTrue(missingReason.isFailure)

        // Admin approves and publishes with audit reason
        val published = repo.saveAdminEvaluationReview(
            submissionId = sub.id,
            overrides = overrides,
            overallRemarks = "Well written clinical points.",
            publishToStudent = true,
            actorUid = "admin_1",
            actorName = "Dr. Admin",
            isAdmin = true,
            modificationReason = "Manual faculty grading of offline submission"
        ).getOrThrow()
        assertEquals(SubmissionWorkflowStatus.PUBLISHED, published.status)
        assertTrue(published.isPublishedToStudent)
        assertEquals(16.0, published.finalApprovedMarks ?: 0.0, 0.01)

        val logs = repo.observeRecentAuditLogs(30).first()
        assertTrue(logs.any { it.entityId == sub.id && it.action == "APPROVED_AND_PUBLISHED" })
    }

    @Test
    fun formalExamination_enforcesTimeWindow_singleSubmissionLock_andRetakeAuthorization() = runBlocking {
        val now = System.currentTimeMillis()
        val today = AcademicDateUtils.todayEpochDay(now)
        val q = AssessmentQuestion(
            id = "fq_1",
            orderIndex = 0,
            questionText = "Discuss Epidemiology and National Control Programme for Tuberculosis (NTEP).",
            questionType = TheoryQuestionType.LONG_ANSWER.name,
            subjectName = "PSM",
            maxMarks = 20,
            rubric = listOf(RubricCriterion("r1", "Epidemiology & NTEP", 20.0))
        )

        // 1. Future (UPCOMING) exam blocks entry
        val futureExam = repo.saveFormalExam(
            exam = FormalExamination(
                id = "fe_future",
                title = "PSM Internal 1",
                subjectId = "psm",
                subjectName = "PSM",
                examDateEpochDay = today + 1,
                windowStartEpochMs = now + 3_600_000L,
                windowEndEpochMs = now + 7_200_000L,
                durationMinutes = 60,
                maxMarks = 20,
                passingMarks = 10,
                instructions = "Official exam",
                questions = listOf(q),
                lifecycle = FormalExamLifecycle.PUBLISHED
            ),
            actorUid = "admin_1",
            isAdmin = true,
            reason = "Scheduled"
        ).getOrThrow()
        assertEquals(FormalExamDisplayStatus.UPCOMING, futureExam.resolveStudentStatus(null, "student_1", now))
        assertTrue(repo.startOrResumeFormalExam(futureExam.id, "student_1", "MBBS Student", now).isFailure)

        // 2. Active window exam allows start & single submission
        val activeExam = repo.saveFormalExam(
            exam = futureExam.copy(
                id = "fe_active",
                windowStartEpochMs = now - 600_000L,
                windowEndEpochMs = now + 3_600_000L
            ),
            actorUid = "admin_1",
            isAdmin = true,
            reason = "Active exam"
        ).getOrThrow()
        assertEquals(FormalExamDisplayStatus.AVAILABLE, activeExam.resolveStudentStatus(null, "student_1", now))

        val attempt1 = repo.startOrResumeFormalExam(activeExam.id, "student_1", "MBBS Student", now).getOrThrow()
        assertEquals(1, attempt1.attemptNumber)
        repo.saveDraftAnswer(attempt1.id, q.id, "NTEP DOTS strategy and CBNAAT diagnostics.").getOrThrow()
        val submitted1 = repo.submitAssessmentAndEvaluate(attempt1.id).getOrThrow()
        assertTrue(submitted1.receiptCode.startsWith("MEDAS-FEX-"))

        // 3. Second attempt MUST be blocked without admin retake authorization
        val duplicateBlocked = repo.startOrResumeFormalExam(activeExam.id, "student_1", "MBBS Student", now)
        assertTrue(duplicateBlocked.isFailure)

        // 4. Admin authorizes retake with mandatory reason -> second attempt now permitted
        repo.authorizeFormalExamRetake(activeExam.id, "student_1", "Medical emergency during first sitting", "admin_1", true).getOrThrow()
        val attempt2 = repo.startOrResumeFormalExam(activeExam.id, "student_1", "MBBS Student", now).getOrThrow()
        assertEquals(2, attempt2.attemptNumber)

        // 5. Cancelling exam requires non-blank reason
        assertTrue(repo.updateFormalExamLifecycle(activeExam.id, FormalExamLifecycle.CANCELLED, "", "admin_1", true).isFailure)
        val cancelled = repo.updateFormalExamLifecycle(activeExam.id, FormalExamLifecycle.CANCELLED, "Rescheduled by Dean", "admin_1", true).getOrThrow()
        assertEquals(FormalExamDisplayStatus.CANCELLED, cancelled.resolveStudentStatus(null, "student_1", now))
    }

    @Test
    fun analyticsAggregator_computesPublishedExamAverage_trendDelta_schedulePct_andRepeatedMistakes() {
        val now = System.currentTimeMillis()
        val today = AcademicDateUtils.todayEpochDay(now)
        val json = Json { encodeDefaults = true }

        val ai1 = AssessmentAiEvaluationReport(
            isProvisional = true,
            totalMaxMarks = 20.0,
            totalAiMarks = 12.0,
            questionEvaluations = listOf(
                QuestionAiEvaluation(
                    questionId = "q1",
                    questionText = "NTEP Guidelines",
                    maxMarks = 20.0,
                    aiMarksAwarded = 12.0,
                    missingPoints = listOf("Forgot BNS/IPC medicolegal reporting timeline", "Missed CBNAAT drug resistance criteria")
                )
            )
        )
        val ai2 = AssessmentAiEvaluationReport(
            isProvisional = true,
            totalMaxMarks = 20.0,
            totalAiMarks = 16.0,
            questionEvaluations = listOf(
                QuestionAiEvaluation(
                    questionId = "q2",
                    questionText = "Toxicology",
                    maxMarks = 20.0,
                    aiMarksAwarded = 16.0,
                    missingPoints = listOf("Forgot BNS/IPC medicolegal reporting timeline")
                )
            )
        )

        val submissions = listOf(
            AssessmentSubmissionEntity(
                id = "s1",
                assessmentKind = AssessmentKind.DAILY_THEORY_TEST.name,
                assessmentId = "dtt_1",
                assessmentTitle = "Day 1 Test",
                subjectName = "PSM",
                scheduledDateEpochDay = today - 2,
                studentUid = "student_1",
                studentName = "Student",
                status = SubmissionWorkflowStatus.PUBLISHED.name,
                startedAtEpochMs = now - 172_800_000L,
                submittedAtEpochMs = now - 172_000_000L,
                aiEvaluationJson = json.encodeToString(AssessmentAiEvaluationReport.serializer(), ai1),
                maxMarks = 20,
                finalApprovedMarks = 12.0,
                isPublishedToStudent = true
            ),
            AssessmentSubmissionEntity(
                id = "s2",
                assessmentKind = AssessmentKind.FORMAL_EXAM.name,
                assessmentId = "fe_1",
                assessmentTitle = "FMT Internal",
                subjectName = "FMT",
                scheduledDateEpochDay = today,
                studentUid = "student_1",
                studentName = "Student",
                status = SubmissionWorkflowStatus.PUBLISHED.name,
                startedAtEpochMs = now - 3_600_000L,
                submittedAtEpochMs = now - 1_800_000L,
                aiEvaluationJson = json.encodeToString(AssessmentAiEvaluationReport.serializer(), ai2),
                maxMarks = 20,
                finalApprovedMarks = 16.0,
                isPublishedToStudent = true
            ),
            // Unpublished submission MUST NOT pollute student's official average!
            AssessmentSubmissionEntity(
                id = "s3_unpublished",
                assessmentKind = AssessmentKind.DAILY_THEORY_TEST.name,
                assessmentId = "dtt_2",
                assessmentTitle = "Unpublished Draft",
                subjectName = "ENT",
                scheduledDateEpochDay = today,
                studentUid = "student_1",
                studentName = "Student",
                status = SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL.name,
                startedAtEpochMs = now,
                maxMarks = 20,
                aiProvisionalMarks = 2.0,
                finalApprovedMarks = null,
                isPublishedToStudent = false
            )
        )

        val topics = listOf(
            DailyScheduleTopicEntity("st1", today, "psm", "PSM", "Ch1", "Topic 1", status = "COMPLETED", lastModifiedAtEpochMs = now),
            DailyScheduleTopicEntity("st2", today, "fmt", "FMT", "Ch2", "Topic 2", status = "NOT_STARTED", lastModifiedAtEpochMs = now)
        )

        val snap = AnalyticsAggregator.compute(
            preferences = StudentPreferences(),
            subjects = emptyList(),
            coverage = CoverageOverview(),
            stage4Summary = Stage4StudySummary(),
            flashcards = emptyList(),
            theoryMocks = emptyList(),
            neetPgAttempts = emptyList(),
            neetPgMocks = emptyList(),
            clinicalProgress = emptyList(),
            spotterAttempts = emptyList(),
            pharmaMastery = emptyList(),
            studyLogs = emptyList(),
            recentNotes = emptyList(),
            nowMs = now,
            scheduleTopics = topics,
            publishedAssessments = submissions
        )

        assertEquals(2, snap.publishedAssessmentsCount)
        assertEquals(70, snap.averagePublishedExamPercent) // avg(60%, 80%) = 70%
        assertEquals(20, snap.scoreTrendDeltaPercent) // 80% - 60% = +20%
        assertEquals(50, snap.dailyScheduleCompletionPercent)
        assertEquals(50, snap.overallScheduleCompletionPercent)
        assertTrue(snap.repeatedMistakes.any { it.contains("Forgot BNS/IPC medicolegal reporting timeline (2x)") })
    }
}
