package com.example.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AcademicYear
import com.example.domain.model.CoverageOverview
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.StudentPreferences
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsData(
    val preferences: StudentPreferences,
    val years: List<AcademicYear>,
    val totalSubjects: Int,
    val coverage: CoverageOverview
)

class SettingsViewModel(
    private val repository: SyllabusRepository
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<UiState<SettingsData>> = combine(
        repository.studentPreferences,
        repository.academicYears,
        repository.totalSubjectCount,
        repository.coverageOverview
    ) { prefs, years, subjectCount, coverage ->
        UiState.Success(
            SettingsData(
                preferences = prefs,
                years = years,
                totalSubjects = subjectCount,
                coverage = coverage
            )
        ) as UiState<SettingsData>
    }
        .catch { e -> emit(UiState.Error(e.message ?: "Unable to load settings.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun saveProfile(name: String, university: String, examLabel: String) {
        if (name.trim().isEmpty()) {
            _statusMessage.value = "Student name cannot be empty."
            return
        }
        viewModelScope.launch {
            repository.updateProfile(name, university, examLabel)
            _statusMessage.value = "Profile saved locally."
        }
    }

    fun selectActiveYear(yearId: String) {
        viewModelScope.launch {
            repository.updateActiveYear(yearId)
        }
    }

    fun updateDailyTarget(hours: Int) {
        viewModelScope.launch {
            repository.updateDailyTargetHours(hours)
        }
    }

    fun selectDefaultMarks(marksOption: ExamMarksOption) {
        viewModelScope.launch {
            repository.updateDefaultMarks(marksOption)
        }
    }

    fun selectPreferredLevel(level: ExplanationLevel) {
        viewModelScope.launch {
            repository.updatePreferredLevel(level)
        }
    }

    fun selectThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(mode)
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch {
            repository.reopenOnboarding()
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            repository.exportBackupToUri(uri)
                .onSuccess { payload ->
                    _statusMessage.value =
                        "Backup saved (${payload.smartNotes.size} notes, ${payload.flashcards.size} cards, ${payload.revisionBookEntries.size} revision items, ${payload.timedExamAttempts.size} mock exams)."
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Backup export failed."
                }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            repository.restoreBackupFromUri(uri)
                .onSuccess { summary ->
                    _statusMessage.value =
                        "Backup restored (${summary.restoredNotesCount} notes, ${summary.restoredTasksCount} tasks, ${summary.restoredFlashcardsCount} cards, ${summary.restoredRevisionEntriesCount} revision items, ${summary.restoredMockAttemptsCount} mock exams)."
                }
                .onFailure { err ->
                    _statusMessage.value = err.message ?: "Backup restore failed."
                }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    class Factory(private val repository: SyllabusRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository) as T
        }
    }
}
