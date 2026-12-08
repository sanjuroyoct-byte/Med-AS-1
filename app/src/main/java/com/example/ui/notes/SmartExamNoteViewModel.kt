package com.example.ui.notes

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.pdf.LargePdfPageExtractor
import com.example.data.pdf.PdfDocumentMetadata
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.Chapter
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.QuestionItem
import com.example.domain.model.SmartExamNote
import com.example.domain.model.StudyPlanPeriod
import com.example.domain.model.Subject
import com.example.domain.model.UiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LargePdfSelectionState(
    val metadata: PdfDocumentMetadata,
    val startPage: Int,
    val endPage: Int,
    val previewPageNumber: Int,
    val previewBitmap: Bitmap? = null,
    val isLoadingPreview: Boolean = false,
    val rangeError: String? = null
)

data class SmartNoteScreenData(
    val question: QuestionItem,
    val parsedQuestion: com.example.data.notes.ParsedQuestionSpec,
    val subject: Subject?,
    val chapter: Chapter?,
    val selectedMarks: ExamMarksOption,
    val selectedLevel: ExplanationLevel,
    val cachedMarksSet: Set<Int>,
    val activeNote: SmartExamNote?,
    val isInbuiltFallback: Boolean = false,
    val isInRevisionBook: Boolean,
    val isGeneratingNote: Boolean,
    val isBackgroundCompleting: Boolean,
    val noteError: String?,
    val statusNotice: String?,
    val generatingDiagramId: String?,
    val diagramErrors: Map<String, String>,
    val isInspectingPdf: Boolean,
    val largePdfSelection: LargePdfSelectionState?
)

private data class GenerationControlsState(
    val selectedMarks: ExamMarksOption,
    val selectedLevel: ExplanationLevel,
    val isGeneratingNote: Boolean = false,
    val noteError: String? = null,
    val statusNotice: String? = null,
    val generatingDiagramId: String? = null,
    val diagramErrors: Map<String, String> = emptyMap(),
    val isInspectingPdf: Boolean = false,
    val largePdfSelection: LargePdfSelectionState? = null
)

