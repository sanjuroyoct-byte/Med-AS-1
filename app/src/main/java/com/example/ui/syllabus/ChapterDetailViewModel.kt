package com.example.ui.syllabus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.Chapter
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.Topic
import com.example.domain.model.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChapterDetailData(
    val chapter: Chapter,
    val topics: List<Topic>,
    val tmQuestions: List<QuestionItem>,
    val additionalQuestions: List<QuestionItem>
)

data class AddTopicDialogState(
    val isOpen: Boolean = false,
    val title: String = "",
    val isHighYieldFocus: Boolean = false,
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

data class AddChapterQuestionDialogState(
    val isOpen: Boolean = false,
    val text: String = "",
    val format: QuestionFormatType = QuestionFormatType.SAQ_VSAQ,
    val marksHint: String = "",
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

class ChapterDetailViewModel(
    private val chapterId: String,
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _dialogState = MutableStateFlow(AddTopicDialogState())
    val dialogState: StateFlow<AddTopicDialogState> = _dialogState.asStateFlow()

    private val _questionDialogState = MutableStateFlow(AddChapterQuestionDialogState())
    val questionDialogState: StateFlow<AddChapterQuestionDialogState> = _questionDialogState.asStateFlow()

    val uiState: StateFlow<UiState<ChapterDetailData>> = combine(
        repository.observeChapter(chapterId),
        repository.observeTopicsByChapter(chapterId),
        repository.observeQuestionsByChapter(chapterId)
    ) { chapter, topics, questions ->
        if (chapter == null) {
            UiState.Error("Chapter could not be found.")
        } else {
            val tm = questions.filter { it.sourceType == QuestionSourceType.TM_ORIGINAL }
            val additional = questions.filter { it.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS }
            UiState.Success(
                ChapterDetailData(
                    chapter = chapter,
                    topics = topics,
                    tmQuestions = tm,
                    additionalQuestions = additional
                )
            )
        }
    }
        .catch { e -> emit(UiState.Error(e.message ?: "Unable to load chapter.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun openAddTopicDialog() {
        _dialogState.value = AddTopicDialogState(isOpen = true)
    }

    fun dismissAddTopicDialog() {
        _dialogState.value = AddTopicDialogState(isOpen = false)
    }

    fun onTopicTitleChanged(title: String) {
        _dialogState.update { it.copy(title = title, errorMessage = null) }
    }

    fun onHighYieldToggled(checked: Boolean) {
        _dialogState.update { it.copy(isHighYieldFocus = checked) }
    }

    fun saveTopic() {
        val current = _dialogState.value
        if (current.title.trim().isEmpty()) {
            _dialogState.update { it.copy(errorMessage = "Topic title cannot be empty.") }
            return
        }

        viewModelScope.launch {
            _dialogState.update { it.copy(isSaving = true, errorMessage = null) }
            repository.addTopic(chapterId, current.title, current.isHighYieldFocus)
                .onSuccess {
                    _dialogState.value = AddTopicDialogState(isOpen = false)
                }
                .onFailure { err ->
                    _dialogState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Could not save topic."
                        )
                    }
                }
        }
    }

    fun deleteTopic(topicId: String) {
        viewModelScope.launch {
            repository.deleteTopic(topicId)
        }
    }

    fun toggleBookmark(question: QuestionItem) {
        viewModelScope.launch {
            repository.toggleBookmark(question.id, !question.isBookmarked)
        }
    }

    fun openAddQuestionDialog() {
        _questionDialogState.value = AddChapterQuestionDialogState(isOpen = true)
    }

    fun dismissAddQuestionDialog() {
        _questionDialogState.value = AddChapterQuestionDialogState(isOpen = false)
    }

    fun onQuestionTextChanged(text: String) {
        _questionDialogState.update { it.copy(text = text, errorMessage = null) }
    }

    fun onQuestionFormatSelected(format: QuestionFormatType) {
        _questionDialogState.update { it.copy(format = format) }
    }

    fun onQuestionMarksChanged(marks: String) {
        _questionDialogState.update { it.copy(marksHint = marks) }
    }

    fun saveAdditionalQuestion(subjectId: String) {
        val current = _questionDialogState.value
        viewModelScope.launch {
            _questionDialogState.update { it.copy(isSaving = true, errorMessage = null) }
            repository.addAdditionalSyllabusQuestion(
                subjectId = subjectId,
                chapterId = chapterId,
                topicId = null,
                text = current.text,
                questionType = current.format,
                marksHint = current.marksHint
            )
                .onSuccess {
                    _questionDialogState.value = AddChapterQuestionDialogState(isOpen = false)
                }
                .onFailure { err ->
                    _questionDialogState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Could not save question."
                        )
                    }
                }
        }
    }

    class Factory(
        private val chapterId: String,
        private val repository: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChapterDetailViewModel(chapterId, repository) as T
        }
    }
}
