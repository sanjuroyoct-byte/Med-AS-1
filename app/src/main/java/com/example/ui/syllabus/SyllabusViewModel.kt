package com.example.ui.syllabus

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AcademicYear
import com.example.domain.model.Subject
import com.example.domain.model.UiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SyllabusUiData(
    val years: List<AcademicYear>,
    val selectedYearId: String,
    val searchQuery: String,
    val subjects: List<Subject>
)

data class AddSubjectDialogState(
    val isOpen: Boolean = false,
    val name: String = "",
    val shortCode: String = "",
    val description: String = "",
    val isTmSupported: Boolean = false,
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

class SyllabusViewModel(
    private val repository: SyllabusRepository
) : ViewModel() {

    private val selectedYearId = MutableStateFlow("year_3")
    private val searchQuery = MutableStateFlow("")

    private val _dialogState = MutableStateFlow(AddSubjectDialogState())
    val dialogState: StateFlow<AddSubjectDialogState> = _dialogState.asStateFlow()

    init {
        viewModelScope.launch {
            val prefs = repository.studentPreferences.first()
            selectedYearId.value = prefs.activeYearId
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<UiState<SyllabusUiData>> = combine(
        repository.academicYears,
        selectedYearId,
        searchQuery,
        selectedYearId.flatMapLatest { yearId -> repository.observeSubjectsByYear(yearId) }
    ) { years, yearId, query, subjects ->
        val filtered = if (query.isBlank()) {
            subjects
        } else {
            subjects.filter {
                it.name.contains(query, ignoreCase = true) ||
                    it.shortCode.contains(query, ignoreCase = true) ||
                    it.description.contains(query, ignoreCase = true)
            }
        }
        SyllabusUiData(
            years = years,
            selectedYearId = yearId,
            searchQuery = query,
            subjects = filtered
        )
    }
        .map<SyllabusUiData, UiState<SyllabusUiData>> { UiState.Success(it) }
        .catch { e -> emit(UiState.Error(e.message ?: "Unable to load syllabus.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun selectYear(yearId: String) {
        selectedYearId.value = yearId
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun openAddSubjectDialog() {
        _dialogState.value = AddSubjectDialogState(
            isOpen = true,
            isTmSupported = selectedYearId.value == "year_3"
        )
    }

    fun dismissAddSubjectDialog() {
        _dialogState.value = AddSubjectDialogState(isOpen = false)
    }

    fun onSubjectNameChanged(value: String) {
        _dialogState.update { it.copy(name = value, errorMessage = null) }
    }

    fun onSubjectCodeChanged(value: String) {
        _dialogState.update { it.copy(shortCode = value.take(6), errorMessage = null) }
    }

    fun onSubjectDescriptionChanged(value: String) {
        _dialogState.update { it.copy(description = value, errorMessage = null) }
    }

    fun onSubjectTmToggled(checked: Boolean) {
        _dialogState.update { it.copy(isTmSupported = checked) }
    }

    fun saveCustomSubject() {
        val current = _dialogState.value
        if (current.name.trim().isEmpty() || current.shortCode.trim().isEmpty()) {
            _dialogState.update {
                it.copy(errorMessage = "Subject name and short code are required.")
            }
            return
        }

        viewModelScope.launch {
            _dialogState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.addCustomSubject(
                yearId = selectedYearId.value,
                name = current.name,
                shortCode = current.shortCode,
                description = current.description,
                isTmSupported = current.isTmSupported
            )
            result.onSuccess {
                _dialogState.value = AddSubjectDialogState(isOpen = false)
            }.onFailure { err ->
                _dialogState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.message ?: "Could not save subject."
                    )
                }
            }
        }
    }

    class Factory(private val repository: SyllabusRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SyllabusViewModel(repository) as T
        }
    }
}
