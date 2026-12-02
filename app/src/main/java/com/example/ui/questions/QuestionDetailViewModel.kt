package com.example.ui.questions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AnswerStatus
import com.example.domain.model.Chapter
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.LinkedQuestionDetail
import com.example.domain.model.QuestionItem
import com.example.domain.model.SmartExamNote
import com.example.domain.model.StudyPlanPeriod
import com.example.domain.model.Subject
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
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QuestionDetailData(
    val question: QuestionItem,
    val subject: Subject?,
    val chapter: Chapter?,
    val importBatch: TmImportBatch?,
    val linkedQuestions: List<LinkedQuestionDetail>,
    val cachedNotes: List<SmartExamNote>,
    val defaultMarks: ExamMarksOption,
    val isInRevisionBook: Boolean
)

class QuestionDetailViewModel(
    private val questionId: String,
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _actionNotice = MutableStateFlow<String?>(null)
    val actionNotice: StateFlow<String?> = _actionNotice.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<UiState<QuestionDetailData>> =
        repository.observeQuestion(questionId).flatMapLatest { question ->
            if (question == null) {
                flowOf(UiState.Error("Question could not be found."))
            } else {
                combine(
                    repository.observeSubject(question.subjectId),
                    repository.observeChapter(question.chapterId),
                    repository.importBatches,
                    repository.observeLinkedQuestions(question.id),
                    repository.observeSmartNotesForQuestion(question.id),
                    repository.studentPreferences,
                    repository.observeIsInRevisionBook(question.id)
                ) { values ->
                    @Suppress("UNCHECKED_CAST")
                    val subject = values[0] as Subject?
                    val chapter = values[1] as Chapter?
                    @Suppress("UNCHECKED_CAST")
                    val batches = values[2] as List<TmImportBatch>
                    @Suppress("UNCHECKED_CAST")
                    val linked = values[3] as List<LinkedQuestionDetail>
                    @Suppress("UNCHECKED_CAST")
                    val cachedNotes = values[4] as List<SmartExamNote>
                    val prefs = values[5] as com.example.domain.model.StudentPreferences
                    val inRevisionBook = values[6] as Boolean

                    val batch = batches.firstOrNull { it.id == question.importBatchId }
                    UiState.Success(
                        QuestionDetailData(
                            question = question,
                            subject = subject,
                            chapter = chapter,
                            importBatch = batch,
                            linkedQuestions = linked,
                            cachedNotes = cachedNotes,
                            defaultMarks = prefs.defaultMarks,
                            isInRevisionBook = inRevisionBook
                        )
                    )
                }
            }
        }
            .catch { e -> emit(UiState.Error(e.message ?: "Failed to load question detail.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = UiState.Loading
            )

    fun toggleBookmark(question: QuestionItem) {
        viewModelScope.launch {
            repository.toggleBookmark(question.id, !question.isBookmarked)
        }
    }

    fun updateAnswerStatus(status: AnswerStatus) {
        viewModelScope.launch {
            repository.updateAnswerStatus(questionId, status)
        }
    }

    fun toggleAsramFirstInternal(question: QuestionItem) {
        viewModelScope.launch {
            repository.updateAsramFirstInternal(question.id, !question.isAsramFirstInternal)
        }
    }

    fun toggleRevisionBook(data: QuestionDetailData, suggestedMarks: Int) {
        viewModelScope.launch {
            if (data.isInRevisionBook) {
                repository.removeFromRevisionBook(data.question.id)
                _actionNotice.value = "Removed from Revision Book."
            } else {
                repository.saveToRevisionBook(
                    question = data.question,
                    subjectName = data.subject?.name ?: "MBBS",
                    chapterTitle = data.chapter?.title ?: "Syllabus",
                    marks = suggestedMarks
                )
                _actionNotice.value = "Saved to Revision Book."
            }
        }
    }

    fun createFlashcard(data: QuestionDetailData) {
        viewModelScope.launch {
            repository.createFlashcardFromQuestion(
                question = data.question,
                subjectName = data.subject?.name ?: "MBBS",
                chapterTitle = data.chapter?.title ?: "Syllabus"
            ).onSuccess {
                _actionNotice.value = "Flashcard added to Study Hub."
            }
        }
    }

    fun addToTodayPlan(data: QuestionDetailData) {
        viewModelScope.launch {
            repository.addStudyPlanTask(
                title = data.question.originalText.take(90),
                subjectId = data.question.subjectId,
                subjectName = data.subject?.name ?: "MBBS",
                questionId = data.question.id,
                planPeriod = StudyPlanPeriod.DAILY,
                targetMinutes = if (data.question.starCount >= 5) 40 else 25
            ).onSuccess {
                _actionNotice.value = "Scheduled in Today's Study Plan."
            }
        }
    }

    fun clearActionNotice() {
        _actionNotice.value = null
    }

    class Factory(
        private val questionId: String,
        private val repository: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return QuestionDetailViewModel(questionId, repository) as T
        }
    }
}
