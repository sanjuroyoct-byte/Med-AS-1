package com.example.domain.model

import kotlinx.serialization.Serializable

enum class ScheduleTopicStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    COMPLETED("Completed"),
    OVERDUE("Overdue");

    companion object {
        fun fromRaw(raw: String?): ScheduleTopicStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_STARTED
    }
}

enum class TheoryQuestionType(val label: String, val defaultMarks: Int) {
    SHORT_ANSWER("Short Answer (SAQ)", 5),
    LONG_ANSWER("Long Answer (LAQ)", 10),
    CLINICAL_CASE("Clinical Case-Based", 10),
    STRUCTURED("Structured Question", 5);

    companion object {
        fun fromRaw(raw: String?): TheoryQuestionType =
            entries.firstOrNull { it.name == raw } ?: SHORT_ANSWER
    }
}

enum class AssessmentKind(val label: String) {
    DAILY_THEORY_TEST("Daily Theory Test"),
    FORMAL_EXAM("Formal Examination");

    companion object {
        fun fromRaw(raw: String?): AssessmentKind =
            entries.firstOrNull { it.name == raw } ?: DAILY_THEORY_TEST
    }
}

enum class FormalExamLifecycle(val label: String) {
    DRAFT("Draft"),
    SCHEDULED("Scheduled"),
    PUBLISHED("Published"),
    REOPENED("Reopened"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): FormalExamLifecycle =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class FormalExamDisplayStatus(val label: String) {
    UPCOMING("Upcoming"),
    AVAILABLE("Available"),
    IN_PROGRESS("In Progress"),
    SUBMITTED("Submitted"),
    UNDER_EVALUATION("Under Evaluation"),
    EVALUATED("Evaluated"),
    PUBLISHED("Published"),
    CANCELLED("Cancelled"),
    MISSED("Missed")
}

enum class SubmissionWorkflowStatus(val label: String) {
    IN_PROGRESS("In Progress"),
    SUBMITTED("Submitted"),
    UNDER_EVALUATION("Under Evaluation"),
    AI_EVALUATED_PROVISIONAL("AI Provisional"),
    REJECTED_FOR_REVALUATION("AI Rejected — Needs Review"),
    EVALUATED_APPROVED("Approved"),
    PUBLISHED("Published");

