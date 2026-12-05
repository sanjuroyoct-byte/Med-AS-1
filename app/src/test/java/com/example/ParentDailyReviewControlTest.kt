package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.academic.AcademicDateUtils
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.MedAsDatabase
import com.example.data.parent.ParentDailyReviewRepository
import com.example.data.parent.ParentMonitoringRepository
import com.example.domain.model.AssessmentKind
import com.example.domain.model.DailyReviewGateStatus
import com.example.domain.model.ParentAuthProvider
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.SubmissionWorkflowStatus
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class ParentDailyReviewControlTest {

    private lateinit var context: Context
    private lateinit var db: MedAsDatabase
    private lateinit var parentRepo: ParentMonitoringRepository
    private lateinit var reviewRepo: ParentDailyReviewRepository

    private val adminUid = "admin_1"
    private val studentUid = "student_alpha"
    private val motherUid = "parent_mother"
    private val fatherUid = "parent_father"
    private val day1 = AcademicDateUtils.todayEpochDay()
    private val day2 = day1 + 1L

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MedAsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        parentRepo = ParentMonitoringRepository(
            context = context,
            parentDao = db.parentLinkingDao(),
            academicDao = db.academicAssessmentDao(),
            enableCloudSync = false
        )
        reviewRepo = ParentDailyReviewRepository(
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

    private suspend fun setupStudentAndGuardians(includeFather: Boolean = true) {
        parentRepo.registerOrSyncStudentProfile(
            studentUid = studentUid,
            studentCode = "MED-301",
            fullName = "Aarav Sharma",
            email = "aarav@med.edu",
            academicYearLabel = "3rd MBBS"
        ).getOrThrow()

        linkGuardian(motherUid, "Meera Sharma", "meera@family.com", ParentRelationship.MOTHER)
        if (includeFather) {
            linkGuardian(fatherUid, "Rajesh Sharma", "rajesh@family.com", ParentRelationship.FATHER)
        }
    }

    private suspend fun linkGuardian(
        parentUid: String,
        parentName: String,
        email: String,
        relationship: ParentRelationship
    ) {
        val invite = parentRepo.createParentInvitation(
            isAdmin = true,
            adminUid = adminUid,
            adminEmail = "admin@medas.edu",
            studentUid = studentUid,
            ttlHours = 24
        ).getOrThrow()

        parentRepo.ensureParentProfile(
            parentUid = parentUid,
            fullName = parentName,
            email = email,
            phoneNumber = "",
            authProvider = ParentAuthProvider.GOOGLE,
            isContactVerified = true
        ).getOrThrow()

        val req = parentRepo.redeemInvitationCode(
            parentUid = parentUid,
            parentName = parentName,
            parentVerifiedContact = email,
            parentAuthProvider = ParentAuthProvider.GOOGLE,
            isContactVerified = true,
            rawCode = invite.plaintextCode,
            relationship = relationship
        ).getOrThrow()

        parentRepo.reviewLinkRequest(
            isAdmin = true,
            adminUid = adminUid,
            adminEmail = "admin@medas.edu",
            requestId = req.requestId,
            approve = true,
            reviewNotes = "Verified guardian"
        ).getOrThrow()
    }

    private suspend fun seedMandatoryTopic(
        id: String,
        epochDay: Long,
        status: ScheduleTopicStatus
    ) {
        val now = System.currentTimeMillis()
        db.academicAssessmentDao().upsertScheduleTopic(
            DailyScheduleTopicEntity(
                id = id,
                scheduledDateEpochDay = epochDay,
                subjectId = "ent",
                subjectName = "ENT",
                chapterTitle = "Middle Ear",
                topicTitle = "Topic $id",
                subtopicsJson = "[]",
                expectedMinutes = 45,
                isMandatory = true,
                orderIndex = 0,
                status = status.name,
                completedAtEpochMs = if (status == ScheduleTopicStatus.COMPLETED) now else null,
                assignedStudentUid = studentUid,
                createdByAdminUid = adminUid,
                lastModifiedAtEpochMs = now
            )
        )
    }

    private suspend fun seedDailyTestSubmission(
        id: String,
        epochDay: Long,
        submittedAtMs: Long,
        status: SubmissionWorkflowStatus = SubmissionWorkflowStatus.SUBMITTED,
        isPublished: Boolean = false,
        aiMarks: Double = 14.5,
        finalMarks: Double? = null
    ) {
        db.academicAssessmentDao().upsertSubmission(
            AssessmentSubmissionEntity(
                id = id,
                assessmentId = "dt_$epochDay",
                assessmentKind = AssessmentKind.DAILY_THEORY_TEST.name,
                assessmentTitle = "Daily Theory Test Day $epochDay",
                subjectName = "ENT",
                scheduledDateEpochDay = epochDay,
                studentUid = studentUid,
                studentName = "Aarav Sharma",
                startedAtEpochMs = submittedAtMs - 900_000L,
                submittedAtEpochMs = submittedAtMs,
                answersJson = "[]",
                maxMarks = 20,
                status = status.name,
                aiProvisionalMarks = aiMarks,
                finalApprovedMarks = finalMarks,
                isPublishedToStudent = isPublished
            )
        )
    }

    @Test
    fun nextDayScheduleGate_requiresTopicsTestAndParentReview_andBlocksEarlySubmission() = runBlocking {
        setupStudentAndGuardians(includeFather = false)
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.IN_PROGRESS)
        seedMandatoryTopic("t2", day2, ScheduleTopicStatus.NOT_STARTED)

        // Day 2 must be LOCKED while Day 1 mandatory topic is incomplete
        val gate1 = reviewRepo.evaluateNextDayScheduleGateSync(studentUid, day2)
        assertTrue(gate1.gateEnforced)
        assertFalse(gate1.isUnlocked)
        assertFalse(gate1.previousTopicsCompleted)
        assertTrue(reviewRepo.assertScheduleDayUnlockedForStudent(studentUid, day2, isAdmin = false).isFailure)

        // Parent CANNOT submit daily review before mandatory topics & test are finished
        val earlyReview = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 5,
            feedback = "Too early"
        )
        assertTrue("Review before topics & test must fail", earlyReview.isFailure)

        // Complete Day 1 topic -> still locked because daily theory test is NOT submitted
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.COMPLETED)
        val gate2 = reviewRepo.evaluateNextDayScheduleGateSync(studentUid, day2)
        assertTrue(gate2.previousTopicsCompleted)
        assertFalse(gate2.previousDailyTestSubmitted)
        assertFalse(gate2.isUnlocked)

        val beforeTestReview = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 4,
            feedback = "Still no test"
        )
        assertTrue("Review before daily test submission must fail", beforeTestReview.isFailure)

        // Submit Day 1 Daily Theory Test -> now pending Parent Satisfaction Review; Day 2 STILL locked
        val now = System.currentTimeMillis()
        seedDailyTestSubmission("sub_d1", day1, now)
        val gate3 = reviewRepo.evaluateNextDayScheduleGateSync(studentUid, day2, nowMs = now)
        assertTrue(gate3.previousTopicsCompleted)
        assertTrue(gate3.previousDailyTestSubmitted)
        assertFalse(gate3.parentReviewSubmitted)
        assertFalse(gate3.isUnlocked)
        assertEquals(DailyReviewGateStatus.PENDING_PARENT_REVIEW, gate3.status)
        assertTrue(reviewRepo.assertScheduleDayUnlockedForStudent(studentUid, day2, isAdmin = false).isFailure)

        // Invalid star ratings (0 or 6) MUST be rejected
        assertTrue(
            reviewRepo.submitParentDailyReview(motherUid, studentUid, day1, 0, "Invalid").isFailure
        )
        assertTrue(
            reviewRepo.submitParentDailyReview(motherUid, studentUid, day1, 6, "Invalid").isFailure
        )

        // Mother submits valid 4-star satisfaction review -> Day 2 unlocks immediately!
        val review = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 4,
            feedback = "Consistent daily revision."
        ).getOrThrow()

        assertEquals(4, review.starRating)
        assertEquals(motherUid, review.parentUid)
        assertEquals(studentUid, review.studentUid)
        assertFalse(review.isLowRating)

        val gate4 = reviewRepo.evaluateNextDayScheduleGateSync(studentUid, day2, nowMs = now)
        assertTrue("Day 2 must unlock after topics + test + parent review", gate4.isUnlocked)
        assertTrue(gate4.parentReviewSubmitted)
        assertTrue(reviewRepo.assertScheduleDayUnlockedForStudent(studentUid, day2, isAdmin = false).isSuccess)
    }

    @Test
    fun lowStarRating_doesNotAlterMarksOrBlockUnlock_andTriggersAdminAlertAndReview() = runBlocking {
        setupStudentAndGuardians(includeFather = false)
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.COMPLETED)
        val now = System.currentTimeMillis()
        seedDailyTestSubmission(
            id = "sub_low",
            epochDay = day1,
            submittedAtMs = now,
            status = SubmissionWorkflowStatus.PUBLISHED,
            isPublished = true,
            aiMarks = 16.0,
            finalMarks = 17.5
        )

        // Mother submits 1-star low satisfaction rating
        val lowReview = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 1,
            feedback = "Student rushed revision and looked stressed."
        ).getOrThrow()

        assertTrue("1-star rating must be flagged as low rating", lowReview.isLowRating)

        // Requirement 6: Star rating must NOT block next-day unlock
        val gate = reviewRepo.evaluateNextDayScheduleGateSync(studentUid, day2, nowMs = now)
        assertTrue("Low star rating must NOT block next-day schedule unlock", gate.isUnlocked)

        // Requirement 6: Star rating must NOT alter academic marks
        val subAfter = db.academicAssessmentDao().getSubmissionByIdSync("sub_low")
        assertNotNull(subAfter)
        assertEquals(17.5, subAfter!!.finalApprovedMarks ?: 0.0, 0.001)
        assertEquals(16.0, subAfter.aiProvisionalMarks ?: 0.0, 0.001)

        // Low rating triggers Admin alert & appears in Admin analytics
        val analyticsBefore = reviewRepo.getAdminSatisfactionAnalyticsSync(todayEpochDay = day1, nowMs = now)
        assertEquals(1, analyticsBefore.lowRatingsCount)
        assertEquals(1, analyticsBefore.unreviewedLowRatingsCount)
        val logs = db.parentLinkingDao().getAllAuditLogsSync()
        assertTrue(logs.any { it.action == "PARENT_LOW_RATING_ALERT" })

        // Non-admin CANNOT acknowledge low rating
        assertTrue(
            reviewRepo.acknowledgeLowRatingReview(false, motherUid, lowReview.reviewId, "Self ack").isFailure
        )

        // Admin acknowledges low rating with follow-up note
        val acked = reviewRepo.acknowledgeLowRatingReview(
            isAdmin = true,
            adminUid = adminUid,
            reviewId = lowReview.reviewId,
            reviewNote = "Scheduled faculty counseling check-in with student & parent."
        ).getOrThrow()
        assertTrue(acked.adminLowRatingReviewed)

        val analyticsAfter = reviewRepo.getAdminSatisfactionAnalyticsSync(todayEpochDay = day1, nowMs = now)
        assertEquals(0, analyticsAfter.unreviewedLowRatingsCount)
    }

    @Test
    fun multipleGuardians_duplicateReviewBlocked_andOnlyAdminCanApplyAuditedCorrection() = runBlocking {
        setupStudentAndGuardians(includeFather = true)
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.COMPLETED)
        val now = System.currentTimeMillis()
        seedDailyTestSubmission("sub_multi", day1, now)

        // Mother submits Day 1 review
        val motherReview = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 5,
            feedback = "Excellent discipline today."
        ).getOrThrow()

        // Father (second authorized guardian for same student) tries to submit duplicate for same day -> BLOCKED!
        val fatherDuplicate = reviewRepo.submitParentDailyReview(
            parentUid = fatherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 3,
            feedback = "Duplicate attempt by co-guardian"
        )
        assertTrue("Duplicate review by co-guardian for same student & day must be rejected", fatherDuplicate.isFailure)

        // Mother also cannot resubmit
        val motherDuplicate = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 4,
            feedback = "Second attempt"
        )
        assertTrue("Duplicate review by same guardian must be rejected", motherDuplicate.isFailure)

        // Non-admin CANNOT correct a submitted review
        val nonAdminCorrection = reviewRepo.correctParentDailyReviewAsAdmin(
            isAdmin = false,
            adminUid = motherUid,
            reviewId = motherReview.reviewId,
            newStarRating = 3,
            newFeedback = "Self edit",
            correctionReason = "Want to change"
        )
        assertTrue("Non-admin must be blocked from correcting reviews", nonAdminCorrection.isFailure)

        // Admin MUST provide a non-empty audit reason
        val missingReason = reviewRepo.correctParentDailyReviewAsAdmin(
            isAdmin = true,
            adminUid = adminUid,
            reviewId = motherReview.reviewId,
            newStarRating = 2,
            newFeedback = "Updated note",
            correctionReason = "   "
        )
        assertTrue("Admin correction without audit reason must fail", missingReason.isFailure)

        // Authorized Admin applies audited correction -> preserves original rating & feedback
        val corrected = reviewRepo.correctParentDailyReviewAsAdmin(
            isAdmin = true,
            adminUid = adminUid,
            reviewId = motherReview.reviewId,
            newStarRating = 2,
            newFeedback = "Corrected after guardian contacted office.",
            correctionReason = "Accidental 5-star tap confirmed via phone"
        ).getOrThrow()

        assertTrue(corrected.isAdminCorrected)
        assertEquals(2, corrected.starRating)
        assertTrue(corrected.isLowRating)
        assertEquals(5, corrected.originalStarRating)
        assertEquals("Excellent discipline today.", corrected.originalFeedback)
        assertEquals(adminUid, corrected.correctedByAdminUid)

        val logs = db.parentLinkingDao().getAllAuditLogsSync()
        assertTrue(logs.any { it.action == "PARENT_REVIEW_ADMIN_CORRECTED" })
    }

    @Test
    fun missedReview_gracePeriodExpiryNotifiesAdmin_andAdminOverrideUnlocksStudent() = runBlocking {
        setupStudentAndGuardians(includeFather = false)
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.COMPLETED)
        seedMandatoryTopic("t2", day2, ScheduleTopicStatus.NOT_STARTED)

        // Admin configures grace period to 6 hours
        val policy = reviewRepo.updateReviewPolicy(
            isAdmin = true,
            adminUid = adminUid,
            gracePeriodHours = 6,
            lowRatingThreshold = 2
        ).getOrThrow()
        assertEquals(6, policy.gracePeriodHours)

        // Non-admin cannot change policy
        assertTrue(reviewRepo.updateReviewPolicy(false, motherUid, 1, 1).isFailure)

        // Student submits daily test at T0
        val submitTime = 1_700_000_000_000L
        seedDailyTestSubmission("sub_grace", day1, submitTime)

        // At T0 + 2h (within 6h grace period): locked, grace NOT expired
        val withinGrace = reviewRepo.evaluateNextDayScheduleGateSync(
            studentUid = studentUid,
            targetEpochDay = day2,
            nowMs = submitTime + 2 * 3_600_000L
        )
        assertFalse(withinGrace.isUnlocked)
        assertFalse(withinGrace.graceExpired)
        assertEquals(DailyReviewGateStatus.PENDING_PARENT_REVIEW, withinGrace.status)

        // At T0 + 7h (past 6h grace period): grace EXPIRED -> Admin alerted & visible in override queue
        val afterGraceTime = submitTime + 7 * 3_600_000L
        val afterGrace = reviewRepo.evaluateNextDayScheduleGateSync(
            studentUid = studentUid,
            targetEpochDay = day2,
            nowMs = afterGraceTime
        )
        assertFalse(afterGrace.isUnlocked)
        assertTrue("Grace period must be marked expired after 6h", afterGrace.graceExpired)
        assertEquals(DailyReviewGateStatus.GRACE_PERIOD_EXPIRED, afterGrace.status)

        val adminAnalytics = reviewRepo.getAdminSatisfactionAnalyticsSync(
            todayEpochDay = day1,
            nowMs = afterGraceTime
        )
        assertEquals(1, adminAnalytics.pendingReviewsCount)
        assertEquals(1, adminAnalytics.graceExpiredCount)

        // Non-admin CANNOT grant override
        assertTrue(
            reviewRepo.grantAdminScheduleOverride(
                isAdmin = false,
                adminUid = studentUid,
                adminName = "Student",
                studentUid = studentUid,
                targetEpochDay = day2,
                reason = "Self unlock attempt"
            ).isFailure
        )

        // Authorized Admin grants override -> Day 2 immediately unlocks so student is NEVER permanently locked
        val overrideCtrl = reviewRepo.grantAdminScheduleOverride(
            isAdmin = true,
            adminUid = adminUid,
            adminName = "Dr. Coordinator",
            studentUid = studentUid,
            targetEpochDay = day2,
            reason = "Parent traveling without signal past 6h grace period"
        ).getOrThrow()
        assertTrue(overrideCtrl.adminOverrideActive)
        assertTrue(overrideCtrl.isUnlocked)

        val gateAfterOverride = reviewRepo.evaluateNextDayScheduleGateSync(
            studentUid = studentUid,
            targetEpochDay = day2,
            nowMs = afterGraceTime
        )
        assertTrue("Student schedule must unlock after authorized Admin override", gateAfterOverride.isUnlocked)
        assertTrue(gateAfterOverride.adminOverrideActive)
        assertEquals(DailyReviewGateStatus.ADMIN_OVERRIDDEN, gateAfterOverride.status)
        assertTrue(reviewRepo.assertScheduleDayUnlockedForStudent(studentUid, day2, isAdmin = false).isSuccess)

        val logs = db.parentLinkingDao().getAllAuditLogsSync()
        assertTrue(logs.any { it.action == "ADMIN_SCHEDULE_OVERRIDE_GRANTED" })
    }

    @Test
    fun revokedParentBlocked_andUnpublishedAiMarksHiddenFromDailySummary() = runBlocking {
        setupStudentAndGuardians(includeFather = true)
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.COMPLETED)
        val now = System.currentTimeMillis()
        // Submission has AI provisional marks (15.5) but is NOT published yet
        seedDailyTestSubmission(
            id = "sub_unpub",
            epochDay = day1,
            submittedAtMs = now,
            status = SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL,
            isPublished = false,
            aiMarks = 15.5,
            finalMarks = null
        )

        // Active Mother views actual daily academic summary -> topics & test submission visible, unpublished AI marks HIDDEN
        val summaries = reviewRepo.getParentDailyReviewSummariesSync(motherUid, studentUid, todayEpochDay = day1, nowMs = now).getOrThrow()
        val day1Summary = summaries.first { it.academicEpochDay == day1 }
        assertEquals(1, day1Summary.mandatoryCompleted)
        assertTrue(day1Summary.dailyTestSubmitted)
        assertNull("Unpublished AI marks must NEVER appear in Parent daily summary", day1Summary.publishedScoreSummary)

        // Revoke Father's link -> Father can neither view daily summaries nor submit a review
        val fatherLink = db.parentLinkingDao().getLinkForPairSync(fatherUid, studentUid)!!
        parentRepo.revokeParentLink(
            isAdmin = true,
            adminUid = adminUid,
            linkId = fatherLink.linkId,
            reason = "Access revoked"
        ).getOrThrow()

        assertTrue(
            reviewRepo.getParentDailyReviewSummariesSync(fatherUid, studentUid, todayEpochDay = day1, nowMs = now).isFailure
        )
        assertTrue(
            reviewRepo.submitParentDailyReview(fatherUid, studentUid, day1, 5, "Revoked parent").isFailure
        )
    }

    @Test
    fun adminSatisfactionAnalytics_computesParticipationAverageLowRatingsPendingAndOverrides() = runBlocking {
        setupStudentAndGuardians(includeFather = false)
        val day0 = day1 - 1L
        val now = System.currentTimeMillis()

        // Day 0: completed + test + 5-star review
        seedMandatoryTopic("t0", day0, ScheduleTopicStatus.COMPLETED)
        seedDailyTestSubmission("sub_d0", day0, now - 86_400_000L)
        reviewRepo.submitParentDailyReview(motherUid, studentUid, day0, 5, "Great day 0").getOrThrow()

        // Day 1: completed + test + pending review (not yet submitted)
        seedMandatoryTopic("t1", day1, ScheduleTopicStatus.COMPLETED)
        seedDailyTestSubmission("sub_d1", day1, now)

        val analytics = reviewRepo.getAdminSatisfactionAnalyticsSync(todayEpochDay = day1, nowMs = now)
        assertEquals(2, analytics.totalEligibleReviewDays)
        assertEquals(1, analytics.submittedReviewsCount)
        assertEquals(50, analytics.parentParticipationPercent)
        assertEquals(5.0, analytics.averageSatisfactionRating, 0.01)
        assertEquals(1, analytics.pendingReviewsCount)
        assertEquals(1, analytics.ratingDistribution[5])
        assertEquals(1, analytics.feedbackTrends.size)
    }

    @Test
    fun crossDeviceCompletionSignal_enablesParentReviewWithoutUnpublishedSubmissionLeak() = runBlocking {
        setupStudentAndGuardians(includeFather = false)
        // Simulate Parent phone: mandatory topic completed & synced, student submitted daily test on Student phone
        // (which synced a safe completion flag in daily_schedule_unlock_controls) — ZERO unpublished submission rows exist on Parent phone!
        seedMandatoryTopic("t1_remote", day1, ScheduleTopicStatus.COMPLETED)
        reviewRepo.recordStudentDailyCompletionSignal(
            studentUid = studentUid,
            studentName = "Aarav Sharma",
            academicEpochDay = day1,
            topicsCompleted = true,
            dailyTestSubmitted = true
        )

        val now = System.currentTimeMillis()
        // Parent summary sees daily test submitted WITHOUT any unpublished marks
        val summaries = reviewRepo.getParentDailyReviewSummariesSync(motherUid, studentUid, todayEpochDay = day1, nowMs = now).getOrThrow()
        val day1Summary = summaries.first { it.academicEpochDay == day1 }
        assertTrue("Parent phone must see dailyTestSubmitted from synced control signal", day1Summary.dailyTestSubmitted)
        assertNull("No unpublished marks may ever be shown", day1Summary.publishedScoreSummary)

        // Parent submits Daily Satisfaction Review from Parent phone -> unlocks Day 2 for Student phone!
        val review = reviewRepo.submitParentDailyReview(
            parentUid = motherUid,
            studentUid = studentUid,
            academicEpochDay = day1,
            starRating = 5,
            feedback = "Reviewed remotely from parent phone."
        ).getOrThrow()
        assertEquals(5, review.starRating)

        val gate = reviewRepo.evaluateNextDayScheduleGateSync(studentUid, day2, nowMs = now)
        assertTrue("Day 2 must unlock after remote parent satisfaction review", gate.isUnlocked)
        assertTrue(gate.parentReviewSubmitted)
    }
}
