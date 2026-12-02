package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AcademicYear
import com.example.domain.model.CoverageOverview
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudentPreferences
import com.example.domain.model.Subject
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeDashboardData(
    val preferences: StudentPreferences,
    val academicYears: List<AcademicYear>,
    val activeYear: AcademicYear?,
    val activeSubjects: List<Subject>,
    val coverage: CoverageOverview,
    val stage4Summary: Stage4StudySummary
)

class HomeViewModel(
    private val repository: SyllabusRepository
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureOfficialTmBanksImported()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<UiState<HomeDashboardData>> = combine(
        repository.studentPreferences,
        repository.academicYears,
        repository.coverageOverview,
        repository.stage4StudySummary,
        repository.studentPreferences.flatMapLatest { prefs ->
            repository.observeSubjectsByYear(prefs.activeYearId)
        }
    ) { prefs, years, coverage, stage4Summary, subjects ->
        val activeYear = years.firstOrNull { it.id == prefs.activeYearId } ?: years.firstOrNull()
        HomeDashboardData(
            preferences = prefs,
            academicYears = years,
            activeYear = activeYear,
            activeSubjects = subjects,
            coverage = coverage,
            stage4Summary = stage4Summary
        )
    }
        .map<HomeDashboardData, UiState<HomeDashboardData>> { UiState.Success(it) }
        .catch { e -> emit(UiState.Error(e.message ?: "Failed to load dashboard.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun switchActiveYear(yearId: String) {
        viewModelScope.launch {
            repository.updateActiveYear(yearId)
        }
    }

    fun toggleQuickTheme(currentTheme: ThemeMode) {
        val next = when (currentTheme) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        viewModelScope.launch {
            repository.updateThemeMode(next)
        }
    }

    class Factory(private val repository: SyllabusRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(repository) as T
        }
    }
}
