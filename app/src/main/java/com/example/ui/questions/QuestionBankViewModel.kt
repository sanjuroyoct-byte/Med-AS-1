package com.example.ui.questions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AnswerStatus
import com.example.domain.model.Chapter
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.Subject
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ImportanceFilter(val label: String) {
    ALL("All Stars"),
    MOST_REPEATED("5★+ Most Repeated"),
    REPEATED("3★–4★ Repeated"),
    IMPORTANT("1★–2★ Important"),
    UNSTARRED("Minor / Unstarred")
}

enum class QuestionFormatFilter(val label: String) {
    ALL("All Formats"),
    LAQ("LAQ"),
    SAQ_VSAQ("SAQ / VSAQ"),
    VSAQ("VSAQ")
}

enum class StatusFilter(val label: String) {
    ALL("All Status"),
    PENDING("Missing Answer"),
    AWAITING_VERIFICATION("Awaiting Verification"),
    COMPLETED("Completed"),
    BOOKMARKED("Bookmarked")
}

data class QuestionFilters(
    val sourceType: QuestionSourceType = QuestionSourceType.TM_ORIGINAL,
    val subjectId: String? = null,
    val searchQuery: String = "",
    val importance: ImportanceFilter = ImportanceFilter.ALL,
    val format: QuestionFormatFilter = QuestionFormatFilter.ALL,
    val categoryTag: String? = null,
    val status: StatusFilter = StatusFilter.ALL,
    val instantReadyOnly: Boolean = false,
    val asramFirstInternalOnly: Boolean = false
)

