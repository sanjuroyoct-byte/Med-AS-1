package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.analytics.AnalyticsAggregator
import com.example.data.analytics.MedAsAnalyticsSnapshot
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsLearningDao
import com.example.data.offline.NetworkConnectivityMonitor
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AcademicYear
import com.example.domain.model.CoverageOverview
import com.example.domain.model.Stage4StudySummary
import com.example.domain.model.StudentPreferences
import com.example.domain.model.Subject
import com.example.domain.model.ThemeMode
import com.example.domain.model.UiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
    val stage4Summary: Stage4StudySummary,
    val analytics: MedAsAnalyticsSnapshot,
    val isOnline: Boolean
)

class HomeViewModel(
    private val repository: SyllabusRepository,
    private val dao: MedAsDao? = null,
    private val learningDao: MedAsLearningDao? = null,
    private val networkMonitor: NetworkConnectivityMonitor? = null
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureOfficialTmBanksImported()
        }
    }

    private val baseDataFlow = combine(
        repository.studentPreferences,
        repository.academicYears,
        repository.coverageOverview,
        repository.stage4StudySummary,
        @OptIn(ExperimentalCoroutinesApi::class)
        repository.studentPreferences.flatMapLatest { prefs ->
            repository.observeSubjectsByYear(prefs.activeYearId)
        }
    ) { prefs, years, coverage, stage4Summary, subjects ->
        BaseDashboardBundle(prefs, years, coverage, stage4Summary, subjects)
    }

    private val extraActivityFlow = if (dao != null && learningDao != null) {
        combine(
            dao.observeFlashcards(),
            dao.observeTimedExamAttempts(),
            learningDao.observeNeetPgQuestionAttempts(),
            learningDao.observeNeetPgMockAttempts(),
            learningDao.observeClinicalCaseProgress()
        ) { cards, theoryMocks, pgAttempts, pgMocks, cases ->
            ExtraActivityPartA(cards, theoryMocks, pgAttempts, pgMocks, cases)
        }
    } else {
        MutableStateFlow(ExtraActivityPartA())
    }

    private val extraActivityPartBFlow = if (learningDao != null) {
        combine(
            learningDao.observeSpotterAttempts(),
            learningDao.observePharmaMastery(),
            learningDao.observeStudySessionLogs(),
            learningDao.observeRecentSmartNotes(10),
            networkMonitor?.isOnline ?: MutableStateFlow(true)
        ) { spotters, pharma, logs, recentNotes, online ->
            ExtraActivityPartB(spotters, pharma, logs, recentNotes, online)
        }
    } else {
        MutableStateFlow(ExtraActivityPartB(isOnline = networkMonitor?.isOnline?.value ?: true))
    }

    val uiState: StateFlow<UiState<HomeDashboardData>> = combine(
        baseDataFlow,
        extraActivityFlow,
        extraActivityPartBFlow
    ) { base, partA, partB ->
        val activeYear = base.years.firstOrNull { it.id == base.prefs.activeYearId }
            ?: base.years.firstOrNull()
        val analytics = AnalyticsAggregator.compute(
            preferences = base.prefs,
            subjects = base.subjects,
            coverage = base.coverage,
            stage4Summary = base.stage4Summary,
            flashcards = partA.flashcards,
            theoryMocks = partA.theoryMocks,
            neetPgAttempts = partA.neetPgAttempts,
            neetPgMocks = partA.neetPgMocks,
            clinicalProgress = partA.clinicalProgress,
            spotterAttempts = partB.spotterAttempts,
            pharmaMastery = partB.pharmaMastery,
            studyLogs = partB.studyLogs,
            recentNotes = partB.recentNotes
        )
        HomeDashboardData(
            preferences = base.prefs,
            academicYears = base.years,
            activeYear = activeYear,
            activeSubjects = base.subjects,
            coverage = base.coverage,
            stage4Summary = base.stage4Summary,
            analytics = analytics,
            isOnline = partB.isOnline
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
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
        }
        viewModelScope.launch {
            repository.updateThemeMode(next)
        }
    }

    private data class BaseDashboardBundle(
        val prefs: StudentPreferences,
        val years: List<AcademicYear>,
        val coverage: CoverageOverview,
        val stage4Summary: Stage4StudySummary,
        val subjects: List<Subject>
    )

    private data class ExtraActivityPartA(
        val flashcards: List<com.example.data.local.FlashcardEntity> = emptyList(),
        val theoryMocks: List<com.example.data.local.TimedExamAttemptEntity> = emptyList(),
        val neetPgAttempts: List<com.example.data.local.NeetPgQuestionAttemptEntity> = emptyList(),
        val neetPgMocks: List<com.example.data.local.NeetPgMockAttemptEntity> = emptyList(),
        val clinicalProgress: List<com.example.data.local.ClinicalCaseProgressEntity> = emptyList()
    )

    private data class ExtraActivityPartB(
        val spotterAttempts: List<com.example.data.local.SpotterAttemptEntity> = emptyList(),
        val pharmaMastery: List<com.example.data.local.PharmaMasteryEntity> = emptyList(),
        val studyLogs: List<com.example.data.local.StudySessionLogEntity> = emptyList(),
        val recentNotes: List<com.example.data.local.SmartExamNoteEntity> = emptyList(),
        val isOnline: Boolean = true
    )

    class Factory(
        private val repository: SyllabusRepository,
        private val dao: MedAsDao? = null,
        private val learningDao: MedAsLearningDao? = null,
        private val networkMonitor: NetworkConnectivityMonitor? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(repository, dao, learningDao, networkMonitor) as T
        }
    }
}
