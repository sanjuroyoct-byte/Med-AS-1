package com.example.ui.study

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.data.study.SpacedRepetitionScheduler
import com.example.domain.model.FlashcardItem
import com.example.domain.model.FlashcardRating
import com.example.domain.model.MockExamPreset
import com.example.domain.model.MockExamRubric
import com.example.domain.model.PracticalVivaStation
import com.example.domain.model.QuestionItem
import com.example.domain.model.RevisionBookEntry
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudyPlanPeriod
import com.example.domain.model.StudyPlanTask
import com.example.domain.model.Subject
import com.example.domain.model.TimedExamAttempt
import com.example.domain.model.TimedExamQuestionProgress
import com.example.domain.model.UiState
import com.example.domain.model.VivaStationCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class StudyHubTab(val label: String) {
    PLANNER("Planner"),
    FLASHCARDS("Flashcards"),
    REVISION_BOOK("Revision Book"),
    VIVA("Viva & OSCE"),
    MOCK_EXAM("Mock Exam")
}

enum class FlashcardFilterMode(val label: String) {
    DUE("Due Now"),
    ALL("All Cards"),
    DIFFICULT("Difficult ★"),
    DIAGRAMS("Diagrams")
}

data class ActiveMockExamSession(
    val title: String,
    val subjectId: String?,
    val subjectName: String,
    val durationMinutes: Int,
    val remainingSeconds: Int,
    val isRunning: Boolean,
    val isEvaluating: Boolean,
    val currentQuestionIndex: Int = 0,
    val items: List<TimedExamQuestionProgress> = emptyList(),
    val rubrics: Map<String, MockExamRubric> = emptyMap()
) {
    val totalMarks: Int get() = items.sumOf { it.marks }
    val scoredMarks: Int get() = items.sumOf { it.selfScoreOutOfMarks }
}

private data class StudyHubFilterState(
    val tab: StudyHubTab,
    val plannerPeriod: StudyPlanPeriod,
    val flashcardFilter: FlashcardFilterMode,
    val revisionQuery: String,
    val revisionSubjectFilterId: String?,
    val vivaSubjectFilterId: String?,
    val vivaCategoryFilter: VivaStationCategory?,
    val isGeneratingViva: Boolean,
    val activeMockExam: ActiveMockExamSession?
)

data class StudyHubData(
    val activeTab: StudyHubTab,
    val summary: Stage4StudySummary,
    val subjects: List<Subject>,
    val plannerPeriod: StudyPlanPeriod,
    val tasks: List<StudyPlanTask>,
    val highYieldSuggestions: List<QuestionItem>,
    val flashcardFilter: FlashcardFilterMode,
    val flashcards: List<FlashcardItem>,
    val revisionEntries: List<RevisionBookEntry>,
    val revisionQuery: String,
    val revisionSubjectFilterId: String?,
    val vivaStations: List<PracticalVivaStation>,
    val vivaSubjectFilterId: String?,
    val vivaCategoryFilter: VivaStationCategory?,
    val isGeneratingViva: Boolean,
    val timedExamAttempts: List<TimedExamAttempt>,
    val activeMockExam: ActiveMockExamSession?
)

