package com.example.ui.spotters

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MedAsLearningDao
import com.example.data.local.SpotterAttemptEntity
import com.example.data.local.StudySessionLogEntity
import com.example.data.spotters.MedicalSpotterItem
import com.example.data.spotters.MedicalSpotterProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

enum class SpottersTab(val label: String) {
    ATLAS("Spotter Atlas"),
    QUIZ("Identification Quiz")
}

data class MedicalSpottersUiState(
    val selectedTab: SpottersTab = SpottersTab.ATLAS,
    val selectedCategory: String = "All",
    val categories: List<String> = listOf("All") + MedicalSpotterProvider.spotters.map { it.category }.distinct(),
    val items: List<MedicalSpotterItem> = MedicalSpotterProvider.spotters,
    val attemptsBySpotterId: Map<String, SpotterAttemptEntity> = emptyMap(),
    val quizSelections: Map<String, Int> = emptyMap()
) {
    val solvedCount: Int get() = attemptsBySpotterId.size
    val correctCount: Int get() = attemptsBySpotterId.values.count { it.isCorrect }
}

class MedicalSpottersViewModel(
    private val learningDao: MedAsLearningDao
) : ViewModel() {

    private val tabFlow = MutableStateFlow(SpottersTab.ATLAS)
    private val categoryFlow = MutableStateFlow("All")
    private val quizSelectionsFlow = MutableStateFlow<Map<String, Int>>(emptyMap())
    private var answeredSinceLog = 0

    val uiState: StateFlow<MedicalSpottersUiState> = combine(
        tabFlow,
        categoryFlow,
        learningDao.observeSpotterAttempts(),
        quizSelectionsFlow
    ) { tab, category, attempts, selections ->
        val filtered = MedicalSpotterProvider.spotters.filter {
            category == "All" || it.category.equals(category, ignoreCase = true)
        }
        MedicalSpottersUiState(
            selectedTab = tab,
            selectedCategory = category,
            items = filtered,
            attemptsBySpotterId = attempts.associateBy { it.spotterId },
            quizSelections = selections
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MedicalSpottersUiState()
    )

    fun selectTab(tab: SpottersTab) {
        tabFlow.value = tab
    }

    fun selectCategory(category: String) {
        categoryFlow.value = category
    }

    fun submitSpotterGuess(item: MedicalSpotterItem, optionIndex: Int) {
        val currentMap = quizSelectionsFlow.value.toMutableMap()
        currentMap[item.id] = optionIndex
        quizSelectionsFlow.value = currentMap

        val now = System.currentTimeMillis()
        val isCorrect = optionIndex == item.correctIndex
        viewModelScope.launch {
            learningDao.upsertSpotterAttempt(
                SpotterAttemptEntity(
                    spotterId = item.id,
                    category = item.category,
                    isCorrect = isCorrect,
                    attemptedAtEpochMs = now
                )
            )
            answeredSinceLog += 1
            if (answeredSinceLog >= 3) {
                answeredSinceLog = 0
                learningDao.insertStudySessionLog(
                    StudySessionLogEntity(
                        id = UUID.randomUUID().toString(),
                        moduleType = "MEDICAL_SPOTTERS",
                        subjectName = item.subjectName,
                        durationMinutes = 5,
                        loggedDateEpochDay = now / 86_400_000L,
                        createdAtEpochMs = now,
                        synced = false
                    )
                )
            }
        }
    }

    fun resetQuizSelection(spotterId: String) {
        quizSelectionsFlow.value = quizSelectionsFlow.value.toMutableMap().apply {
            remove(spotterId)
        }
    }

    class Factory(
        private val learningDao: MedAsLearningDao
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MedicalSpottersViewModel(learningDao) as T
        }
    }
}
