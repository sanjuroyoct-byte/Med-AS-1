package com.example.ui.clinical

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.clinical.ClinicalCaseProvider
import com.example.data.clinical.ClinicalCaseScenario
import com.example.data.local.ClinicalCaseProgressEntity
import com.example.data.local.MedAsLearningDao
import com.example.data.local.StudySessionLogEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class ActiveClinicalRun(
    val scenario: ClinicalCaseScenario,
    val stageIndex: Int = 0,
    val selectedOptions: Map<Int, Int> = emptyMap(),
    val isFinished: Boolean = false
) {
    val correctCount: Int
        get() = scenario.stages.indices.count { idx ->
            selectedOptions[idx] == scenario.stages[idx].correctIndex
        }
    val scorePercent: Int
        get() = if (scenario.stages.isEmpty()) 0 else (correctCount * 100) / scenario.stages.size
}

data class ClinicalCasesUiState(
    val cases: List<ClinicalCaseScenario> = ClinicalCaseProvider.cases,
    val progressByCaseId: Map<String, ClinicalCaseProgressEntity> = emptyMap(),
    val selectedSubject: String = "All",
    val activeRun: ActiveClinicalRun? = null
) {
    val completedCasesCount: Int get() = progressByCaseId.values.count { it.isCompleted }
    val subjects: List<String> get() = listOf("All") + cases.map { it.subjectName }.distinct().sorted()
}

class ClinicalCasesViewModel(
    private val learningDao: MedAsLearningDao
) : ViewModel() {

    private val selectedSubjectFlow = MutableStateFlow("All")
    private val activeRunFlow = MutableStateFlow<ActiveClinicalRun?>(null)

    val uiState: StateFlow<ClinicalCasesUiState> = combine(
        learningDao.observeClinicalCaseProgress(),
        selectedSubjectFlow,
        activeRunFlow
    ) { progressList, subject, activeRun ->
        val filtered = ClinicalCaseProvider.cases.filter {
            subject == "All" || it.subjectName.equals(subject, ignoreCase = true)
        }
        ClinicalCasesUiState(
            cases = filtered,
            progressByCaseId = progressList.associateBy { it.caseId },
            selectedSubject = subject,
            activeRun = activeRun
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ClinicalCasesUiState()
    )

    fun selectSubject(subject: String) {
        selectedSubjectFlow.value = subject
    }

    fun startCase(scenario: ClinicalCaseScenario) {
        activeRunFlow.value = ActiveClinicalRun(scenario = scenario)
    }

    fun selectOptionForCurrentStage(optionIndex: Int) {
        val run = activeRunFlow.value ?: return
        if (run.selectedOptions.containsKey(run.stageIndex)) return
        val updated = run.selectedOptions.toMutableMap().apply {
            put(run.stageIndex, optionIndex)
        }
        activeRunFlow.value = run.copy(selectedOptions = updated)

        val now = System.currentTimeMillis()
        viewModelScope.launch {
            learningDao.upsertClinicalCaseProgress(
                ClinicalCaseProgressEntity(
                    caseId = run.scenario.id,
                    subjectName = run.scenario.subjectName,
                    currentStep = run.stageIndex + 1,
                    isCompleted = false,
                    scorePercent = run.copy(selectedOptions = updated).scorePercent,
                    updatedAtEpochMs = now
                )
            )
        }
    }

    fun advanceOrFinishCase() {
        val run = activeRunFlow.value ?: return
        val nextIndex = run.stageIndex + 1
        if (nextIndex < run.scenario.stages.size) {
            activeRunFlow.value = run.copy(stageIndex = nextIndex)
        } else {
            val finishedRun = run.copy(isFinished = true)
            activeRunFlow.value = finishedRun
            val now = System.currentTimeMillis()
            viewModelScope.launch {
                learningDao.upsertClinicalCaseProgress(
                    ClinicalCaseProgressEntity(
                        caseId = run.scenario.id,
                        subjectName = run.scenario.subjectName,
                        currentStep = run.scenario.stages.size,
                        isCompleted = true,
                        scorePercent = finishedRun.scorePercent,
                        updatedAtEpochMs = now
                    )
                )
                learningDao.insertStudySessionLog(
                    StudySessionLogEntity(
                        id = UUID.randomUUID().toString(),
                        moduleType = "CLINICAL_CASE",
                        subjectName = run.scenario.subjectName,
                        durationMinutes = 10,
                        loggedDateEpochDay = now / 86_400_000L,
                        createdAtEpochMs = now,
                        synced = false
                    )
                )
            }
        }
    }

    fun closeActiveCase() {
        activeRunFlow.value = null
    }

    class Factory(
        private val learningDao: MedAsLearningDao
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ClinicalCasesViewModel(learningDao) as T
        }
    }
}
