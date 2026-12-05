package com.example.ui.notesstudio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.notesstudio.AiNotesStudioRepository
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.FlashcardRecallAction
import com.example.domain.model.StudentTopicMaterialProgress
import com.example.domain.model.StudioFlashcard
import com.example.domain.model.StudyMaterialPackage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StudentTopicStudyUiState(
    val scheduleTopicIdFilter: String? = null,
    val topicHeaderTitle: String = "Approved MBBS Notes & Flashcards",
    val publishedPackages: List<StudyMaterialPackage> = emptyList(),
    val selectedPackage: StudyMaterialPackage? = null,
    val flashcards: List<StudioFlashcard> = emptyList(),
    val selectedCategoryFilter: AiFlashcardCategory? = null,
    val difficultOnlyFilter: Boolean = false,
    val shuffledOrderIds: List<String> = emptyList(),
    val progressByPackageId: Map<String, StudentTopicMaterialProgress> = emptyMap(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudentTopicStudyViewModel(
    private val studentUid: String,
    private val scheduleTopicIdFilter: String?,
    private val initialTopicTitle: String?,
    private val repo: AiNotesStudioRepository
) : ViewModel() {

    private val _selectedPackageId = MutableStateFlow<String?>(null)
    private val _categoryFilter = MutableStateFlow<AiFlashcardCategory?>(null)
    private val _difficultOnly = MutableStateFlow(false)
    private val _shuffledOrderIds = MutableStateFlow<List<String>>(emptyList())
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val packagesFlow = if (!scheduleTopicIdFilter.isNullOrBlank()) {
        repo.observePublishedPackagesForScheduleTopic(scheduleTopicIdFilter)
    } else {
        repo.observePublishedPackagesForStudent()
    }

    private val activePackageIdFlow = combine(packagesFlow, _selectedPackageId) { pkgs, chosen ->
        pkgs.firstOrNull { it.packageId == chosen }?.packageId ?: pkgs.firstOrNull()?.packageId
    }

    private val cardsFlow = activePackageIdFlow.flatMapLatest { pkgId ->
        if (pkgId.isNullOrBlank()) flowOf(emptyList()) else repo.observePublishedFlashcardsForPackage(pkgId)
    }

    val uiState: StateFlow<StudentTopicStudyUiState> = combine(
        packagesFlow,
        activePackageIdFlow,
        cardsFlow,
        repo.observeStudentProgress(studentUid),
        combine(_categoryFilter, _difficultOnly, _shuffledOrderIds, _statusMessage, _errorMessage) { cat, diff, shuf, st, err ->
            FilterAndStatus(cat, diff, shuf, st, err)
        }
    ) { pkgs, activeId, cards, progressList, fs ->
        val selected = pkgs.firstOrNull { it.packageId == activeId }
        val filteredCards = cards.filter { c ->
            (fs.category == null || c.category == fs.category) &&
                (!fs.difficultOnly || c.isDifficult)
        }
        val orderedCards = if (fs.shuffledIds.isNotEmpty()) {
            val byId = filteredCards.associateBy { it.cardId }
            val shuffled = fs.shuffledIds.mapNotNull { byId[it] }
            val remaining = filteredCards.filterNot { it.cardId in fs.shuffledIds.toSet() }
            shuffled + remaining
        } else {
            // Spaced-repetition priority: difficult & due cards appear first
            filteredCards.sortedWith(
                compareByDescending<StudioFlashcard> { it.isDifficult }
                    .thenBy { it.nextReviewAtEpochMs }
            )
        }
        StudentTopicStudyUiState(
            scheduleTopicIdFilter = scheduleTopicIdFilter,
            topicHeaderTitle = initialTopicTitle?.takeIf { it.isNotBlank() }
                ?: selected?.topicTitle
                ?: "Approved Study Notes & Flashcards",
            publishedPackages = pkgs,
            selectedPackage = selected,
            flashcards = orderedCards,
            selectedCategoryFilter = fs.category,
            difficultOnlyFilter = fs.difficultOnly,
            shuffledOrderIds = fs.shuffledIds,
            progressByPackageId = progressList.associateBy { it.packageId },
            statusMessage = fs.status,
            errorMessage = fs.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = StudentTopicStudyUiState(
            scheduleTopicIdFilter = scheduleTopicIdFilter,
            topicHeaderTitle = initialTopicTitle ?: "Approved MBBS Notes & Flashcards"
        )
    )

    init {
        viewModelScope.launch {
            repo.syncFromCloudSafe(isAdmin = false)
        }
    }

    fun selectPackage(packageId: String) {
        _selectedPackageId.value = packageId
        _shuffledOrderIds.value = emptyList()
    }

    fun setCategoryFilter(category: AiFlashcardCategory?) {
        _categoryFilter.value = category
    }

    fun toggleDifficultOnly(enabled: Boolean) {
        _difficultOnly.value = enabled
    }

    fun shuffleFlashcards() {
        val current = uiState.value.flashcards.map { it.cardId }
        _shuffledOrderIds.value = current.shuffled()
        _statusMessage.value = "Flashcard deck shuffled."
    }

    fun resetDeckOrder() {
        _shuffledOrderIds.value = emptyList()
        _difficultOnly.value = false
        _categoryFilter.value = null
        _statusMessage.value = "Deck reset to spaced-repetition priority order."
    }

    fun recordFlashcardRecall(cardId: String, action: FlashcardRecallAction) {
        viewModelScope.launch {
            repo.recordFlashcardRecall(studentUid = studentUid, cardId = cardId, action = action)
                .onSuccess { updated ->
                    _statusMessage.value = when (action) {
                        FlashcardRecallAction.DONT_KNOW -> "Marked Difficult — will reappear frequently for spaced repetition."
                        FlashcardRecallAction.HARD -> "Scheduled for short-interval review (6 hours)."
                        FlashcardRecallAction.KNOW -> "Mastery updated! Next review in ${updated.intervalDays} day(s)."
                    }
                }
                .onFailure { _errorMessage.value = it.message }
        }
    }

    fun markNotesRevised(packageId: String) {
        viewModelScope.launch {
            repo.recordStudentStudyAction(studentUid = studentUid, packageId = packageId, markNotesRevised = true)
                .onSuccess { _statusMessage.value = "Revision recorded (total revisions: ${it.revisionCount})." }
                .onFailure { _errorMessage.value = it.message }
        }
    }

    fun markOriginalNotesViewed(packageId: String) {
        viewModelScope.launch {
            repo.recordStudentStudyAction(studentUid = studentUid, packageId = packageId, markOriginalViewed = true)
        }
    }

    fun markRecallAnswered(packageId: String) {
        viewModelScope.launch {
            repo.recordStudentStudyAction(studentUid = studentUid, packageId = packageId, incrementRecallAnswered = true)
                .onSuccess { _statusMessage.value = "Active recall check logged." }
        }
    }

    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    private data class FilterAndStatus(
        val category: AiFlashcardCategory?,
        val difficultOnly: Boolean,
        val shuffledIds: List<String>,
        val status: String?,
        val error: String?
    )

    class Factory(
        private val studentUid: String,
        private val scheduleTopicIdFilter: String?,
        private val initialTopicTitle: String?,
        private val repo: AiNotesStudioRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            StudentTopicStudyViewModel(studentUid, scheduleTopicIdFilter, initialTopicTitle, repo) as T
    }
}
