package com.example.ui.syllabus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.Chapter
import com.example.domain.model.Subject
import com.example.domain.model.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SubjectDetailData(
    val subject: Subject,
    val chapters: List<Chapter>
)

data class AddChapterDialogState(
    val isOpen: Boolean = false,
    val title: String = "",
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

class SubjectDetailViewModel(
    private val subjectId: String,
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _dialogState = MutableStateFlow(AddChapterDialogState())
    val dialogState: StateFlow<AddChapterDialogState> = _dialogState.asStateFlow()

    val uiState: StateFlow<UiState<SubjectDetailData>> = combine(
        repository.observeSubject(subjectId),
        repository.observeChaptersBySubject(subjectId)
    ) { subject, chapters ->
        if (subject == null) {
            UiState.Error("Subject could not be found in local database.")
        } else {
            UiState.Success(SubjectDetailData(subject = subject, chapters = chapters))
        }
    }
        .catch { e -> emit(UiState.Error(e.message ?: "Failed to load subject details.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun openAddChapterDialog() {
        _dialogState.value = AddChapterDialogState(isOpen = true)
    }

    fun dismissAddChapterDialog() {
        _dialogState.value = AddChapterDialogState(isOpen = false)
    }

    fun onChapterTitleChanged(title: String) {
        _dialogState.update { it.copy(title = title, errorMessage = null) }
    }

    fun saveChapter() {
        val current = _dialogState.value
        if (current.title.trim().isEmpty()) {
            _dialogState.update { it.copy(errorMessage = "Chapter title cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _dialogState.update { it.copy(isSaving = true, errorMessage = null) }
            repository.addChapter(subjectId, current.title)
                .onSuccess {
                    _dialogState.value = AddChapterDialogState(isOpen = false)
                }
                .onFailure { err ->
                    _dialogState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Could not save chapter."
                        )
                    }
                }
        }
    }

    fun deleteCustomChapter(chapterId: String) {
        viewModelScope.launch {
            repository.deleteCustomChapter(chapterId)
        }
    }

    class Factory(
        private val subjectId: String,
        private val repository: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SubjectDetailViewModel(subjectId, repository) as T
        }
    }
}
