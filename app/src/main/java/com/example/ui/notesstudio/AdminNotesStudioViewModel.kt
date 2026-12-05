package com.example.ui.notesstudio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicManagementRepository
import com.example.data.college.CollegeExamRepository
import com.example.data.local.AcademicYearEntity
import com.example.data.local.MedAsDao
import com.example.data.local.SubjectWithCountsRow
import com.example.data.notesstudio.AiNotesStudioRepository
import com.example.domain.model.AdminAccessState
import com.example.domain.model.AiFlashcardCategory
import com.example.domain.model.AiNotesStudioCostAndLimitsInfo
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.ExamOrientedNotesBundle
import com.example.domain.model.NotesUploadSourceType
import com.example.domain.model.StudioFlashcard
import com.example.domain.model.StudyMaterialPackage
import com.example.domain.model.StudyMaterialVersionRecord
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdminNotesStudioUiState(
    val adminAccess: AdminAccessState = AdminAccessState(),
    val academicYears: List<AcademicYearEntity> = emptyList(),
    val subjectsForSelectedYear: List<SubjectWithCountsRow> = emptyList(),
    val selectedYearId: String = "year_3",
    val scheduleTopics: List<DailyScheduleTopic> = emptyList(),
    val packages: List<StudyMaterialPackage> = emptyList(),
    val selectedPackageId: String? = null,
    val selectedPackage: StudyMaterialPackage? = null,
    val selectedPackageVersions: List<StudyMaterialVersionRecord> = emptyList(),
    val selectedPackageFlashcards: List<StudioFlashcard> = emptyList(),
    val costAndLimits: AiNotesStudioCostAndLimitsInfo = AiNotesStudioCostAndLimitsInfo(),
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class AdminNotesStudioViewModel(
    private val adminUid: String,
    private val adminName: String,
    private val repo: AiNotesStudioRepository,
    private val medAsDao: MedAsDao,
    private val academicRepo: AcademicManagementRepository,
    private val collegeRepo: CollegeExamRepository
) : ViewModel() {

    private val _selectedYearId = MutableStateFlow("year_3")
    private val _selectedPackageId = MutableStateFlow<String?>(null)
    private val _adminAccess = MutableStateFlow(AdminAccessState())
    private val _isBusy = MutableStateFlow(false)
    private val _busyLabel = MutableStateFlow("")
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _errorMessage = MutableStateFlow<String?>(null)

    private val subjectsFlow = _selectedYearId.flatMapLatest { yearId ->
        medAsDao.observeSubjectsByYear(yearId)
    }

    private val selectedVersionsFlow = _selectedPackageId.flatMapLatest { pkgId ->
        if (pkgId.isNullOrBlank()) flowOf(emptyList()) else repo.observeVersionsForPackage(pkgId)
    }

    private val selectedCardsFlow = _selectedPackageId.flatMapLatest { pkgId ->
        if (pkgId.isNullOrBlank()) flowOf(emptyList()) else repo.observeAllFlashcardsForPackageAdmin(pkgId)
    }

    private val baseDataFlow = combine(
        _adminAccess,
        medAsDao.observeAcademicYears(),
        subjectsFlow,
        academicRepo.observeAllScheduleTopics(),
        repo.observeAllPackagesForAdmin()
    ) { access, years, subjects, scheduleTopics, packages ->
        BaseData(access, years, subjects, scheduleTopics, packages)
    }

    private val selectionFlow = combine(
        _selectedYearId,
        _selectedPackageId,
        selectedVersionsFlow,
        selectedCardsFlow
    ) { yearId, pkgId, versions, cards ->
        SelectionData(yearId, pkgId, versions, cards)
    }

    private val feedbackFlow = combine(
        _isBusy,
        _busyLabel,
        _statusMessage,
        _errorMessage
    ) { busy, label, status, error ->
        FeedbackData(busy, label, status, error)
    }

    val uiState: StateFlow<AdminNotesStudioUiState> = combine(
        baseDataFlow,
        selectionFlow,
        feedbackFlow
    ) { base, sel, fb ->
        val selectedPkg = base.packages.firstOrNull { it.packageId == sel.pkgId } ?: base.packages.firstOrNull()
        AdminNotesStudioUiState(
            adminAccess = base.access,
            academicYears = base.years,
            subjectsForSelectedYear = base.subjects,
            selectedYearId = sel.yearId,
            scheduleTopics = base.scheduleTopics,
            packages = base.packages,
            selectedPackageId = selectedPkg?.packageId,
            selectedPackage = selectedPkg,
            selectedPackageVersions = if (selectedPkg?.packageId == sel.pkgId) sel.versions else emptyList(),
            selectedPackageFlashcards = if (selectedPkg?.packageId == sel.pkgId) sel.cards else emptyList(),
            isBusy = fb.busy,
            busyLabel = fb.label,
            statusMessage = fb.status,
            errorMessage = fb.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AdminNotesStudioUiState()
    )

    init {
        refreshAdminAndSync()
    }

    fun refreshAdminAndSync() {
        viewModelScope.launch {
            val access = collegeRepo.observeAdminAccess(adminUid).first()
            _adminAccess.value = access
            repo.syncFromCloudSafe(isAdmin = access.isAdmin)
        }
    }

    fun selectYear(yearId: String) {
        _selectedYearId.value = yearId
    }

    fun selectPackage(packageId: String) {
        _selectedPackageId.value = packageId
    }

    fun clearMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun uploadNotesFromUris(
        mbbsYearId: String,
        mbbsYearLabel: String,
        subjectId: String,
        subjectName: String,
        unitTitle: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        linkedScheduleTopicId: String?,
        sourceType: NotesUploadSourceType,
        configuredMarkPatterns: List<Int>,
        uris: List<Uri>
    ) {
        runAdminAction("Uploading ${uris.size} note page(s) securely...") {
            val created = repo.createUploadPackageFromUris(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { _adminAccess.value.email ?: "Admin" },
                mbbsYearId = mbbsYearId,
                mbbsYearLabel = mbbsYearLabel,
                subjectId = subjectId,
                subjectName = subjectName,
                unitTitle = unitTitle,
                chapterTitle = chapterTitle,
                topicTitle = topicTitle,
                subtopicTitle = subtopicTitle,
                linkedScheduleTopicId = linkedScheduleTopicId,
                linkedSyllabusTopicId = null,
                sourceType = sourceType,
                configuredMarkPatterns = configuredMarkPatterns,
                uris = uris
            ).getOrThrow()
            _selectedPackageId.value = created.packageId
            "Uploaded ${created.pages.size} page(s) for '${created.topicTitle}'. Run AI OCR extraction next."
        }
    }

    fun movePage(packageId: String, fromIndex: Int, toIndex: Int) {
        runAdminAction("Reordering original note pages...") {
            repo.reorderPages(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                fromIndex = fromIndex,
                toIndex = toIndex
            ).getOrThrow()
            "Updated original page order (version history recorded)."
        }
    }

    fun runOcrExtraction(packageId: String) {
        runAdminAction("Running AI OCR & vision extraction (free-tier Gemini)...") {
            val updated = repo.runOcrExtraction(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId
            ).getOrThrow()
            val unclearCount = updated.ocrExtraction?.unclearSections?.size ?: 0
            "OCR complete. $unclearCount unclear section(s) flagged — please review and verify before generating notes."
        }
    }

    fun verifyOcrText(packageId: String, editedFullText: String, note: String) {
        runAdminAction("Saving Admin-verified OCR...") {
            repo.saveAndVerifyOcr(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                editedFullText = editedFullText,
                adminVerificationNote = note
            ).getOrThrow()
            "OCR verified by Admin. You can now generate Exam-Oriented Notes & Instant Flashcards."
        }
    }

    fun generateNotesAndFlashcards(packageId: String, markPatterns: List<Int>) {
        runAdminAction("Generating MBBS Exam Notes (${markPatterns.joinToString("/")}M) & Instant Flashcards...") {
            val updated = repo.generateNotesAndFlashcards(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                markPatternsOverride = markPatterns
            ).getOrThrow()
            "Draft generated (${updated.examNotes?.sections?.size ?: 0} sections, ${updated.flashcardCount} flashcards). Review & approve before publishing."
        }
    }

    fun saveEditedExamNotes(packageId: String, updatedBundle: ExamOrientedNotesBundle, editNote: String) {
        runAdminAction("Saving edited exam notes...") {
            repo.updateExamNotesDraft(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                updatedNotes = updatedBundle,
                editNote = editNote
            ).getOrThrow()
            "Exam-oriented notes updated (new version saved)."
        }
    }

    fun saveAdminFlashcard(
        packageId: String,
        cardId: String?,
        category: AiFlashcardCategory,
        front: String,
        back: String,
        sourcePageRef: Int?,
        basis: String,
        isSupplementary: Boolean
    ) {
        runAdminAction("Saving flashcard...") {
            repo.updateAdminFlashcard(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                cardId = cardId,
                category = category,
                frontQuestion = front,
                backAnswer = back,
                sourcePageRef = sourcePageRef,
                uploadedSourceBasis = basis,
                isAiSupplementary = isSupplementary
            ).getOrThrow()
            "Flashcard saved to package."
        }
    }

    fun approveAndPublish(packageId: String, approvalNote: String) {
        runAdminAction("Approving & publishing to students...") {
            val pub = repo.approveAndPublishPackage(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                approvalNote = approvalNote
            ).getOrThrow()
            "Published '${pub.topicTitle}' with ${pub.flashcardCount} flashcards to Student Schedule & Study module."
        }
    }

    fun withdrawMaterial(packageId: String, reason: String) {
        runAdminAction("Withdrawing published material...") {
            repo.withdrawPublishedPackage(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                reason = reason
            ).getOrThrow()
            "Material withdrawn. Hidden immediately from Student access."
        }
    }

    fun deleteMaterial(packageId: String, reason: String) {
        runAdminAction("Deleting material...") {
            repo.deletePackage(
                isAdmin = _adminAccess.value.isAdmin,
                adminUid = adminUid,
                adminName = adminName.ifBlank { "Admin" },
                packageId = packageId,
                reason = reason
            ).getOrThrow()
            _selectedPackageId.value = null
            "Study material package deleted (version audit logged)."
        }
    }

    private fun runAdminAction(label: String, block: suspend () -> String) {
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = label
            _errorMessage.value = null
            try {
                _statusMessage.value = block()
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Operation failed."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    private data class BaseData(
        val access: AdminAccessState,
        val years: List<AcademicYearEntity>,
        val subjects: List<SubjectWithCountsRow>,
        val scheduleTopics: List<DailyScheduleTopic>,
        val packages: List<StudyMaterialPackage>
    )

    private data class SelectionData(
        val yearId: String,
        val pkgId: String?,
        val versions: List<StudyMaterialVersionRecord>,
        val cards: List<StudioFlashcard>
    )

    private data class FeedbackData(
        val busy: Boolean,
        val label: String,
        val status: String?,
        val error: String?
    )

    class Factory(
        private val adminUid: String,
        private val adminName: String,
        private val repo: AiNotesStudioRepository,
        private val medAsDao: MedAsDao,
        private val academicRepo: AcademicManagementRepository,
        private val collegeRepo: CollegeExamRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            AdminNotesStudioViewModel(adminUid, adminName, repo, medAsDao, academicRepo, collegeRepo) as T
    }
}
