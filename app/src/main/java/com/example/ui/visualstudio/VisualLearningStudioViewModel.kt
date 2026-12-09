package com.example.ui.visualstudio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.college.CollegeExamRepository
import com.example.data.visualstudio.VisualStudioRepository
import com.example.domain.model.AdminAccessState
import com.example.domain.visualstudio.VisualDiagramLabel
import com.example.domain.visualstudio.VisualStudioProgress
import com.example.domain.visualstudio.VisualStudioTopicPackage
import com.example.domain.visualstudio.VisualSubjectTrack
import com.example.domain.visualstudio.VisualSyllabusTopicOption
import com.example.domain.visualstudio.VisualWorkflowStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VisualLearningStudioUiState(
    val selectedTrack: VisualSubjectTrack? = null, // null = All 3rd MBBS tracks
    val searchQuery: String = "",
    val workflowFilter: VisualWorkflowStatus? = null, // Admin filter
    val allPackages: List<VisualStudioTopicPackage> = emptyList(),
    val syllabusOptions: List<VisualSyllabusTopicOption> = emptyList(),
    val isLoadingSyllabus: Boolean = false,
    val progressByPackageId: Map<String, VisualStudioProgress> = emptyMap(),
    val activePackageId: String? = null,
    val adminAccess: AdminAccessState = AdminAccessState(),
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val activePackage: VisualStudioTopicPackage?
        get() = activePackageId?.let { id -> allPackages.firstOrNull { it.packageId == id } }

    fun studentVisiblePackages(): List<VisualStudioTopicPackage> {
        val q = searchQuery.trim().lowercase()
        return allPackages.filter { pkg ->
            val trackOk = selectedTrack == null || pkg.subjectId == selectedTrack.subjectId
            val visibleToStudent = pkg.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED ||
                pkg.workflowStatus == VisualWorkflowStatus.NEEDS_REVIEW
            val queryOk = q.isBlank() ||
                pkg.topicTitle.lowercase().contains(q) ||
                pkg.chapterTitle.lowercase().contains(q) ||
                pkg.subjectName.lowercase().contains(q) ||
                pkg.linkedQuestionText.lowercase().contains(q)
            trackOk && visibleToStudent && queryOk
        }.sortedWith(
            compareByDescending<VisualStudioTopicPackage> { it.workflowStatus == VisualWorkflowStatus.APPROVED_PUBLISHED }
                .thenByDescending { !it.hasUnverifiedDiagrams }
                .thenByDescending { it.updatedAtEpochMs }
        )
    }

    fun adminVisiblePackages(): List<VisualStudioTopicPackage> {
        val q = searchQuery.trim().lowercase()
        return allPackages.filter { pkg ->
            val trackOk = selectedTrack == null || pkg.subjectId == selectedTrack.subjectId
            val statusOk = workflowFilter == null || pkg.workflowStatus == workflowFilter
            val queryOk = q.isBlank() ||
                pkg.topicTitle.lowercase().contains(q) ||
                pkg.chapterTitle.lowercase().contains(q) ||
                pkg.subjectName.lowercase().contains(q)
            trackOk && statusOk && queryOk
        }.sortedWith(
            compareByDescending<VisualStudioTopicPackage> { it.workflowStatus == VisualWorkflowStatus.NEEDS_REVIEW }
                .thenByDescending { it.hasUnverifiedDiagrams }
                .thenByDescending { it.updatedAtEpochMs }
        )
    }

    fun filteredSyllabusOptions(): List<VisualSyllabusTopicOption> {
        val q = searchQuery.trim().lowercase()
        return syllabusOptions.filter { opt ->
            q.isBlank() ||
                opt.topicTitle.lowercase().contains(q) ||
                opt.chapterTitle.lowercase().contains(q) ||
                opt.sampleQuestionText.lowercase().contains(q)
        }
    }
}

