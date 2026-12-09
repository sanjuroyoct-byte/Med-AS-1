package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object OnboardingRoute

@Serializable
data object HomeRoute

@Serializable
data object LearnWorkspaceRoute

@Serializable
data object ExamsWorkspaceRoute

@Serializable
data object ProgressWorkspaceRoute

@Serializable
data object SyllabusRoute

@Serializable
data object CoverageRoute

@Serializable
data class SubjectDetailRoute(val subjectId: String)

@Serializable
data class ChapterDetailRoute(val chapterId: String)

@Serializable
data class QuestionBankRoute(
    val subjectId: String? = null,
    val initialHighYieldOnly: Boolean = false,
    val initialSourceTab: String = "TM_ORIGINAL"
)

@Serializable
data class QuestionDetailRoute(val questionId: String)

@Serializable
data class SmartExamNoteRoute(
    val questionId: String,
    val initialMarks: Int = 5
)

@Serializable
data class StudyHubRoute(
    val initialTab: String = "PLANNER"
)

@Serializable
data object SettingsRoute

@Serializable
data class CollegeExamPrepRoute(
    val initialCollegeId: String? = null
)

@Serializable
data class MyWrittenAnswersRoute(
    val questionId: String? = null,
    val examId: String? = null,
    val collegeId: String? = null
)

@Serializable
data class WrittenAnswerResultRoute(
    val collegeId: String,
    val submissionId: String
)

@Serializable
data object MedSignAdminRoute

@Serializable
data object AnalyticsRoute

@Serializable
data object NeetPgRoute

@Serializable
data object ClinicalCasesRoute

@Serializable
data object MedicalSpottersRoute

@Serializable
data object PharmacologyRoute

@Serializable
data object OfflineDownloadsRoute

@Serializable
data object DailyScheduleRoute

@Serializable
data class DailyTheoryTestRoute(
    val epochDay: Long
)

@Serializable
data object FormalExamCentreRoute

@Serializable
data object AcademicAdminDashboardRoute

@Serializable
data class AdminEvaluationReviewRoute(
    val submissionId: String
)

@Serializable
data object ParentPortalRoute

@Serializable
data object AdminParentManagementRoute

@Serializable
data object StudentGuardianSharingRoute

@Serializable
data object AdminNotesStudioRoute

@Serializable
data class StudentTopicStudyRoute(
    val scheduleTopicId: String? = null,
    val topicTitle: String? = null
)

@Serializable
data class PostTestReviewRoute(
    val initialSubmissionId: String? = null,
    val studentUid: String? = null,
    val isParentReadOnly: Boolean = false,
    val parentUid: String? = null
)

@Serializable
data class VisualLearningStudioRoute(
    val initialSubjectId: String? = null,
    val initialPackageId: String? = null
)

@Serializable
data object AdminVisualStudioRoute

@Serializable
data object QuestionChecklistRoute



