package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.academic.AcademicDateUtils
import com.example.data.academic.AcademicManagementRepository
import com.example.data.academic.PostTestReviewRepository
import com.example.data.ai.StrictTheoryAiEvaluator
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.DailyTheoryTestEntity
import com.example.data.local.MedAsDatabase
import com.example.data.local.ParentStudentLinkEntity
import com.example.data.local.StudentProfileEntity
import com.example.data.parent.ParentMonitoringRepository
import com.example.domain.model.AdminQuestionMarkOverride
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.EvaluationVersionAction
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.MistakeMasteryStatus
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ParentStudentLinkStatus
import com.example.domain.model.QuestionAiEvaluation
import com.example.domain.model.RubricComponentScore
import com.example.domain.model.RubricCriterion
import com.example.domain.model.StudentQuestionAnswer
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TheoryQuestionType
import com.example.domain.model.UploadedSheetPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class PostTestReviewModuleTest {

    private lateinit var context: Context
    private lateinit var db: MedAsDatabase
    private lateinit var academicRepo: AcademicManagementRepository
    private lateinit var postTestRepo: PostTestReviewRepository
    private lateinit var parentRepo: ParentMonitoringRepository

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        academicRepo = AcademicManagementRepository(
            context = context,
            dao = db.academicAssessmentDao(),
            aiEvaluator = StrictTheoryAiEvaluator(context = null),
            enableCloudSync = false,
            postTestReviewDao = db.postTestReviewDao()
        )
        postTestRepo = PostTestReviewRepository(
            context = context,
            academicDao = db.academicAssessmentDao(),
            postTestDao = db.postTestReviewDao(),
            parentDao = db.parentLinkingDao(),
            enableCloudSync = false
        )
        parentRepo = ParentMonitoringRepository(
            context = context,
            parentDao = db.parentLinkingDao(),
            academicDao = db.academicAssessmentDao(),
            enableCloudSync = false
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun migration12To13_preservesSubmissionsAndCreatesPostTestTables() {
        val dbFile = File(context.cacheDir, "migration_12_13_test.db")
        if (dbFile.exists()) dbFile.delete()

        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbFile.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS assessment_submissions (
                            id TEXT PRIMARY KEY NOT NULL,
                            assessment_kind TEXT NOT NULL,
                            assessment_id TEXT NOT NULL,
                            assessment_title TEXT NOT NULL,
                            subject_name TEXT NOT NULL,
                            scheduled_date_epoch_day INTEGER NOT NULL,
                            student_uid TEXT NOT NULL,
                            student_name TEXT NOT NULL,
                            attempt_number INTEGER NOT NULL DEFAULT 1,
                            status TEXT NOT NULL,
                            started_at_epoch_ms INTEGER NOT NULL,
                            submitted_at_epoch_ms INTEGER,
                            receipt_code TEXT NOT NULL DEFAULT '',
                            answers_json TEXT NOT NULL DEFAULT '[]',
                            uploaded_sheets_json TEXT NOT NULL DEFAULT '[]',
                            ai_evaluation_json TEXT,
                            admin_review_json TEXT,
                            max_marks INTEGER NOT NULL,
                            ai_provisional_marks REAL,
                            final_approved_marks REAL,
                            is_published_to_student INTEGER NOT NULL DEFAULT 0,
                            synced INTEGER NOT NULL DEFAULT 0
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO assessment_submissions (
                            id, assessment_kind, assessment_id, assessment_title, subject_name,
                            scheduled_date_epoch_day, student_uid, student_name, status, started_at_epoch_ms, max_marks
                        ) VALUES ('sub_legacy', 'DAILY_THEORY_TEST', 'dt_1', 'Legacy Test', 'ENT', 20000, 'stu_1', 'Aarav', 'PUBLISHED', 1000, 20)
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        val sqlite = helper.writableDatabase
        MedAsDatabase.MIGRATION_12_13.migrate(sqlite)

        listOf("evaluation_versions", "mistake_notebook_entries").forEach { table ->
            val c = sqlite.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table))
            assertTrue("Expected $table to exist after MIGRATION_12_13", c.moveToFirst())
            c.close()
        }

        val subCursor = sqlite.query(
            "SELECT original_submission_checksum, evaluation_version, published_at_epoch_ms FROM assessment_submissions WHERE id = 'sub_legacy'"
        )
        assertTrue("Legacy submission row must be preserved", subCursor.moveToFirst())
        assertEquals("", subCursor.getString(0))
        assertEquals(0, subCursor.getInt(1))
        assertTrue(subCursor.isNull(2))
        subCursor.close()
        helper.close()
        dbFile.delete()
    }

    @Test
    fun adminEvaluationWorkflow_requiresReasons_preservesOriginalSubmission_andRecordsVersionHistory() = runBlocking {
        val seeded = seedSubmittedTestWithProvisionalAi(
            submissionId = "sub_admin_flow",
            studentUid = "student_alpha",
            studentName = "Aarav Sharma"
        )

        // 1. Original submission is permanently locked against student edits
        val postSubmitEdit = academicRepo.saveDraftAnswer(
            submissionId = seeded.submissionId,
            questionId = seeded.q1.id,
            typedAnswer = "Trying to tamper after submit"
        )
        assertTrue("Post-submission edit by student must fail", postSubmitEdit.isFailure)

        // 2. Non-admin cannot reject, approve, publish, or withdraw
        assertTrue(
            academicRepo.rejectAiEvaluation(seeded.submissionId, "Bad AI", "student_alpha", "Student", isAdmin = false).isFailure
        )
        assertTrue(
            academicRepo.saveAdminEvaluationReview(
                submissionId = seeded.submissionId,
                overrides = listOf(AdminQuestionMarkOverride(seeded.q1.id, 7.0, 7.0)),
                overallRemarks = "Unauthorized",
                publishToStudent = true,
                actorUid = "student_alpha",
                actorName = "Student",
                isAdmin = false,
                modificationReason = "Attempted self-publish"
            ).isFailure
        )

        // 3. Reject AI requires mandatory reason
        assertTrue(
            academicRepo.rejectAiEvaluation(seeded.submissionId, "   ", "admin_1", "Dr. Rao", isAdmin = true).isFailure
        )
        val rejected = academicRepo.rejectAiEvaluation(
            submissionId = seeded.submissionId,
            rejectionReason = "AI missed credit for equivalent diagram labeling on page 2.",
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true
        ).getOrThrow()
        assertEquals(SubmissionWorkflowStatus.REJECTED_FOR_REVALUATION, rejected.status)
        assertFalse(rejected.isPublishedToStudent)
        assertEquals("Original submission checksum must remain unchanged", seeded.checksum, rejected.originalSubmissionChecksum)
        assertEquals("Original student answers must remain untouched", seeded.originalAnswers, rejected.answers)
        assertEquals("Original uploaded sheets must remain untouched", seeded.originalSheets, rejected.uploadedSheets)

        // 4. Mark override without mandatory reason fails
        val overrideWithoutReason = academicRepo.saveAdminEvaluationReview(
            submissionId = seeded.submissionId,
            overrides = listOf(
                AdminQuestionMarkOverride(seeded.q1.id, aiProvisionalMarks = 7.0, finalApprovedMarks = 8.5, adminRemarks = "Diagram credit"),
                AdminQuestionMarkOverride(seeded.q2.id, aiProvisionalMarks = 5.0, finalApprovedMarks = 5.0)
            ),
            overallRemarks = "Good clinical reasoning",
            publishToStudent = false,
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true,
            modificationReason = ""
        )
        assertTrue("Override without reason must fail", overrideWithoutReason.isFailure)

        // 5. Approve Draft (unpublished) stays hidden from student
        val approvedDraft = academicRepo.saveAdminEvaluationReview(
            submissionId = seeded.submissionId,
            overrides = listOf(
                AdminQuestionMarkOverride(seeded.q1.id, aiProvisionalMarks = 7.0, finalApprovedMarks = 8.5, adminRemarks = "Diagram credit"),
                AdminQuestionMarkOverride(seeded.q2.id, aiProvisionalMarks = 5.0, finalApprovedMarks = 5.0)
            ),
            overallRemarks = "Verified against Dhingra ENT standard",
            publishToStudent = false,
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true,
            modificationReason = "Added +1.5 marks for well-labelled tympanic membrane diagram on sheet 1."
        ).getOrThrow()
        assertEquals(SubmissionWorkflowStatus.EVALUATED_APPROVED, approvedDraft.status)
        assertFalse(approvedDraft.isPublishedToStudent)
        assertTrue(
            "Draft approved result must not be exposed to student before publish",
            postTestRepo.loadPublishedReviewBundleForStudent("student_alpha", seeded.submissionId).isFailure
        )

        // 6. Approve & Publish makes it visible and populates Mistake Notebook
        val published = academicRepo.saveAdminEvaluationReview(
            submissionId = seeded.submissionId,
            overrides = listOf(
                AdminQuestionMarkOverride(seeded.q1.id, aiProvisionalMarks = 7.0, finalApprovedMarks = 8.5, adminRemarks = "Diagram credit"),
                AdminQuestionMarkOverride(seeded.q2.id, aiProvisionalMarks = 5.0, finalApprovedMarks = 5.0)
            ),
            overallRemarks = "Officially approved and published",
            publishToStudent = true,
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true,
            modificationReason = "Final faculty sign-off and publication."
        ).getOrThrow()
        assertEquals(SubmissionWorkflowStatus.PUBLISHED, published.status)
        assertTrue(published.isPublishedToStudent)
        assertNotNull(published.publishedAtEpochMs)
        assertEquals(13.5, published.finalApprovedMarks ?: 0.0, 0.01)
        assertEquals(seeded.checksum, published.originalSubmissionChecksum)

        // 7. Withdraw publication hides result again and clears mistake entries
        val withdrawn = academicRepo.withdrawPublishedResult(
            submissionId = seeded.submissionId,
            withdrawReason = "Re-checking Q2 rubric weightage.",
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true
        ).getOrThrow()
        assertFalse(withdrawn.isPublishedToStudent)
        assertEquals(SubmissionWorkflowStatus.EVALUATED_APPROVED, withdrawn.status)
        assertTrue(postTestRepo.observePublishedSubmissionsForStudent("student_alpha").first().isEmpty())

        // 8. Admin-only evaluation version history captured every step cleanly
        assertTrue(postTestRepo.getEvaluationVersionsForAdminSync(seeded.submissionId, isAdmin = false).isFailure)
        val versions = postTestRepo.getEvaluationVersionsForAdminSync(seeded.submissionId, isAdmin = true).getOrThrow()
        assertEquals(4, versions.size)
        val actions = versions.map { it.action }
        assertTrue(EvaluationVersionAction.ADMIN_REJECTED_AI in actions)
        assertTrue(EvaluationVersionAction.ADMIN_MODIFIED_MARKS in actions)
        assertTrue(EvaluationVersionAction.ADMIN_PUBLISHED in actions)
        assertTrue(EvaluationVersionAction.ADMIN_UNPUBLISHED in actions)
    }

    @Test
    fun studentPostTestReview_mistakeNotebook_wrongQuestionRetry_andCrossStudentIsolation() = runBlocking {
        val seeded = seedSubmittedTestWithProvisionalAi(
            submissionId = "sub_student_pub",
            studentUid = "student_alpha",
            studentName = "Aarav Sharma"
        )
        academicRepo.saveAdminEvaluationReview(
            submissionId = seeded.submissionId,
            overrides = listOf(
                AdminQuestionMarkOverride(seeded.q1.id, 7.0, 7.5, adminRemarks = "Good structure"),
                AdminQuestionMarkOverride(seeded.q2.id, 5.0, 5.0, adminRemarks = "Revise antibiotic dosing")
            ),
            overallRemarks = "Solid effort; focus on ASOM dosing",
            publishToStudent = true,
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true,
            modificationReason = "Awarded +0.5 for clear subheadings on Q1."
        ).getOrThrow()

        // Cross-student isolation enforced
        val otherStudentAttempt = postTestRepo.loadPublishedReviewBundleForStudent("student_beta", seeded.submissionId)
        assertTrue("Another student must NEVER access student_alpha's submission", otherStudentAttempt.isFailure)
        assertTrue(otherStudentAttempt.exceptionOrNull() is SecurityException)

        // Owner student loads full published bundle
        val bundle = postTestRepo.loadPublishedReviewBundleForStudent("student_alpha", seeded.submissionId).getOrThrow()
        assertFalse(bundle.isReadOnlyParentMode)
        assertEquals(12.5, bundle.submission.finalApprovedMarks ?: 0.0, 0.01)
        assertEquals(2, bundle.submission.uploadedSheets.size)
        assertEquals(2, bundle.mistakeEntries.size)

        // Mistake Notebook retry preserves original submission untouched
        val q2Mistake = bundle.mistakeEntries.first { it.questionId == seeded.q2.id }
        val retried = postTestRepo.submitMistakeRetryAttempt(
            actorUid = "student_alpha",
            actorRole = MedAsUserRole.STUDENT,
            entryId = q2Mistake.entryId,
            retryAnswerText = "First-line ASOM management: Oral Amoxicillin 40-50 mg/kg/day for 7-10 days, analgesics, nasal decongestants, dry mopping, and myringotomy for bulging TM.",
            coveredMissingPoints = q2Mistake.missingPoints + q2Mistake.incorrectStatements,
            reflectionNote = "Always include exact dose and 7-10 day duration.",
            markMastered = true
        ).getOrThrow()
        assertEquals(1, retried.retryAttempts.size)
        assertEquals(1, retried.revisionCount)
        assertEquals(MistakeMasteryStatus.MASTERED, retried.masteryStatus)

        // Confirm original submission is 100% untouched after student retry!
        val submissionAfterRetry = db.academicAssessmentDao().getSubmissionByIdSync(seeded.submissionId)!!
        assertEquals(seeded.checksum, submissionAfterRetry.originalSubmissionChecksum)
        assertEquals(12.5, submissionAfterRetry.finalApprovedMarks ?: 0.0, 0.01)
        val answersAfterRetry = json.decodeFromString(
            ListSerializer(StudentQuestionAnswer.serializer()),
            submissionAfterRetry.answersJson
        )
        assertEquals(seeded.originalAnswers, answersAfterRetry)

        // Performance Analysis computation
        val publishedList = postTestRepo.observePublishedSubmissionsForStudent("student_alpha").first()
        val allMistakes = postTestRepo.observeMistakeNotebookForStudent("student_alpha").first()
        val analysis = postTestRepo.computePerformanceAnalysis(publishedList, allMistakes)
        assertEquals(1, analysis.publishedCount)
        assertEquals(63, analysis.overallAveragePercent) // 12.5 / 20 = 62.5 -> 63%
        assertEquals(1, analysis.masteredMistakesCount)
        assertEquals(1, analysis.activeMistakesCount)
        assertTrue(analysis.topicWeaknesses.isNotEmpty())
        assertTrue(analysis.recommendedActions.isNotEmpty())
    }

    @Test
    fun parentReadOnlyAccess_hidesProvisionalMarks_enforcesLinkAndBlocksMutations() = runBlocking {
        val now = System.currentTimeMillis()
        val today = AcademicDateUtils.todayEpochDay()

        // Create student profile & active parent link for parent_1 -> student_alpha
        db.parentLinkingDao().upsertStudentProfile(
            StudentProfileEntity(
                studentUid = "student_alpha",
                studentCode = "MED-ALPHA",
                fullName = "Aarav Sharma",
                email = "aarav@med.edu",
                academicYearLabel = "3rd Year Part 1",
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        db.parentLinkingDao().upsertLink(
            ParentStudentLinkEntity(
                linkId = "link_parent1_alpha",
                parentUid = "parent_1",
                parentName = "Meera Sharma",
                parentVerifiedContact = "meera@parent.com",
                studentUid = "student_alpha",
                studentName = "Aarav Sharma",
                studentCode = "MED-ALPHA",
                relationship = ParentRelationship.MOTHER.name,
                status = ParentStudentLinkStatus.ACTIVE.name,
                approvedByAdminUid = "admin_1",
                approvedAtEpochMs = now,
                sourceInvitationId = "inv_1",
                sourceRequestId = "req_1"
            )
        )
        // Revoked link for parent_revoked -> student_alpha
        db.parentLinkingDao().upsertLink(
            ParentStudentLinkEntity(
                linkId = "link_revoked_alpha",
                parentUid = "parent_revoked",
                parentName = "Old Guardian",
                parentVerifiedContact = "old@parent.com",
                studentUid = "student_alpha",
                studentName = "Aarav Sharma",
                studentCode = "MED-ALPHA",
                relationship = ParentRelationship.GUARDIAN.name,
                status = ParentStudentLinkStatus.REVOKED.name,
                approvedByAdminUid = "admin_1",
                approvedAtEpochMs = now - 5000,
                sourceInvitationId = "inv_old",
                sourceRequestId = "req_old",
                revokedAtEpochMs = now
            )
        )

        // Seed 1 PUBLISHED submission and 1 UNPUBLISHED AI PROVISIONAL submission
        val pubSeed = seedSubmittedTestWithProvisionalAi("sub_pub_parent", "student_alpha", "Aarav Sharma")
        academicRepo.saveAdminEvaluationReview(
            submissionId = pubSeed.submissionId,
            overrides = listOf(
                AdminQuestionMarkOverride(pubSeed.q1.id, 7.0, 8.0, adminRemarks = "Accurate anatomy"),
                AdminQuestionMarkOverride(pubSeed.q2.id, 5.0, 6.0, adminRemarks = "Good staging")
            ),
            overallRemarks = "Approved for parent and student review",
            publishToStudent = true,
            actorUid = "admin_1",
            actorName = "Dr. Rao",
            isAdmin = true,
            modificationReason = "Verified handwriting and rubric credit."
        ).getOrThrow()

        val unpubSeed = seedSubmittedTestWithProvisionalAi("sub_provisional_hidden", "student_alpha", "Aarav Sharma")

        // 1. Authorized Parent sees ONLY published submission, with aiProvisionalMarks STRICTLY NULL
        val parentVisible = postTestRepo.observePublishedSubmissionsForParent("parent_1", "student_alpha").first()
        assertEquals(1, parentVisible.size)
        assertEquals(pubSeed.submissionId, parentVisible.first().id)
        assertNull("Provisional AI marks must NEVER be exposed to parents", parentVisible.first().aiProvisionalMarks)
        assertEquals(14.0, parentVisible.first().finalApprovedMarks ?: 0.0, 0.01)

        // 2. Direct load of unpublished AI provisional evaluation by Parent MUST FAIL with SecurityException
        val unpubLoad = postTestRepo.loadPublishedReviewBundleForParent("parent_1", "student_alpha", unpubSeed.submissionId)
        assertTrue("Parent must NEVER access unpublished/provisional evaluation", unpubLoad.isFailure)
        assertTrue(unpubLoad.exceptionOrNull() is SecurityException)

        // 3. Direct load of published evaluation succeeds in read-only mode, with original answer sheets & sanitized AI marks
        val parentBundle = postTestRepo.loadPublishedReviewBundleForParent("parent_1", "student_alpha", pubSeed.submissionId).getOrThrow()
        assertTrue(parentBundle.isReadOnlyParentMode)
        assertNull(parentBundle.submission.aiProvisionalMarks)
        assertEquals(2, parentBundle.submission.uploadedSheets.size)
        assertFalse(parentBundle.submission.aiEvaluation?.isProvisional ?: true)

        // 4. ParentMonitoringRepository snapshot also strips aiProvisionalMarks completely
        val monitoringSnap = parentRepo.getAuthorizedMonitoringSnapshot("parent_1", "student_alpha", today).getOrThrow()
        assertEquals(1, monitoringSnap.dailyTestRecords.size)
        assertNull("ParentMonitoringSnapshot must never expose aiProvisionalMarks", monitoringSnap.dailyTestRecords.first().aiProvisionalMarks)
        assertEquals(14.0, monitoringSnap.dailyTestRecords.first().finalApprovedMarks ?: 0.0, 0.01)

        // 5. Parent cannot submit retries or modify revision tracking (strict read-only!)
        val mistakeId = parentBundle.mistakeEntries.first().entryId
        val parentRetry = postTestRepo.submitMistakeRetryAttempt(
            actorUid = "parent_1",
            actorRole = MedAsUserRole.PARENT,
            entryId = mistakeId,
            retryAnswerText = "Parent trying to submit retry answer",
            coveredMissingPoints = emptyList()
        )
        assertTrue(parentRetry.isFailure)
        assertTrue(parentRetry.exceptionOrNull() is SecurityException)

        val parentRevisionEdit = postTestRepo.updateMistakeRevisionTracking(
            actorUid = "parent_1",
            actorRole = MedAsUserRole.PARENT,
            entryId = mistakeId,
            masteryStatus = MistakeMasteryStatus.MASTERED,
            personalNotes = "Parent edit attempt"
        )
        assertTrue(parentRevisionEdit.isFailure)
        assertTrue(parentRevisionEdit.exceptionOrNull() is SecurityException)

        // 6. Revoked or unlinked parent is completely blocked
        assertTrue(postTestRepo.observePublishedSubmissionsForParent("parent_revoked", "student_alpha").first().isEmpty())
        assertTrue(postTestRepo.loadPublishedReviewBundleForParent("parent_revoked", "student_alpha", pubSeed.submissionId).isFailure)
        assertTrue(postTestRepo.loadPublishedReviewBundleForParent("parent_unlinked", "student_alpha", pubSeed.submissionId).isFailure)
    }

    private data class SeededSubmission(
        val submissionId: String,
        val q1: AssessmentQuestion,
        val q2: AssessmentQuestion,
        val originalAnswers: List<StudentQuestionAnswer>,
        val originalSheets: List<UploadedSheetPage>,
        val checksum: String
    )

    private suspend fun seedSubmittedTestWithProvisionalAi(
        submissionId: String,
        studentUid: String,
        studentName: String
    ): SeededSubmission {
        val today = AcademicDateUtils.todayEpochDay()
        val now = System.currentTimeMillis()
        val testId = "dt_$submissionId"

        val q1 = AssessmentQuestion(
            id = "${submissionId}_q1",
            questionType = TheoryQuestionType.SHORT_ANSWER.name,
            questionText = "Describe the layers and nerve supply of the Tympanic Membrane.",
            subjectName = "ENT",
            chapterTitle = "Anatomy of Ear",
            topicTitle = "Tympanic Membrane",
            maxMarks = 10,
            rubric = listOf(
                RubricCriterion(id = "r1", title = "Three histological layers", maxMarks = 4.0, expectedPoints = listOf("Outer, middle fibrous, inner mucosal")),
                RubricCriterion(id = "r2", title = "Sensory nerve supply", maxMarks = 4.0, expectedPoints = listOf("V3, X, IX")),
                RubricCriterion(id = "r3", title = "Cone of light & blood supply", maxMarks = 2.0, expectedPoints = listOf("Anteroinferior quadrant + arterial supply"))
            ),
            modelAnswer = "Outer stratified squamous, middle fibrous, inner mucosal; V3 + X laterally, IX medially; cone of light in anteroinferior quadrant.",
            textbookReference = "Dhingra ENT Ch. 1"
        )
        val q2 = AssessmentQuestion(
            id = "${submissionId}_q2",
            questionType = TheoryQuestionType.CLINICAL_CASE.name,
            questionText = "Outline stages and management of Acute Suppurative Otitis Media (ASOM).",
            subjectName = "ENT",
            chapterTitle = "Diseases of Middle Ear",
            topicTitle = "ASOM Management",
            maxMarks = 10,
            rubric = listOf(
                RubricCriterion(id = "r4", title = "4 Clinical stages", maxMarks = 4.0, expectedPoints = listOf("Tubal occlusion, presuppuration, suppuration, resolution")),
                RubricCriterion(id = "r5", title = "Medical & surgical therapy", maxMarks = 6.0, expectedPoints = listOf("Amoxicillin 7-10 days + myringotomy"))
            ),
            modelAnswer = "4 stages; oral Amoxicillin 40-50 mg/kg/day for 7-10 days, analgesics, decongestants, dry mopping, myringotomy.",
            textbookReference = "Dhingra ENT Ch. 11"
        )

        db.academicAssessmentDao().upsertDailyTest(
            DailyTheoryTestEntity(
                id = testId,
                scheduledDateEpochDay = today,
                title = "ENT Daily Theory Test ($submissionId)",
                subjectNamesJson = "[\"ENT\"]",
                topicIdsJson = "[]",
                topicTitlesJson = "[\"Tympanic Membrane\",\"ASOM Management\"]",
                totalMarks = 20,
                passingMarks = 10,
                durationMinutes = 30,
                questionCount = 2,
                instructions = "Answer clearly",
                questionsJson = json.encodeToString(ListSerializer(AssessmentQuestion.serializer()), listOf(q1, q2)),
                createdAtEpochMs = now - 60_000L
            )
        )

        val sheets = listOf(
            UploadedSheetPage(
                pageOrder = 1,
                fileName = "sheet_page_1.jpg",
                mimeType = "image/jpeg",
                localUri = "content://medas/sheet1.jpg",
                sha256Checksum = "1111aaaa2222bbbb",
                uploadedAtEpochMs = now - 30_000L
            ),
            UploadedSheetPage(
                pageOrder = 2,
                fileName = "sheet_page_2.pdf",
                mimeType = "application/pdf",
                localUri = "content://medas/sheet2.pdf",
                sha256Checksum = "3333cccc4444dddd",
                uploadedAtEpochMs = now - 25_000L
            )
        )
        val answers = listOf(
            StudentQuestionAnswer(
                questionId = q1.id,
                typedAnswer = "Outer epithelial, middle fibrous, inner mucosal. Supplied by auriculotemporal and Arnold nerve laterally, tympanic branch of IX medially.",
                attachedPages = listOf(sheets[0]),
                lastSavedAtEpochMs = now - 20_000L
            ),
            StudentQuestionAnswer(
                questionId = q2.id,
                typedAnswer = "Stages: tubal occlusion, presuppuration, suppuration, resolution. Give amoxicillin and myringotomy if bulging.",
                attachedPages = listOf(sheets[1]),
                lastSavedAtEpochMs = now - 18_000L
            )
        )

        val aiReport = AssessmentAiEvaluationReport(
            isProvisional = true,
            evaluatedAtEpochMs = now - 10_000L,
            totalMaxMarks = 20.0,
            totalAiMarks = 12.0,
            overallSummary = "Solid core knowledge; revise antibiotic duration and arterial supply.",
            extractedPagesCount = 2,
            questionEvaluations = listOf(
                QuestionAiEvaluation(
                    questionId = q1.id,
                    questionText = q1.questionText,
                    maxMarks = 10.0,
                    aiMarksAwarded = 7.0,
                    rubricBreakdown = listOf(
                        RubricComponentScore("Three histological layers", 4.0, 4.0, "All three layers accurate"),
                        RubricComponentScore("Sensory nerve supply", 4.0, 3.0, "Accurate nerves"),
                        RubricComponentScore("Cone of light & blood supply", 2.0, 0.0, "Not mentioned")
                    ),
                    correctPoints = listOf("All 3 layers listed", "V3, X, IX sensory supply accurate"),
                    equivalentWordingAccepted = listOf("tympanic branch of IX credited as Jacobson nerve"),
                    missingPoints = listOf("Cone of light anteroinferior quadrant", "Arterial blood supply"),
                    detailedExplanation = "Deducted 3 marks for missing cone of light location and blood supply.",
                    deductionExplanation = "-2 for blood supply/cone of light; -1 for pars flaccida nuance.",
                    modelAnswer = q1.modelAnswer,
                    textbookReference = q1.textbookReference,
                    improvementSuggestions = listOf("Include anteroinferior quadrant of cone of light")
                ),
                QuestionAiEvaluation(
                    questionId = q2.id,
                    questionText = q2.questionText,
                    maxMarks = 10.0,
                    aiMarksAwarded = 5.0,
                    rubricBreakdown = listOf(
                        RubricComponentScore("4 Clinical stages", 4.0, 3.0, "All 4 stages named"),
                        RubricComponentScore("Medical & surgical therapy", 6.0, 2.0, "Dose/duration omitted")
                    ),
                    correctPoints = listOf("4 stages accurately sequenced", "Myringotomy indication noted"),
                    missingPoints = listOf("Amoxicillin dosage (40-50 mg/kg/day) and 7-10 day duration", "Dry mopping and decongestants"),
                    incorrectStatements = listOf("Did not mention supportive analgesics/ear toilet"),
                    contradictions = emptyList(),
                    detailedExplanation = "Clinical staging is strong, but medical therapy lacks university-exam dose and duration.",
                    deductionExplanation = "-5 for incomplete therapy protocol.",
                    modelAnswer = q2.modelAnswer,
                    textbookReference = q2.textbookReference,
                    improvementSuggestions = listOf("Memorize first-line ASOM antibiotic dosage & duration")
                )
            )
        )

        val checksum = "sha256_locked_$submissionId"
        db.academicAssessmentDao().upsertSubmission(
            AssessmentSubmissionEntity(
                id = submissionId,
                assessmentKind = AssessmentKind.DAILY_THEORY_TEST.name,
                assessmentId = testId,
                assessmentTitle = "ENT Daily Theory Test ($submissionId)",
                subjectName = "ENT",
                scheduledDateEpochDay = today,
                studentUid = studentUid,
                studentName = studentName,
                attemptNumber = 1,
                status = SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL.name,
                startedAtEpochMs = now - 40_000L,
                submittedAtEpochMs = now - 15_000L,
                receiptCode = "MEDAS-$submissionId",
                answersJson = json.encodeToString(ListSerializer(StudentQuestionAnswer.serializer()), answers),
                uploadedSheetsJson = json.encodeToString(ListSerializer(UploadedSheetPage.serializer()), sheets),
                aiEvaluationJson = json.encodeToString(AssessmentAiEvaluationReport.serializer(), aiReport),
                maxMarks = 20,
                aiProvisionalMarks = 12.0,
                finalApprovedMarks = null,
                isPublishedToStudent = false,
                originalSubmissionChecksum = checksum,
                evaluationVersion = 1
            )
        )

        return SeededSubmission(
            submissionId = submissionId,
            q1 = q1,
            q2 = q2,
            originalAnswers = answers,
            originalSheets = sheets,
            checksum = checksum
        )
    }
}
