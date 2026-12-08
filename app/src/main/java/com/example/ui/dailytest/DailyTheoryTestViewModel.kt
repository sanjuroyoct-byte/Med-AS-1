package com.example.ui.dailytest

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicDateUtils
import com.example.data.academic.AcademicManagementRepository
import com.example.data.college.CollegeExamRepository
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AssessmentKind
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.DailyTheoryTest
import com.example.domain.model.DayScheduleSummary
import com.example.domain.model.TheoryQuestionType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DailyTheoryTestUiState(
    val epochDay: Long = AcademicDateUtils.todayEpochDay(),
    val daySummary: DayScheduleSummary = DayScheduleSummary(
        epochDay = AcademicDateUtils.todayEpochDay(),
        topics = emptyList(),
        totalCount = 0,
        completedCount = 0,
        inProgressCount = 0,
        overdueCount = 0,
        pendingCount = 0,
        mandatoryTotalCount = 0,
        mandatoryCompletedCount = 0,
        progressPercent = 0,
        isDailyTestUnlocked = false
    ),
    val dailyTest: DailyTheoryTest? = null,
    val currentSubmission: AssessmentSubmission? = null,
    val pastDailySubmissions: List<AssessmentSubmission> = emptyList(),
    val adminAccess: AdminAccessState = AdminAccessState(),
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class DailyTheoryTestViewModel(
    private val epochDay: Long,
    private val repo: AcademicManagementRepository,
    private val collegeRepo: CollegeExamRepository
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val busyLabel = MutableStateFlow("")
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val currentUid: String
        get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: repo.currentUidOrLocal()

    private val adminAccessFlow = collegeRepo.observeAdminAccess(
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
    )

    private data class BusyBundle(
        val busy: Boolean,
        val label: String,
        val status: String?,
        val error: String?
    )

    private val busyFlow = combine(isBusy, busyLabel, statusMessage, errorMessage) { b, l, s, e ->
        BusyBundle(b, l, s, e)
    }

    val uiState: StateFlow<DailyTheoryTestUiState> = combine(
        repo.observeDaySummary(epochDay),
        repo.observeDailyTestForDay(epochDay),
        repo.observeSubmissionsForStudent(currentUid),
        adminAccessFlow,
        busyFlow
    ) { summary, dailyTest, studentSubs, adminAccess, feedback ->
        val dailySubs = studentSubs.filter { it.assessmentKind == AssessmentKind.DAILY_THEORY_TEST }
        val activeForDay = dailySubs.firstOrNull { it.scheduledDateEpochDay == epochDay }
        val pastSubs = dailySubs.filter { it.scheduledDateEpochDay != epochDay || it.isPublishedToStudent }

        DailyTheoryTestUiState(
            epochDay = epochDay,
            daySummary = summary,
            dailyTest = dailyTest,
            currentSubmission = activeForDay,
            pastDailySubmissions = pastSubs,
            adminAccess = adminAccess,
            isBusy = feedback.busy,
            busyLabel = feedback.label,
            statusMessage = feedback.status,
            errorMessage = feedback.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DailyTheoryTestUiState(epochDay = epochDay)
    )

    init {
        viewModelScope.launch {
            repo.syncAllWithCloud(uiState.value.adminAccess.isAdmin)
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun startOrResumeTest() {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Preparing Daily Theory Assessment..."
            clearMessages()
            val res = repo.startOrResumeDailyTest(
                epochDay = epochDay,
                studentUid = currentUid,
                studentName = repo.currentDisplayNameOrDefault(),
                isAdmin = uiState.value.adminAccess.isAdmin
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess {
                statusMessage.value = "Daily Theory Assessment started. Answers auto-save as you write."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Cannot start Daily Theory Test."
            }
        }
    }

    fun generateDailyTestAsAdmin(
        totalMarks: Int,
        passingMarks: Int,
        durationMinutes: Int,
        questionCount: Int,
        types: List<TheoryQuestionType>,
        instructions: String
    ) {
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Generating MBBS theory paper strictly from today's topics..."
            clearMessages()
            val res = repo.generateAndSaveDailyTest(
                epochDay = epochDay,
                totalMarks = totalMarks,
                passingMarks = passingMarks,
                durationMinutes = durationMinutes,
                questionCount = questionCount,
                allowedTypes = types,
                instructions = instructions,
                adminUid = currentUid,
                isAdmin = uiState.value.adminAccess.isAdmin
            )
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess {
                statusMessage.value = "Daily Theory Test generated (${it.questionCount} questions, ${it.totalMarks} marks)."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to generate Daily Theory Test."
            }
        }
    }

    fun autoSaveAnswer(questionId: String, typedAnswer: String) {
        val subId = uiState.value.currentSubmission?.id ?: return
        viewModelScope.launch {
            repo.saveDraftAnswer(subId, questionId, typedAnswer)
        }
    }

    fun attachAnswerSheet(questionId: String?, uri: Uri, displayName: String, mimeType: String) {
        val subId = uiState.value.currentSubmission?.id ?: return
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Saving answer sheet..."
            val res = repo.attachAnswerSheetPage(subId, questionId, uri, displayName, mimeType)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess {
                statusMessage.value = "Attached $displayName"
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Could not attach file."
            }
        }
    }

    fun removeAnswerSheet(questionId: String?, pageOrder: Int) {
        val subId = uiState.value.currentSubmission?.id ?: return
        viewModelScope.launch {
            repo.removeAnswerSheetPage(subId, questionId, pageOrder)
        }
    }

    fun submitTest() {
        val subId = uiState.value.currentSubmission?.id ?: return
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Locking submission & running Strict AI MBBS Theory Evaluation..."
            clearMessages()
            val res = repo.submitAssessmentAndEvaluate(subId)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { sub ->
                val cloudRes = repo.syncSubmissionToAdminNow(sub.id)
                cloudRes.onSuccess {
                    statusMessage.value = "Submitted! Receipt: ${sub.receiptCode}. Sent to Administrator Portal for AI evaluation & review."
                }.onFailure { syncErr ->
                    errorMessage.value = "Saved locally (${sub.receiptCode}), but cloud delivery needs retry: ${syncErr.localizedMessage ?: "check network"}"
                }
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Submission failed."
            }
        }
    }

    fun syncSubmissionToAdminNow() {
        val subId = uiState.value.currentSubmission?.id ?: return
        viewModelScope.launch {
            isBusy.value = true
            busyLabel.value = "Syncing submission to Administrator Portal..."
            clearMessages()
            val res = repo.syncSubmissionToAdminNow(subId)
            isBusy.value = false
            busyLabel.value = ""
            res.onSuccess { msg ->
                statusMessage.value = msg
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Could not sync submission to Admin Portal."
            }
        }
    }

    class Factory(
        private val epochDay: Long,
        private val repo: AcademicManagementRepository,
        private val collegeRepo: CollegeExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DailyTheoryTestViewModel(epochDay, repo, collegeRepo) as T
        }
    }
}