class VisualLearningStudioViewModel(
    private val currentUid: String,
    private val initialSubjectId: String?,
    private val initialPackageId: String?,
    private val isAdminMode: Boolean,
    private val repository: VisualStudioRepository,
    private val collegeRepo: CollegeExamRepository
) : ViewModel() {

    private val _selectedTrack = MutableStateFlow(
        initialSubjectId?.let { id -> VisualSubjectTrack.entries.firstOrNull { it.subjectId == id } }
    )
    private val _searchQuery = MutableStateFlow("")
    private val _workflowFilter = MutableStateFlow<VisualWorkflowStatus?>(null)
    private val _syllabusOptions = MutableStateFlow<List<VisualSyllabusTopicOption>>(emptyList())
    private val _isLoadingSyllabus = MutableStateFlow(false)
    private val _activePackageId = MutableStateFlow(initialPackageId)
    private val _isBusy = MutableStateFlow(false)
    private val _busyLabel = MutableStateFlow("")
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private data class LocalControls(
        val selectedTrack: VisualSubjectTrack?,
        val searchQuery: String,
        val workflowFilter: VisualWorkflowStatus?,
        val syllabusOptions: List<VisualSyllabusTopicOption>,
        val isLoadingSyllabus: Boolean,
        val activePackageId: String?
    )

    private data class BusyFeedback(
        val isBusy: Boolean,
        val busyLabel: String,
        val statusMessage: String?,
        val errorMessage: String?
    )

    private val controlsFlow = combine(
        _selectedTrack,
        _searchQuery,
        _workflowFilter,
        _syllabusOptions,
        _isLoadingSyllabus,
        _activePackageId
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        LocalControls(
            selectedTrack = values[0] as VisualSubjectTrack?,
            searchQuery = values[1] as String,
            workflowFilter = values[2] as VisualWorkflowStatus?,
            syllabusOptions = values[3] as List<VisualSyllabusTopicOption>,
            isLoadingSyllabus = values[4] as Boolean,
            activePackageId = values[5] as String?
        )
    }

    private val feedbackFlow = combine(
        _isBusy,
        _busyLabel,
        _statusMessage,
        _errorMessage
    ) { busy, label, status, error ->
        BusyFeedback(busy, label, status, error)
    }

    val uiState: StateFlow<VisualLearningStudioUiState> = combine(
        repository.observeAllPackages(),
        repository.observeStudentProgress(currentUid.ifBlank { "local_student" }),
        collegeRepo.observeAdminAccess(currentUid),
        controlsFlow,
        feedbackFlow
    ) { packages, progressMap, adminAccess, controls, feedback ->
        VisualLearningStudioUiState(
            selectedTrack = controls.selectedTrack,
            searchQuery = controls.searchQuery,
            workflowFilter = controls.workflowFilter,
            allPackages = packages,
            syllabusOptions = controls.syllabusOptions,
            isLoadingSyllabus = controls.isLoadingSyllabus,
            progressByPackageId = progressMap,
            activePackageId = controls.activePackageId,
            adminAccess = adminAccess,
            isBusy = feedback.isBusy,
            busyLabel = feedback.busyLabel,
            statusMessage = feedback.statusMessage,
            errorMessage = feedback.errorMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = VisualLearningStudioUiState(
            selectedTrack = _selectedTrack.value,
            activePackageId = initialPackageId
        )
    )

    init {
        viewModelScope.launch {
            runCatching { repository.ensureCuratedSeedLoaded() }
            runCatching { repository.syncFromCloud(isAdmin = isAdminMode) }
        }
        loadSyllabusForTrack(_selectedTrack.value ?: VisualSubjectTrack.ENT)
    }

    fun selectTrack(track: VisualSubjectTrack?) {
        _selectedTrack.value = track
        loadSyllabusForTrack(track ?: VisualSubjectTrack.ENT)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectWorkflowFilter(status: VisualWorkflowStatus?) {
        _workflowFilter.value = status
    }

    fun openPackage(packageId: String?) {
        _activePackageId.value = packageId
    }

    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun syncNow() {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Syncing Visual Learning Studio..."
            try {
                repository.ensureCuratedSeedLoaded()
                val count = repository.syncFromCloud(isAdmin = isAdminMode || uiState.value.adminAccess.isAdmin)
                _statusMessage.value = if (count > 0) {
                    "Synced $count updated visual topic package(s)."
                } else {
                    "Visual Learning Studio is up to date."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Unable to sync right now."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    private fun loadSyllabusForTrack(track: VisualSubjectTrack) {
        viewModelScope.launch {
            _isLoadingSyllabus.value = true
            try {
                _syllabusOptions.value = repository.loadThirdYearSyllabusOptions(track.subjectId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _syllabusOptions.value = emptyList()
            } finally {
                _isLoadingSyllabus.value = false
            }
        }
    }

    fun generateForSyllabusTopic(option: VisualSyllabusTopicOption) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Building 8-section visual module for \"${option.topicTitle.take(42)}\"..."
            _errorMessage.value = null
            try {
                val pkg = repository.generateForTopicOption(
                    option = option,
                    publishImmediatelyAsAdmin = false
                )
                _activePackageId.value = pkg.packageId
                _statusMessage.value = "Visual learning module created. AI diagrams are clearly flagged for Admin review until verified."
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Failed to generate visual module."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun generateCustomTopic(
        track: VisualSubjectTrack,
        chapterTitle: String,
        topicTitle: String,
        exactQuestion: String
    ) {
        if (topicTitle.isBlank()) {
            _errorMessage.value = "Enter a valid 3rd MBBS syllabus topic title."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Creating visual module for \"${topicTitle.trim().take(42)}\"..."
            _errorMessage.value = null
            try {
                val pkg = repository.generateCustomTopic(
                    track = track,
                    chapterTitle = chapterTitle,
                    topicTitle = topicTitle,
                    exactQuestion = exactQuestion
                )
                _activePackageId.value = pkg.packageId
                _statusMessage.value = "Visual module generated. Diagrams are flagged for Admin review until verified."
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Failed to generate visual module."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    // --- Student Active Recall Progress ---

    fun toggleFlashcardMastered(packageId: String, cardId: String) {
        viewModelScope.launch {
            runCatching { repository.toggleFlashcardMastered(currentUid, packageId, cardId) }
        }
    }

    fun toggleRecallQuestionDone(packageId: String, questionId: String) {
        viewModelScope.launch {
            runCatching { repository.toggleRecallQuestionCompleted(currentUid, packageId, questionId) }
        }
    }

    fun toggleTopicCompleted(packageId: String) {
        viewModelScope.launch {
            runCatching { repository.toggleTopicCompleted(currentUid, packageId) }
        }
    }

    // --- Admin Diagram Governance & Publication ---

    fun uploadAdminVerifiedDiagram(
        packageId: String,
        sourceUri: Uri,
        title: String,
        caption: String,
        labels: List<VisualDiagramLabel>,
        replaceDiagramId: String? = null
    ) {
        if (!uiState.value.adminAccess.isAdmin) {
            _errorMessage.value = "Administrator privileges required to upload verified diagrams."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = if (replaceDiagramId != null) {
                "Replacing diagram with verified upload..."
            } else {
                "Uploading verified diagram..."
            }
            _errorMessage.value = null
            try {
                repository.uploadAdminVerifiedDiagram(
                    packageId = packageId,
                    sourceUri = sourceUri,
                    diagramTitle = title,
                    diagramCaption = caption,
                    labels = labels,
                    replaceDiagramId = replaceDiagramId
                )
                _statusMessage.value = if (replaceDiagramId != null) {
                    "Diagram replaced and marked Admin-verified."
                } else {
                    "Verified diagram attached to this syllabus topic."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Diagram upload failed."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun updateDiagramLabels(
        packageId: String,
        diagramId: String,
        newTitle: String,
        newCaption: String,
        newLabels: List<VisualDiagramLabel>,
        markVerified: Boolean
    ) {
        if (!uiState.value.adminAccess.isAdmin) {
            _errorMessage.value = "Administrator privileges required to edit diagram labels."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Saving updated diagram labels..."
            try {
                repository.updateDiagramLabels(
                    packageId = packageId,
                    diagramId = diagramId,
                    newTitle = newTitle,
                    newCaption = newCaption,
                    newLabels = newLabels,
                    markVerified = markVerified
                )
                _statusMessage.value = if (markVerified) {
                    "Diagram labels updated and verified."
                } else {
                    "Diagram labels updated (kept flagged for review)."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Unable to update diagram labels."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun removeDiagram(packageId: String, diagramId: String) {
        if (!uiState.value.adminAccess.isAdmin) {
            _errorMessage.value = "Administrator privileges required to remove diagrams."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Removing diagram..."
            try {
                repository.removeDiagram(packageId, diagramId)
                _statusMessage.value = "Diagram removed from topic."
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Unable to remove diagram."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun approveAndPublishPackage(
        packageId: String,
        reviewerNote: String,
        verifyAllDiagrams: Boolean = true
    ) {
        if (!uiState.value.adminAccess.isAdmin) {
            _errorMessage.value = "Administrator privileges required to publish."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Approving & publishing to 3rd MBBS students..."
            try {
                repository.approveAndPublishPackage(packageId, reviewerNote, verifyAllDiagrams)
                _statusMessage.value = "Topic approved and published to Visual Learning Studio."
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Approval failed."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun withdrawPackage(packageId: String, reason: String) {
        if (!uiState.value.adminAccess.isAdmin) {
            _errorMessage.value = "Administrator privileges required to withdraw."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Withdrawing topic from student view..."
            try {
                repository.withdrawPackage(packageId, reason)
                _statusMessage.value = "Topic withdrawn for further review."
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _errorMessage.value = t.localizedMessage ?: "Unable to withdraw topic."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    class Factory(
        private val currentUid: String,
        private val initialSubjectId: String? = null,
        private val initialPackageId: String? = null,
        private val isAdminMode: Boolean = false,
        private val repository: VisualStudioRepository,
        private val collegeRepo: CollegeExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VisualLearningStudioViewModel(
                currentUid = currentUid,
                initialSubjectId = initialSubjectId,
                initialPackageId = initialPackageId,
                isAdminMode = isAdminMode,
                repository = repository,
                collegeRepo = collegeRepo
            ) as T
        }
    }
}
