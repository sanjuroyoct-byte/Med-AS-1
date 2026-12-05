package com.example.domain.model

enum class DailyReviewGateStatus(val label: String) {
    NOT_READY("Awaiting Student Completion"),
    PENDING_PARENT_REVIEW("Pending Parent Review"),
    GRACE_PERIOD_EXPIRED("Grace Period Expired — Admin Alerted"),
    REVIEW_SUBMITTED("Parent Review Submitted"),
    ADMIN_OVERRIDDEN("Unlocked via Admin Override");

    companion object {
        fun fromCode(raw: String?): DailyReviewGateStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOT_READY
    }
}

data class ParentReviewPolicyConfig(
    val policyId: String = "default",
    val gracePeriodHours: Int = 12,
    val lowRatingThreshold: Int = 2,
    val updatedByAdminUid: String = "",
    val updatedAtEpochMs: Long = 0L
)

data class ParentDailyReview(
    val reviewId: String,
    val studentUid: String,
    val studentName: String,
    val studentCode: String,
    val academicEpochDay: Long,
    val parentUid: String,
    val parentName: String,
    val parentRelationship: ParentRelationship,
    val starRating: Int,
    val feedback: String = "",
    val submittedAtEpochMs: Long,
    val isLowRating: Boolean = false,
    val adminLowRatingReviewed: Boolean = false,
    val adminLowRatingReviewNote: String = "",
    val adminReviewedByUid: String? = null,
    val adminReviewedAtEpochMs: Long? = null,
    val isAdminCorrected: Boolean = false,
    val originalStarRating: Int? = null,
    val originalFeedback: String? = null,
    val correctionReason: String = "",
    val correctedByAdminUid: String? = null,
    val correctedAtEpochMs: Long? = null
)

data class DailyScheduleUnlockControl(
    val controlId: String,
    val studentUid: String,
    val studentName: String,
    val previousAcademicEpochDay: Long,
    val targetEpochDay: Long,
    val previousTopicsCompleted: Boolean,
    val previousDailyTestSubmitted: Boolean,
    val parentReviewSubmitted: Boolean,
    val parentReviewId: String? = null,
    val adminOverrideActive: Boolean = false,
    val overrideByAdminUid: String? = null,
    val overrideByAdminName: String = "",
    val overrideReason: String = "",
    val overrideAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isUnlocked: Boolean
        get() = adminOverrideActive || (previousTopicsCompleted && previousDailyTestSubmitted && parentReviewSubmitted)
}

data class DailyAcademicReviewSummary(
    val studentUid: String,
    val studentName: String,
    val studentCode: String,
    val academicEpochDay: Long,
    val topicsTotal: Int,
    val topicsCompleted: Int,
    val mandatoryTotal: Int,
    val mandatoryCompleted: Int,
    val topicSummaries: List<String> = emptyList(),
    val dailyTestTitle: String = "",
    val dailyTestSubmitted: Boolean = false,
    val dailyTestSubmittedAtEpochMs: Long? = null,
    val publishedScoreSummary: String? = null,
    val gateStatus: DailyReviewGateStatus = DailyReviewGateStatus.NOT_READY,
    val graceDeadlineEpochMs: Long? = null,
    val graceExpired: Boolean = false,
    val submittedReview: ParentDailyReview? = null,
    val nextDayUnlockControl: DailyScheduleUnlockControl? = null
)

data class NextDayScheduleGateEvaluation(
    val studentUid: String,
    val targetEpochDay: Long,
    val previousEpochDay: Long,
    val gateEnforced: Boolean,
    val isUnlocked: Boolean,
    val status: DailyReviewGateStatus = DailyReviewGateStatus.NOT_READY,
    val previousTopicsCompleted: Boolean,
    val previousMandatoryCompleted: Int = 0,
    val previousMandatoryTotal: Int = 0,
    val previousDailyTestSubmitted: Boolean,
    val parentReviewSubmitted: Boolean,
    val adminOverrideActive: Boolean,
    val graceExpired: Boolean,
    val gracePeriodHours: Int = 12,
    val graceDeadlineEpochMs: Long? = null,
    val overrideReason: String = "",
    val blockingReason: String = "",
    val submittedReview: ParentDailyReview? = null
)

data class ParentFeedbackTrendPoint(
    val academicEpochDay: Long,
    val dateLabel: String,
    val averageRating: Double,
    val reviewCount: Int,
    val lowRatingCount: Int
)

data class AdminSatisfactionAnalytics(
    val policy: ParentReviewPolicyConfig = ParentReviewPolicyConfig(),
    val totalEligibleReviewDays: Int = 0,
    val submittedReviewsCount: Int = 0,
    val parentParticipationPercent: Int = 0,
    val averageSatisfactionRating: Double = 0.0,
    val lowRatingsCount: Int = 0,
    val unreviewedLowRatingsCount: Int = 0,
    val pendingReviewsCount: Int = 0,
    val graceExpiredCount: Int = 0,
    val adminOverridesCount: Int = 0,
    val ratingDistribution: Map<Int, Int> = mapOf(1 to 0, 2 to 0, 3 to 0, 4 to 0, 5 to 0),
    val feedbackTrends: List<ParentFeedbackTrendPoint> = emptyList(),
    val pendingSummaries: List<DailyAcademicReviewSummary> = emptyList(),
    val lowRatingReviews: List<ParentDailyReview> = emptyList(),
    val allReviews: List<ParentDailyReview> = emptyList(),
    val activeOverrides: List<DailyScheduleUnlockControl> = emptyList()
)
