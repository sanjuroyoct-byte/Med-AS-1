package com.example.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.analytics.AnalyticsAggregator
import com.example.data.analytics.MedAsAnalyticsSnapshot
import com.example.data.local.MedAsDao
import com.example.data.local.MedAsLearningDao
import com.example.data.local.StudySessionLogEntity
import com.example.data.repository.SyllabusRepository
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
import java.util.UUID

data class AnalyticsUiData(
    val dailyTargetHours: Int,
    val subjectNames: List<String>,
    val snapshot: MedAsAnalyticsSnapshot
)

class AnalyticsViewModel(
    private val repository: SyllabusRepository,
    private val dao: MedAsDao,
    private val learningDao: MedAsLearningDao,
    private val academicDao: com.example.data.local.AcademicAssessmentDao? = null
) : ViewModel() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val coreFlow = combine(
        repository.studentPreferences,
        repository.coverageOverview,
        repository.stage4StudySummary,
        repository.studentPreferences.flatMapLatest { prefs ->
            repository.observeSubjectsByYear(prefs.activeYearId)
        }
    ) { prefs, coverage, stage4Summary, subjects ->
        CoreBundle(prefs, coverage, stage4Summary, subjects)
    }

    private val localMetricsFlow = combine(
        dao.observeFlashcards(),
        dao.observeTimedExamAttempts(),
        learningDao.observeNeetPgQuestionAttempts(),
        learningDao.observeNeetPgMockAttempts(),
        learningDao.observeClinicalCaseProgress()
    ) { cards, theoryMocks, pgAttempts, pgMocks, cases ->
        LocalBundleA(cards, theoryMocks, pgAttempts, pgMocks, cases)
    }

    private val activityMetricsFlow = combine(
        learningDao.observeSpotterAttempts(),
        learningDao.observePharmaMastery(),
        learningDao.observeStudySessionLogs(),
        learningDao.observeRecentSmartNotes(10)
    ) { spotters, pharma, logs, notes ->
        LocalBundleB(spotters, pharma, logs, notes)
    }

    private val academicMetricsFlow = combine(
        academicDao?.observeAllScheduleTopics() ?: kotlinx.coroutines.flow.flowOf(emptyList()),
        academicDao?.observeAllSubmissions() ?: kotlinx.coroutines.flow.flowOf(emptyList())
    ) { topics, submissions ->
        topics to submissions
    }

    val uiState: StateFlow<UiState<AnalyticsUiData>> = combine(
        coreFlow,
        localMetricsFlow,
        activityMetricsFlow,
        academicMetricsFlow
    ) { core, partA, partB, academicPair ->
        val snapshot = AnalyticsAggregator.compute(
            preferences = core.prefs,
            subjects = core.subjects,
            coverage = core.coverage,
            stage4Summary = core.stage4Summary,
            flashcards = partA.flashcards,
            theoryMocks = partA.theoryMocks,
            neetPgAttempts = partA.neetPgAttempts,
            neetPgMocks = partA.neetPgMocks,
            clinicalProgress = partA.clinicalProgress,
            spotterAttempts = partB.spotters,
            pharmaMastery = partB.pharma,
            studyLogs = partB.logs,
            recentNotes = partB.notes,
            scheduleTopics = academicPair.first,
            publishedAssessments = academicPair.second
        )
        AnalyticsUiData(
            dailyTargetHours = core.prefs.dailyTargetHours,
            subjectNames = core.subjects.map { it.name }.ifEmpty {
                listOf("ENT", "Ophthalmology", "FMT", "Community Medicine", "General Medicine", "Surgery")
            },
            snapshot = snapshot
        )
    }
        .map<AnalyticsUiData, UiState<AnalyticsUiData>> { UiState.Success(it) }
        .catch { e -> emit(UiState.Error(e.message ?: "Unable to compute analytics.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun logStudySession(
        moduleType: String,
        subjectName: String,
        durationMinutes: Int
    ) {
        val safeMins = durationMinutes.coerceIn(5, 720)
        val now = System.currentTimeMillis()
        val epochDay = now / 86_400_000L
        viewModelScope.launch {
            learningDao.insertStudySessionLog(
                StudySessionLogEntity(
                    id = UUID.randomUUID().toString(),
                    moduleType = moduleType.ifBlank { "SELF_STUDY" },
                    subjectName = subjectName.trim().ifBlank { "General MBBS" },
                    durationMinutes = safeMins,
                    loggedDateEpochDay = epochDay,
                    createdAtEpochMs = now,
                    synced = false
                )
            )
        }
    }

    private data class CoreBundle(
        val prefs: com.example.domain.model.StudentPreferences,
        val coverage: com.example.domain.model.CoverageOverview,
        val stage4Summary: com.example.domain.model.Stage4StudySummary,
        val subjects: List<com.example.domain.model.Subject>
    )

    private data class LocalBundleA(
        val flashcards: List<com.example.data.local.FlashcardEntity>,
        val theoryMocks: List<com.example.data.local.TimedExamAttemptEntity>,
        val neetPgAttempts: List<com.example.data.local.NeetPgQuestionAttemptEntity>,
        val neetPgMocks: List<com.example.data.local.NeetPgMockAttemptEntity>,
        val clinicalProgress: List<com.example.data.local.ClinicalCaseProgressEntity>
    )

    private data class LocalBundleB(
        val spotters: List<com.example.data.local.SpotterAttemptEntity>,
        val pharma: List<com.example.data.local.PharmaMasteryEntity>,
        val logs: List<com.example.data.local.StudySessionLogEntity>,
        val notes: List<com.example.data.local.SmartExamNoteEntity>
    )

    class Factory(
        private val repository: SyllabusRepository,
        private val dao: MedAsDao,
        private val learningDao: MedAsLearningDao,
        private val academicDao: com.example.data.local.AcademicAssessmentDao? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AnalyticsViewModel(repository, dao, learningDao, academicDao) as T
        }
    }
}
