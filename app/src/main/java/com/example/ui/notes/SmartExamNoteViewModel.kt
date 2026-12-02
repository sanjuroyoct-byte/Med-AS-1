package com.example.ui.notes

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.Chapter
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.ExplanationLevel
import com.example.domain.model.NoteGenerationStatus
import com.example.domain.model.QuestionItem
import com.example.domain.model.SmartExamNote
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

data class SmartNoteScreenData(
    val question: QuestionItem,
    val subject: Subject?,
    val chapter: Chapter?,
    val selectedMarks: ExamMarksOption,
    val selectedLevel: ExplanationLevel,
    val cachedMarksSet: Set<Int>,
    val activeNote: SmartExamNote?,
    val isGeneratingNote: Boolean,
    val isBackgroundCompleting: Boolean,
    val noteError: String?,
    val statusNotice: String?,
    val generatingDiagramId: String?,
    val diagramErrors: Map<String, String>
)

private data class GenerationControlsState(
    val selectedMarks: ExamMarksOption,
    val selectedLevel: ExplanationLevel,
    val isGeneratingNote: Boolean = false,
    val noteError: String? = null,
    val statusNotice: String? = null,
    val generatingDiagramId: String? = null,
    val diagramErrors: Map<String, String> = emptyMap()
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

    private val autoTriggeredBasicKeys = mutableSetOf<String>()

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
                    repository.backgroundPrepProgress,
                    _controls
                ) { subject, chapter, allNotes, bgProgress, controls ->
                    val cachedMarks = allNotes.map { it.marks }.toSet()
                    val activeNote = allNotes.firstOrNull { it.marks == controls.selectedMarks.marks }
                    val key = "${question.id}_${controls.selectedMarks.marks}"
                    val bgActiveForCurrent = key in bgProgress.activeNoteKeys

                    // Non-blocking auto-completion ONLY when a basic prepared note exists
                    if (activeNote != null &&
                        activeNote.generationStatus == NoteGenerationStatus.BASIC_PREPARED &&
                        !bgActiveForCurrent &&
                        autoTriggeredBasicKeys.add(key)
                    ) {
                        repository.requestBackgroundCompletionIfNeeded(
                            question = question,
                            subjectName = subject?.name ?: "MBBS",
                            chapterTitle = chapter?.title ?: "Syllabus",
                            marksOption = controls.selectedMarks
                        )
                    }

                    val combinedError = controls.noteError ?: activeNote?.lastError
                    UiState.Success(
                        SmartNoteScreenData(
                            question = question,
                            subject = subject,
                            chapter = chapter,
                            selectedMarks = controls.selectedMarks,
                            selectedLevel = controls.selectedLevel,
                            cachedMarksSet = cachedMarks,
                            activeNote = activeNote,
                            isGeneratingNote = controls.isGeneratingNote || bgActiveForCurrent,
                            isBackgroundCompleting = bgActiveForCurrent,
                            noteError = combinedError,
                            statusNotice = controls.statusNotice,
                            generatingDiagramId = controls.generatingDiagramId,
                            diagramErrors = controls.diagramErrors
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
            currentData.activeNote.generationStatus == NoteGenerationStatus.READY_COMPLETE

        viewModelScope.launch {
            _controls.update { it.copy(isGeneratingNote = true, noteError = null, statusNotice = null) }
            val result = repository.generateOrUpdateSmartNote(
                question = currentData.question,
                subjectName = currentData.subject?.name ?: "MBBS",
                chapterTitle = currentData.chapter?.title ?: "Syllabus",
                marksOption = currentData.selectedMarks,
                isExplicitUpdate = isExplicitUpdate
            )
            result
                .onSuccess { updated ->
                    _controls.update {
                        it.copy(
                            isGeneratingNote = false,
                            noteError = null,
                            statusNotice = if (isExplicitUpdate) {
                                "Updated to v${updated.contentVersion} (previous verified snapshot saved)."
                            } else {
                                "Notes generated and saved locally for offline study."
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
                noteId = note.id,
                questionId = note.questionId,
                isVerified = !note.isVerified
            )
        }
    }

    fun dismissNotice() {
        _controls.update { it.copy(statusNotice = null, noteError = null) }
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
