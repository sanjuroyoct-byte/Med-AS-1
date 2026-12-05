package com.example.domain.model

import kotlinx.serialization.Serializable

enum class EvaluationVersionAction(val label: String) {
    AI_PROVISIONAL_GENERATED("AI Provisional Generated"),
    ADMIN_APPROVED_DRAFT("Admin Approved (Draft)"),
    ADMIN_MODIFIED_MARKS("Admin Modified Marks"),
    ADMIN_REJECTED_AI("Admin Rejected AI Evaluation"),
    ADMIN_PUBLISHED("Approved & Published"),
    ADMIN_REVISED_PUBLISHED("Published Result Revised"),
    ADMIN_UNPUBLISHED("Publication Withdrawn");

    companion object {
        fun fromRaw(raw: String?): EvaluationVersionAction =
            entries.firstOrNull { it.name == raw } ?: ADMIN_APPROVED_DRAFT
    }
}

data class EvaluationVersionRecord(
    val versionId: String,
    val submissionId: String,
    val versionNumber: Int,
    val action: EvaluationVersionAction,
    val actorUid: String,
    val actorName: String,
    val actorRole: String,
    val aiProvisionalMarks: Double? = null,
    val finalApprovedMarks: Double? = null,
    val maxMarks: Double = 0.0,
    val isPublished: Boolean = false,
    val reason: String = "",
    val overallRemarks: String = "",
    val questionOverrides: List<AdminQuestionMarkOverride> = emptyList(),
    val timestampEpochMs: Long,
    val synced: Boolean = false
)

enum class MistakeMasteryStatus(val label: String) {
    NEEDS_REVISION("Needs Revision"),
    IN_REVISION("In Revision"),
    MASTERED("Mastered");

    companion object {
        fun fromRaw(raw: String?): MistakeMasteryStatus =
            entries.firstOrNull { it.name == raw } ?: NEEDS_REVISION
    }
}

@Serializable
data class MistakeRetryAttempt(
    val attemptId: String,
    val attemptedAtEpochMs: Long,
    val retryAnswerText: String,
    val coveredMissingPoints: List<String> = emptyList(),
    val selfChecklistPercent: Int = 0,
    val reflectionNote: String = ""
)

data class MistakeNotebookEntry(
    val entryId: String,
    val studentUid: String,
    val submissionId: String,
    val assessmentKind: AssessmentKind,
    val assessmentTitle: String,
    val subjectName: String,
    val chapterTitle: String = "",
    val topicTitle: String = "",
    val questionId: String,
    val questionText: String,
    val maxMarks: Double,
    val awardedMarks: Double,
    val originalSubmittedAnswer: String = "",
    val correctPoints: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList(),
    val incorrectStatements: List<String> = emptyList(),
    val contradictions: List<String> = emptyList(),
    val detailedExplanation: String = "",
    val modelAnswer: String = "",
    val textbookReference: String = "",
    val improvementSuggestions: List<String> = emptyList(),
    val masteryStatus: MistakeMasteryStatus = MistakeMasteryStatus.NEEDS_REVISION,
    val revisionCount: Int = 0,
    val retryAttempts: List<MistakeRetryAttempt> = emptyList(),
    val personalRevisionNotes: String = "",
    val lastRevisedAtEpochMs: Long? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val synced: Boolean = false
) {
    val scorePercent: Int
        get() = if (maxMarks <= 0.0) 0 else ((awardedMarks / maxMarks) * 100.0).toInt().coerceIn(0, 100)
}

data class TopicWeaknessSummary(
    val subjectName: String,
    val topicTitle: String,
    val questionsEvaluated: Int,
    val averagePercent: Int,
    val missedPointsCount: Int,
    val factualErrorsCount: Int,
    val contradictionsCount: Int,
    val recommendedAction: String
)

data class PostTestScoreTrendPoint(
    val submissionId: String,
    val title: String,
    val subjectName: String,
    val dateLabel: String,
    val scheduledDateEpochDay: Long,
    val scorePercent: Int,
    val awardedMarks: Double,
    val maxMarks: Int,
    val assessmentKind: AssessmentKind
)

data class SubjectPublishedAverage(
    val subjectName: String,
    val publishedTestsCount: Int,
    val averagePercent: Int,
    val latestPercent: Int,
    val trendDeltaPercent: Int? = null
)

data class PostTestPerformanceAnalysis(
    val publishedCount: Int = 0,
    val overallAveragePercent: Int? = null,
    val dailyTestAveragePercent: Int? = null,
    val formalExamAveragePercent: Int? = null,
    val improvementDeltaPercent: Int? = null,
    val scoreTrend: List<PostTestScoreTrendPoint> = emptyList(),
    val subjectAverages: List<SubjectPublishedAverage> = emptyList(),
    val topicWeaknesses: List<TopicWeaknessSummary> = emptyList(),
    val totalMissingConcepts: Int = 0,
    val totalFactualErrors: Int = 0,
    val totalContradictions: Int = 0,
    val activeMistakesCount: Int = 0,
    val masteredMistakesCount: Int = 0,
    val improvementReportSummary: String = "",
    val recommendedActions: List<String> = emptyList()
)

data class PostTestReviewBundle(
    val submission: AssessmentSubmission,
    val questions: List<AssessmentQuestion>,
    val passingMarks: Int,
    val mistakeEntries: List<MistakeNotebookEntry> = emptyList(),
    val evaluationVersions: List<EvaluationVersionRecord> = emptyList(),
    val isReadOnlyParentMode: Boolean = false
)
