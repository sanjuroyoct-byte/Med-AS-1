package com.example.data.parent

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.academic.AcademicDateUtils
import com.example.data.local.AcademicAssessmentDao
import com.example.data.local.AccessAuditLogEntity
import com.example.data.local.AssessmentSubmissionEntity
import com.example.data.local.DailyScheduleTopicEntity
import com.example.data.local.DailyScheduleUnlockControlEntity
import com.example.data.local.ParentDailyReviewEntity
import com.example.data.local.ParentLinkingDao
import com.example.data.local.ParentReviewConfigEntity
import com.example.domain.model.AdminSatisfactionAnalytics
import com.example.domain.model.AssessmentKind
import com.example.domain.model.DailyAcademicReviewSummary
import com.example.domain.model.DailyReviewGateStatus
import com.example.domain.model.DailyScheduleUnlockControl
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.NextDayScheduleGateEvaluation
import com.example.domain.model.ParentDailyReview
import com.example.domain.model.ParentFeedbackTrendPoint
import com.example.domain.model.ParentRelationship
import com.example.domain.model.ParentReviewPolicyConfig
import com.example.domain.model.ParentStudentLinkStatus
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.SubmissionWorkflowStatus
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

class ParentDailyReviewRepository(
    context: Context?,
    private val parentDao: ParentLinkingDao,
    private val academicDao: AcademicAssessmentDao,
    private val enableCloudSync: Boolean = true
) {
    private val appContext = context?.applicationContext

    private fun firestoreOrNull(): FirebaseFirestore? {
        if (!enableCloudSync) return null
        val ctx = appContext ?: return null
        return runCatching {
            if (FirebaseApp.getApps(ctx).isEmpty()) return null
            val dbId = ctx.getString(R.string.firestore_database_id)
            FirebaseFirestore.getInstance(dbId)
        }.getOrNull()
    }

    // =========================================================================
    // POLICY CONFIGURATION (GRACE PERIOD & LOW RATING THRESHOLD)
    // =========================================================================

    fun observeReviewPolicy(): Flow<ParentReviewPolicyConfig> =
        parentDao.observeReviewPolicyConfig().map { it?.toDomain() ?: ParentReviewPolicyConfig() }

    suspend fun getReviewPolicySync(): ParentReviewPolicyConfig = withContext(Dispatchers.IO) {
        parentDao.getReviewPolicyConfigSync()?.toDomain() ?: ParentReviewPolicyConfig()
    }

    suspend fun updateReviewPolicy(
        isAdmin: Boolean,
        adminUid: String,
        gracePeriodHours: Int,
        lowRatingThreshold: Int = 2,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ParentReviewPolicyConfig> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isAdmin) {
                throw SecurityException("Only an Administrator can modify daily review grace period settings.")
            }
            if (gracePeriodHours !in 1..72) {
                throw IllegalArgumentException("Grace period must be between 1 and 72 hours.")
            }
            if (lowRatingThreshold !in 1..3) {
                throw IllegalArgumentException("Low rating threshold must be between 1 and 3 stars.")
            }
            val entity = ParentReviewConfigEntity(
                policyId = "default",
                gracePeriodHours = gracePeriodHours,
                lowRatingThreshold = lowRatingThreshold,
                updatedByAdminUid = adminUid,
                updatedAtEpochMs = nowMs,
                synced = false
            )
            parentDao.upsertReviewPolicyConfig(entity)
            pushReviewPolicyToCloud(entity)
            logAudit(
                action = "REVIEW_POLICY_UPDATED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                details = "Grace period set to ${gracePeriodHours}h; low-rating alert threshold <= $lowRatingThreshold stars.",
                nowMs = nowMs
            )
            entity.toDomain()
        }
    }

    // =========================================================================
    // PARENT DAILY SATISFACTION REVIEW SUBMISSION (DUPLICATE-PROOF)
    // =========================================================================

    suspend fun submitParentDailyReview(
        parentUid: String,
        studentUid: String,
        academicEpochDay: Long,
        starRating: Int,
        feedback: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): Result<ParentDailyReview> = withContext(Dispatchers.IO) {
        runCatching {
            if (starRating !in 1..5) {
                throw IllegalArgumentException("Satisfaction rating must be between 1 and 5 stars.")
            }
            val link = parentDao.getLinkForPairSync(parentUid, studentUid)
                ?: throw SecurityException("Access denied: you are not linked to this student.")
            if (ParentStudentLinkStatus.fromCode(link.status) != ParentStudentLinkStatus.ACTIVE) {
                throw SecurityException("Access denied: your guardian link is revoked or inactive.")
            }

            // Enforce duplicate prevention across ALL guardians for the same student + academic day
            val existing = parentDao.getDailyReviewForStudentDaySync(studentUid, academicEpochDay)
            if (existing != null) {
                throw IllegalStateException(
                    "A daily satisfaction review for ${link.studentName} on ${AcademicDateUtils.formatEpochDay(academicEpochDay)} has already been submitted by ${existing.parentName}. Corrections require an authorized Admin audit."
                )
            }

            // Enforce backend precondition: Student must have completed required daily topics AND submitted daily theory test.
            // Also honors the student-synced daily_schedule_unlock_controls signal so parents on another phone can review
            // as soon as the student submits (without ever exposing unpublished marks or answers).
            val existingNextControl = parentDao.getUnlockControlSync(studentUid, academicEpochDay + 1L)
            val topics = academicDao.getScheduleTopicsForDaySync(academicEpochDay)
                .filter { it.assignedStudentUid == "ALL" || it.assignedStudentUid == studentUid }
            val mandatoryTopics = topics.filter { it.isMandatory }
            val localMandatoryDone = mandatoryTopics.isNotEmpty() &&
                mandatoryTopics.all { it.status == ScheduleTopicStatus.COMPLETED.name }
            if (!localMandatoryDone && existingNextControl?.previousTopicsCompleted != true) {
                throw IllegalStateException("Cannot submit review yet: student has not completed all mandatory scheduled topics for this day.")
            }

            val submissions = academicDao.getSubmissionsForStudentSync(studentUid)
            val localDailyTestSubmitted = submissions.any {
                it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST.name &&
                    it.scheduledDateEpochDay == academicEpochDay &&
                    it.status != SubmissionWorkflowStatus.IN_PROGRESS.name
            }
            if (!localDailyTestSubmitted && existingNextControl?.previousDailyTestSubmitted != true) {
                throw IllegalStateException("Cannot submit review yet: student has not submitted the required Daily Theory Test for this day.")
            }

            val policy = getReviewPolicySync()
            val isLow = starRating <= policy.lowRatingThreshold
            val cleanFeedback = feedback.trim().take(2000)
            val reviewId = buildReviewId(studentUid, academicEpochDay)

            val reviewEntity = ParentDailyReviewEntity(
                reviewId = reviewId,
                studentUid = studentUid,
                studentName = link.studentName,
                studentCode = link.studentCode,
                academicEpochDay = academicEpochDay,
                parentUid = parentUid,
                parentName = link.parentName,
                parentRelationship = link.relationship,
                starRating = starRating,
                feedback = cleanFeedback,
                submittedAtEpochMs = nowMs,
                isLowRating = isLow,
                adminLowRatingReviewed = false,
                adminLowRatingReviewNote = "",
                isAdminCorrected = false,
                synced = false
            )

            // Strict insert aborts on unique (student_uid, academic_epoch_day) collision
            parentDao.insertDailyReviewStrict(reviewEntity)

            // Atomically unlock NEXT day's schedule (star rating NEVER affects marks or blocks progression!)
            val targetEpochDay = academicEpochDay + 1L
            val existingControl = parentDao.getUnlockControlSync(studentUid, targetEpochDay)
            val unlockControl = DailyScheduleUnlockControlEntity(
                controlId = buildUnlockControlId(studentUid, targetEpochDay),
                studentUid = studentUid,
                studentName = link.studentName,
                previousAcademicEpochDay = academicEpochDay,
                targetEpochDay = targetEpochDay,
                previousTopicsCompleted = true,
                previousDailyTestSubmitted = true,
                parentReviewSubmitted = true,
                parentReviewId = reviewId,
                adminOverrideActive = existingControl?.adminOverrideActive ?: false,
                overrideByAdminUid = existingControl?.overrideByAdminUid,
                overrideByAdminName = existingControl?.overrideByAdminName ?: "",
                overrideReason = existingControl?.overrideReason ?: "",
                overrideAtEpochMs = existingControl?.overrideAtEpochMs,
                updatedAtEpochMs = nowMs,
                synced = false
            )
            parentDao.upsertUnlockControl(unlockControl)

            pushDailyReviewToCloud(reviewEntity, isNew = true)
            pushUnlockControlToCloud(unlockControl)

            logAudit(
                action = "PARENT_DAILY_REVIEW_SUBMITTED",
                actorUid = parentUid,
                actorRole = MedAsUserRole.PARENT,
                targetStudentUid = studentUid,
                targetParentUid = parentUid,
                linkId = link.linkId,
                details = "Submitted $starRating/5 daily review for ${AcademicDateUtils.formatEpochDay(academicEpochDay)}. Next day (${AcademicDateUtils.formatEpochDay(targetEpochDay)}) unlocked.",
                nowMs = nowMs
            )

            if (isLow) {
                logAudit(
                    action = "PARENT_LOW_RATING_ALERT",
                    actorUid = parentUid,
                    actorRole = MedAsUserRole.PARENT,
                    targetStudentUid = studentUid,
                    targetParentUid = parentUid,
                    linkId = link.linkId,
                    details = "Low daily satisfaction rating ($starRating/5) submitted for ${link.studentName} on ${AcademicDateUtils.formatEpochDay(academicEpochDay)}. Flagged for Admin review (schedule NOT blocked).",
                    nowMs = nowMs
                )
            }

            reviewEntity.toDomain()
        }
    }

    // =========================================================================
    // AUTHORIZED ADMIN OVERRIDE, LOW-RATING REVIEW & AUDITED CORRECTION
    // =========================================================================

    suspend fun grantAdminScheduleOverride(
        isAdmin: Boolean,
        adminUid: String,
        adminName: String,
        studentUid: String,
        targetEpochDay: Long,
        reason: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<DailyScheduleUnlockControl> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isAdmin) {
                throw SecurityException("Only an authorized Administrator can grant a next-day schedule override.")
            }
            val cleanReason = reason.trim()
            if (cleanReason.length < 4) {
                throw IllegalArgumentException("Please enter an audit reason for the schedule unlock override.")
            }
            val student = parentDao.getStudentProfileSync(studentUid)
            val studentName = student?.fullName ?: "MBBS Student"
            val prevDay = targetEpochDay - 1L
            val prevEval = evaluateNextDayScheduleGateSync(studentUid, targetEpochDay, nowMs)
            val controlId = buildUnlockControlId(studentUid, targetEpochDay)
            val entity = DailyScheduleUnlockControlEntity(
                controlId = controlId,
                studentUid = studentUid,
                studentName = studentName,
                previousAcademicEpochDay = prevDay,
                targetEpochDay = targetEpochDay,
                previousTopicsCompleted = prevEval.previousTopicsCompleted,
                previousDailyTestSubmitted = prevEval.previousDailyTestSubmitted,
                parentReviewSubmitted = prevEval.parentReviewSubmitted,
                parentReviewId = prevEval.submittedReview?.reviewId,
                adminOverrideActive = true,
                overrideByAdminUid = adminUid,
                overrideByAdminName = adminName.ifBlank { "Administrator" },
                overrideReason = cleanReason,
                overrideAtEpochMs = nowMs,
                updatedAtEpochMs = nowMs,
                synced = false
            )
            parentDao.upsertUnlockControl(entity)
            pushUnlockControlToCloud(entity)

            logAudit(
                action = "ADMIN_SCHEDULE_OVERRIDE_GRANTED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = studentUid,
                details = "Unlocked ${AcademicDateUtils.formatEpochDay(targetEpochDay)} schedule for $studentName via Admin override. Reason: $cleanReason",
                nowMs = nowMs
            )

            entity.toDomain()
        }
    }

    suspend fun correctParentDailyReviewAsAdmin(
        isAdmin: Boolean,
        adminUid: String,
        reviewId: String,
        newStarRating: Int,
        newFeedback: String,
        correctionReason: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ParentDailyReview> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isAdmin) {
                throw SecurityException("Only an authorized Administrator can correct a submitted parent review.")
            }
            if (newStarRating !in 1..5) {
                throw IllegalArgumentException("Corrected star rating must be between 1 and 5.")
            }
            val cleanReason = correctionReason.trim()
            if (cleanReason.length < 4) {
                throw IllegalArgumentException("An audit reason is required to correct a submitted review.")
            }
            val existing = parentDao.getDailyReviewByIdSync(reviewId)
                ?: throw IllegalArgumentException("Daily review not found.")
            val policy = getReviewPolicySync()
            val updated = existing.copy(
                originalStarRating = existing.originalStarRating ?: existing.starRating,
                originalFeedback = existing.originalFeedback ?: existing.feedback,
                starRating = newStarRating,
                feedback = newFeedback.trim().take(2000),
                isLowRating = newStarRating <= policy.lowRatingThreshold,
                isAdminCorrected = true,
                correctionReason = cleanReason,
                correctedByAdminUid = adminUid,
                correctedAtEpochMs = nowMs,
                synced = false
            )
            parentDao.upsertDailyReview(updated)
            pushDailyReviewToCloud(updated, isNew = false)

            logAudit(
                action = "PARENT_REVIEW_ADMIN_CORRECTED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = existing.studentUid,
                targetParentUid = existing.parentUid,
                details = "Admin corrected review $reviewId from ${existing.starRating}/5 to $newStarRating/5. Reason: $cleanReason",
                nowMs = nowMs
            )

            updated.toDomain()
        }
    }

    suspend fun acknowledgeLowRatingReview(
        isAdmin: Boolean,
        adminUid: String,
        reviewId: String,
        reviewNote: String,
        nowMs: Long = System.currentTimeMillis()
    ): Result<ParentDailyReview> = withContext(Dispatchers.IO) {
        runCatching {
            if (!isAdmin) {
                throw SecurityException("Administrator role required to acknowledge low-rating alerts.")
            }
            val cleanNote = reviewNote.trim()
            if (cleanNote.length < 3) {
                throw IllegalArgumentException("Please enter a follow-up action note.")
            }
            val existing = parentDao.getDailyReviewByIdSync(reviewId)
                ?: throw IllegalArgumentException("Daily review not found.")
            val updated = existing.copy(
                adminLowRatingReviewed = true,
                adminLowRatingReviewNote = cleanNote,
                adminReviewedByUid = adminUid,
                adminReviewedAtEpochMs = nowMs,
                synced = false
            )
            parentDao.upsertDailyReview(updated)
            pushDailyReviewToCloud(updated, isNew = false)

            logAudit(
                action = "ADMIN_LOW_RATING_REVIEWED",
                actorUid = adminUid,
                actorRole = MedAsUserRole.ADMIN,
                targetStudentUid = existing.studentUid,
                targetParentUid = existing.parentUid,
                details = "Reviewed low rating (${existing.starRating}/5) for ${existing.studentName}: $cleanNote",
                nowMs = nowMs
            )

            updated.toDomain()
        }
    }

    // =========================================================================
    // NEXT-DAY SCHEDULE UNLOCK GATE EVALUATION (ENFORCED IN DB / REPOSITORY)
    // =========================================================================

    fun observeNextDayScheduleGate(
        studentUid: String,
        targetEpochDay: Long
    ): Flow<NextDayScheduleGateEvaluation> {
        val coreFlow = combine(
            parentDao.observeLinksForStudent(studentUid),
            academicDao.observeAllScheduleTopics(),
            academicDao.observeSubmissionsForStudent(studentUid),
            parentDao.observeDailyReviewsForStudent(studentUid),
            parentDao.observeUnlockControlsForStudent(studentUid)
        ) { links, topics, submissions, reviews, controls ->
            GateFlowBundle(links.any { it.status == ParentStudentLinkStatus.ACTIVE.name }, topics, submissions, reviews, controls)
        }
        return combine(coreFlow, observeReviewPolicy()) { bundle, policy ->
            computeGateEvaluation(
                studentUid = studentUid,
                targetEpochDay = targetEpochDay,
                hasActiveGuardian = bundle.hasActiveGuardian,
                allTopics = bundle.topics,
                studentSubmissions = bundle.submissions,
                studentReviews = bundle.reviews,
                studentControls = bundle.controls,
                policy = policy,
                nowMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun evaluateNextDayScheduleGateSync(
        studentUid: String,
        targetEpochDay: Long,
        nowMs: Long = System.currentTimeMillis()
    ): NextDayScheduleGateEvaluation = withContext(Dispatchers.IO) {
        val hasActiveGuardian = parentDao.getActiveLinksForStudentSync(studentUid).isNotEmpty()
        val allTopics = academicDao.getAllScheduleTopicsSync()
        val submissions = academicDao.getSubmissionsForStudentSync(studentUid)
        val reviews = parentDao.getDailyReviewsForStudentSync(studentUid)
        val controls = parentDao.getUnlockControlsForStudentSync(studentUid)
        val policy = getReviewPolicySync()

        computeGateEvaluation(
            studentUid = studentUid,
            targetEpochDay = targetEpochDay,
            hasActiveGuardian = hasActiveGuardian,
            allTopics = allTopics,
            studentSubmissions = submissions,
            studentReviews = reviews,
            studentControls = controls,
            policy = policy,
            nowMs = nowMs
        )
    }

    suspend fun assertScheduleDayUnlockedForStudent(
        studentUid: String,
        targetEpochDay: Long,
        isAdmin: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Result<NextDayScheduleGateEvaluation> = withContext(Dispatchers.IO) {
        runCatching {
            val eval = evaluateNextDayScheduleGateSync(studentUid, targetEpochDay, nowMs)
            if (!isAdmin && eval.gateEnforced && !eval.isUnlocked) {
                throw IllegalStateException(eval.blockingReason)
            }
            eval
        }
    }

    private fun computeGateEvaluation(
        studentUid: String,
        targetEpochDay: Long,
        hasActiveGuardian: Boolean,
        allTopics: List<DailyScheduleTopicEntity>,
        studentSubmissions: List<AssessmentSubmissionEntity>,
        studentReviews: List<ParentDailyReviewEntity>,
        studentControls: List<DailyScheduleUnlockControlEntity>,
        policy: ParentReviewPolicyConfig,
        nowMs: Long
    ): NextDayScheduleGateEvaluation {
        val prevDay = targetEpochDay - 1L
        val prevDayTopics = allTopics.filter {
            it.scheduledDateEpochDay == prevDay &&
                (it.assignedStudentUid == "ALL" || it.assignedStudentUid == studentUid)
        }
        val control = studentControls.firstOrNull { it.targetEpochDay == targetEpochDay }
        val prevMandatory = prevDayTopics.filter { it.isMandatory }
        val prevTopicsDone = (prevMandatory.isNotEmpty() &&
            prevMandatory.all { it.status == ScheduleTopicStatus.COMPLETED.name }) ||
            control?.previousTopicsCompleted == true

        val prevDailyTestSub = studentSubmissions.firstOrNull {
            it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST.name &&
                it.scheduledDateEpochDay == prevDay &&
                it.status != SubmissionWorkflowStatus.IN_PROGRESS.name
        }
        val prevTestSubmitted = prevDailyTestSub != null || control?.previousDailyTestSubmitted == true

        val prevReview = studentReviews.firstOrNull { it.academicEpochDay == prevDay }?.toDomain()
        val reviewSubmitted = prevReview != null || control?.parentReviewSubmitted == true

        val overrideActive = control?.adminOverrideActive == true

        // Gate applies when the student has at least 1 active linked guardian AND previous day had mandatory topics
        val gateEnforced = hasActiveGuardian && prevMandatory.isNotEmpty()

        val testSubmitMs = prevDailyTestSub?.submittedAtEpochMs
            ?: prevDailyTestSub?.startedAtEpochMs
            ?: control?.takeIf { it.previousDailyTestSubmitted }?.updatedAtEpochMs
        val graceDeadlineMs = if (prevTopicsDone && prevTestSubmitted && testSubmitMs != null) {
            testSubmitMs + policy.gracePeriodHours * 3_600_000L
        } else null
        val graceExpired = graceDeadlineMs != null && !reviewSubmitted && !overrideActive && nowMs >= graceDeadlineMs

        val isUnlocked = !gateEnforced || overrideActive || (prevTopicsDone && prevTestSubmitted && reviewSubmitted)

        val blockingReason = when {
            isUnlocked -> ""
            !prevTopicsDone ->
                "Next-day schedule locked: complete all mandatory topics from ${AcademicDateUtils.formatEpochDay(prevDay)} first."
            !prevTestSubmitted ->
                "Next-day schedule locked: submit the required Daily Theory Test for ${AcademicDateUtils.formatEpochDay(prevDay)} first."
            graceExpired ->
                "Parent daily satisfaction review grace period (${policy.gracePeriodHours}h) expired. Administrator has been notified and can grant an unlock override."
            else ->
                "Awaiting linked parent's daily satisfaction review for ${AcademicDateUtils.formatEpochDay(prevDay)} to unlock ${AcademicDateUtils.formatEpochDay(targetEpochDay)}."
        }

        val prevMandatoryCompleted = prevMandatory.count { it.status == ScheduleTopicStatus.COMPLETED.name }
        val gateStatus = when {
            reviewSubmitted -> DailyReviewGateStatus.REVIEW_SUBMITTED
            overrideActive -> DailyReviewGateStatus.ADMIN_OVERRIDDEN
            !prevTopicsDone || !prevTestSubmitted -> DailyReviewGateStatus.NOT_READY
            graceExpired -> DailyReviewGateStatus.GRACE_PERIOD_EXPIRED
            else -> DailyReviewGateStatus.PENDING_PARENT_REVIEW
        }

        return NextDayScheduleGateEvaluation(
            studentUid = studentUid,
            targetEpochDay = targetEpochDay,
            previousEpochDay = prevDay,
            gateEnforced = gateEnforced,
            isUnlocked = isUnlocked,
            status = gateStatus,
            previousTopicsCompleted = prevTopicsDone,
            previousMandatoryCompleted = prevMandatoryCompleted,
            previousMandatoryTotal = prevMandatory.size,
            previousDailyTestSubmitted = prevTestSubmitted,
            parentReviewSubmitted = reviewSubmitted,
            adminOverrideActive = overrideActive,
            graceExpired = graceExpired,
            gracePeriodHours = policy.gracePeriodHours,
            graceDeadlineEpochMs = graceDeadlineMs,
            overrideReason = control?.overrideReason.orEmpty(),
            blockingReason = blockingReason,
            submittedReview = prevReview
        )
    }

    // =========================================================================
    // PARENT PORTAL: DAILY SUMMARIES, PENDING REVIEWS & HISTORY
    // =========================================================================

    fun observeParentDailyReviewSummaries(
        parentUid: String,
        studentUid: String,
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay()
    ): Flow<List<DailyAcademicReviewSummary>> {
        val core = combine(
            parentDao.observeActiveLinksForParent(parentUid),
            academicDao.observeAllScheduleTopics(),
            academicDao.observeSubmissionsForStudent(studentUid),
            parentDao.observeDailyReviewsForStudent(studentUid),
            parentDao.observeUnlockControlsForStudent(studentUid)
        ) { activeLinks, topics, submissions, reviews, controls ->
            val link = activeLinks.firstOrNull {
                it.studentUid == studentUid && it.status == ParentStudentLinkStatus.ACTIVE.name
            }
            ParentReviewFlowBundle(link, topics, submissions, reviews, controls)
        }
        return combine(core, observeReviewPolicy()) { bundle, policy ->
            val link = bundle.link ?: return@combine emptyList()
            val nowMs = System.currentTimeMillis()
            buildStudentReviewSummaries(
                studentUid = studentUid,
                studentName = link.studentName,
                studentCode = link.studentCode,
                allTopics = bundle.topics,
                studentSubmissions = bundle.submissions,
                studentReviews = bundle.reviews,
                studentControls = bundle.controls,
                policy = policy,
                todayEpochDay = todayEpochDay,
                nowMs = nowMs
            )
        }
    }

    suspend fun getParentDailyReviewSummariesSync(
        parentUid: String,
        studentUid: String,
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay(),
        nowMs: Long = System.currentTimeMillis()
    ): Result<List<DailyAcademicReviewSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val link = parentDao.getLinkForPairSync(parentUid, studentUid)
                ?: throw SecurityException("Access denied: guardian link not found.")
            if (ParentStudentLinkStatus.fromCode(link.status) != ParentStudentLinkStatus.ACTIVE) {
                throw SecurityException("Access denied: guardian link is revoked.")
            }
            buildStudentReviewSummaries(
                studentUid = studentUid,
                studentName = link.studentName,
                studentCode = link.studentCode,
                allTopics = academicDao.getAllScheduleTopicsSync(),
                studentSubmissions = academicDao.getSubmissionsForStudentSync(studentUid),
                studentReviews = parentDao.getDailyReviewsForStudentSync(studentUid),
                studentControls = parentDao.getUnlockControlsForStudentSync(studentUid),
                policy = getReviewPolicySync(),
                todayEpochDay = todayEpochDay,
                nowMs = nowMs
            )
        }
    }

    private fun buildStudentReviewSummaries(
        studentUid: String,
        studentName: String,
        studentCode: String,
        allTopics: List<DailyScheduleTopicEntity>,
        studentSubmissions: List<AssessmentSubmissionEntity>,
        studentReviews: List<ParentDailyReviewEntity>,
        studentControls: List<DailyScheduleUnlockControlEntity>,
        policy: ParentReviewPolicyConfig,
        todayEpochDay: Long,
        nowMs: Long
    ): List<DailyAcademicReviewSummary> {
        val scopedTopics = allTopics.filter {
            it.assignedStudentUid == "ALL" || it.assignedStudentUid == studentUid
        }
        val candidateDays = buildSet {
            scopedTopics.filter { it.scheduledDateEpochDay <= todayEpochDay }.forEach { add(it.scheduledDateEpochDay) }
            studentSubmissions.filter { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST.name }
                .forEach { add(it.scheduledDateEpochDay) }
            studentReviews.forEach { add(it.academicEpochDay) }
            studentControls.forEach { add(it.previousAcademicEpochDay) }
        }.sortedDescending().take(21)

        return candidateDays.map { epochDay ->
            val dayTopics = scopedTopics.filter { it.scheduledDateEpochDay == epochDay }
            val mandatoryTopics = dayTopics.filter { it.isMandatory }
            val completedCount = dayTopics.count { it.status == ScheduleTopicStatus.COMPLETED.name }
            val mandatoryCompleted = mandatoryTopics.count { it.status == ScheduleTopicStatus.COMPLETED.name }
            val nextDayControlEntity = studentControls.firstOrNull { it.targetEpochDay == epochDay + 1L }
            val allMandatoryDone = (mandatoryTopics.isNotEmpty() && mandatoryCompleted == mandatoryTopics.size) ||
                (nextDayControlEntity?.previousTopicsCompleted == true)

            val dailySub = studentSubmissions.firstOrNull {
                it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST.name &&
                    it.scheduledDateEpochDay == epochDay &&
                    it.status != SubmissionWorkflowStatus.IN_PROGRESS.name
            }
            val testSubmitted = dailySub != null || (nextDayControlEntity?.previousDailyTestSubmitted == true)
            val testSubmitMs = dailySub?.submittedAtEpochMs
                ?: dailySub?.startedAtEpochMs
                ?: if (nextDayControlEntity?.previousDailyTestSubmitted == true) nextDayControlEntity.updatedAtEpochMs else null

            // STRICT SECURITY: Show ONLY published, admin-approved marks; NEVER unpublished AI evaluation or draft marks!
            val publishedSummary = if (
                dailySub != null &&
                dailySub.isPublishedToStudent &&
                dailySub.status == SubmissionWorkflowStatus.PUBLISHED.name &&
                dailySub.finalApprovedMarks != null
            ) {
                val pct = if (dailySub.maxMarks > 0) ((dailySub.finalApprovedMarks * 100.0) / dailySub.maxMarks).roundToInt() else 0
                "Official Published: ${formatScore(dailySub.finalApprovedMarks)} / ${dailySub.maxMarks} ($pct%)"
            } else null

            val submittedReview = studentReviews.firstOrNull { it.academicEpochDay == epochDay }?.toDomain()
            val nextDayControl = nextDayControlEntity?.toDomain()

            val graceDeadlineMs = if (allMandatoryDone && testSubmitted && testSubmitMs != null) {
                testSubmitMs + policy.gracePeriodHours * 3_600_000L
            } else null
            val graceExpired = graceDeadlineMs != null &&
                submittedReview == null &&
                nextDayControl?.adminOverrideActive != true &&
                nowMs >= graceDeadlineMs

            val gateStatus = when {
                submittedReview != null -> DailyReviewGateStatus.REVIEW_SUBMITTED
                nextDayControl?.adminOverrideActive == true -> DailyReviewGateStatus.ADMIN_OVERRIDDEN
                !allMandatoryDone || !testSubmitted -> DailyReviewGateStatus.NOT_READY
                graceExpired -> DailyReviewGateStatus.GRACE_PERIOD_EXPIRED
                else -> DailyReviewGateStatus.PENDING_PARENT_REVIEW
            }

            DailyAcademicReviewSummary(
                studentUid = studentUid,
                studentName = studentName,
                studentCode = studentCode,
                academicEpochDay = epochDay,
                topicsTotal = dayTopics.size,
                topicsCompleted = completedCount,
                mandatoryTotal = mandatoryTopics.size,
                mandatoryCompleted = mandatoryCompleted,
                topicSummaries = dayTopics.map { "${it.subjectName}: ${it.topicTitle} (${it.status})" },
                dailyTestTitle = dailySub?.assessmentTitle ?: "Daily Theory Assessment",
                dailyTestSubmitted = testSubmitted,
                dailyTestSubmittedAtEpochMs = testSubmitMs,
                publishedScoreSummary = publishedSummary,
                gateStatus = gateStatus,
                graceDeadlineEpochMs = graceDeadlineMs,
                graceExpired = graceExpired,
                submittedReview = submittedReview,
                nextDayUnlockControl = nextDayControl
            )
        }
    }

    // =========================================================================
    // ADMIN DASHBOARD: SATISFACTION ANALYTICS, LOW RATINGS & OVERRIDE QUEUE
    // =========================================================================

    fun observeAdminSatisfactionAnalytics(
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay()
    ): Flow<AdminSatisfactionAnalytics> {
        val core = combine(
            parentDao.observeActiveStudents(),
            parentDao.observeAllLinks(),
            academicDao.observeAllScheduleTopics(),
            academicDao.observeAllSubmissions(),
            parentDao.observeAllDailyReviews()
        ) { students, links, topics, submissions, reviews ->
            AdminCoreBundle(students, links, topics, submissions, reviews)
        }
        return combine(
            core,
            parentDao.observeAllUnlockControls(),
            observeReviewPolicy()
        ) { bundle, controls, policy ->
            buildAdminAnalytics(
                students = bundle.students.map { Triple(it.studentUid, it.fullName, it.studentCode) },
                activeStudentUidsWithParents = bundle.links
                    .filter { it.status == ParentStudentLinkStatus.ACTIVE.name }
                    .map { it.studentUid }
                    .toSet(),
                allTopics = bundle.topics,
                allSubmissions = bundle.submissions,
                allReviews = bundle.reviews,
                allControls = controls,
                policy = policy,
                todayEpochDay = todayEpochDay,
                nowMs = System.currentTimeMillis()
            )
        }
    }

    suspend fun getAdminSatisfactionAnalyticsSync(
        todayEpochDay: Long = AcademicDateUtils.todayEpochDay(),
        nowMs: Long = System.currentTimeMillis()
    ): AdminSatisfactionAnalytics = withContext(Dispatchers.IO) {
        val students = parentDao.getAllStudentsSync()
            .filter { it.isActive }
            .map { Triple(it.studentUid, it.fullName, it.studentCode) }
        val activeParentStudentUids = students.map { it.first }
            .filter { parentDao.getActiveLinksForStudentSync(it).isNotEmpty() }
            .toSet()
        buildAdminAnalytics(
            students = students,
            activeStudentUidsWithParents = activeParentStudentUids,
            allTopics = academicDao.getAllScheduleTopicsSync(),
            allSubmissions = academicDao.getAllSubmissionsSync(),
            allReviews = parentDao.getAllDailyReviewsSync(),
            allControls = students.flatMap { parentDao.getUnlockControlsForStudentSync(it.first) },
            policy = getReviewPolicySync(),
            todayEpochDay = todayEpochDay,
            nowMs = nowMs
        )
    }

    private fun buildAdminAnalytics(
        students: List<Triple<String, String, String>>,
        activeStudentUidsWithParents: Set<String>,
        allTopics: List<DailyScheduleTopicEntity>,
        allSubmissions: List<AssessmentSubmissionEntity>,
        allReviews: List<ParentDailyReviewEntity>,
        allControls: List<DailyScheduleUnlockControlEntity>,
        policy: ParentReviewPolicyConfig,
        todayEpochDay: Long,
        nowMs: Long
    ): AdminSatisfactionAnalytics {
        val allPending = mutableListOf<DailyAcademicReviewSummary>()
        var totalEligibleDays = 0

        students.filter { it.first in activeStudentUidsWithParents }.forEach { (uid, name, code) ->
            val stuSubs = allSubmissions.filter { it.studentUid == uid }
            val stuRevs = allReviews.filter { it.studentUid == uid }
            val stuCtrls = allControls.filter { it.studentUid == uid }
            val summaries = buildStudentReviewSummaries(
                studentUid = uid,
                studentName = name,
                studentCode = code,
                allTopics = allTopics,
                studentSubmissions = stuSubs,
                studentReviews = stuRevs,
                studentControls = stuCtrls,
                policy = policy,
                todayEpochDay = todayEpochDay,
                nowMs = nowMs
            )
            summaries.forEach { s ->
                if (s.gateStatus != DailyReviewGateStatus.NOT_READY) {
                    totalEligibleDays++
                }
                if (s.gateStatus == DailyReviewGateStatus.PENDING_PARENT_REVIEW ||
                    s.gateStatus == DailyReviewGateStatus.GRACE_PERIOD_EXPIRED
                ) {
                    allPending += s
                }
            }
        }

        val domainReviews = allReviews.map { it.toDomain() }
        val submittedCount = domainReviews.size
        val denominator = maxOf(totalEligibleDays, submittedCount)
        val participationPct = if (denominator > 0) {
            ((submittedCount * 100.0) / denominator).roundToInt().coerceIn(0, 100)
        } else 0

        val avgRating = if (domainReviews.isNotEmpty()) {
            (domainReviews.map { it.starRating }.average() * 10.0).roundToInt() / 10.0
        } else 0.0

        val lowRatings = domainReviews.filter { it.isLowRating }
        val unreviewedLowCount = lowRatings.count { !it.adminLowRatingReviewed }

        val dist = (1..5).associateWith { star -> domainReviews.count { it.starRating == star } }

        val trends = domainReviews
            .groupBy { it.academicEpochDay }
            .entries
            .sortedBy { it.key }
            .takeLast(10)
            .map { (day, list) ->
                val dayAvg = (list.map { it.starRating }.average() * 10.0).roundToInt() / 10.0
                ParentFeedbackTrendPoint(
                    academicEpochDay = day,
                    dateLabel = AcademicDateUtils.formatEpochDay(day, "dd MMM"),
                    averageRating = dayAvg,
                    reviewCount = list.size,
                    lowRatingCount = list.count { it.isLowRating }
                )
            }

        val activeOverrides = allControls.filter { it.adminOverrideActive }.map { it.toDomain() }

        return AdminSatisfactionAnalytics(
            policy = policy,
            totalEligibleReviewDays = denominator,
            submittedReviewsCount = submittedCount,
            parentParticipationPercent = participationPct,
            averageSatisfactionRating = avgRating,
            lowRatingsCount = lowRatings.size,
            unreviewedLowRatingsCount = unreviewedLowCount,
            pendingReviewsCount = allPending.size,
            graceExpiredCount = allPending.count { it.graceExpired },
            adminOverridesCount = activeOverrides.size,
            ratingDistribution = dist,
            feedbackTrends = trends,
            pendingSummaries = allPending.sortedWith(
                compareByDescending<DailyAcademicReviewSummary> { it.graceExpired }
                    .thenByDescending { it.academicEpochDay }
            ),
            lowRatingReviews = lowRatings,
            allReviews = domainReviews,
            activeOverrides = activeOverrides
        )
    }

    // =========================================================================
    // CLOUD FIRESTORE SYNC
    // =========================================================================

    /**
     * Records student's daily topics & daily theory test completion signal in daily_schedule_unlock_controls
     * so linked parents on other devices immediately see that today is ready for their Daily Satisfaction Review
     * (without exposing unpublished marks or student answers).
     */
    suspend fun recordStudentDailyCompletionSignal(
        studentUid: String,
        studentName: String,
        academicEpochDay: Long,
        topicsCompleted: Boolean,
        dailyTestSubmitted: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val targetEpochDay = academicEpochDay + 1L
            val existing = parentDao.getUnlockControlSync(studentUid, targetEpochDay)
            val updated = DailyScheduleUnlockControlEntity(
                controlId = buildUnlockControlId(studentUid, targetEpochDay),
                studentUid = studentUid,
                studentName = studentName.ifBlank { existing?.studentName ?: "MBBS Student" },
                previousAcademicEpochDay = academicEpochDay,
                targetEpochDay = targetEpochDay,
                previousTopicsCompleted = topicsCompleted || (existing?.previousTopicsCompleted == true),
                previousDailyTestSubmitted = dailyTestSubmitted || (existing?.previousDailyTestSubmitted == true),
                parentReviewSubmitted = existing?.parentReviewSubmitted ?: false,
                parentReviewId = existing?.parentReviewId,
                adminOverrideActive = existing?.adminOverrideActive ?: false,
                overrideByAdminUid = existing?.overrideByAdminUid,
                overrideByAdminName = existing?.overrideByAdminName ?: "",
                overrideReason = existing?.overrideReason ?: "",
                overrideAtEpochMs = existing?.overrideAtEpochMs,
                updatedAtEpochMs = nowMs,
                synced = false
            )
            parentDao.upsertUnlockControl(updated)
            pushStudentCompletionControlToCloud(updated)
        }
    }

    /**
     * Real-time Firestore listener for parent daily reviews, next-day unlock controls, and policy config.
     */
    fun observeCloudReviewsRealtime(
        actorUid: String,
        isAdmin: Boolean,
        linkedStudentUids: List<String> = emptyList()
    ): Flow<Unit> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || actorUid.isBlank()) {
            trySend(Unit)
            close()
            return@callbackFlow
        }

        val registrations = mutableListOf<ListenerRegistration>()

        registrations += db.collection("parent_review_settings").document("default")
            .addSnapshotListener { doc, err ->
                if (err != null) Log.w(TAG, "Realtime parent_review_settings: ${err.message}")
                if (doc != null && doc.exists()) {
                    launch(Dispatchers.IO) {
                        runCatching {
                            parentDao.upsertReviewPolicyConfig(
                                ParentReviewConfigEntity(
                                    policyId = "default",
                                    gracePeriodHours = (doc.getLong("gracePeriodHours") ?: 12L).toInt().coerceIn(1, 72),
                                    lowRatingThreshold = (doc.getLong("lowRatingThreshold") ?: 2L).toInt().coerceIn(1, 3),
                                    updatedByAdminUid = doc.getString("updatedByAdminUid") ?: "",
                                    updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: 0L,
                                    synced = true
                                )
                            )
                        }
                        trySend(Unit)
                    }
                }
            }

        val studentScope = linkedStudentUids.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { listOf(actorUid) }.take(10)

        val reviewQuery = if (isAdmin) {
            db.collection("parent_daily_reviews")
        } else {
            db.collection("parent_daily_reviews").whereIn("studentUid", studentScope)
        }
        registrations += reviewQuery.addSnapshotListener { snap, err ->
            if (err != null) Log.w(TAG, "Realtime parent_daily_reviews: ${err.message}")
            val list = snap?.documents?.mapNotNull { parseReviewDoc(it) }.orEmpty()
            if (list.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    runCatching { parentDao.upsertDailyReviews(list) }
                    trySend(Unit)
                }
            }
        }

        val controlQuery = if (isAdmin) {
            db.collection("daily_schedule_unlock_controls")
        } else {
            db.collection("daily_schedule_unlock_controls").whereIn("studentUid", studentScope)
        }
        registrations += controlQuery.addSnapshotListener { snap, err ->
            if (err != null) Log.w(TAG, "Realtime daily_schedule_unlock_controls: ${err.message}")
            val list = snap?.documents?.mapNotNull { parseUnlockControlDoc(it) }.orEmpty()
            if (list.isNotEmpty()) {
                launch(Dispatchers.IO) {
                    runCatching { parentDao.upsertUnlockControls(list) }
                    trySend(Unit)
                }
            }
        }

        awaitClose {
            registrations.forEach { reg -> runCatching { reg.remove() } }
        }
    }

    private fun parseReviewDoc(doc: DocumentSnapshot): ParentDailyReviewEntity? {
        val studentUid = doc.getString("studentUid") ?: return null
        val day = doc.getLong("academicEpochDay") ?: return null
        return ParentDailyReviewEntity(
            reviewId = doc.getString("reviewId") ?: doc.id,
            studentUid = studentUid,
            studentName = doc.getString("studentName") ?: "Student",
            studentCode = doc.getString("studentCode") ?: "",
            academicEpochDay = day,
            parentUid = doc.getString("parentUid") ?: "",
            parentName = doc.getString("parentName") ?: "Parent",
            parentRelationship = doc.getString("parentRelationship") ?: ParentRelationship.GUARDIAN.name,
            starRating = (doc.getLong("starRating") ?: 5L).toInt().coerceIn(1, 5),
            feedback = doc.getString("feedback") ?: "",
            submittedAtEpochMs = doc.getLong("submittedAtEpochMs") ?: System.currentTimeMillis(),
            isLowRating = doc.getBoolean("isLowRating") ?: false,
            adminLowRatingReviewed = doc.getBoolean("adminLowRatingReviewed") ?: false,
            adminLowRatingReviewNote = doc.getString("adminLowRatingReviewNote") ?: "",
            adminReviewedByUid = doc.getString("adminReviewedByUid"),
            adminReviewedAtEpochMs = doc.getLong("adminReviewedAtEpochMs"),
            isAdminCorrected = doc.getBoolean("isAdminCorrected") ?: false,
            originalStarRating = doc.getLong("originalStarRating")?.toInt(),
            originalFeedback = doc.getString("originalFeedback"),
            correctionReason = doc.getString("correctionReason") ?: "",
            correctedByAdminUid = doc.getString("correctedByAdminUid"),
            correctedAtEpochMs = doc.getLong("correctedAtEpochMs"),
            synced = true
        )
    }

    private fun parseUnlockControlDoc(doc: DocumentSnapshot): DailyScheduleUnlockControlEntity? {
        val studentUid = doc.getString("studentUid") ?: return null
        val targetDay = doc.getLong("targetEpochDay") ?: return null
        return DailyScheduleUnlockControlEntity(
            controlId = doc.getString("controlId") ?: doc.id,
            studentUid = studentUid,
            studentName = doc.getString("studentName") ?: "Student",
            previousAcademicEpochDay = doc.getLong("previousAcademicEpochDay") ?: (targetDay - 1L),
            targetEpochDay = targetDay,
            previousTopicsCompleted = doc.getBoolean("previousTopicsCompleted") ?: false,
            previousDailyTestSubmitted = doc.getBoolean("previousDailyTestSubmitted") ?: false,
            parentReviewSubmitted = doc.getBoolean("parentReviewSubmitted") ?: false,
            parentReviewId = doc.getString("parentReviewId"),
            adminOverrideActive = doc.getBoolean("adminOverrideActive") ?: false,
            overrideByAdminUid = doc.getString("overrideByAdminUid"),
            overrideByAdminName = doc.getString("overrideByAdminName") ?: "",
            overrideReason = doc.getString("overrideReason") ?: "",
            overrideAtEpochMs = doc.getLong("overrideAtEpochMs"),
            updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: System.currentTimeMillis(),
            synced = true
        )
    }

    suspend fun syncReviewsFromCloud(actorUid: String, isAdmin: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val db = firestoreOrNull() ?: return@runCatching
                try {
                    // Sync grace period policy
                    val policyDoc = db.collection("parent_review_settings").document("default").get().await()
                    if (policyDoc.exists()) {
                        parentDao.upsertReviewPolicyConfig(
                            ParentReviewConfigEntity(
                                policyId = "default",
                                gracePeriodHours = (policyDoc.getLong("gracePeriodHours") ?: 12L).toInt().coerceIn(1, 72),
                                lowRatingThreshold = (policyDoc.getLong("lowRatingThreshold") ?: 2L).toInt().coerceIn(1, 3),
                                updatedByAdminUid = policyDoc.getString("updatedByAdminUid") ?: "",
                                updatedAtEpochMs = policyDoc.getLong("updatedAtEpochMs") ?: 0L,
                                synced = true
                            )
                        )
                    }

                    // Sync reviews
                    val reviewSnap = if (isAdmin) {
                        db.collection("parent_daily_reviews").get().await()
                    } else {
                        val linkedStudentUids = parentDao.getActiveLinksForParentSync(actorUid)
                            .map { it.studentUid }
                            .ifEmpty { listOf(actorUid) }
                        db.collection("parent_daily_reviews")
                            .whereIn("studentUid", linkedStudentUids.take(10))
                            .get().await()
                    }
                    val reviews = reviewSnap.documents.mapNotNull { parseReviewDoc(it) }
                    if (reviews.isNotEmpty()) parentDao.upsertDailyReviews(reviews)

                    // Sync unlock controls
                    val ctrlSnap = if (isAdmin) {
                        db.collection("daily_schedule_unlock_controls").get().await()
                    } else {
                        val linkedStudentUids = parentDao.getActiveLinksForParentSync(actorUid)
                            .map { it.studentUid }
                            .ifEmpty { listOf(actorUid) }
                        db.collection("daily_schedule_unlock_controls")
                            .whereIn("studentUid", linkedStudentUids.take(10))
                            .get().await()
                    }
                    val controls = ctrlSnap.documents.mapNotNull { parseUnlockControlDoc(it) }
                    if (controls.isNotEmpty()) parentDao.upsertUnlockControls(controls)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "Partial review cloud sync deferred: ${t.message}")
                }
            }
        }

    private suspend fun pushDailyReviewToCloud(entity: ParentDailyReviewEntity, isNew: Boolean) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("parent_daily_reviews").document(entity.reviewId)
            val exists = if (isNew) false else docRef.get().await().exists()
            val payload = hashMapOf<String, Any?>(
                "reviewId" to entity.reviewId,
                "studentUid" to entity.studentUid,
                "studentName" to entity.studentName,
                "studentCode" to entity.studentCode,
                "academicEpochDay" to entity.academicEpochDay,
                "parentUid" to entity.parentUid,
                "parentName" to entity.parentName,
                "parentRelationship" to entity.parentRelationship,
                "starRating" to entity.starRating,
                "feedback" to entity.feedback.take(1000),
                "submittedAtEpochMs" to entity.submittedAtEpochMs,
                "isLowRating" to entity.isLowRating,
                "adminLowRatingReviewed" to entity.adminLowRatingReviewed,
                "adminLowRatingReviewNote" to entity.adminLowRatingReviewNote,
                "adminReviewedByUid" to entity.adminReviewedByUid,
                "adminReviewedAtEpochMs" to entity.adminReviewedAtEpochMs,
                "isAdminCorrected" to entity.isAdminCorrected,
                "originalStarRating" to entity.originalStarRating,
                "originalFeedback" to entity.originalFeedback,
                "correctionReason" to entity.correctionReason,
                "correctedByAdminUid" to entity.correctedByAdminUid,
                "correctedAtEpochMs" to entity.correctedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            parentDao.upsertDailyReview(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push parent_daily_review deferred: ${it.message}") }
    }

    private suspend fun pushStudentCompletionControlToCloud(entity: DailyScheduleUnlockControlEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("daily_schedule_unlock_controls").document(entity.controlId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "studentName" to entity.studentName,
                        "previousTopicsCompleted" to entity.previousTopicsCompleted,
                        "previousDailyTestSubmitted" to entity.previousDailyTestSubmitted,
                        "isUnlocked" to entity.toDomain().isUnlocked,
                        "updatedAtEpochMs" to entity.updatedAtEpochMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val payload = hashMapOf<String, Any?>(
                    "controlId" to entity.controlId,
                    "studentUid" to entity.studentUid,
                    "studentName" to entity.studentName,
                    "previousAcademicEpochDay" to entity.previousAcademicEpochDay,
                    "targetEpochDay" to entity.targetEpochDay,
                    "previousTopicsCompleted" to entity.previousTopicsCompleted,
                    "previousDailyTestSubmitted" to entity.previousDailyTestSubmitted,
                    "parentReviewSubmitted" to false,
                    "parentReviewId" to null,
                    "adminOverrideActive" to false,
                    "overrideByAdminUid" to null,
                    "overrideByAdminName" to "",
                    "overrideReason" to "",
                    "overrideAtEpochMs" to null,
                    "isUnlocked" to false,
                    "updatedAtEpochMs" to entity.updatedAtEpochMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            parentDao.upsertUnlockControl(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push student completion signal deferred: ${it.message}") }
    }

    private suspend fun pushUnlockControlToCloud(entity: DailyScheduleUnlockControlEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val docRef = db.collection("daily_schedule_unlock_controls").document(entity.controlId)
            val exists = docRef.get().await().exists()
            val payload = hashMapOf<String, Any?>(
                "controlId" to entity.controlId,
                "studentUid" to entity.studentUid,
                "studentName" to entity.studentName,
                "previousAcademicEpochDay" to entity.previousAcademicEpochDay,
                "targetEpochDay" to entity.targetEpochDay,
                "previousTopicsCompleted" to entity.previousTopicsCompleted,
                "previousDailyTestSubmitted" to entity.previousDailyTestSubmitted,
                "parentReviewSubmitted" to entity.parentReviewSubmitted,
                "parentReviewId" to entity.parentReviewId,
                "adminOverrideActive" to entity.adminOverrideActive,
                "overrideByAdminUid" to entity.overrideByAdminUid,
                "overrideByAdminName" to entity.overrideByAdminName,
                "overrideReason" to entity.overrideReason,
                "overrideAtEpochMs" to entity.overrideAtEpochMs,
                "isUnlocked" to entity.toDomain().isUnlocked,
                "updatedAtEpochMs" to entity.updatedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                docRef.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            parentDao.upsertUnlockControl(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push unlock_control deferred: ${it.message}") }
    }

    private suspend fun pushReviewPolicyToCloud(entity: ParentReviewConfigEntity) {
        val db = firestoreOrNull() ?: return
        runCatching {
            val payload = hashMapOf<String, Any?>(
                "policyId" to entity.policyId,
                "gracePeriodHours" to entity.gracePeriodHours,
                "lowRatingThreshold" to entity.lowRatingThreshold,
                "updatedByAdminUid" to entity.updatedByAdminUid,
                "updatedAtEpochMs" to entity.updatedAtEpochMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("parent_review_settings").document(entity.policyId)
                .set(payload, SetOptions.merge()).await()
            parentDao.upsertReviewPolicyConfig(entity.copy(synced = true))
        }.onFailure { Log.w(TAG, "Cloud push review policy deferred: ${it.message}") }
    }

    private suspend fun logAudit(
        action: String,
        actorUid: String,
        actorRole: MedAsUserRole,
        targetStudentUid: String = "",
        targetParentUid: String = "",
        linkId: String = "",
        details: String,
        nowMs: Long
    ) {
        val logId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val entity = AccessAuditLogEntity(
            logId = logId,
            action = action,
            actorUid = actorUid,
            actorRole = actorRole.name,
            targetStudentUid = targetStudentUid,
            targetParentUid = targetParentUid,
            linkId = linkId,
            details = details,
            timestampEpochMs = nowMs,
            synced = false
        )
        parentDao.insertAuditLog(entity)
        val db = firestoreOrNull() ?: return
        if (actorRole == MedAsUserRole.ADMIN) {
            runCatching {
                db.collection("access_audit_logs").document(logId).set(
                    hashMapOf(
                        "logId" to logId,
                        "action" to action,
                        "actorUid" to actorUid,
                        "actorRole" to actorRole.name,
                        "targetStudentUid" to targetStudentUid,
                        "targetParentUid" to targetParentUid,
                        "linkId" to linkId,
                        "reason" to details,
                        "timestampEpochMs" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    private fun formatScore(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

    private fun ParentDailyReviewEntity.toDomain() = ParentDailyReview(
        reviewId = reviewId,
        studentUid = studentUid,
        studentName = studentName,
        studentCode = studentCode,
        academicEpochDay = academicEpochDay,
        parentUid = parentUid,
        parentName = parentName,
        parentRelationship = ParentRelationship.fromCode(parentRelationship),
        starRating = starRating,
        feedback = feedback,
        submittedAtEpochMs = submittedAtEpochMs,
        isLowRating = isLowRating,
        adminLowRatingReviewed = adminLowRatingReviewed,
        adminLowRatingReviewNote = adminLowRatingReviewNote,
        adminReviewedByUid = adminReviewedByUid,
        adminReviewedAtEpochMs = adminReviewedAtEpochMs,
        isAdminCorrected = isAdminCorrected,
        originalStarRating = originalStarRating,
        originalFeedback = originalFeedback,
        correctionReason = correctionReason,
        correctedByAdminUid = correctedByAdminUid,
        correctedAtEpochMs = correctedAtEpochMs
    )

    private fun DailyScheduleUnlockControlEntity.toDomain() = DailyScheduleUnlockControl(
        controlId = controlId,
        studentUid = studentUid,
        studentName = studentName,
        previousAcademicEpochDay = previousAcademicEpochDay,
        targetEpochDay = targetEpochDay,
        previousTopicsCompleted = previousTopicsCompleted,
        previousDailyTestSubmitted = previousDailyTestSubmitted,
        parentReviewSubmitted = parentReviewSubmitted,
        parentReviewId = parentReviewId,
        adminOverrideActive = adminOverrideActive,
        overrideByAdminUid = overrideByAdminUid,
        overrideByAdminName = overrideByAdminName,
        overrideReason = overrideReason,
        overrideAtEpochMs = overrideAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private fun ParentReviewConfigEntity.toDomain() = ParentReviewPolicyConfig(
        policyId = policyId,
        gracePeriodHours = gracePeriodHours,
        lowRatingThreshold = lowRatingThreshold,
        updatedByAdminUid = updatedByAdminUid,
        updatedAtEpochMs = updatedAtEpochMs
    )

    private data class GateFlowBundle(
        val hasActiveGuardian: Boolean,
        val topics: List<DailyScheduleTopicEntity>,
        val submissions: List<AssessmentSubmissionEntity>,
        val reviews: List<ParentDailyReviewEntity>,
        val controls: List<DailyScheduleUnlockControlEntity>
    )

    private data class ParentReviewFlowBundle(
        val link: com.example.data.local.ParentStudentLinkEntity?,
        val topics: List<DailyScheduleTopicEntity>,
        val submissions: List<AssessmentSubmissionEntity>,
        val reviews: List<ParentDailyReviewEntity>,
        val controls: List<DailyScheduleUnlockControlEntity>
    )

    private data class AdminCoreBundle(
        val students: List<com.example.data.local.StudentProfileEntity>,
        val links: List<com.example.data.local.ParentStudentLinkEntity>,
        val topics: List<DailyScheduleTopicEntity>,
        val submissions: List<AssessmentSubmissionEntity>,
        val reviews: List<ParentDailyReviewEntity>
    )

    companion object {
        private const val TAG = "ParentDailyReviewRepo"

        fun buildReviewId(studentUid: String, academicEpochDay: Long): String =
            "${studentUid}_${academicEpochDay}"

        fun buildUnlockControlId(studentUid: String, targetEpochDay: Long): String =
            "${studentUid}_${targetEpochDay}"
    }
}
