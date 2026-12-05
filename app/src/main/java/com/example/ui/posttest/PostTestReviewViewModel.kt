package com.example.ui.posttest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.PostTestReviewRepository
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.MedAsUserRole
import com.example.domain.model.MistakeMasteryStatus
import com.example.domain.model.MistakeNotebookEntry
import com.example.domain.model.PostTestPerformanceAnalysis
import com.example.domain.model.PostTestReviewBundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PostTestReviewTab(val label: String) {
    TEST_RESULTS("Test Results"),
    ANSWER_PAPER("Answer Paper"),
    QUESTION_REVIEW("Question Review"),
    MISTAKE_NOTEBOOK("Mistake Notebook"),
    PERFORMANCE_ANALYSIS("Performance")
}

data class PostTestReviewUiState(
    val isParentReadOnly: Boolean = false,
    val studentUid: String = "",
    val parentUid: String? = null,
    val selectedTab: PostTestReviewTab = PostTestReviewTab.TEST_RESULTS,
    val publishedSubmissions: List<AssessmentSubmission> = emptyList(),
    val selectedSubmissionId: String? = null,
    val activeBundle: PostTestReviewBundle? = null,
    val mistakeNotebook: List<MistakeNotebookEntry> = emptyList(),
    val mistakeStatusFilter: MistakeMasteryStatus? = null,
    val mistakeSubjectFilter: String = "ALL",
    val performanceAnalysis: PostTestPerformanceAnalysis = PostTestPerformanceAnalysis(),
    val isLoadingBundle: Boolean = false,
    val isSubmittingAction: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

class PostTestReviewViewModel(
    private val repository: PostTestReviewRepository,
    private val studentUid: String,
    private val isParentReadOnly: Boolean,
    private val parentUid: String?,
    private val initialSubmissionId: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PostTestReviewUiState(
            isParentReadOnly = isParentReadOnly,
            studentUid = studentUid,
            parentUid = parentUid,
            selectedSubmissionId = initialSubmissionId
        )
    )
    val uiState: StateFlow<PostTestReviewUiState> = _uiState.asStateFlow()

    init {
        observePublishedData()
    }

    private fun observePublishedData() {
        val submissionsFlow = if (isParentReadOnly && !parentUid.isNullOrBlank()) {
            repository.observePublishedSubmissionsForParent(parentUid, studentUid)
        } else {
            repository.observePublishedSubmissionsForStudent(studentUid)
        }

        val mistakesFlow = if (isParentReadOnly && !parentUid.isNullOrBlank()) {
            repository.observeMistakeNotebookForParent(parentUid, studentUid)
        } else {
            repository.observeMistakeNotebookForStudent(studentUid)
        }

        viewModelScope.launch {
            combine(submissionsFlow, mistakesFlow) { subs, mistakes -> subs to mistakes }
                .collect { (subs, mistakes) ->
                    val analysis = repository.computePerformanceAnalysis(subs, mistakes)
                    val currentSelected = _uiState.value.selectedSubmissionId
                    val nextSelected = when {
                        currentSelected != null && subs.any { it.id == currentSelected } -> currentSelected
                        initialSubmissionId != null && subs.any { it.id == initialSubmissionId } -> initialSubmissionId
                        else -> subs.firstOrNull()?.id
                    }

                    val selectionChanged = nextSelected != _uiState.value.activeBundle?.submission?.id
                    _uiState.update {
                        it.copy(
                            publishedSubmissions = subs,
                            mistakeNotebook = mistakes,
                            performanceAnalysis = analysis,
                            selectedSubmissionId = nextSelected,
                            activeBundle = if (nextSelected == null) null else it.activeBundle
                        )
                    }

                    if (nextSelected != null && (selectionChanged || _uiState.value.activeBundle == null)) {
                        loadBundle(nextSelected)
                    }
                }
        }
    }

    fun selectTab(tab: PostTestReviewTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectSubmission(submissionId: String) {
        _uiState.update { it.copy(selectedSubmissionId = submissionId, errorMessage = null) }
        loadBundle(submissionId)
    }

    fun setMistakeStatusFilter(status: MistakeMasteryStatus?) {
        _uiState.update { it.copy(mistakeStatusFilter = status) }
    }

    fun setMistakeSubjectFilter(subject: String) {
        _uiState.update { it.copy(mistakeSubjectFilter = subject) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(feedbackMessage = null, errorMessage = null) }
    }

    private fun loadBundle(submissionId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingBundle = true, errorMessage = null) }
            val result = if (isParentReadOnly && !parentUid.isNullOrBlank()) {
                repository.loadPublishedReviewBundleForParent(parentUid, studentUid, submissionId)
            } else {
                repository.loadPublishedReviewBundleForStudent(studentUid, submissionId)
            }
            result.onSuccess { bundle ->
                _uiState.update {
                    it.copy(
                        isLoadingBundle = false,
                        activeBundle = bundle,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingBundle = false,
                        activeBundle = null,
                        errorMessage = err.message ?: "Unable to load published evaluation."
                    )
                }
            }
        }
    }

    fun submitMistakeRetry(
        entryId: String,
        retryAnswerText: String,
        coveredMissingPoints: List<String>,
        reflectionNote: String,
        markMastered: Boolean
    ) {
        if (isParentReadOnly) {
            _uiState.update {
                it.copy(errorMessage = "Parent/Guardian accounts are strictly read-only and cannot submit retries.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true, errorMessage = null, feedbackMessage = null) }
            val result = repository.submitMistakeRetryAttempt(
                actorUid = studentUid,
                actorRole = MedAsUserRole.STUDENT,
                entryId = entryId,
                retryAnswerText = retryAnswerText,
                coveredMissingPoints = coveredMissingPoints,
                reflectionNote = reflectionNote,
                markMastered = markMastered
            )
            result.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        feedbackMessage = "Retry attempt #${updated.retryAttempts.size} saved (${updated.masteryStatus.label}). Your original exam submission remains preserved unchanged."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        errorMessage = err.message ?: "Could not save retry attempt."
                    )
                }
            }
        }
    }

    fun updateMistakeRevision(
        entryId: String,
        masteryStatus: MistakeMasteryStatus,
        personalNotes: String,
        incrementRevision: Boolean = true
    ) {
        if (isParentReadOnly) {
            _uiState.update {
                it.copy(errorMessage = "Parent/Guardian accounts are strictly read-only and cannot modify revision tracking.")
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingAction = true, errorMessage = null, feedbackMessage = null) }
            val result = repository.updateMistakeRevisionTracking(
                actorUid = studentUid,
                actorRole = MedAsUserRole.STUDENT,
                entryId = entryId,
                masteryStatus = masteryStatus,
                personalNotes = personalNotes,
                incrementRevision = incrementRevision
            )
            result.onSuccess { updated ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        feedbackMessage = "Revision updated: ${updated.masteryStatus.label} (${updated.revisionCount} revision${if (updated.revisionCount == 1) "" else "s"})."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingAction = false,
                        errorMessage = err.message ?: "Could not update revision status."
                    )
                }
            }
        }
    }

    companion object {
        fun provideFactory(
            repository: PostTestReviewRepository,
            studentUid: String,
            isParentReadOnly: Boolean,
            parentUid: String?,
            initialSubmissionId: String?
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return PostTestReviewViewModel(
                    repository = repository,
                    studentUid = studentUid,
                    isParentReadOnly = isParentReadOnly,
                    parentUid = parentUid,
                    initialSubmissionId = initialSubmissionId
                ) as T
            }
        }
    }
}
