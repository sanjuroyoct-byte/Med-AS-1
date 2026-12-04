package com.example.ui.offline

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.MedAsLearningDao
import com.example.data.local.OfflineDownloadPackEntity
import com.example.data.offline.NetworkConnectivityMonitor
import com.example.data.offline.OfflinePackRepository
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.Subject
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

data class OfflineLibraryUiData(
    val isOnline: Boolean,
    val subjects: List<Subject>,
    val downloadedPacks: List<OfflineDownloadPackEntity>,
    val totalCachedKb: Long,
    val unsyncedRecordsCount: Int,
    val busyPackId: String? = null
)

class OfflineDownloadsViewModel(
    private val syllabusRepository: SyllabusRepository,
    private val offlineRepository: OfflinePackRepository,
    private val learningDao: MedAsLearningDao,
    private val networkMonitor: NetworkConnectivityMonitor
) : ViewModel() {

    private val busyPackFlow = MutableStateFlow<String?>(null)
    private val statusMessageFlow = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = statusMessageFlow

    @OptIn(ExperimentalCoroutinesApi::class)
    private val activeSubjectsFlow = syllabusRepository.studentPreferences.flatMapLatest { prefs ->
        syllabusRepository.observeSubjectsByYear(prefs.activeYearId)
    }

    val uiState: StateFlow<UiState<OfflineLibraryUiData>> = combine(
        networkMonitor.isOnline,
        activeSubjectsFlow,
        offlineRepository.observeDownloadedPacks(),
        combine(
            learningDao.observeUnsyncedNeetPgMockCount(),
            learningDao.observeUnsyncedStudyLogCount()
        ) { mocks, logs -> mocks + logs },
        busyPackFlow
    ) { online, subjects, packs, unsyncedCount, busyId ->
        val totalKb = packs.sumOf { it.cachedBytesEstimate } / 1024L
        OfflineLibraryUiData(
            isOnline = online,
            subjects = subjects,
            downloadedPacks = packs,
            totalCachedKb = totalKb,
            unsyncedRecordsCount = unsyncedCount,
            busyPackId = busyId
        )
    }
        .map<OfflineLibraryUiData, UiState<OfflineLibraryUiData>> { UiState.Success(it) }
        .catch { e -> emit(UiState.Error(e.message ?: "Unable to load offline library.")) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UiState.Loading
        )

    fun downloadSubjectPack(subjectId: String, marks: ExamMarksOption = ExamMarksOption.FIVE) {
        val packKey = "notes_${subjectId}_${marks.marks}m"
        busyPackFlow.value = packKey
        viewModelScope.launch {
            offlineRepository.downloadSubjectNotesPack(subjectId, marks)
                .onSuccess { pack ->
                    statusMessageFlow.value = "Downloaded ${pack.itemCount} Smart Exam Notes (${pack.title}) offline."
                }
                .onFailure { err ->
                    statusMessageFlow.value = err.message ?: "Failed to cache subject notes."
                }
            busyPackFlow.value = null
        }
    }

    fun downloadNeetPgBankPack() {
        busyPackFlow.value = "neet_pg_bank"
        viewModelScope.launch {
            runCatching {
                offlineRepository.downloadCustomModulePack(
                    packId = "neet_pg_curated_bank",
                    packType = "NEET_PG_MCQ",
                    subjectId = "all_pg",
                    title = "NEET-PG High-Yield Clinical MCQ & PYQ Bank",
                    itemCount = 24,
                    bytesEstimate = 68_400L
                )
            }.onSuccess {
                statusMessageFlow.value = "NEET-PG MCQ Bank verified and cached for offline practice."
            }.onFailure {
                statusMessageFlow.value = it.message ?: "Failed to cache NEET-PG bank."
            }
            busyPackFlow.value = null
        }
    }

    fun removePack(packId: String) {
        viewModelScope.launch {
            offlineRepository.removeDownloadPackRecord(packId)
            statusMessageFlow.value = "Removed download index entry (your personal notes remain safe)."
        }
    }

    fun exportRevisionBookPdf(uri: Uri) {
        viewModelScope.launch {
            syllabusRepository.exportRevisionBookPdfToUri(uri)
                .onSuccess { count ->
                    statusMessageFlow.value = "Exported Revision Book ($count entries) to printable PDF."
                }
                .onFailure { err ->
                    statusMessageFlow.value = err.message ?: "Could not export Revision Book PDF."
                }
        }
    }

    fun clearStatusMessage() {
        statusMessageFlow.value = null
    }

    class Factory(
        private val syllabusRepository: SyllabusRepository,
        private val offlineRepository: OfflinePackRepository,
        private val learningDao: MedAsLearningDao,
        private val networkMonitor: NetworkConnectivityMonitor
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return OfflineDownloadsViewModel(
                syllabusRepository = syllabusRepository,
                offlineRepository = offlineRepository,
                learningDao = learningDao,
                networkMonitor = networkMonitor
            ) as T
        }
    }
}