class SmartExamNoteViewModel(
    private val questionId: String,
    initialMarks: Int,
    private val repository: SyllabusRepository
) : ViewModel() {

    private val defaultOption = ExamMarksOption.entries.firstOrNull { it.marks == initialMarks }
        ?: ExamMarksOption.FIVE

    private val _controls = MutableStateFlow(
        GenerationControlsState(
            selectedMarks = defaultOption,
            selectedLevel = ExplanationLevel.WRITE_IN_EXAM
        )
    )

    init {
        viewModelScope.launch {
            val prefs = repository.studentPreferences.first()
            _controls.update {
                it.copy(
                    selectedMarks = if (initialMarks > 0) defaultOption else prefs.defaultMarks,
                    selectedLevel = prefs.preferredLevel
                )
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<UiState<SmartNoteScreenData>> =
        repository.observeQuestion(questionId).flatMapLatest { question ->
            if (question == null) {
                flowOf(UiState.Error("Question could not be found."))
            } else {
                combine(
                    repository.observeSubject(question.subjectId),
                    repository.observeChapter(question.chapterId),
                    repository.observeSmartNotesForQuestion(question.id),
                    repository.observeIsInRevisionBook(question.id),
                    repository.backgroundPrepProgress,
                    _controls
                ) { values ->
                    @Suppress("UNCHECKED_CAST")
                    val subject = values[0] as Subject?
                    val chapter = values[1] as Chapter?
                    @Suppress("UNCHECKED_CAST")
                    val allNotes = values[2] as List<SmartExamNote>
                    val inRevisionBook = values[3] as Boolean
                    val bgProgress = values[4] as com.example.domain.model.BackgroundPrepProgress
                    val controls = values[5] as GenerationControlsState

                    val parsedSpec = com.example.data.notes.QuestionContentValidator.parseQuestion(question)
                    val cachedMarks = allNotes
                        .filter { note ->
                            note.questionId == question.id &&
                                note.generationStatus == NoteGenerationStatus.READY_COMPLETE &&
                                note.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED &&
                                com.example.data.notes.QuestionContentValidator.validateNoteAgainstQuestion(question, note).isValid
                        }
                        .map { it.marks }
                        .toSet()
                    val (resolvedNote, isCustomOrPersisted) = repository.resolveInstantSmartNote(
                        question = question,
                        subjectName = subject?.name ?: "MBBS",
                        chapterTitle = chapter?.title ?: "Syllabus",
                        marksOption = controls.selectedMarks,
                        cachedDbNotes = allNotes
                    )
                    val key = "${question.id}_${controls.selectedMarks.marks}"
                    val bgActiveForCurrent = key in bgProgress.activeNoteKeys

                    val combinedError = controls.noteError ?: (if (isCustomOrPersisted) resolvedNote.lastError else null)
                    UiState.Success(
                        SmartNoteScreenData(
                            question = question,
                            parsedQuestion = parsedSpec,
                            subject = subject,
                            chapter = chapter,
                            selectedMarks = controls.selectedMarks,
                            selectedLevel = controls.selectedLevel,
                            cachedMarksSet = cachedMarks,
                            activeNote = resolvedNote,
                            isInbuiltFallback = !isCustomOrPersisted,
                            isInRevisionBook = inRevisionBook,
                            isGeneratingNote = controls.isGeneratingNote || bgActiveForCurrent,
                            isBackgroundCompleting = bgActiveForCurrent,
                            noteError = combinedError,
                            statusNotice = controls.statusNotice,
                            generatingDiagramId = controls.generatingDiagramId,
                            diagramErrors = controls.diagramErrors,
                            isInspectingPdf = controls.isInspectingPdf,
                            largePdfSelection = controls.largePdfSelection
                        )
                    )
                }
            }
        }
            .catch { e -> emit(UiState.Error(e.message ?: "Failed to load Smart Exam Note.")) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = UiState.Loading
            )

    fun selectMarks(marksOption: ExamMarksOption) {
        _controls.update { it.copy(selectedMarks = marksOption, noteError = null, statusNotice = null) }
    }

    fun selectLevel(level: ExplanationLevel) {
        _controls.update { it.copy(selectedLevel = level) }
    }

    fun generateSmartNote() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        if (_controls.value.isGeneratingNote) return

        val isExplicitUpdate = currentData.activeNote != null &&
            !currentData.isInbuiltFallback &&
            currentData.activeNote.generationStatus == NoteGenerationStatus.READY_COMPLETE &&
            currentData.activeNote.relevanceStatus == com.example.domain.model.NoteRelevanceStatus.VERIFIED

        viewModelScope.launch {
            _controls.update { it.copy(isGeneratingNote = true, noteError = null, statusNotice = null) }
            val result = repository.generateOrUpdateSmartNote(
                question = currentData.question,
                subjectName = currentData.subject?.name ?: "MBBS",
                chapterTitle = currentData.chapter?.title ?: "Syllabus",
                marksOption = currentData.selectedMarks,
                isExplicitUpdate = true
            )
            result
                .onSuccess { updated ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = null,
                            statusNotice = if (isExplicitUpdate) {
                                "Regenerated & relevance-verified v${updated.contentVersion} for ${currentData.question.id} (previous verified snapshot saved)."
                            } else {
                                "Generated & verified exact ${currentData.selectedMarks.label} answer for ${currentData.question.id} (saved offline)."
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = err.message ?: "Failed to generate Smart Exam Note."
                        )
                    }
                }
        }
    }

    fun onPdfSelected(uri: Uri) {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        if (_controls.value.isGeneratingNote || _controls.value.isInspectingPdf) return

        viewModelScope.launch {
            _controls.update { it.copy(isInspectingPdf = true, noteError = null, statusNotice = null) }
            val metaResult = repository.inspectStudyPdfUri(uri)
            val meta = metaResult.getOrElse { err ->
                _controls.update {
                    it.copy(
                        isInspectingPdf = false,
                        noteError = err.message ?: "Unable to read the selected PDF."
                    )
                }
                return@launch
            }

            if (!meta.requiresPageRange) {
                // <= 15 MB PDF: direct inline upload path
                _controls.update { it.copy(isInspectingPdf = false) }
                generateSmartNoteFromPdf(uri)
            } else {
                // Large PDF (e.g. 500 MB Marrow notes): open page-range selector + load page 1 preview
                val initialEnd = minOf(5, meta.pageCount)
                _controls.update {
                    it.copy(
                        isInspectingPdf = false,
                        largePdfSelection = LargePdfSelectionState(
                            metadata = meta,
                            startPage = 1,
                            endPage = initialEnd,
                            previewPageNumber = 1,
                            isLoadingPreview = true
                        )
                    )
                }
                val preview = repository.renderPdfPagePreview(uri, 1).getOrNull()
                _controls.update { state ->
                    val currentSel = state.largePdfSelection ?: return@update state
                    state.copy(
                        largePdfSelection = currentSel.copy(
                            previewBitmap = preview,
                            isLoadingPreview = false
                        )
                    )
                }
            }
        }
    }

    fun updateLargePdfRange(startPage: Int, endPage: Int) {
        _controls.update { state ->
            val currentSel = state.largePdfSelection ?: return@update state
            val rangeError = runCatching {
                LargePdfPageExtractor.validatePageRange(startPage, endPage, currentSel.metadata.pageCount)
            }.exceptionOrNull()?.message

            state.copy(
                largePdfSelection = currentSel.copy(
                    startPage = startPage,
                    endPage = endPage,
                    rangeError = rangeError
                )
            )
        }
    }

    fun previewLargePdfPage(pageNumber: Int) {
        val sel = _controls.value.largePdfSelection ?: return
        val clamped = pageNumber.coerceIn(1, sel.metadata.pageCount)
        viewModelScope.launch {
            _controls.update { state ->
                val current = state.largePdfSelection ?: return@update state
                state.copy(
                    largePdfSelection = current.copy(
                        previewPageNumber = clamped,
                        isLoadingPreview = true
                    )
                )
            }
            val bitmap = repository.renderPdfPagePreview(sel.metadata.uri, clamped).getOrNull()
            _controls.update { state ->
                val current = state.largePdfSelection ?: return@update state
                current.previewBitmap?.let { old -> if (old != bitmap && !old.isRecycled) old.recycle() }
                state.copy(
                    largePdfSelection = current.copy(
                        previewBitmap = bitmap,
                        isLoadingPreview = false
                    )
                )
            }
        }
    }

    fun confirmLargePdfExtraction() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        val sel = _controls.value.largePdfSelection ?: return
        if (_controls.value.isGeneratingNote) return

        val validationError = runCatching {
            LargePdfPageExtractor.validatePageRange(sel.startPage, sel.endPage, sel.metadata.pageCount)
        }.exceptionOrNull()?.message

        if (validationError != null) {
            _controls.update {
                it.copy(largePdfSelection = sel.copy(rangeError = validationError))
            }
            return
        }

        val pageLabel = if (sel.startPage == sel.endPage) "page ${sel.startPage}" else "pages ${sel.startPage}–${sel.endPage}"
        sel.previewBitmap?.let { if (!it.isRecycled) it.recycle() }

        viewModelScope.launch {
            _controls.update {
                it.copy(
                    largePdfSelection = null,
                    isGeneratingNote = true,
                    noteError = null,
                    statusNotice = null
                )
            }
            val result = repository.importSmartNoteFromPdfPages(
                uri = sel.metadata.uri,
                startPageOneBased = sel.startPage,
                endPageOneBased = sel.endPage,
                question = currentData.question,
                subjectName = currentData.subject?.name ?: "MBBS",
                chapterTitle = currentData.chapter?.title ?: "Syllabus",
                marksOption = currentData.selectedMarks
            )
            result
                .onSuccess { updated ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = null,
                            statusNotice = "Extracted $pageLabel (${sel.metadata.sizeMbLabel}) & saved University Model note v${updated.contentVersion} with ${updated.diagrams.size} diagram(s) offline."
                        )
                    }
                }
                .onFailure { err ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = err.message ?: "Could not synthesize exam notes from selected PDF pages."
                        )
                    }
                }
        }
    }

    fun dismissLargePdfDialog() {
        _controls.update { state ->
            state.largePdfSelection?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
            state.copy(largePdfSelection = null)
        }
    }

    fun generateSmartNoteFromPdf(uri: Uri) {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        if (_controls.value.isGeneratingNote) return

        viewModelScope.launch {
            _controls.update { it.copy(isGeneratingNote = true, noteError = null, statusNotice = null) }
            val result = repository.importSmartNoteFromPdfUri(
                uri = uri,
                question = currentData.question,
                subjectName = currentData.subject?.name ?: "MBBS",
                chapterTitle = currentData.chapter?.title ?: "Syllabus",
                marksOption = currentData.selectedMarks
            )
            result
                .onSuccess { updated ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = null,
                            statusNotice = "Synthesized MBBS University Model answer & ${updated.diagrams.size} diagram(s) from PDF (v${updated.contentVersion}, saved offline)."
                        )
                    }
                }
                .onFailure { err ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = err.message ?: "Could not synthesize exam notes from the selected PDF."
                        )
                    }
                }
        }
    }

    fun toggleRevisionBook() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            if (currentData.isInRevisionBook) {
                repository.removeFromRevisionBook(currentData.question.id)
                _controls.update { it.copy(statusNotice = "Removed from Revision Book.") }
            } else {
                repository.saveToRevisionBook(
                    question = currentData.question,
                    subjectName = currentData.subject?.name ?: "MBBS",
                    chapterTitle = currentData.chapter?.title ?: "Syllabus",
                    marks = currentData.selectedMarks.marks
                )
                _controls.update { it.copy(statusNotice = "Saved to Revision Book (available offline & PDF exportable).") }
            }
        }
    }

    fun createFlashcard() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.createFlashcardFromQuestion(
                question = currentData.question,
                subjectName = currentData.subject?.name ?: "MBBS",
                chapterTitle = currentData.chapter?.title ?: "Syllabus"
            ).onSuccess {
                _controls.update { it.copy(statusNotice = "Flashcard added to Study Hub (Spaced Repetition).") }
            }
        }
    }

    fun addToTodayStudyPlan() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.addStudyPlanTask(
                title = currentData.question.originalText.take(90),
                subjectId = currentData.question.subjectId,
                subjectName = currentData.subject?.name ?: "MBBS",
                questionId = currentData.question.id,
                planPeriod = StudyPlanPeriod.DAILY,
                targetMinutes = if (currentData.selectedMarks.marks >= 10) 45 else 25
            ).onSuccess {
                _controls.update { it.copy(statusNotice = "Added to Today's Study Plan.") }
            }
        }
    }

    fun restorePreviousVerified() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val result = repository.restorePreviousVerifiedNote(
                questionId = currentData.question.id,
                marks = currentData.selectedMarks.marks
            )
            result
                .onSuccess { restored ->
                    _controls.update {
                        it.copy(
                            noteError = null,
                            statusNotice = "Restored previous verified note (v${restored.contentVersion})."
                        )
                    }
                }
                .onFailure { err ->
                    _controls.update {
                        it.copy(noteError = err.message ?: "Could not restore previous note.")
                    }
                }
        }
    }

    fun addToPreparationQueue() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.enqueueNotePreparation(
                question = currentData.question,
                marks = currentData.selectedMarks.marks
            )
            _controls.update {
                it.copy(
                    statusNotice = "Queued ${currentData.selectedMarks.label} answer in background preparation queue."
                )
            }
        }
    }

    fun generateDiagramIllustration(diagramId: String) {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        if (_controls.value.generatingDiagramId != null) return

        viewModelScope.launch {
            _controls.update {
                it.copy(
                    generatingDiagramId = diagramId,
                    diagramErrors = it.diagramErrors - diagramId
                )
            }
            val result = repository.generateAndAttachDiagramImage(
                questionId = currentData.question.id,
                marks = currentData.selectedMarks.marks,
                diagramId = diagramId,
                questionText = currentData.question.originalText,
                subjectName = currentData.subject?.name ?: "MBBS"
            )
            result
                .onSuccess {
                    _controls.update { it.copy(generatingDiagramId = null) }
                }
                .onFailure { err ->
                    _controls.update { state ->
                        state.copy(
                            generatingDiagramId = null,
                            diagramErrors = state.diagramErrors + (diagramId to (err.message ?: "Illustration failed."))
                        )
                    }
                }
        }
    }

    fun toggleBookmark() {
        val currentData = (uiState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            repository.toggleBookmark(currentData.question.id, !currentData.question.isBookmarked)
        }
    }

    fun toggleVerified(note: SmartExamNote) {
        viewModelScope.launch {
            repository.toggleSmartNoteVerification(
                note = note,
                isVerified = !note.isVerified
            )
        }
    }

    fun dismissNotice() {
        _controls.update { it.copy(statusNotice = null, noteError = null) }
    }

    override fun onCleared() {
        _controls.value.largePdfSelection?.previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        super.onCleared()
    }

    class Factory(
        private val questionId: String,
        private val initialMarks: Int,
        private val repository: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SmartExamNoteViewModel(
                questionId = questionId,
                initialMarks = initialMarks,
                repository = repository
            ) as T
        }
    }
}
