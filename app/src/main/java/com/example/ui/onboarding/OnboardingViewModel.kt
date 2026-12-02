package com.example.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AcademicYear
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OnboardingUiState(
    val studentName: String = "",
    val universityName: String = "",
    val selectedYearId: String = "year_3",
    val dailyTargetHours: Int = 4,
    val selectedMarks: ExamMarksOption = ExamMarksOption.FIVE,
    val selectedThemeMode: ThemeMode = ThemeMode.SYSTEM,
    val nameError: String? = null,
    val isSaving: Boolean = false,
    val saveError: String? = null
)

class OnboardingViewModel(
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    val academicYears: StateFlow<List<AcademicYear>> = repository.academicYears
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            val existing = repository.studentPreferences.first()
            _uiState.update {
                it.copy(
                    studentName = existing.studentName,
                    universityName = existing.universityName,
                    selectedYearId = existing.activeYearId,
                    dailyTargetHours = existing.dailyTargetHours,
                    selectedMarks = existing.defaultMarks,
                    selectedThemeMode = existing.themeMode
                )
            }
        }
    }

    fun onNameChanged(name: String) {
        _uiState.update { it.copy(studentName = name, nameError = null, saveError = null) }
    }

    fun onUniversityChanged(university: String) {
        _uiState.update { it.copy(universityName = university, saveError = null) }
    }

    fun onYearSelected(yearId: String) {
        _uiState.update { it.copy(selectedYearId = yearId, saveError = null) }
    }

    fun onDailyTargetChanged(hours: Int) {
        _uiState.update { it.copy(dailyTargetHours = hours.coerceIn(1, 12)) }
    }

    fun onMarksSelected(marksOption: ExamMarksOption) {
        _uiState.update { it.copy(selectedMarks = marksOption) }
    }

    fun onThemeSelected(themeMode: ThemeMode) {
        _uiState.update { it.copy(selectedThemeMode = themeMode) }
        viewModelScope.launch {
            repository.updateThemeMode(themeMode)
        }
    }

    fun submitOnboarding(onComplete: () -> Unit) {
        val current = _uiState.value
        if (current.studentName.trim().isEmpty()) {
            _uiState.update {
                it.copy(nameError = "Please enter your name or study alias to personalize your workspace.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveError = null) }
            runCatching {
                repository.completeOnboarding(
                    studentName = current.studentName,
                    universityName = current.universityName,
                    activeYearId = current.selectedYearId,
                    dailyTargetHours = current.dailyTargetHours,
                    defaultMarks = current.selectedMarks,
                    themeMode = current.selectedThemeMode
                )
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false) }
                onComplete()
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = throwable.message ?: "Unable to save preferences."
                    )
                }
            }
        }
    }

    class Factory(private val repository: SyllabusRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OnboardingViewModel(repository) as T
        }
    }
}
