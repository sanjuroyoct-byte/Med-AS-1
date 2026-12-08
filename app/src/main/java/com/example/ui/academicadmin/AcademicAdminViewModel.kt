package com.example.ui.academicadmin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicDateUtils
import com.example.data.academic.AcademicManagementRepository
import com.example.data.academic.PostTestReviewRepository
import com.example.data.ai.StrictTheoryAiEvaluator
import com.example.data.college.CollegeExamRepository
import com.example.data.parent.ParentMonitoringRepository
import com.example.domain.model.AcademicAuditLogItem
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AdminQuestionMarkOverride
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.EvaluationVersionRecord
import com.example.domain.model.FormalExamDisplayStatus
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.FormalExamination
import com.example.domain.model.ParentLinkRequestStatus
import com.example.domain.model.ParentStudentLinkStatus
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.StudentProfile
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TheoryQuestionType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class SubjectPerformanceRow(
    val subjectName: String,
    val publishedCount: Int,
    val averagePercent: Int
)

data class AcademicAdminUiState(
    val adminAccess: AdminAccessState = AdminAccessState(),
    val allTopics: List<DailyScheduleTopic> = emptyList(),
    val allFormalExams: List<FormalExamination> = emptyList(),
    val allSubmissions: List<AssessmentSubmission> = emptyList(),
    val auditLogs: List<AcademicAuditLogItem> = emptyList(),
    val todayCompletionPercent: Int = 0,
    val completedTopicsCount: Int = 0,
    val pendingTopicsCount: Int = 0,
    val overdueTopicsCount: Int = 0,
    val dailyTestAttemptsCount: Int = 0,
    val formalExamAttemptsCount: Int = 0,
    val pendingEvaluationCount: Int = 0,
    val provisionalAwaitingApprovalCount: Int = 0,
    val publishedResultsCount: Int = 0,
    val missedFormalExamsCount: Int = 0,
    val subjectPerformance: List<SubjectPerformanceRow> = emptyList(),
    val weakTopics: List<String> = emptyList(),
    val registeredStudents: List<StudentProfile> = emptyList(),
    val pendingParentLinkRequestsCount: Int = 0,
    val activeGuardianLinksCount: Int = 0,
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class AcademicAdminViewModel(
    private val repo: AcademicManagementRepository,
    private val collegeRepo: CollegeExamRepository,
    private val aiEvaluator: StrictTheoryAiEvaluator,
    private val postTestRepo: PostTestReviewRepository? = null,
    private val parentRepo: ParentMonitoringRepository? = null
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val busyLabel = MutableStateFlow("")
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val currentUid: String
        get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: repo.currentUidOrLocal()

    private val currentAdminName: String
        get() = runCatching { Firebase.auth.currentUser?.displayName ?: Firebase.auth.currentUser?.email }.getOrNull()
            ?: "Administrator"

    private val adminAccessFlow = collegeRepo.observeAdminAccess(
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
    )

    private data class CoreData(
        val access: AdminAccessState,
        val topics: List<DailyScheduleTopic>,
        val exams: List<FormalExamination>,
        val submissions: List<AssessmentSubmission>,
        val logs: List<AcademicAuditLogItem>
    )

    private val coreFlow = combine(
        adminAccessFlow,
        repo.observeAllScheduleTopics(),
        repo.observeAllFormalExams(),
        repo.observeAllSubmissions(),
        repo.observeRecentAuditLogs(150)
    ) { access, topics, exams, subs, logs ->
        CoreData(access, topics, exams, subs, logs)
    }

    private data class Feedback(
        val busy: Boolean,
        val label: String,
        val status: String?,
        val error: String?
    )

    private data class RosterSummary(
        val students: List<StudentProfile>,
        val pendingRequestsCount: Int,
        val activeLinksCount: Int
    )

    private val rosterFlow = combine(
        parentRepo?.observeActiveStudents() ?: flowOf(emptyList()),
        parentRepo?.observeAllLinkRequests() ?: flowOf(emptyList()),
        parentRepo?.observeAllLinks() ?: flowOf(emptyList())
    ) { students, requests, links ->
        RosterSummary(
            students = students,
            pendingRequestsCount = requests.count { it.status == ParentLinkRequestStatus.PENDING },
            activeLinksCount = links.count { it.status == ParentStudentLinkStatus.ACTIVE }
        )
    }

    private val feedbackFlow = combine(isBusy, busyLabel, statusMessage, errorMessage) { b, l, s, e ->
        Feedback(b, l, s, e)
    }

    val uiState: StateFlow<AcademicAdminUiState> = combine(coreFlow, feedbackFlow, rosterFlow) { core, fb, roster ->
        val today = AcademicDateUtils.todayEpochDay()
        val now = System.currentTimeMillis()
        val todayTopics = core.topics.filter { it.scheduledDateEpochDay == today }
        val todayDone = todayTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val todayPct = if (todayTopics.isEmpty()) 0 else ((todayDone * 100.0) / todayTopics.size).roundToInt()

        val completedTotal = core.topics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val overdueTotal = core.topics.count { it.effectiveStatus(today) == ScheduleTopicStatus.OVERDUE }
        val pendingTotal = core.topics.count {
            val eff = it.effectiveStatus(today)
            eff == ScheduleTopicStatus.NOT_STARTED || eff == ScheduleTopicStatus.IN_PROGRESS
        }

        val dailyAttempts = core.submissions.count { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST }
        val formalAttempts = core.submissions.count { it.assessmentKind == AssessmentKind.FORMAL_EXAM }
        val pendingAi = core.submissions.count {
            it.status == SubmissionWorkflowStatus.SUBMITTED ||
                it.status == SubmissionWorkflowStatus.UNDER_EVALUATION ||
                it.status == SubmissionWorkflowStatus.REJECTED_FOR_REVALUATION
        }
        val provisionalAwaiting = core.submissions.count {
            it.status == SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL || it.status == SubmissionWorkflowStatus.EVALUATED_APPROVED
        }
        val publishedSubs = core.submissions.filter { it.isPublishedToStudent }

        val missedFormal = core.exams.count { exam ->
            exam.lifecycle in listOf(FormalExamLifecycle.SCHEDULED, FormalExamLifecycle.PUBLISHED) &&
                now > exam.windowEndEpochMs &&
                core.submissions.none { it.assessmentId == exam.id && it.status != SubmissionWorkflowStatus.IN_PROGRESS }
        }

        val subjectPerf = publishedSubs
            .groupBy { it.subjectName.ifBlank { "General" } }
            .map { (subj, list) ->
                val avgPct = list.map { sub ->
                    val marks = sub.finalApprovedMarks ?: 0.0
                    ((marks / sub.maxMarks.coerceAtLeast(1).toDouble()) * 100.0).coerceIn(0.0, 100.0)
                }.average().roundToInt()
                SubjectPerformanceRow(subj, list.size, avgPct)
            }.sortedBy { it.averagePercent }

        // Weak topics derived from missing points & low-scoring questions across evaluated submissions
        val weakTopicCounts = mutableMapOf<String, Int>()
        core.submissions.forEach { sub ->
            sub.aiEvaluation?.questionEvaluations?.forEach { qe ->
                val ratio = if (qe.maxMarks > 0) qe.aiMarksAwarded / qe.maxMarks else 1.0
                if (ratio < 0.6 || qe.missingPoints.isNotEmpty()) {
                    val key = "${sub.subjectName}: ${qe.questionText.take(65)}"
                    weakTopicCounts[key] = (weakTopicCounts[key] ?: 0) + 1
                }
            }
        }
        val weakTopics = weakTopicCounts.entries.sortedByDescending { it.value }.take(8).map { it.key }

        AcademicAdminUiState(
            adminAccess = core.access,
            allTopics = core.topics,
            allFormalExams = core.exams,
            allSubmissions = core.submissions,
            auditLogs = core.logs,
            todayCompletionPercent = todayPct,
            completedTopicsCount = completedTotal,
            pendingTopicsCount = pendingTotal,
            overdueTopicsCount = overdueTotal,
            dailyTestAttemptsCount = dailyAttempts,
            formalExamAttemptsCount = formalAttempts,
            pendingEvaluationCount = pendingAi,
            provisionalAwaitingApprovalCount = provisionalAwaiting,
            publishedResultsCount = publishedSubs.size,
            missedFormalExamsCount = missedFormal,
            subjectPerformance = subjectPerf,
            weakTopics = weakTopics,
            registeredStudents = roster.students,
            pendingParentLinkRequestsCount = roster.pendingRequestsCount,
            activeGuardianLinksCount = roster.activeLinksCount,
            isBusy = fb.busy,
            busyLabel = fb.label,
            statusMessage = fb.status,
            errorMessage = fb.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AcademicAdminUiState()
    )

    init {
        viewModelScope.launch {
            repo.syncAllWithCloud(true)
            parentRepo?.syncParentDataFromCloud(actorUid = currentUid, isAdmin = true)
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun syncNow() {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Syncing academic & student roster records..."
            val isAdmin = uiState.value.adminAccess.isAdmin
            val res = repo.syncAllWithCloud(isAdmin)
            parentRepo?.syncParentDataFromCloud(actorUid = currentUid, isAdmin = isAdmin)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { statusMessage.value = "Synchronized $it academic record(s) & student roster." }
                .onFailure { errorMessage.value = it.localizedMessage ?: "Offline sync pending." }
        }
    }

    fun saveFormalExamWithAiOrManual(
        existingId: String?,
        title: String,
        subjectName: String,
        topicFocus: String,
        dayOffsetFromToday: Long,
        startHour: Int,
        endHour: Int,
        durationMinutes: Int,
        maxMarks: Int,
        passingMarks: Int,
        questionCount: Int,
        allowedTypes: List<TheoryQuestionType>,
        instructions: String,
        manualQuestions: List<AssessmentQuestion>,
        generateWithAi: Boolean,
        publishImmediately: Boolean
    ) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = if (generateWithAi) "Generating official MBBS examination paper & rubrics..." else "Saving formal examination..."
            clearMessages()
            val examDay = AcademicDateUtils.todayEpochDay() + dayOffsetFromToday
            val windowStart = AcademicDateUtils.epochDayAndTimeToMs(examDay, startHour, 0)
            val windowEnd = AcademicDateUtils.epochDayAndTimeToMs(examDay, endHour.coerceAtLeast(startHour + 1), 0)

            val questions = if (generateWithAi) {
                aiEvaluator.generateFormalExamQuestions(
                    subjectName = subjectName,
                    topicFocus = topicFocus,
                    questionCount = questionCount,
                    totalMarks = maxMarks,
                    allowedTypes = allowedTypes
                )
            } else {
                manualQuestions
            }

            val lifecycle = if (publishImmediately) FormalExamLifecycle.PUBLISHED else FormalExamLifecycle.DRAFT
            val subjectId = subjectName.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "mbbs" }
            val exam = FormalExamination(
                id = existingId.orEmpty(),
                title = title.trim(),
                subjectId = subjectId,
                subjectName = subjectName.trim(),
                examDateEpochDay = examDay,
                windowStartEpochMs = windowStart,
                windowEndEpochMs = windowEnd,
                durationMinutes = durationMinutes,
                maxMarks = questions.sumOf { it.maxMarks }.takeIf { it > 0 } ?: maxMarks,
                passingMarks = passingMarks,
                instructions = instructions,
                questions = questions,
                lifecycle = lifecycle,
                statusReason = if (publishImmediately) "Scheduled and published by Administrator" else "Saved as draft",
                createdByAdminUid = currentUid
            )
            val res = repo.saveFormalExam(
                exam = exam,
                actorUid = currentUid,
                isAdmin = uiState.value.adminAccess.isAdmin,
                reason = exam.statusReason
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { saved ->
                statusMessage.value = "Formal Examination \"${saved.title}\" saved (${saved.lifecycle.label}, ${saved.questions.size} Qs)."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to save formal examination."
            }
        }
    }

    fun updateFormalExamLifecycle(examId: String, lifecycle: FormalExamLifecycle, reason: String) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Updating examination status..."
            val res = repo.updateFormalExamLifecycle(examId, lifecycle, reason, currentUid, uiState.value.adminAccess.isAdmin)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { statusMessage.value = "Examination marked ${it.lifecycle.label}." }
                .onFailure { errorMessage.value = it.localizedMessage ?: "Failed to update examination." }
        }
    }

    fun authorizeRetake(examId: String, studentUid: String, reason: String) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Authorizing student retake..."
            val res = repo.authorizeFormalExamRetake(examId, studentUid, reason, currentUid, uiState.value.adminAccess.isAdmin)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { statusMessage.value = "Retake authorized for student ($studentUid)." }
                .onFailure { errorMessage.value = it.localizedMessage ?: "Failed to authorize retake." }
        }
    }

    fun deleteFormalExam(examId: String, reason: String) {
        viewModelScope.launch {
            val res = repo.deleteFormalExam(examId, currentUid, uiState.value.adminAccess.isAdmin, reason)
            res.onSuccess { statusMessage.value = "Formal Examination deleted." }
                .onFailure { errorMessage.value = it.localizedMessage ?: "Failed to delete examination." }
        }
    }

    fun rerunAiEvaluation(submissionId: String) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Running Strict AI MBBS Theory Evaluation..."
            val res = repo.rerunAiEvaluation(submissionId, currentUid, uiState.value.adminAccess.isAdmin)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { sub ->
                if (sub.aiEvaluation?.pendingOnlineAi == true) {
                    val detail = sub.aiEvaluation.overallSummary.takeIf { it.isNotBlank() }
                        ?: "AI evaluation could not complete — manual evaluation available."
                    errorMessage.value = detail
                } else {
                    statusMessage.value =
                        "Provisional AI marks updated: ${sub.aiProvisionalMarks ?: 0.0} / ${sub.maxMarks}."
                }
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "AI re-evaluation failed."
            }
        }
    }

    fun saveAdminReview(
        submissionId: String,
        overrides: List<AdminQuestionMarkOverride>,
        overallRemarks: String,
        publishToStudent: Boolean,
        modificationReason: String
    ) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = if (publishToStudent) "Publishing official marks..." else "Saving administrator approval..."
            val res = repo.saveAdminEvaluationReview(
                submissionId = submissionId,
                overrides = overrides,
                overallRemarks = overallRemarks,
                publishToStudent = publishToStudent,
                actorUid = currentUid,
                actorName = currentAdminName,
                isAdmin = uiState.value.adminAccess.isAdmin,
                modificationReason = modificationReason
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { sub ->
                statusMessage.value = if (publishToStudent) {
                    "Official result published (${sub.finalApprovedMarks} / ${sub.maxMarks})."
                } else {
                    "Evaluation saved as Approved (${sub.finalApprovedMarks} / ${sub.maxMarks})."
                }
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to save evaluation review."
            }
        }
    }

    fun rejectAiEvaluation(submissionId: String, rejectionReason: String) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Rejecting provisional AI evaluation..."
            val res = repo.rejectAiEvaluation(
                submissionId = submissionId,
                rejectionReason = rejectionReason,
                actorUid = currentUid,
                actorName = currentAdminName,
                isAdmin = uiState.value.adminAccess.isAdmin
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess {
                statusMessage.value = "Provisional AI evaluation rejected and logged. You may re-run AI or enter manual marks."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to reject AI evaluation."
            }
        }
    }

    fun withdrawPublishedResult(submissionId: String, withdrawalReason: String) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Withdrawing published result..."
            val res = repo.withdrawPublishedResult(
                submissionId = submissionId,
                withdrawReason = withdrawalReason,
                actorUid = currentUid,
                actorName = currentAdminName,
                isAdmin = uiState.value.adminAccess.isAdmin
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess {
                statusMessage.value = "Result publication withdrawn from student & parent views and recorded in audit trail."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to withdraw publication."
            }
        }
    }

    fun observeEvaluationVersions(submissionId: String): Flow<List<EvaluationVersionRecord>> {
        val ptr = postTestRepo ?: return flowOf(emptyList())
        return ptr.observeEvaluationVersionsForAdmin(submissionId, uiState.value.adminAccess.isAdmin)
    }

    suspend fun loadQuestionsForSubmission(submission: AssessmentSubmission): List<AssessmentQuestion> =
        repo.getQuestionsForSubmission(submission)

    fun observeSubmissionById(submissionId: String) = repo.observeSubmissionById(submissionId)

    class Factory(
        private val repo: AcademicManagementRepository,
        private val collegeRepo: CollegeExamRepository,
        private val aiEvaluator: StrictTheoryAiEvaluator,
        private val postTestRepo: PostTestReviewRepository? = null,
        private val parentRepo: ParentMonitoringRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AcademicAdminViewModel(repo, collegeRepo, aiEvaluator, postTestRepo, parentRepo) as T
        }
    }
}
