package com.example.ui.formalexam

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicManagementRepository
import com.example.data.college.CollegeExamRepository
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.FormalExamDisplayStatus
import com.example.domain.model.FormalExamLifecycle
import com.example.domain.model.FormalExamination
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FormalExamEntryItem(
    val exam: FormalExamination,
    val latestSubmission: AssessmentSubmission?,
    val displayStatus: FormalExamDisplayStatus,
    val retakeAuthorized: Boolean
)

data class FormalExamCentreUiState(
    val exams: List<FormalExamEntryItem> = emptyList(),
    val selectedExamId: String? = null,
    val activeExam: FormalExamination? = null,
    val activeSubmission: AssessmentSubmission? = null,
    val allFormalSubmissions: List<AssessmentSubmission> = emptyList(),
    val adminAccess: AdminAccessState = AdminAccessState(),
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class FormalExamCentreViewModel(
    private val repo: AcademicManagementRepository,
    private val collegeRepo: CollegeExamRepository
) : ViewModel() {

    private val selectedExamId = MutableStateFlow<String?>(null)
    private val isBusy = MutableStateFlow(false)
    private val busyLabel = MutableStateFlow("")
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val currentUid: String
        get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: repo.currentUidOrLocal()

    private val adminAccessFlow = collegeRepo.observeAdminAccess(
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
    )

    private data class FeedbackBundle(
        val busy: Boolean,
        val label: String,
        val status: String?,
        val error: String?
    )

    private val feedbackFlow = combine(isBusy, busyLabel, statusMessage, errorMessage) { b, l, s, e ->
        FeedbackBundle(b, l, s, e)
    }

    val uiState: StateFlow<FormalExamCentreUiState> = combine(
        repo.observeAllFormalExams(),
        repo.observeSubmissionsForStudent(currentUid),
        selectedExamId,
        adminAccessFlow,
        feedbackFlow
    ) { allExams, studentSubs, pickedExamId, adminAccess, feedback ->
        val formalSubs = studentSubs.filter { it.assessmentKind == AssessmentKind.FORMAL_EXAM }
        val visibleExams = allExams.filter {
            it.lifecycle != FormalExamLifecycle.DRAFT
        }
        val now = System.currentTimeMillis()
        val entries = visibleExams.map { exam ->
            val latest = formalSubs
                .filter { it.assessmentId == exam.id }
                .maxByOrNull { it.attemptNumber }
            FormalExamEntryItem(
                exam = exam,
                latestSubmission = latest,
                displayStatus = exam.resolveStudentStatus(latest, currentUid, now),
                retakeAuthorized = currentUid in exam.allowRetakeForUids
            )
        }

        val activeExam = entries.firstOrNull { it.exam.id == pickedExamId }?.exam
        val activeSub = activeExam?.let { exam ->
            formalSubs.filter { it.assessmentId == exam.id }.maxByOrNull { it.attemptNumber }
        }

        FormalExamCentreUiState(
            exams = entries,
            selectedExamId = pickedExamId,
            activeExam = activeExam,
            activeSubmission = activeSub,
            allFormalSubmissions = formalSubs,
            adminAccess = adminAccess,
            isBusy = feedback.busy,
            busyLabel = feedback.label,
            statusMessage = feedback.status,
            errorMessage = feedback.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FormalExamCentreUiState()
    )

    init {
        viewModelScope.launch {
            repo.syncAllWithCloud(uiState.value.adminAccess.isAdmin)
        }
    }

    fun selectExam(examId: String?) {
        selectedExamId.value = examId
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun syncNow() {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Synchronizing examination timetable..."
            val res = repo.syncAllWithCloud(uiState.value.adminAccess.isAdmin)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { statusMessage.value = "Examination Centre synchronized." }
                .onFailure { errorMessage.value = it.localizedMessage ?: "Offline mode active." }
        }
    }

    fun startOrResumeExam(examId: String) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Verifying examination window & initializing answer sheet..."
            clearMessages()
            val res = repo.startOrResumeFormalExam(
                examId = examId,
                studentUid = currentUid,
                studentName = repo.currentDisplayNameOrDefault()
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess {
                selectedExamId.value = examId
                statusMessage.value = "Formal Examination started. Answers auto-save automatically."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Unable to start examination."
            }
        }
    }

    fun autoSaveAnswer(questionId: String, typedAnswer: String) {
        val subId = uiState.value.activeSubmission?.id ?: return
        viewModelScope.launch {
            repo.saveDraftAnswer(subId, questionId, typedAnswer)
        }
    }

    fun attachAnswerSheet(questionId: String?, uri: Uri, displayName: String, mimeType: String) {
        val subId = uiState.value.activeSubmission?.id ?: return
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Uploading answer sheet..."
            val res = repo.attachAnswerSheetPage(subId, questionId, uri, displayName, mimeType)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { statusMessage.value = "Attached $displayName" }
                .onFailure { errorMessage.value = it.localizedMessage ?: "Failed to attach sheet." }
        }
    }

    fun removeAnswerSheet(questionId: String?, pageOrder: Int) {
        val subId = uiState.value.activeSubmission?.id ?: return
        viewModelScope.launch {
            repo.removeAnswerSheetPage(subId, questionId, pageOrder)
        }
    }

    fun submitFormalExam() {
        val subId = uiState.value.activeSubmission?.id ?: return
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Locking examination script & running Strict AI Evaluation..."
            clearMessages()
            val res = repo.submitAssessmentAndEvaluate(subId)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { sub ->
                statusMessage.value = "Formal Examination submitted. Official Receipt: ${sub.receiptCode}"
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to submit examination."
            }
        }
    }

    class Factory(
        private val repo: AcademicManagementRepository,
        private val collegeRepo: CollegeExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return FormalExamCentreViewModel(repo, collegeRepo) as T
        }
    }
}
