package com.example.ui.coverage

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.BackgroundPrepProgress
import com.example.domain.model.CoverageOverview
import com.example.domain.model.NotePrepQueueSummary
import com.example.domain.model.Subject
import com.example.domain.model.SubjectCoverageStat
import com.example.domain.model.TmImportBatch
import com.example.domain.model.UiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CoverageDashboardData(
    val overview: CoverageOverview,
    val subjectStats: List<SubjectCoverageStat>,
    val importBatches: List<TmImportBatch>,
    val availableSubjects: List<Subject>,
    val activeYearId: String,
    val queueSummary: NotePrepQueueSummary,
    val prepProgress: BackgroundPrepProgress
)

data class CustomImportState(
    val pendingUri: Uri? = null,
    val selectedSubjectId: String = "subj_ophth",
    val customTitle: String = "",
    val isDialogOpen: Boolean = false,
    val isImporting: Boolean = false,
    val feedbackMessage: String? = null,
    val isError: Boolean = false
)

class CoverageViewModel(
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _customImportState = MutableStateFlow(CustomImportState())
    val customImportState: StateFlow<CustomImportState> = _customImportState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureOfficialTmBanksImported()
        }
    }

    @Suppress("UNCHECKED_CAST")
    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<UiState<CoverageDashboardData>> = combine(
        repository.coverageOverview,
        repository.importBatches,
        repository.studentPreferences,
        repository.studentPreferences.flatMapLatest { prefs ->
            repository.observeSubjectCoverageStats(prefs.activeYearId)
        },
        repository.observeSubjectsByYear("year_3"),
        repository.notePrepQueueSummary,
        repository.backgroundPrepProgress
    ) { values ->
        val overview = values[0] as CoverageOverview
        val batches = values[1] as List<TmImportBatch>
        val prefs = values[2] as com.example.domain.model.StudentPreferences
        val activeStats = values[3] as List<SubjectCoverageStat>
        val thirdYearSubjects = values[4] as List<Subject>
        val queueSummary = values[5] as NotePrepQueueSummary
        val prepProgress = values[6] as BackgroundPrepProgress

        val allSubjects = (activeStats.map { it.subject } + thirdYearSubjects).distinctBy { it.id }
        UiState.Success(
            CoverageDashboardData(
                overview = overview,
                subjectStats = activeStats,
                importBatches = batches,
                availableSubjects = allSubjects,
                activeYearId = prefs.activeYearId,
                queueSummary = queueSummary,
                prepProgress = prepProgress
            )
        )
    }
        .catch<UiState<CoverageDashboardData>> { e ->
            emit(UiState.Error(e.message ?: "Failed to load coverage dashboard."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun runNextPrepBatch() {
        viewModelScope.launch {
            repository.runNextPreparationBatch(batchSize = 3)
        }
    }

    fun retryFailedPrepItems() {
        viewModelScope.launch {
            repository.retryFailedPreparationQueue()
            repository.runNextPreparationBatch(batchSize = 3)
        }
    }

    fun clearPrepMessage() {
        repository.clearPreparationBatchMessage()
    }

    fun onFilePicked(uri: Uri?, defaultSubjectId: String) {
        if (uri == null) return
        _customImportState.update {
            it.copy(
                pendingUri = uri,
                selectedSubjectId = defaultSubjectId,
                customTitle = "",
                isDialogOpen = true,
                feedbackMessage = null,
                isError = false
            )
        }
    }

    fun onImportSubjectSelected(subjectId: String) {
        _customImportState.update { it.copy(selectedSubjectId = subjectId) }
    }

    fun onImportTitleChanged(title: String) {
        _customImportState.update { it.copy(customTitle = title) }
    }

    fun dismissImportDialog() {
        _customImportState.update {
            it.copy(isDialogOpen = false, pendingUri = null, isImporting = false)
        }
    }

    fun clearFeedback() {
        _customImportState.update { it.copy(feedbackMessage = null, isError = false) }
    }

    fun confirmCustomImport() {
        val current = _customImportState.value
        val uri = current.pendingUri ?: return
        viewModelScope.launch {
            _customImportState.update { it.copy(isImporting = true, feedbackMessage = null, isError = false) }
            repository.importCustomTmUri(
                uri = uri,
                subjectId = current.selectedSubjectId,
                customTitle = current.customTitle
            )
                .onSuccess { batch ->
                    _customImportState.update {
                        it.copy(
                            isDialogOpen = false,
                            pendingUri = null,
                            isImporting = false,
                            feedbackMessage = "Imported ${batch.totalQuestionsParsed} questions from \"${batch.sourceTitle}\".",
                            isError = false
                        )
                    }
                }
                .onFailure { err ->
                    _customImportState.update {
                        it.copy(
                            isDialogOpen = false,
                            pendingUri = null,
                            isImporting = false,
                            feedbackMessage = err.message ?: "Could not import selected file.",
                            isError = true
                        )
                    }
                }
        }
    }

    class Factory(private val repository: SyllabusRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CoverageViewModel(repository) as T
        }
    }
}