class StudyHubViewModel(
    initialTabName: String,
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _activeTab = MutableStateFlow(
        runCatching { StudyHubTab.valueOf(initialTabName.uppercase()) }.getOrDefault(StudyHubTab.PLANNER)
    )
    private val _plannerPeriod = MutableStateFlow(StudyPlanPeriod.DAILY)
    private val _flashcardFilter = MutableStateFlow(FlashcardFilterMode.DUE)
    private val _revisionQuery = MutableStateFlow("")
    private val _revisionSubjectFilterId = MutableStateFlow<String?>(null)
    private val _vivaSubjectFilterId = MutableStateFlow<String?>(null)
    private val _vivaCategoryFilter = MutableStateFlow<VivaStationCategory?>(null)
    private val _isGeneratingViva = MutableStateFlow(false)
    private val _activeMockExam = MutableStateFlow<ActiveMockExamSession?>(null)
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var timerJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeSubjectsFlow = repository.studentPreferences.flatMapLatest { prefs ->
        repository.observeSubjectsByYear(prefs.activeYearId)
    }

    private val revisionFiltersFlow = combine(
        _activeTab,
        _plannerPeriod,
        _flashcardFilter,
        _revisionQuery,
        _revisionSubjectFilterId
    ) { tab, period, fcFilter, revQuery, revSubj ->
        arrayOf<Any?>(tab, period, fcFilter, revQuery, revSubj)
    }

    private val stage5FiltersFlow = combine(
        _vivaSubjectFilterId,
        _vivaCategoryFilter,
        _isGeneratingViva,
        _activeMockExam
    ) { vivaSubj, vivaCat, generatingViva, activeMock ->
        arrayOf<Any?>(vivaSubj, vivaCat, generatingViva, activeMock)
    }

    private val filterStateFlow = combine(revisionFiltersFlow, stage5FiltersFlow) { revArr, s5Arr ->
        StudyHubFilterState(
            tab = revArr[0] as StudyHubTab,
            plannerPeriod = revArr[1] as StudyPlanPeriod,
            flashcardFilter = revArr[2] as FlashcardFilterMode,
            revisionQuery = revArr[3] as String,
            revisionSubjectFilterId = revArr[4] as String?,
            vivaSubjectFilterId = s5Arr[0] as String?,
            vivaCategoryFilter = s5Arr[1] as VivaStationCategory?,
            isGeneratingViva = s5Arr[2] as Boolean,
            activeMockExam = s5Arr[3] as ActiveMockExamSession?
        )
    }

    private val coreDataFlow = combine(
        repository.stage4StudySummary,
        activeSubjectsFlow,
        repository.studyPlanTasks,
        repository.flashcards,
        repository.revisionBookEntries
    ) { summary, subjects, tasks, cards, revisions ->
        arrayOf<Any>(summary, subjects, tasks, cards, revisions)
    }

    private val stage5DataFlow = combine(
        repository.allQuestions,
        repository.practicalVivaStations,
        repository.timedExamAttempts
    ) { questions, stations, attempts ->
        Triple(questions, stations, attempts)
    }

    val uiState: StateFlow<UiState<StudyHubData>> = combine(
        filterStateFlow,
        coreDataFlow,
        stage5DataFlow
    ) { filters, coreArr, stage5Triple ->
        val summary = coreArr[0] as Stage4StudySummary
        @Suppress("UNCHECKED_CAST")
        val subjects = coreArr[1] as List<Subject>
        @Suppress("UNCHECKED_CAST")
        val allTasks = coreArr[2] as List<StudyPlanTask>
        @Suppress("UNCHECKED_CAST")
        val allCards = coreArr[3] as List<FlashcardItem>
        @Suppress("UNCHECKED_CAST")
        val allRevisions = coreArr[4] as List<RevisionBookEntry>
        val (allQuestions, allStations, allAttempts) = stage5Triple

        val nowMs = System.currentTimeMillis()
        val filteredCards = when (filters.flashcardFilter) {
            FlashcardFilterMode.DUE -> allCards.filter { it.nextReviewAtEpochMs <= nowMs }
            FlashcardFilterMode.ALL -> allCards
            FlashcardFilterMode.DIFFICULT -> allCards.filter { it.isDifficult }
            FlashcardFilterMode.DIAGRAMS -> allCards.filter { it.diagramSpec != null }
        }

        val normalizedQuery = filters.revisionQuery.trim().lowercase()
        val filteredRevisions = allRevisions.filter { entry ->
            val matchesSubject = filters.revisionSubjectFilterId == null ||
                entry.subjectId == filters.revisionSubjectFilterId
            val matchesQuery = normalizedQuery.isEmpty() ||
                entry.originalQuestion.lowercase().contains(normalizedQuery) ||
                entry.personalNotes.lowercase().contains(normalizedQuery) ||
                entry.subjectName.lowercase().contains(normalizedQuery) ||
                entry.chapterTitle.lowercase().contains(normalizedQuery)
            matchesSubject && matchesQuery
        }

        val filteredStations = allStations.filter { station ->
            val matchesSubject = filters.vivaSubjectFilterId == null ||
                station.subjectId == filters.vivaSubjectFilterId
            val matchesCategory = filters.vivaCategoryFilter == null ||
                station.category == filters.vivaCategoryFilter
            matchesSubject && matchesCategory
        }

        val scheduledQIds = allTasks.mapNotNull { it.questionId }.toSet()
        val suggestions = allQuestions
            .filter { (it.isAsramFirstInternal || it.starCount >= 5) && it.id !in scheduledQIds }
            .sortedWith(
                compareByDescending<QuestionItem> { it.isAsramFirstInternal }
                    .thenByDescending { it.starCount }
            )
            .take(5)

        UiState.Success(
            StudyHubData(
                activeTab = filters.tab,
                summary = summary,
                subjects = subjects,
                plannerPeriod = filters.plannerPeriod,
                tasks = allTasks.filter { it.planPeriod == filters.plannerPeriod },
                highYieldSuggestions = suggestions,
                flashcardFilter = filters.flashcardFilter,
                flashcards = filteredCards,
                revisionEntries = filteredRevisions,
                revisionQuery = filters.revisionQuery,
                revisionSubjectFilterId = filters.revisionSubjectFilterId,
                vivaStations = filteredStations,
                vivaSubjectFilterId = filters.vivaSubjectFilterId,
                vivaCategoryFilter = filters.vivaCategoryFilter,
                isGeneratingViva = filters.isGeneratingViva,
                timedExamAttempts = allAttempts,
                activeMockExam = filters.activeMockExam
            )
        ) as UiState<StudyHubData>
    }
        .catch { e -> emit(UiState.Error(e.message ?: "Unable to load Study Hub.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun selectTab(tab: StudyHubTab) {
        _activeTab.value = tab
    }

    fun selectPlannerPeriod(period: StudyPlanPeriod) {
        _plannerPeriod.value = period
    }

    fun addStudyTask(
        title: String,
        subject: Subject?,
        period: StudyPlanPeriod,
        targetMinutes: Int,
        reminderEnabled: Boolean,
        reminderHour: Int,
        notes: String
    ) {
        viewModelScope.launch {
            repository.addStudyPlanTask(
                title = title,
                subjectId = subject?.id,
                subjectName = subject?.name ?: "MBBS General",
                planPeriod = period,
                scheduledDateEpochDay = SpacedRepetitionScheduler.currentLocalEpochDay(),
                targetMinutes = targetMinutes,
                reminderEnabled = reminderEnabled,
                reminderHour = reminderHour,
                notes = notes
            ).onSuccess {
                _statusMessage.value = if (reminderEnabled) {
                    "Study task & ${reminderHour}:00 notification scheduled."
                } else {
                    "Study task scheduled."
                }
            }.onFailure { err ->
                _statusMessage.value = err.message
            }
        }
    }

    fun scheduleSuggestedHighYieldQuestion(question: QuestionItem, subjectName: String) {
        viewModelScope.launch {
            repository.addStudyPlanTask(
                title = question.originalText.take(90),
                subjectId = question.subjectId,
                subjectName = subjectName,
                questionId = question.id,
                planPeriod = _plannerPeriod.value,
                scheduledDateEpochDay = SpacedRepetitionScheduler.currentLocalEpochDay(),
                targetMinutes = if (question.starCount >= 5) 40 else 25
            ).onSuccess {
                _statusMessage.value = "Added high-yield question to ${_plannerPeriod.value.label}."
            }
        }
    }

    fun toggleTaskCompleted(task: StudyPlanTask) {
        viewModelScope.launch {
            repository.toggleStudyPlanTaskCompleted(task.id, !task.isCompleted)
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteStudyPlanTask(taskId)
        }
    }

    fun selectFlashcardFilter(mode: FlashcardFilterMode) {
        _flashcardFilter.value = mode
    }

    fun autoCreateFlashcardsFromNotes() {
        viewModelScope.launch {
            repository.autoCreateFlashcardsFromCachedNotes()
                .onSuccess { added ->
                    _statusMessage.value = if (added > 0) {
                        "Created $added new flashcard(s) from your cached Smart Exam Notes."
                    } else {
                        "All cached Smart Exam Notes already have flashcards."
                    }
                }
        }
    }

    fun createCustomFlashcard(
        subject: Subject?,
        chapterTitle: String,
        front: String,
        back: String,
        markDifficult: Boolean
    ) {
        viewModelScope.launch {
            repository.createCustomFlashcard(
                subjectId = subject?.id,
                subjectName = subject?.name ?: "Custom",
                chapterTitle = chapterTitle,
                frontPrompt = front,
                backAnswer = back,
                markDifficult = markDifficult
            ).onSuccess {
                _statusMessage.value = "Flashcard saved for spaced repetition."
            }.onFailure { err ->
                _statusMessage.value = err.message
            }
        }
    }

    fun reviewFlashcard(cardId: String, rating: FlashcardRating) {
        viewModelScope.launch {
            repository.reviewFlashcard(cardId, rating)
        }
    }

    fun toggleFlashcardDifficult(card: FlashcardItem) {
        viewModelScope.launch {
            repository.toggleFlashcardDifficult(card.id, !card.isDifficult)
        }
    }

    fun deleteFlashcard(cardId: String) {
        viewModelScope.launch {
            repository.deleteFlashcard(cardId)
        }
    }

    fun updateRevisionQuery(query: String) {
        _revisionQuery.value = query
    }

    fun selectRevisionSubjectFilter(subjectId: String?) {
        _revisionSubjectFilterId.value = subjectId
    }

    fun updateRevisionPersonalNotes(questionId: String, notes: String) {
        viewModelScope.launch {
            repository.updateRevisionPersonalNotes(questionId, notes)
            _statusMessage.value = "Personal revision note updated."
        }
    }

    fun removeFromRevisionBook(questionId: String) {
        viewModelScope.launch {
            repository.removeFromRevisionBook(questionId)
            _statusMessage.value = "Removed from Revision Book."
        }
    }

    fun exportRevisionBookPdf(uri: Uri) {
        viewModelScope.launch {
            repository.exportRevisionBookPdfToUri(
                uri = uri,
                subjectFilterId = _revisionSubjectFilterId.value
            ).onSuccess { count ->
                _statusMessage.value = "Exported $count Revision Book entry(s) to PDF."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "PDF export failed."
            }
        }
    }

    // --- Stage 5: Practical & Viva OSCE Actions ---
    fun selectVivaSubjectFilter(subjectId: String?) {
        _vivaSubjectFilterId.value = subjectId
    }

    fun selectVivaCategoryFilter(category: VivaStationCategory?) {
        _vivaCategoryFilter.value = category
    }

    fun toggleVivaMastered(station: PracticalVivaStation) {
        viewModelScope.launch {
            repository.toggleVivaStationMastered(station.id, !station.isMastered)
        }
    }

    fun generateAiVivaStation(
        subject: Subject?,
        category: VivaStationCategory,
        topicOrInstrument: String
    ) {
        if (_isGeneratingViva.value) return
        viewModelScope.launch {
            _isGeneratingViva.value = true
            val result = repository.generateAiVivaStation(
                subjectId = subject?.id ?: "subj_ent",
                subjectName = subject?.name ?: "Third MBBS Practical",
                category = category,
                topicOrInstrument = topicOrInstrument
            )
            _isGeneratingViva.value = false
            result.onSuccess { station ->
                _statusMessage.value = "Added Viva station: ${station.title}"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Unable to generate Viva station."
            }
        }
    }

    // --- Stage 5: Timed Mock Theory Exam Actions ---
    fun startMockExam(preset: MockExamPreset, subject: Subject?) {
        viewModelScope.launch {
            val items = repository.buildMockExamPaper(
                subjectId = subject?.id,
                laqCount = preset.laqCount,
                saqCount = preset.saqCount,
                highYieldOnly = preset.highYieldOnly
            )
            if (items.isEmpty()) {
                _statusMessage.value = "No questions found for the selected subject yet."
                return@launch
            }
            val subjectName = subject?.name ?: "Mixed Third MBBS"
            _activeMockExam.value = ActiveMockExamSession(
                title = "${preset.label.substringBefore(" •")} — $subjectName",
                subjectId = subject?.id,
                subjectName = subjectName,
                durationMinutes = preset.durationMinutes,
                remainingSeconds = preset.durationMinutes * 60,
                isRunning = true,
                isEvaluating = false,
                currentQuestionIndex = 0,
                items = items
            )
            startCountdownTimer()
        }
    }

    private fun startCountdownTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val current = _activeMockExam.value ?: break
                if (!current.isRunning) break
                val nextSeconds = (current.remainingSeconds - 1).coerceAtLeast(0)
                _activeMockExam.value = current.copy(remainingSeconds = nextSeconds)
                if (nextSeconds == 0) {
                    finishExamAndEvaluate()
                    break
                }
            }
        }
    }

    fun selectMockExamQuestion(index: Int) {
        val current = _activeMockExam.value ?: return
        if (index in current.items.indices) {
            _activeMockExam.value = current.copy(currentQuestionIndex = index)
        }
    }

    fun updateQuestionOutline(questionId: String, outline: String) {
        val current = _activeMockExam.value ?: return
        _activeMockExam.value = current.copy(
            items = current.items.map { item ->
                if (item.questionId == questionId) item.copy(studentOutline = outline) else item
            }
        )
    }

    fun finishExamAndEvaluate() {
        timerJob?.cancel()
        val current = _activeMockExam.value ?: return
        if (current.isEvaluating) return
        viewModelScope.launch {
            val rubrics = current.items.associate { item ->
                item.questionId to repository.getMockExamEvaluationRubric(item.questionId, item.marks)
            }
            _activeMockExam.value = current.copy(
                isRunning = false,
                isEvaluating = true,
                currentQuestionIndex = 0,
                rubrics = rubrics
            )
        }
    }

    fun toggleRubricHeading(questionId: String, heading: String) {
        val current = _activeMockExam.value ?: return
        val rubric = current.rubrics[questionId]
        val updatedItems = current.items.map { item ->
            if (item.questionId != questionId) {
                item
            } else {
                val updatedChecked = if (heading in item.checkedHeadings) {
                    item.checkedHeadings - heading
                } else {
                    item.checkedHeadings + heading
                }
                val suggested = computeSuggestedSelfScore(
                    marks = item.marks,
                    checkedCount = updatedChecked.size,
                    totalHeadings = rubric?.expectedHeadings?.size ?: 4,
                    diagramChecked = item.diagramChecked,
                    hasDiagramExpectation = rubric?.expectedDiagrams?.isNotEmpty() == true
                )
                item.copy(
                    checkedHeadings = updatedChecked,
                    selfScoreOutOfMarks = suggested
                )
            }
        }
        _activeMockExam.value = current.copy(items = updatedItems)
    }

    fun toggleRubricDiagram(questionId: String) {
        val current = _activeMockExam.value ?: return
        val rubric = current.rubrics[questionId]
        val updatedItems = current.items.map { item ->
            if (item.questionId != questionId) {
                item
            } else {
                val nextDiagramChecked = !item.diagramChecked
                val suggested = computeSuggestedSelfScore(
                    marks = item.marks,
                    checkedCount = item.checkedHeadings.size,
                    totalHeadings = rubric?.expectedHeadings?.size ?: 4,
                    diagramChecked = nextDiagramChecked,
                    hasDiagramExpectation = rubric?.expectedDiagrams?.isNotEmpty() == true
                )
                item.copy(
                    diagramChecked = nextDiagramChecked,
                    selfScoreOutOfMarks = suggested
                )
            }
        }
        _activeMockExam.value = current.copy(items = updatedItems)
    }

    fun setQuestionSelfScore(questionId: String, score: Int) {
        val current = _activeMockExam.value ?: return
        _activeMockExam.value = current.copy(
            items = current.items.map { item ->
                if (item.questionId == questionId) {
                    item.copy(selfScoreOutOfMarks = score.coerceIn(0, item.marks))
                } else {
                    item
                }
            }
        )
    }

    fun submitMockExamAttempt() {
        val current = _activeMockExam.value ?: return
        viewModelScope.launch {
            repository.saveTimedExamAttempt(
                title = current.title,
                subjectId = current.subjectId,
                subjectName = current.subjectName,
                durationMinutes = current.durationMinutes,
                items = current.items
            ).onSuccess {
                _activeMockExam.value = null
                _statusMessage.value = "Mock exam saved (${current.scoredMarks}/${current.totalMarks} marks)."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Unable to save mock exam attempt."
            }
        }
    }

    fun discardMockExam() {
        timerJob?.cancel()
        _activeMockExam.value = null
    }

    private fun computeSuggestedSelfScore(
        marks: Int,
        checkedCount: Int,
        totalHeadings: Int,
        diagramChecked: Boolean,
        hasDiagramExpectation: Boolean
    ): Int {
        val headingWeight = if (hasDiagramExpectation) 0.8f else 1.0f
        val diagramWeight = if (hasDiagramExpectation) 0.2f else 0.0f
        val headingRatio = if (totalHeadings > 0) {
            (checkedCount.toFloat() / totalHeadings.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val diagramRatio = if (diagramChecked) 1f else 0f
        return ((headingRatio * headingWeight + diagramRatio * diagramWeight) * marks)
            .roundToInt()
            .coerceIn(0, marks)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val initialTabName: String,
        private val repository: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudyHubViewModel(initialTabName, repository) as T
        }
    }
}
