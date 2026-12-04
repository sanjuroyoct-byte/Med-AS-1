package com.example.ui.neetpg

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MedAsLearningDao
import com.example.data.local.NeetPgMockAttemptEntity
import com.example.data.local.NeetPgQuestionAttemptEntity
import com.example.data.local.StudySessionLogEntity
import com.example.data.neetpg.NeetPgBankProvider
import com.example.data.neetpg.NeetPgQuestion
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class NeetPgTab(val label: String) {
    PRACTICE("Practice Q-Bank"),
    MOCK_TEST("Timed Mock"),
    HISTORY("Mock History")
}

data class NeetPgMockSession(
    val id: String,
    val subjectFilter: String,
    val questions: List<NeetPgQuestion>,
    val currentIndex: Int = 0,
    val selectedAnswers: Map<Int, Int> = emptyMap(),
    val totalDurationSeconds: Int,
    val remainingSeconds: Int,
    val startedAtEpochMs: Long,
    val isSubmitted: Boolean = false,
    val resultAttempt: NeetPgMockAttemptEntity? = null
)

data class NeetPgUiState(
    val selectedTab: NeetPgTab = NeetPgTab.PRACTICE,
    val selectedSubject: String = "All Subjects",
    val pyqOnly: Boolean = false,
    val clinicalOnly: Boolean = false,
    val filteredQuestions: List<NeetPgQuestion> = NeetPgBankProvider.questions,
    val practiceAttempts: Map<String, NeetPgQuestionAttemptEntity> = emptyMap(),
    val mockHistory: List<NeetPgMockAttemptEntity> = emptyList(),
    val mockSession: NeetPgMockSession? = null
) {
    val attemptedCount: Int get() = practiceAttempts.size
    val correctCount: Int get() = practiceAttempts.values.count { it.isCorrect }
    val accuracyPercent: Int
        get() = if (practiceAttempts.isEmpty()) 0 else (correctCount * 100) / practiceAttempts.size
}

