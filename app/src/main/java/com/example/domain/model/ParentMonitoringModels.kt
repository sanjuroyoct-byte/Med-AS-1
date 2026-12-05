package com.example.domain.model

enum class ParentNotificationCategory(val label: String, val description: String) {
    DAILY_SCHEDULE_COMPLETED(
        "Daily Schedule Completion",
        "Alert when all assigned daily study topics are completed"
    ),
    DAILY_TEST_SUBMITTED(
        "Daily Test Submission",
        "Alert when the student submits a daily theory test"
    ),
    FORMAL_EXAM_COMPLETED(
        "Formal Examination Completion",
        "Alert when a scheduled formal examination is completed"
    ),
    RESULTS_PUBLISHED(
        "Published Examination Results",
        "Alert when an administrator approves and publishes final marks"
    ),
    MISSED_TESTS(
        "Missed Tests & Exams",
        "Alert when a scheduled daily test or formal exam window is missed"
    ),
    OVERDUE_TOPICS(
        "Overdue Academic Topics",
        "Alert when mandatory daily study topics become overdue"
    ),
    WEEKLY_REPORT_AVAILABLE(
        "Weekly Academic Reports",
        "Alert when the automated weekly performance report is ready"
    );

    companion object {
        fun fromCode(raw: String?): ParentNotificationCategory =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
                ?: WEEKLY_REPORT_AVAILABLE
    }
}

data class ParentNotificationPreferences(
    val parentUid: String,
    val dailyScheduleCompleted: Boolean = true,
    val dailyTestSubmitted: Boolean = true,
    val formalExamCompleted: Boolean = true,
    val resultsPublished: Boolean = true,
    val missedTests: Boolean = true,
    val overdueTopics: Boolean = true,
    val weeklyReportAvailable: Boolean = true,
    val updatedAtEpochMs: Long = 0L
) {
    fun isEnabled(category: ParentNotificationCategory): Boolean = when (category) {
        ParentNotificationCategory.DAILY_SCHEDULE_COMPLETED -> dailyScheduleCompleted
        ParentNotificationCategory.DAILY_TEST_SUBMITTED -> dailyTestSubmitted
        ParentNotificationCategory.FORMAL_EXAM_COMPLETED -> formalExamCompleted
        ParentNotificationCategory.RESULTS_PUBLISHED -> resultsPublished
        ParentNotificationCategory.MISSED_TESTS -> missedTests
        ParentNotificationCategory.OVERDUE_TOPICS -> overdueTopics
        ParentNotificationCategory.WEEKLY_REPORT_AVAILABLE -> weeklyReportAvailable
    }
}

data class ParentAdminMessage(
    val messageId: String,
    val threadId: String,
    val parentUid: String,
    val parentName: String,
    val studentUid: String,
    val studentName: String,
    val senderUid: String,
    val senderRole: MedAsUserRole,
    val senderName: String,
    val subject: String,
    val body: String,
    val createdAtEpochMs: Long,
    val isReadByAdmin: Boolean = false,
    val isReadByParent: Boolean = false
)

enum class ParentMarkStatus(val displayLabel: String) {
    ADMIN_APPROVED_PUBLISHED("Admin Approved"),
    AI_PROVISIONAL_PENDING_REVIEW("AI Provisional (Pending Review)"),
    SUBMITTED_UNDER_EVALUATION("Submitted • Under Evaluation")
}

data class ParentAssessmentRecord(
    val submissionId: String,
    val assessmentKind: AssessmentKind,
    val assessmentTitle: String,
    val subjectName: String,
    val scheduledDateEpochDay: Long,
    val markStatus: ParentMarkStatus,
    val aiProvisionalMarks: Double?,
    val finalApprovedMarks: Double?,
    val maxMarks: Int,
    val effectivePercentage: Int?,
    val passed: Boolean?,
    val submittedAtEpochMs: Long?,
    val adminRemarks: String = "",
    val missingPoints: List<String> = emptyList()
)

data class ParentSubjectProgress(
    val subjectName: String,
    val totalTopics: Int,
    val completedTopics: Int,
    val overdueTopics: Int,
    val pendingTopics: Int,
    val completionPercent: Int,
    val averageApprovedPercent: Int?,
    val averageAiProvisionalPercent: Int?,
    val recentScoreTrend: List<Int> = emptyList(),
    val trendDeltaPercent: Int? = null
)

data class ParentDailyActivityPoint(
    val epochDay: Long,
    val dateLabel: String,
    val assignedTopics: Int,
    val completedTopics: Int,
    val dailyTestParticipated: Boolean,
    val scorePercent: Int?,
    val isApprovedScore: Boolean
)

data class ParentWeeklyReportDetail(
    val studentName: String,
    val studentCode: String,
    val guardianName: String,
    val guardianRelationship: String,
    val weekLabel: String,
    val startEpochDay: Long,
    val endEpochDay: Long,
    val assignedTopicsCount: Int,
    val completedTopicsCount: Int,
    val overdueTopicsCount: Int,
    val missedTopicsTitles: List<String>,
    val missedTestsCount: Int,
    val dailyTestsParticipated: Int,
    val formalExamsParticipated: Int,
    val averageApprovedScorePercent: Int?,
    val averageAiProvisionalScorePercent: Int?,
    val previousWeekAveragePercent: Int?,
    val improvementDeltaPercent: Int?,
    val subjectPerformance: List<ParentSubjectProgress>,
    val weakTopics: List<String>,
    val repeatedMistakes: List<String>,
    val examReadinessScore: Int,
    val examReadinessLabel: String,
    val recommendedRevisionAreas: List<String>,
    val generatedAtEpochMs: Long
)

data class ParentAnalyticsSnapshot(
    val dailyActivityPoints: List<ParentDailyActivityPoint>,
    val subjectProgressList: List<ParentSubjectProgress>,
    val averageApprovedPercent: Int?,
    val averageAiProvisionalPercent: Int?,
    val improvementDeltaPercent: Int?,
    val weakTopics: List<String>,
    val repeatedMistakes: List<String>,
    val syllabusCompletionPercent: Int,
    val examReadinessScore: Int,
    val examReadinessLabel: String,
    val approvedAssessmentsCount: Int,
    val aiProvisionalAssessmentsCount: Int
)

data class ParentMonitoringSnapshot(
    val link: ParentStudentLink,
    val studentProfile: StudentProfile,
    val todayTopics: List<DailyScheduleTopic>,
    val pendingAndOverdueTopics: List<DailyScheduleTopic>,
    val recentScheduleTopics: List<DailyScheduleTopic>,
    val scheduledDailyTestsCount: Int,
    val dailyTestParticipationCount: Int,
    val dailyTestRecords: List<ParentAssessmentRecord>,
    val formalExamRecords: List<ParentAssessmentRecord>,
    val upcomingFormalExams: List<ParentFormalExamNotice>,
    val analytics: ParentAnalyticsSnapshot,
    val weeklyReport: ParentWeeklyReportDetail,
    val monthlySummary: ParentPeriodProgressSummary,
    val notifications: List<ParentAcademicNotification>,
    val unreadAdminRepliesCount: Int,
    val generatedAtEpochMs: Long
)

data class StudentSharedDataCategory(
    val title: String,
    val description: String,
    val isSharedWithGuardians: Boolean
)