    companion object {
        fun fromRaw(raw: String?): SubmissionWorkflowStatus =
            entries.firstOrNull { it.name == raw } ?: IN_PROGRESS
    }
}

data class DailyScheduleTopic(
    val id: String,
    val scheduledDateEpochDay: Long,
    val subjectId: String,
    val subjectName: String,
    val chapterTitle: String,
    val topicTitle: String,
    val subtopics: List<String> = emptyList(),
    val expectedMinutes: Int = 45,
    val isMandatory: Boolean = true,
    val status: ScheduleTopicStatus = ScheduleTopicStatus.NOT_STARTED,
    val completedAtEpochMs: Long? = null,
    val completedByUid: String? = null,
    val lastModifiedAtEpochMs: Long = 0L,
    val lastModifiedByUid: String = "",
    val lastModificationReason: String = "",
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 19,
    val reminderMinute: Int = 0,
    val orderIndex: Int = 0,
    val assignedStudentUid: String = "ALL",
    val createdByAdminUid: String = "",
    val synced: Boolean = false
) {
    fun effectiveStatus(todayEpochDay: Long): ScheduleTopicStatus {
        return if (status != ScheduleTopicStatus.COMPLETED && scheduledDateEpochDay < todayEpochDay) {
            ScheduleTopicStatus.OVERDUE
        } else {
            status
        }
    }
}

data class DayScheduleSummary(
    val epochDay: Long,
    val topics: List<DailyScheduleTopic>,
    val totalCount: Int,
    val completedCount: Int,
    val inProgressCount: Int,
    val overdueCount: Int,
    val pendingCount: Int,
    val mandatoryTotalCount: Int,
    val mandatoryCompletedCount: Int,
    val progressPercent: Int,
    val isDailyTestUnlocked: Boolean
)

@Serializable
data class RubricCriterion(
    val id: String = "",
    val title: String,
    val maxMarks: Double,
    val expectedPoints: List<String> = emptyList()
)

@Serializable
data class AssessmentQuestion(
    val id: String,
    val orderIndex: Int = 0,
    val questionText: String,
    val questionType: String = TheoryQuestionType.SHORT_ANSWER.name,
    val subjectName: String,
    val chapterTitle: String = "",
    val topicTitle: String = "",
    val maxMarks: Int = 5,
    val rubric: List<RubricCriterion> = emptyList(),
    val modelAnswer: String = "",
    val textbookReference: String = ""
) {
    val resolvedType: TheoryQuestionType
        get() = TheoryQuestionType.fromRaw(questionType)
}

@Serializable
data class UploadedSheetPage(
    val pageOrder: Int,
    val fileName: String,
    val mimeType: String,
    val localUri: String = "",
    val storagePath: String = "",
    val downloadUrl: String = "",
    val sha256Checksum: String = "",
    val uploadedAtEpochMs: Long = 0L
)

@Serializable
data class StudentQuestionAnswer(
    val questionId: String,
    val typedAnswer: String = "",
    val attachedPages: List<UploadedSheetPage> = emptyList(),
    val lastSavedAtEpochMs: Long = 0L
)

@Serializable
data class RubricComponentScore(
    val criterionTitle: String,
    val maxMarks: Double,
    val awardedMarks: Double,
    val justification: String = ""
)

@Serializable
data class QuestionAiEvaluation(
    val questionId: String,
    val questionText: String,
    val maxMarks: Double,
    val aiMarksAwarded: Double,
    val rubricBreakdown: List<RubricComponentScore> = emptyList(),
    val correctPoints: List<String> = emptyList(),
    val equivalentWordingAccepted: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList(),
    val incorrectStatements: List<String> = emptyList(),
    val contradictions: List<String> = emptyList(),
    val irrelevantContent: List<String> = emptyList(),
    val detailedExplanation: String = "",
    val deductionExplanation: String = "",
    val modelAnswer: String = "",
    val textbookReference: String = "",
    val improvementSuggestions: List<String> = emptyList(),
    val extractedHandwrittenText: String = "",
    val unreadableFlags: List<String> = emptyList(),
    val needsClearerImage: Boolean = false,
    val uncertainJudgments: List<String> = emptyList(),
    val medicalTerminologyNote: String = ""
)

@Serializable
data class AssessmentAiEvaluationReport(
    val isProvisional: Boolean = true,
    val evaluationEngineNote: String = "Provisional AI Evaluation — Requires Administrator review and approval before final publication.",
    val evaluatedAtEpochMs: Long = 0L,
    val totalMaxMarks: Double = 0.0,
    val totalAiMarks: Double = 0.0,
    val overallSummary: String = "",
    val pageOrderVerified: Boolean = true,
    val extractedPagesCount: Int = 0,
    val unreadableImageWarning: Boolean = false,
    val pendingOnlineAi: Boolean = false,
    val questionEvaluations: List<QuestionAiEvaluation> = emptyList()
)

@Serializable
data class AdminQuestionMarkOverride(
    val questionId: String,
    val aiProvisionalMarks: Double,
    val finalApprovedMarks: Double,
    val adminRemarks: String = "",
    val overrideReason: String = ""
)

@Serializable
data class AdminEvaluationReview(
    val reviewerUid: String = "",
    val reviewerName: String = "",
    val reviewedAtEpochMs: Long = 0L,
    val publishedAtEpochMs: Long? = null,
    val overallAdminRemarks: String = "",
    val totalFinalMarks: Double = 0.0,
    val totalMaxMarks: Double = 0.0,
    val questionOverrides: List<AdminQuestionMarkOverride> = emptyList()
)

data class DailyTheoryTest(
    val id: String,
    val scheduledDateEpochDay: Long,
    val title: String,
    val subjectNames: List<String>,
    val topicIds: List<String>,
    val topicTitles: List<String>,
    val totalMarks: Int,
    val passingMarks: Int,
    val durationMinutes: Int,
    val questionCount: Int,
    val instructions: String,
    val questions: List<AssessmentQuestion>,
    val configuredByAdminUid: String = "",
    val createdAtEpochMs: Long = 0L,
    val synced: Boolean = false
)

data class FormalExamination(
    val id: String,
    val title: String,
    val subjectId: String,
    val subjectName: String,
    val examDateEpochDay: Long,
    val windowStartEpochMs: Long,
    val windowEndEpochMs: Long,
    val durationMinutes: Int,
    val maxMarks: Int,
    val passingMarks: Int,
    val instructions: String,
    val questions: List<AssessmentQuestion>,
    val lifecycle: FormalExamLifecycle = FormalExamLifecycle.DRAFT,
    val statusReason: String = "",
    val allowRetakeForUids: List<String> = emptyList(),
    val createdByAdminUid: String = "",
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val synced: Boolean = false
) {
    fun resolveStudentStatus(
        studentSubmission: AssessmentSubmission?,
        studentUid: String,
        nowMs: Long = System.currentTimeMillis()
    ): FormalExamDisplayStatus {
        if (lifecycle == FormalExamLifecycle.CANCELLED) return FormalExamDisplayStatus.CANCELLED
        val retakeAuthorized = studentUid in allowRetakeForUids
        if (studentSubmission != null && !retakeAuthorized) {
            return when (studentSubmission.status) {
                SubmissionWorkflowStatus.IN_PROGRESS -> FormalExamDisplayStatus.IN_PROGRESS
                SubmissionWorkflowStatus.SUBMITTED -> FormalExamDisplayStatus.SUBMITTED
                SubmissionWorkflowStatus.UNDER_EVALUATION -> FormalExamDisplayStatus.UNDER_EVALUATION
                SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL -> FormalExamDisplayStatus.UNDER_EVALUATION
                SubmissionWorkflowStatus.REJECTED_FOR_REVALUATION -> FormalExamDisplayStatus.UNDER_EVALUATION
                SubmissionWorkflowStatus.EVALUATED_APPROVED -> FormalExamDisplayStatus.EVALUATED
                SubmissionWorkflowStatus.PUBLISHED -> FormalExamDisplayStatus.PUBLISHED
            }
        }
        if (studentSubmission?.status == SubmissionWorkflowStatus.IN_PROGRESS) {
            return FormalExamDisplayStatus.IN_PROGRESS
        }
        if (lifecycle == FormalExamLifecycle.REOPENED) return FormalExamDisplayStatus.AVAILABLE
        return when {
            nowMs < windowStartEpochMs -> FormalExamDisplayStatus.UPCOMING
            nowMs in windowStartEpochMs..windowEndEpochMs -> FormalExamDisplayStatus.AVAILABLE
            retakeAuthorized -> FormalExamDisplayStatus.AVAILABLE
            else -> FormalExamDisplayStatus.MISSED
        }
    }
}

data class AssessmentSubmission(
    val id: String,
    val assessmentKind: AssessmentKind,
    val assessmentId: String,
    val assessmentTitle: String,
    val subjectName: String,
    val scheduledDateEpochDay: Long,
    val studentUid: String,
    val studentName: String,
    val attemptNumber: Int = 1,
    val status: SubmissionWorkflowStatus = SubmissionWorkflowStatus.IN_PROGRESS,
    val startedAtEpochMs: Long,
    val submittedAtEpochMs: Long? = null,
    val receiptCode: String = "",
    val answers: List<StudentQuestionAnswer> = emptyList(),
    val uploadedSheets: List<UploadedSheetPage> = emptyList(),
    val aiEvaluation: AssessmentAiEvaluationReport? = null,
    val adminReview: AdminEvaluationReview? = null,
    val maxMarks: Int,
    val aiProvisionalMarks: Double? = null,
    val finalApprovedMarks: Double? = null,
    val isPublishedToStudent: Boolean = false,
    val originalSubmissionChecksum: String = "",
    val evaluationVersion: Int = 0,
    val publishedAtEpochMs: Long? = null,
    val synced: Boolean = false
)

data class AcademicAuditLogItem(
    val id: String,
    val entityType: String,
    val entityId: String,
    val action: String,
    val actorUid: String,
    val actorRole: String,
    val previousValue: String,
    val newValue: String,
    val reason: String,
    val timestampEpochMs: Long,
    val synced: Boolean = false
)