data class AddAdditionalQuestionDialogState(
    val isOpen: Boolean = false,
    val subjectId: String = "subj_ophth",
    val chapterId: String = "",
    val questionText: String = "",
    val format: QuestionFormatType = QuestionFormatType.SAQ_VSAQ,
    val marksHint: String = "",
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

data class QuestionBankUiData(
    val filters: QuestionFilters,
    val questions: List<QuestionItem>,
    val totalMatchingCount: Int,
    val hasMoreQuestions: Boolean,
    val totalInSource: Int,
    val tmTotalCount: Int,
    val additionalTotalCount: Int,
    val subjectsById: Map<String, Subject>,
    val chaptersById: Map<String, Chapter>,
    val availableSubjects: List<Subject>,
    val chaptersForDialogSubject: List<Chapter>
)

class QuestionBankViewModel(
    initialSubjectId: String?,
    initialHighYieldOnly: Boolean,
    initialSourceTab: String,
    private val repository: SyllabusRepository
) : ViewModel() {

    private val initialSource = runCatching {
        QuestionSourceType.valueOf(initialSourceTab)
    }.getOrDefault(QuestionSourceType.TM_ORIGINAL)

    private val _filters = MutableStateFlow(
        QuestionFilters(
            sourceType = initialSource,
            subjectId = initialSubjectId,
            importance = if (initialHighYieldOnly) ImportanceFilter.MOST_REPEATED else ImportanceFilter.ALL
        )
    )
    val filters: StateFlow<QuestionFilters> = _filters.asStateFlow()

    private val _dialogState = MutableStateFlow(
        AddAdditionalQuestionDialogState(
            subjectId = initialSubjectId ?: "subj_ophth"
        )
    )
    val dialogState: StateFlow<AddAdditionalQuestionDialogState> = _dialogState.asStateFlow()

    private val _visibleLimit = MutableStateFlow(PAGE_SIZE)

    init {
        viewModelScope.launch {
            repository.ensureOfficialTmBanksImported()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val allSubjectsFlow = combine(
        repository.observeSubjectsByYear("year_1"),
        repository.observeSubjectsByYear("year_2"),
        repository.observeSubjectsByYear("year_3"),
        repository.observeSubjectsByYear("year_4")
    ) { y1, y2, y3, y4 ->
        y3 + y2 + y1 + y4
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val allChaptersBySubjectFlow = allSubjectsFlow.flatMapLatest { subjects ->
        if (subjects.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(subjects.map { repository.observeChaptersBySubject(it.id) }) { arrays ->
                arrays.flatMap { it }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<UiState<QuestionBankUiData>> = combine(
        _filters,
        _dialogState,
        _visibleLimit,
        repository.allQuestions,
        allSubjectsFlow,
        allChaptersBySubjectFlow
    ) { values ->
        val filters = values[0] as QuestionFilters
        val dialog = values[1] as AddAdditionalQuestionDialogState
        val visibleLimit = values[2] as Int
        val allQuestions = values[3] as List<QuestionItem>
        val subjects = values[4] as List<Subject>
        val chapters = values[5] as List<Chapter>

        val subjectsById = subjects.associateBy { it.id }
        val chaptersById = chapters.associateBy { it.id }

        val tmTotal = allQuestions.count { it.sourceType == QuestionSourceType.TM_ORIGINAL }
        val additionalTotal = allQuestions.count { it.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS }

        val sourceFiltered = allQuestions.filter { it.sourceType == filters.sourceType }
        val query = filters.searchQuery.trim().lowercase()

        val filtered = sourceFiltered.filter { q ->
            if (filters.subjectId != null && q.subjectId != filters.subjectId) return@filter false

            if (filters.sourceType == QuestionSourceType.TM_ORIGINAL) {
                val starMatch = when (filters.importance) {
                    ImportanceFilter.ALL -> true
                    ImportanceFilter.MOST_REPEATED -> q.starCount >= 5
                    ImportanceFilter.REPEATED -> q.starCount in 3..4
                    ImportanceFilter.IMPORTANT -> q.starCount in 1..2
                    ImportanceFilter.UNSTARRED -> q.starCount == 0
                }
                if (!starMatch) return@filter false
            }

            val formatMatch = when (filters.format) {
                QuestionFormatFilter.ALL -> true
                QuestionFormatFilter.LAQ -> q.questionType == QuestionFormatType.LAQ
                QuestionFormatFilter.SAQ_VSAQ -> q.questionType == QuestionFormatType.SAQ_VSAQ
                QuestionFormatFilter.VSAQ -> q.questionType == QuestionFormatType.VSAQ
            }
            if (!formatMatch) return@filter false

            if (filters.categoryTag != null && !q.categoryTags.contains(filters.categoryTag)) {
                return@filter false
            }

            if (filters.instantReadyOnly && !q.hasCachedNote) {
                return@filter false
            }

            if (filters.asramFirstInternalOnly && !q.isAsramFirstInternal) {
                return@filter false
            }

            val statusMatch = when (filters.status) {
                StatusFilter.ALL -> true
                StatusFilter.PENDING -> q.answerStatus == AnswerStatus.PENDING
                StatusFilter.AWAITING_VERIFICATION -> q.answerStatus == AnswerStatus.AWAITING_VERIFICATION
                StatusFilter.COMPLETED -> q.answerStatus == AnswerStatus.COMPLETED
                StatusFilter.BOOKMARKED -> q.isBookmarked
            }
            if (!statusMatch) return@filter false

            if (query.isNotEmpty()) {
                val chTitle = chaptersById[q.chapterId]?.title?.lowercase().orEmpty()
                val matches = q.originalText.lowercase().contains(query) ||
                    (q.remarks?.lowercase()?.contains(query) == true) ||
                    (q.marksHint?.lowercase()?.contains(query) == true) ||
                    chTitle.contains(query) ||
                    q.categoryTags.any { it.lowercase().contains(query) }
                if (!matches) return@filter false
            }

            true
        }

        val paginated = filtered.take(visibleLimit)
        val dialogChapters = chapters.filter { it.subjectId == dialog.subjectId }

        UiState.Success(
            QuestionBankUiData(
                filters = filters,
                questions = paginated,
                totalMatchingCount = filtered.size,
                hasMoreQuestions = filtered.size > paginated.size,
                totalInSource = sourceFiltered.size,
                tmTotalCount = tmTotal,
                additionalTotalCount = additionalTotal,
                subjectsById = subjectsById,
                chaptersById = chaptersById,
                availableSubjects = subjects.filter { it.isTmSupported || it.questionCount > 0 },
                chaptersForDialogSubject = dialogChapters
            )
        )
    }
        .catch<UiState<QuestionBankUiData>> { e ->
            emit(UiState.Error(e.message ?: "Failed to load questions."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun selectSourceTab(sourceType: QuestionSourceType) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update {
            it.copy(
                sourceType = sourceType,
                importance = if (sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS) ImportanceFilter.ALL else it.importance
            )
        }
    }

    fun selectSubject(subjectId: String?) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(subjectId = subjectId) }
    }

    fun onSearchQueryChanged(query: String) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(searchQuery = query) }
    }

    fun selectImportance(importance: ImportanceFilter) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(importance = importance) }
    }

    fun selectFormat(format: QuestionFormatFilter) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(format = format) }
    }

    fun selectCategoryTag(tag: String?) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(categoryTag = if (it.categoryTag == tag) null else tag) }
    }

    fun selectStatus(status: StatusFilter) {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(status = status) }
    }

    fun toggleInstantReadyFilter() {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(instantReadyOnly = !it.instantReadyOnly) }
    }

    fun toggleAsramFilter() {
        _visibleLimit.value = PAGE_SIZE
        _filters.update { it.copy(asramFirstInternalOnly = !it.asramFirstInternalOnly) }
    }

    fun loadMoreQuestions() {
        _visibleLimit.update { it + PAGE_SIZE }
    }

    fun clearAllFilters() {
        _visibleLimit.value = PAGE_SIZE
        _filters.update {
            QuestionFilters(sourceType = it.sourceType)
        }
    }

    fun toggleBookmark(question: QuestionItem) {
        viewModelScope.launch {
            repository.toggleBookmark(question.id, !question.isBookmarked)
        }
    }

    fun openAddAdditionalDialog(defaultChapters: List<Chapter>) {
        val currentSubj = _filters.value.subjectId ?: "subj_ophth"
        val validChapter = defaultChapters.firstOrNull { it.subjectId == currentSubj }?.id
            ?: defaultChapters.firstOrNull()?.id.orEmpty()
        _dialogState.value = AddAdditionalQuestionDialogState(
            isOpen = true,
            subjectId = currentSubj,
            chapterId = validChapter
        )
    }

    fun dismissAddAdditionalDialog() {
        _dialogState.update { it.copy(isOpen = false, errorMessage = null) }
    }

    fun onDialogSubjectSelected(subjectId: String, availableChapters: List<Chapter>) {
        val firstChap = availableChapters.firstOrNull { it.subjectId == subjectId }?.id.orEmpty()
        _dialogState.update {
            it.copy(subjectId = subjectId, chapterId = firstChap, errorMessage = null)
        }
    }

    fun onDialogChapterSelected(chapterId: String) {
        _dialogState.update { it.copy(chapterId = chapterId, errorMessage = null) }
    }

    fun onDialogTextChanged(text: String) {
        _dialogState.update { it.copy(questionText = text, errorMessage = null) }
    }

    fun onDialogFormatSelected(format: QuestionFormatType) {
        _dialogState.update { it.copy(format = format) }
    }

    fun onDialogMarksHintChanged(hint: String) {
        _dialogState.update { it.copy(marksHint = hint) }
    }

    fun saveAdditionalQuestion(chaptersForSubject: List<Chapter>) {
        val current = _dialogState.value
        val targetChapterId = current.chapterId.ifBlank {
            chaptersForSubject.firstOrNull()?.id.orEmpty()
        }
        if (targetChapterId.isBlank()) {
            _dialogState.update {
                it.copy(errorMessage = "Please add a chapter in this subject first.")
            }
            return
        }
        viewModelScope.launch {
            _dialogState.update { it.copy(isSaving = true, errorMessage = null) }
            repository.addAdditionalSyllabusQuestion(
                subjectId = current.subjectId,
                chapterId = targetChapterId,
                topicId = null,
                text = current.questionText,
                questionType = current.format,
                marksHint = current.marksHint
            )
                .onSuccess {
                    _dialogState.update { it.copy(isOpen = false, isSaving = false, questionText = "", marksHint = "") }
                }
                .onFailure { err ->
                    _dialogState.update {
                        it.copy(isSaving = false, errorMessage = err.message ?: "Failed to save question.")
                    }
                }
        }
    }

    class Factory(
        private val initialSubjectId: String?,
        private val initialHighYieldOnly: Boolean,
        private val initialSourceTab: String,
        private val repository: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return QuestionBankViewModel(
                initialSubjectId = initialSubjectId,
                initialHighYieldOnly = initialHighYieldOnly,
                initialSourceTab = initialSourceTab,
                repository = repository
            ) as T
        }
    }

    companion object {
        const val PAGE_SIZE = 40
    }
}