class NeetPgViewModel(
    private val learningDao: MedAsLearningDao
) : ViewModel() {

    private val selectedTabFlow = MutableStateFlow(NeetPgTab.PRACTICE)
    private val selectedSubjectFlow = MutableStateFlow("All Subjects")
    private val pyqOnlyFlow = MutableStateFlow(false)
    private val clinicalOnlyFlow = MutableStateFlow(false)
    private val mockSessionFlow = MutableStateFlow<NeetPgMockSession?>(null)

    private var timerJob: Job? = null
    private var practiceLogsSinceLastSave = 0

    private val filterBundleFlow = combine(
        selectedTabFlow,
        selectedSubjectFlow,
        pyqOnlyFlow,
        clinicalOnlyFlow
    ) { tab, subject, pyq, clinical ->
        FilterState(tab, subject, pyq, clinical)
    }

    val uiState: StateFlow<NeetPgUiState> = combine(
        filterBundleFlow,
        learningDao.observeNeetPgQuestionAttempts(),
        learningDao.observeNeetPgMockAttempts(),
        mockSessionFlow
    ) { filter, attempts, mocks, session ->
        val filtered = NeetPgBankProvider.questions.filter { q ->
            val subjectOk = filter.subject == "All Subjects" || q.subjectName.equals(filter.subject, ignoreCase = true)
            val pyqOk = !filter.pyqOnly || q.isPyq
            val clinicalOk = !filter.clinicalOnly || q.isClinicalVignette
            subjectOk && pyqOk && clinicalOk
        }
        NeetPgUiState(
            selectedTab = filter.tab,
            selectedSubject = filter.subject,
            pyqOnly = filter.pyqOnly,
            clinicalOnly = filter.clinicalOnly,
            filteredQuestions = filtered,
            practiceAttempts = attempts.associateBy { it.questionId },
            mockHistory = mocks,
            mockSession = session
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NeetPgUiState()
    )

    fun selectTab(tab: NeetPgTab) {
        selectedTabFlow.value = tab
    }

    fun selectSubject(subject: String) {
        selectedSubjectFlow.value = subject
    }

    fun togglePyqOnly() {
        pyqOnlyFlow.value = !pyqOnlyFlow.value
    }

    fun toggleClinicalOnly() {
        clinicalOnlyFlow.value = !clinicalOnlyFlow.value
    }

    fun submitPracticeAnswer(question: NeetPgQuestion, selectedOption: Int) {
        val now = System.currentTimeMillis()
        val isCorrect = selectedOption == question.correctIndex
        viewModelScope.launch {
            learningDao.upsertNeetPgQuestionAttempt(
                NeetPgQuestionAttemptEntity(
                    questionId = question.id,
                    subjectName = question.subjectName,
                    topicTag = question.topicTag,
                    selectedOption = selectedOption,
                    isCorrect = isCorrect,
                    timeSpentSec = 45,
                    attemptedAtEpochMs = now,
                    synced = false
                )
            )
            practiceLogsSinceLastSave += 1
            if (practiceLogsSinceLastSave >= 3) {
                practiceLogsSinceLastSave = 0
                learningDao.insertStudySessionLog(
                    StudySessionLogEntity(
                        id = UUID.randomUUID().toString(),
                        moduleType = "NEET_PG_MCQ",
                        subjectName = question.subjectName,
                        durationMinutes = 5,
                        loggedDateEpochDay = now / 86_400_000L,
                        createdAtEpochMs = now,
                        synced = false
                    )
                )
            }
        }
    }

    fun startTimedMock(subjectFilter: String, desiredCount: Int) {
        timerJob?.cancel()
        val pool = NeetPgBankProvider.questions.filter { q ->
            subjectFilter == "All Subjects" || q.subjectName.equals(subjectFilter, ignoreCase = true)
        }
        if (pool.isEmpty()) return

        val picked = pool.shuffled().take(desiredCount.coerceIn(1, pool.size))
        val durationSec = picked.size * 60 // 1 min per MCQ (NEET-PG pacing)
        val session = NeetPgMockSession(
            id = UUID.randomUUID().toString(),
            subjectFilter = subjectFilter,
            questions = picked,
            currentIndex = 0,
            selectedAnswers = emptyMap(),
            totalDurationSeconds = durationSec,
            remainingSeconds = durationSec,
            startedAtEpochMs = System.currentTimeMillis(),
            isSubmitted = false
        )
        mockSessionFlow.value = session
        selectedTabFlow.value = NeetPgTab.MOCK_TEST
        startTimer()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = mockSessionFlow.value ?: break
                if (current.isSubmitted) break
                val nextRemaining = (current.remainingSeconds - 1).coerceAtLeast(0)
                mockSessionFlow.value = current.copy(remainingSeconds = nextRemaining)
                if (nextRemaining == 0) {
                    submitTimedMock()
                    break
                }
            }
        }
    }

    fun selectMockOption(questionIndex: Int, optionIndex: Int) {
        val current = mockSessionFlow.value ?: return
        if (current.isSubmitted) return
        val updated = current.selectedAnswers.toMutableMap().apply {
            put(questionIndex, optionIndex)
        }
        mockSessionFlow.value = current.copy(selectedAnswers = updated)
    }

    fun clearMockOption(questionIndex: Int) {
        val current = mockSessionFlow.value ?: return
        if (current.isSubmitted) return
        val updated = current.selectedAnswers.toMutableMap().apply {
            remove(questionIndex)
        }
        mockSessionFlow.value = current.copy(selectedAnswers = updated)
    }

    fun jumpToMockQuestion(index: Int) {
        val current = mockSessionFlow.value ?: return
        if (index in current.questions.indices) {
            mockSessionFlow.value = current.copy(currentIndex = index)
        }
    }

    fun submitTimedMock() {
        val current = mockSessionFlow.value ?: return
        if (current.isSubmitted) return
        timerJob?.cancel()

        var correct = 0
        var wrong = 0
        var skipped = 0
        current.questions.forEachIndexed { idx, question ->
            val selected = current.selectedAnswers[idx]
            when {
                selected == null -> skipped++
                selected == question.correctIndex -> correct++
                else -> wrong++
            }
        }
        val scoreMarks = (correct * 4) - wrong
        val maxMarks = current.questions.size * 4
        val elapsedSeconds = (current.totalDurationSeconds - current.remainingSeconds).coerceAtLeast(60)
        val durationMins = (elapsedSeconds / 60).coerceAtLeast(1)
        val now = System.currentTimeMillis()

        val attempt = NeetPgMockAttemptEntity(
            id = current.id,
            modeTitle = "NEET-PG ${current.questions.size}Q Timed Mock",
            subjectFilter = current.subjectFilter,
            totalQuestions = current.questions.size,
            correctCount = correct,
            wrongCount = wrong,
            skippedCount = skipped,
            scoreMarks = scoreMarks,
            maxMarks = maxMarks,
            durationMinutes = durationMins,
            completedAtEpochMs = now,
            synced = false
        )

        mockSessionFlow.value = current.copy(
            isSubmitted = true,
            resultAttempt = attempt
        )

        viewModelScope.launch {
            learningDao.upsertNeetPgMockAttempt(attempt)
            current.questions.forEachIndexed { idx, q ->
                val sel = current.selectedAnswers[idx]
                if (sel != null) {
                    learningDao.upsertNeetPgQuestionAttempt(
                        NeetPgQuestionAttemptEntity(
                            questionId = q.id,
                            subjectName = q.subjectName,
                            topicTag = q.topicTag,
                            selectedOption = sel,
                            isCorrect = sel == q.correctIndex,
                            timeSpentSec = (elapsedSeconds / current.questions.size.coerceAtLeast(1)).coerceAtLeast(15),
                            attemptedAtEpochMs = now,
                            synced = false
                        )
                    )
                }
            }
            learningDao.insertStudySessionLog(
                StudySessionLogEntity(
                    id = UUID.randomUUID().toString(),
                    moduleType = "NEET_PG_MOCK",
                    subjectName = current.subjectFilter,
                    durationMinutes = durationMins,
                    loggedDateEpochDay = now / 86_400_000L,
                    createdAtEpochMs = now,
                    synced = false
                )
            )
        }
    }

    fun dismissMockSession() {
        timerJob?.cancel()
        mockSessionFlow.value = null
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }

    private data class FilterState(
        val tab: NeetPgTab,
        val subject: String,
        val pyqOnly: Boolean,
        val clinicalOnly: Boolean
    )

    class Factory(
        private val learningDao: MedAsLearningDao
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NeetPgViewModel(learningDao) as T
        }
    }
}
