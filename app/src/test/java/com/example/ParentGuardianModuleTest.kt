package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.academic.AcademicDateUtils
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.DailyTheoryTestEntity
import com.example.data.local.FormalExaminationEntity
import com.example.data.local.MedAsDatabase
import com.example.data.parent.ParentMonitoringRepository
import com.example.data.pdf.ParentWeeklyReportPdfExporter
import com.example.domain.model.AdminEvaluationReview
import com.example.domain.model.AssessmentAiEvaluationReport
import com.example.domain.model.AssessmentKind
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.ParentAuthProvider
import com.example.domain.model.ParentMarkStatus
import com.example.domain.model.ParentNotificationCategory
import com.example.domain.model.ParentNotificationPreferences
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ParentStudentLinkStatus
import com.example.domain.model.QuestionAiEvaluation
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.SubmissionWorkflowStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class ParentGuardianModuleTest {

    private lateinit var context: Context
    private lateinit var db: MedAsDatabase
    private lateinit var repo: ParentMonitoringRepository
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ParentMonitoringRepository(
            context = context,
            parentDao = db.parentLinkingDao(),
            academicDao = db.academicAssessmentDao(),
            enableCloudSync = false
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun parentInvitation_adminOnly_singleUse_multiGuardian_andRevocationIsolation() = runBlocking {
        // Register two students
        repo.registerOrSyncStudentProfile(
            studentUid = "student_alpha",
            studentCode = "MED-101",
            fullName = "Aarav Sharma",
            email = "aarav@med.edu",
            academicYearLabel = "2nd MBBS"
        ).getOrThrow()

        repo.registerOrSyncStudentProfile(
            studentUid = "student_beta",
            studentCode = "MED-202",
            fullName = "Diya Verma",
            email = "diya@med.edu",
            academicYearLabel = "3rd MBBS"
        ).getOrThrow()

        // Non-admin CANNOT generate parent invitations
        val unauthorizedInvite = repo.createParentInvitation(
            isAdmin = false,
            adminUid = "student_alpha",
            adminEmail = "aarav@med.edu",
            studentUid = "student_alpha"
        )
        assertTrue("Non-admin must be blocked from creating invitations", unauthorizedInvite.isFailure)

        // Admin generates single-use invitation for Student Alpha
        val gen1 = repo.createParentInvitation(
            isAdmin = true,
            adminUid = "admin_1",
            adminEmail = "admin@medas.edu",
            studentUid = "student_alpha",
            ttlHours = 24
        ).getOrThrow()

        // Plaintext code is NOT stored in DB (only SHA-256 hash)
        assertNotEquals(gen1.plaintextCode, gen1.invitation.codeHash)
        assertEquals(64, gen1.invitation.codeHash.length)

        // Unverified contact parent CANNOT redeem code
        val unverifiedRedeem = repo.redeemInvitationCode(
            parentUid = "parent_mother",
            parentName = "Meera Sharma",
            parentVerifiedContact = "meera@family.com",
            parentAuthProvider = ParentAuthProvider.EMAIL,
            isContactVerified = false,
            rawCode = gen1.plaintextCode,
            relationship = ParentRelationship.MOTHER
        )
        assertTrue("Unverified guardian must be rejected", unverifiedRedeem.isFailure)

        // Verified Mother redeems code -> PENDING request (not active yet!)
        repo.ensureParentProfile(
            parentUid = "parent_mother",
            fullName = "Meera Sharma",
            email = "meera@family.com",
            phoneNumber = "",
            authProvider = ParentAuthProvider.GOOGLE,
            isContactVerified = true
        ).getOrThrow()

        val req1 = repo.redeemInvitationCode(
            parentUid = "parent_mother",
            parentName = "Meera Sharma",
            parentVerifiedContact = "meera@family.com",
            parentAuthProvider = ParentAuthProvider.GOOGLE,
            isContactVerified = true,
            rawCode = gen1.plaintextCode,
            relationship = ParentRelationship.MOTHER
        ).getOrThrow()

        // Single-use replay MUST fail
        val replayAttempt = repo.redeemInvitationCode(
            parentUid = "parent_other",
            parentName = "Intruder",
            parentVerifiedContact = "intruder@test.com",
            parentAuthProvider = ParentAuthProvider.EMAIL,
            isContactVerified = true,
            rawCode = gen1.plaintextCode,
            relationship = ParentRelationship.GUARDIAN
        )
        assertTrue("Single-use code replay must fail", replayAttempt.isFailure)

        // Before admin approval, Mother CANNOT view Student Alpha's report
        val preApprovalRead = repo.getAuthorizedMonitoringSnapshot("parent_mother", "student_alpha")
        assertTrue("Unapproved parent must be denied access", preApprovalRead.isFailure)

        // Non-admin CANNOT approve link request
        val nonAdminApprove = repo.reviewLinkRequest(
            isAdmin = false,
            adminUid = "parent_mother",
            adminEmail = "meera@family.com",
            requestId = req1.requestId,
            approve = true
        )
        assertTrue("Parent must never self-approve link requests", nonAdminApprove.isFailure)

        // Admin approves Mother's link
        val link1 = repo.reviewLinkRequest(
            isAdmin = true,
            adminUid = "admin_1",
            adminEmail = "admin@medas.edu",
            requestId = req1.requestId,
            approve = true,
            reviewNotes = "Verified ID"
        ).getOrThrow()
        assertNotNull(link1)
        assertEquals(ParentStudentLinkStatus.ACTIVE, link1!!.status)

        // Multiple guardians for the same student: Father also links via second invitation
        val gen2 = repo.createParentInvitation(
            isAdmin = true,
            adminUid = "admin_1",
            adminEmail = "admin@medas.edu",
            studentUid = "student_alpha"
        ).getOrThrow()
        val req2 = repo.redeemInvitationCode(
            parentUid = "parent_father",
            parentName = "Rajesh Sharma",
            parentVerifiedContact = "rajesh@family.com",
            parentAuthProvider = ParentAuthProvider.EMAIL,
            isContactVerified = true,
            rawCode = gen2.plaintextCode,
            relationship = ParentRelationship.FATHER
        ).getOrThrow()
        repo.reviewLinkRequest(
            isAdmin = true,
            adminUid = "admin_1",
            adminEmail = "admin@medas.edu",
            requestId = req2.requestId,
            approve = true
        ).getOrThrow()

        val studentAlphaGuardians = repo.observeLinksForStudent("student_alpha").first()
        assertEquals(2, studentAlphaGuardians.count { it.status == ParentStudentLinkStatus.ACTIVE })

        // Strict isolation: Mother linked to Alpha CANNOT access Beta's data or message about Beta
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_mother", "student_alpha").isSuccess)
        assertTrue(
            "Parent must NEVER access another student's records",
            repo.getAuthorizedMonitoringSnapshot("parent_mother", "student_beta").isFailure
        )
        assertTrue(
            "Parent must NEVER send messages for an unlinked student",
            repo.sendParentMessageToAdmin("parent_mother", "student_beta", "Test", "Hello").isFailure
        )

        // Admin revokes Mother's access -> immediate denial
        repo.revokeParentLink(
            isAdmin = true,
            adminUid = "admin_1",
            linkId = link1.linkId,
            reason = "Guardian requested removal"
        ).getOrThrow()

        assertTrue(
            "Revoked parent must immediately lose read access",
            repo.getAuthorizedMonitoringSnapshot("parent_mother", "student_alpha").isFailure
        )
        // Father still retains active access
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_father", "student_alpha").isSuccess)

        // Audit logs recorded full lifecycle
        val auditActions = repo.observeRecentAuditLogs().first().map { it.action }
        assertTrue(auditActions.contains("INVITATION_CREATED"))
        assertTrue(auditActions.contains("LINK_REQUEST_SUBMITTED"))
        assertTrue(auditActions.contains("LINK_APPROVED"))
        assertTrue(auditActions.contains("LINK_REVOKED"))
    }

    @Test
    fun parentRoleReadOnlyEnforcement_blocksAllAcademicMutations() {
        val restrictedActions = listOf(
            "change academic schedules",
            "mark topics completed",
            "start or submit examinations",
            "edit student answers",
            "modify marks",
            "publish results"
        )
        restrictedActions.forEach { action ->
            val thrown = runCatching {
                repo.assertParentCannotMutateAcademicData(MedAsUserRole.PARENT, action)
            }.exceptionOrNull()
            assertTrue("Expected SecurityException for $action", thrown is SecurityException)
        }
    }

    @Test
    fun analytics_weeklyReport_pdfExport_notifications_andParentAdminMessaging() = runBlocking {
        val today = AcademicDateUtils.todayEpochDay()
        val now = System.currentTimeMillis()

        // Setup student + active linked parent
        repo.registerOrSyncStudentProfile(
            studentUid = "student_1",
            studentCode = "MED-505",
            fullName = "Ananya Rao",
            email = "ananya@med.edu",
            academicYearLabel = "2nd MBBS"
        ).getOrThrow()
        val inv = repo.createParentInvitation(true, "admin_1", "admin@med.edu", "student_1").getOrThrow()
        val req = repo.redeemInvitationCode(
            parentUid = "parent_1",
            parentName = "Sunita Rao",
            parentVerifiedContact = "sunita@family.com",
            parentAuthProvider = ParentAuthProvider.GOOGLE,
            isContactVerified = true,
            rawCode = inv.plaintextCode,
            relationship = ParentRelationship.MOTHER
        ).getOrThrow()
        repo.reviewLinkRequest(true, "admin_1", "admin@med.edu", req.requestId, true).getOrThrow()

        // Seed real academic topics (1 completed today, 1 overdue from 2 days ago)
        val academicDao = db.academicAssessmentDao()
        academicDao.upsertScheduleTopic(
            DailyScheduleTopicEntity(
                id = "topic_today_1",
                scheduledDateEpochDay = today,
                subjectId = "pathology",
                subjectName = "Pathology",
                chapterTitle = "Inflammation",
                topicTitle = "Acute Inflammation Mediators",
                status = ScheduleTopicStatus.COMPLETED.name,
                completedAtEpochMs = now,
                lastModifiedAtEpochMs = now,
                assignedStudentUid = "student_1"
            )
        )
        academicDao.upsertScheduleTopic(
            DailyScheduleTopicEntity(
                id = "topic_overdue_1",
                scheduledDateEpochDay = today - 2,
                subjectId = "pharmacology",
                subjectName = "Pharmacology",
                chapterTitle = "ANS",
                topicTitle = "Cholinergic Antagonists",
                status = ScheduleTopicStatus.NOT_STARTED.name,
                lastModifiedAtEpochMs = now - 172_800_000L,
                assignedStudentUid = "student_1"
            )
        )

        // Seed scheduled daily tests (today submitted, yesterday missed)
        academicDao.upsertDailyTest(
            DailyTheoryTestEntity(
                id = "dt_today",
                scheduledDateEpochDay = today,
                title = "Pathology Daily Theory Test",
                totalMarks = 20,
                passingMarks = 10,
                createdAtEpochMs = now
            )
        )
        academicDao.upsertDailyTest(
            DailyTheoryTestEntity(
                id = "dt_yesterday",
                scheduledDateEpochDay = today - 1,
                title = "Pharmacology Daily Theory Test",
                totalMarks = 20,
                passingMarks = 10,
                createdAtEpochMs = now - 86_400_000L
            )
        )

        // Seed 3 submissions:
        // 1) Admin-Approved Published Daily Test (16/20 = 80%)
        val evalReport = AssessmentAiEvaluationReport(
            totalMaxMarks = 20.0,
            totalAiMarks = 15.0,
            questionEvaluations = listOf(
                QuestionAiEvaluation(
                    questionId = "q1",
                    questionText = "Explain arachidonic acid pathway",
                    maxMarks = 10.0,
                    aiMarksAwarded = 7.0,
                    missingPoints = listOf("COX-2 selective inhibition", "Leukotriene B4 chemotaxis")
                )
            )
        )
        val adminReview = AdminEvaluationReview(
            reviewerUid = "admin_1",
            reviewerName = "Dr. Faculty",
            reviewedAtEpochMs = now,
            publishedAtEpochMs = now,
            overallAdminRemarks = "Clear diagram and strong clinical correlation.",
            totalFinalMarks = 16.0,
            totalMaxMarks = 20.0
        )
        academicDao.upsertSubmission(
            AssessmentSubmissionEntity(
                id = "sub_approved",
                assessmentKind = AssessmentKind.DAILY_THEORY_TEST.name,
                assessmentId = "dt_today",
                assessmentTitle = "Pathology Daily Theory Test",
                subjectName = "Pathology",
                scheduledDateEpochDay = today,
                studentUid = "student_1",
                studentName = "Ananya Rao",
                status = SubmissionWorkflowStatus.PUBLISHED.name,
                startedAtEpochMs = now - 3600_000L,
                submittedAtEpochMs = now - 1800_000L,
                aiEvaluationJson = json.encodeToString(AssessmentAiEvaluationReport.serializer(), evalReport),
                adminReviewJson = json.encodeToString(AdminEvaluationReview.serializer(), adminReview),
                maxMarks = 20,
                aiProvisionalMarks = 15.0,
                finalApprovedMarks = 16.0,
                isPublishedToStudent = true
            )
        )

        // 2) AI Provisional Formal Exam (NOT yet approved by Admin: 62/100 = 62%)
        academicDao.upsertFormalExam(
            FormalExaminationEntity(
                id = "exam_1",
                title = "2nd MBBS Internal Assessment",
                subjectId = "pharmacology",
                subjectName = "Pharmacology",
                examDateEpochDay = today,
                windowStartEpochMs = now - 7200_000L,
                windowEndEpochMs = now + 7200_000L,
                maxMarks = 100,
                passingMarks = 50,
                lifecycleState = FormalExamLifecycle.SCHEDULED.name,
                createdAtEpochMs = now - 86_400_000L,
                updatedAtEpochMs = now
            )
        )
        academicDao.upsertSubmission(
            AssessmentSubmissionEntity(
                id = "sub_provisional",
                assessmentKind = AssessmentKind.FORMAL_EXAM.name,
                assessmentId = "exam_1",
                assessmentTitle = "2nd MBBS Internal Assessment",
                subjectName = "Pharmacology",
                scheduledDateEpochDay = today,
                studentUid = "student_1",
                studentName = "Ananya Rao",
                status = SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL.name,
                startedAtEpochMs = now - 5400_000L,
                submittedAtEpochMs = now - 600_000L,
                maxMarks = 100,
                aiProvisionalMarks = 62.0,
                finalApprovedMarks = null,
                isPublishedToStudent = false
            )
        )

        // 3) IN_PROGRESS draft -> MUST NEVER be exposed to Parent!
        academicDao.upsertSubmission(
            AssessmentSubmissionEntity(
                id = "sub_draft",
                assessmentKind = AssessmentKind.DAILY_THEORY_TEST.name,
                assessmentId = "dt_draft",
                assessmentTitle = "Unfinished Draft",
                subjectName = "Microbiology",
                scheduledDateEpochDay = today,
                studentUid = "student_1",
                studentName = "Ananya Rao",
                status = SubmissionWorkflowStatus.IN_PROGRESS.name,
                startedAtEpochMs = now,
                maxMarks = 20,
                isPublishedToStudent = false
            )
        )

        // Verify Parent Snapshot
        val snap = repo.getAuthorizedMonitoringSnapshot("parent_1", "student_1", today).getOrThrow()

        // STRICT SECURITY: Draft AND unpublished AI evaluation MUST be excluded; only Admin-Approved PUBLISHED results visible!
        assertEquals(1, snap.dailyTestRecords.size)
        assertEquals(ParentMarkStatus.ADMIN_APPROVED_PUBLISHED, snap.dailyTestRecords.first().markStatus)
        assertEquals(80, snap.analytics.averageApprovedPercent)

        assertTrue(
            "Unpublished AI evaluation must NEVER be exposed to parents",
            snap.formalExamRecords.isEmpty()
        )
        assertEquals(null, snap.analytics.averageAiProvisionalPercent)

        // Weekly report metrics & PDF export
        assertEquals(2, snap.weeklyReport.assignedTopicsCount)
        assertEquals(1, snap.weeklyReport.completedTopicsCount)
        assertEquals(1, snap.weeklyReport.overdueTopicsCount)
        assertEquals(1, snap.weeklyReport.missedTestsCount)
        assertTrue(snap.analytics.repeatedMistakes.any { it.contains("COX-2") })

        val pdfBytes = ByteArrayOutputStream()
        val pageCount = ParentWeeklyReportPdfExporter.exportToStream(snap.weeklyReport, pdfBytes).getOrThrow()
        assertTrue("PDF should have >= 1 page", pageCount >= 1)
        val header = pdfBytes.toByteArray().copyOfRange(0, 5).toString(Charsets.US_ASCII)
        assertEquals("%PDF-", header)

        // Notification preference filtering
        assertTrue(snap.notifications.any { it.category == ParentNotificationCategory.OVERDUE_TOPICS.name })
        assertTrue(snap.notifications.any { it.category == ParentNotificationCategory.WEEKLY_REPORT_AVAILABLE.name })

        repo.saveNotificationPreferences(
            ParentNotificationPreferences(
                parentUid = "parent_1",
                overdueTopics = false,
                weeklyReportAvailable = false
            )
        ).getOrThrow()
        val filteredSnap = repo.getAuthorizedMonitoringSnapshot("parent_1", "student_1", today).getOrThrow()
        assertFalse(filteredSnap.notifications.any { it.category == ParentNotificationCategory.OVERDUE_TOPICS.name })
        assertFalse(filteredSnap.notifications.any { it.category == ParentNotificationCategory.WEEKLY_REPORT_AVAILABLE.name })
        assertTrue(filteredSnap.notifications.any { it.category == ParentNotificationCategory.RESULTS_PUBLISHED.name })

        // Parent-Admin bidirectional messaging
        repo.sendParentMessageToAdmin(
            parentUid = "parent_1",
            studentUid = "student_1",
            subject = "Pharmacology Overdue Topic",
            body = "Could we arrange a brief revision check for Cholinergic Antagonists?"
        ).getOrThrow()
        repo.sendAdminReplyToParent(
            isAdmin = true,
            adminUid = "admin_1",
            adminName = "Dr. Dean",
            parentUid = "parent_1",
            studentUid = "student_1",
            subject = "Re: Pharmacology Overdue Topic",
            body = "Yes, we have scheduled a guided revision session tomorrow."
        ).getOrThrow()

        val thread = repo.observeMessagesForParentAndStudent("parent_1", "student_1").first()
        assertEquals(2, thread.size)
        assertEquals(MedAsUserRole.PARENT, thread[0].senderRole)
        assertEquals(MedAsUserRole.ADMIN, thread[1].senderRole)

        // Student transparency disclosures
        val disclosures = repo.getStudentSharingDisclosures()
        assertTrue(disclosures.any { it.isSharedWithGuardians })
        assertTrue(disclosures.any { !it.isSharedWithGuardians })
    }

    @Test
    fun completionTests_expiration_invalidCodes_rejection_revokedInvite_andOneParentMultipleStudents() = runBlocking {
        // Register two students
        repo.registerOrSyncStudentProfile("stu_one", "MED-701", "Rohan Kulkarni", "rohan@med.edu").getOrThrow()
        repo.registerOrSyncStudentProfile("stu_two", "MED-702", "Neha Kulkarni", "neha@med.edu").getOrThrow()

        // 1. Invalid code and predictable student ID code MUST fail
        assertTrue(
            repo.redeemInvitationCode(
                parentUid = "parent_multi",
                parentName = "Suresh Kulkarni",
                parentVerifiedContact = "+919876543210",
                parentAuthProvider = ParentAuthProvider.PHONE,
                isContactVerified = true,
                rawCode = "MED-701",
                relationship = ParentRelationship.FATHER
            ).isFailure
        )
        assertTrue(
            repo.redeemInvitationCode(
                parentUid = "parent_multi",
                parentName = "Suresh Kulkarni",
                parentVerifiedContact = "+919876543210",
                parentAuthProvider = ParentAuthProvider.PHONE,
                isContactVerified = true,
                rawCode = "MEDP-AAAA-BBBB-CCCC",
                relationship = ParentRelationship.FATHER
            ).isFailure
        )

        // 2. Unused invitation revoked by Admin CANNOT be redeemed
        val revokedGen = repo.createParentInvitation(true, "admin_1", "admin@med.edu", "stu_one").getOrThrow()
        repo.revokeParentInvitation(true, "admin_1", revokedGen.invitation.invitationId, "Issued in error").getOrThrow()
        assertTrue(
            "Revoked invitation must not be redeemable",
            repo.redeemInvitationCode(
                parentUid = "parent_multi",
                parentName = "Suresh Kulkarni",
                parentVerifiedContact = "+919876543210",
                parentAuthProvider = ParentAuthProvider.PHONE,
                isContactVerified = true,
                rawCode = revokedGen.plaintextCode,
                relationship = ParentRelationship.FATHER
            ).isFailure
        )

        // 3. Expired invitation (past 24h TTL) CANNOT be redeemed
        val expiredGen = repo.createParentInvitation(true, "admin_1", "admin@med.edu", "stu_one").getOrThrow()
        val storedExpired = db.parentLinkingDao().getInvitationByIdSync(expiredGen.invitation.invitationId)!!
        db.parentLinkingDao().upsertInvitation(
            storedExpired.copy(expiresAtEpochMs = System.currentTimeMillis() - 60_000L)
        )
        assertTrue(
            "Expired invitation must be rejected",
            repo.redeemInvitationCode(
                parentUid = "parent_multi",
                parentName = "Suresh Kulkarni",
                parentVerifiedContact = "+919876543210",
                parentAuthProvider = ParentAuthProvider.PHONE,
                isContactVerified = true,
                rawCode = expiredGen.plaintextCode,
                relationship = ParentRelationship.FATHER
            ).isFailure
        )

        // 4. Admin REJECTION denies access and records audit log
        val rejectGen = repo.createParentInvitation(true, "admin_1", "admin@med.edu", "stu_one").getOrThrow()
        val rejectReq = repo.redeemInvitationCode(
            parentUid = "parent_rejected",
            parentName = "Unknown Contact",
            parentVerifiedContact = "unknown@example.com",
            parentAuthProvider = ParentAuthProvider.EMAIL,
            isContactVerified = true,
            rawCode = rejectGen.plaintextCode,
            relationship = ParentRelationship.OTHER
        ).getOrThrow()
        val rejectedLink = repo.reviewLinkRequest(
            isAdmin = true,
            adminUid = "admin_1",
            adminEmail = "admin@med.edu",
            requestId = rejectReq.requestId,
            approve = false,
            reviewNotes = "Guardian identity could not be verified"
        ).getOrThrow()
        assertEquals(null, rejectedLink)
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_rejected", "stu_one").isFailure)

        // 5. One Parent linked to MULTIPLE students with separate relationships & independent revocation
        val genOne = repo.createParentInvitation(true, "admin_1", "admin@med.edu", "stu_one").getOrThrow()
        val genTwo = repo.createParentInvitation(true, "admin_1", "admin@med.edu", "stu_two").getOrThrow()

        // Ensure generated codes never contain student IDs
        assertFalse(genOne.plaintextCode.contains("701"))
        assertFalse(genTwo.plaintextCode.contains("702"))

        val reqOne = repo.redeemInvitationCode(
            parentUid = "parent_multi",
            parentName = "Suresh Kulkarni",
            parentVerifiedContact = "+919876543210",
            parentAuthProvider = ParentAuthProvider.PHONE,
            isContactVerified = true,
            rawCode = genOne.plaintextCode,
            relationship = ParentRelationship.FATHER
        ).getOrThrow()
        val reqTwo = repo.redeemInvitationCode(
            parentUid = "parent_multi",
            parentName = "Suresh Kulkarni",
            parentVerifiedContact = "+919876543210",
            parentAuthProvider = ParentAuthProvider.PHONE,
            isContactVerified = true,
            rawCode = genTwo.plaintextCode,
            relationship = ParentRelationship.GUARDIAN
        ).getOrThrow()

        val linkOne = repo.reviewLinkRequest(true, "admin_1", "admin@med.edu", reqOne.requestId, true).getOrThrow()!!
        val linkTwo = repo.reviewLinkRequest(true, "admin_1", "admin@med.edu", reqTwo.requestId, true).getOrThrow()!!

        val activeLinks = repo.observeActiveLinksForParent("parent_multi").first()
        assertEquals(2, activeLinks.size)
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_multi", "stu_one").isSuccess)
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_multi", "stu_two").isSuccess)

        // Revoking link to stu_one does NOT revoke link to stu_two
        repo.revokeParentLink(true, "admin_1", linkOne.linkId, "Graduated").getOrThrow()
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_multi", "stu_one").isFailure)
        assertTrue(repo.getAuthorizedMonitoringSnapshot("parent_multi", "stu_two").isSuccess)
        assertEquals(ParentRelationship.GUARDIAN, linkTwo.relationship)

        val actions = repo.observeRecentAuditLogs().first().map { it.action }
        assertTrue(actions.contains("INVITATION_REVOKED"))
        assertTrue(actions.contains("LINK_REQUEST_REJECTED"))
        assertTrue(actions.contains("LINK_REVOKED"))
    }
}
