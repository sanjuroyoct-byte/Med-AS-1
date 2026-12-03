package com.example.ui.written

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ai.HandwrittenAiEvaluator
import com.example.data.college.CollegeExamRepository
import com.example.data.college.HandwrittenAnswerRepository
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AiHandwritingEvaluation
import com.example.domain.model.CollegeEnrollmentItem
import com.example.domain.model.CollegeExaminationItem
import com.example.domain.model.CollegeItem
import com.example.domain.model.ExamMarksOption
import com.example.domain.model.HandwrittenAnswerSubmissionItem
import com.example.domain.model.HandwrittenPageItem
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionItem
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
import java.util.UUID

data class WrittenComposerState(
    val editingSubmissionId: String? = null,
    val draftStorageFolderId: String = "sub_${UUID.randomUUID().toString().take(8)}",
    val selectedCollegeId: String? = null,
    val selectedExamId: String = "general_exam",
    val selectedQuestionId: String = "",
    val selectedQuestionText: String = "",
    val selectedSubjectId: String = "subj_general",
    val selectedSubjectName: String = "MBBS",
    val selectedChapterId: String = "",
    val selectedChapterTitle: String = "",
    val selectedTopicTitle: String = "",
    val selectedQuestionType: String = "LAQ",
    val maxMarks: Int = 10,
    val studentNotes: String = "",
    val pages: List<HandwrittenPageItem> = emptyList(),
    val aiEvaluation: AiHandwritingEvaluation? = null
)

data class MyWrittenAnswersUiState(
    val isLoading: Boolean = false,
    val colleges: List<CollegeItem> = emptyList(),
    val enrollments: List<CollegeEnrollmentItem> = emptyList(),
    val examsInSelectedCollege: List<CollegeExaminationItem> = emptyList(),
    val tmQuestions: List<QuestionItem> = emptyList(),
    val submissions: List<HandwrittenAnswerSubmissionItem> = emptyList(),
    val composer: WrittenComposerState = WrittenComposerState(),
    val isRunningAi: Boolean = false,
    val isSavingOrSubmitting: Boolean = false
) {
    val activeCollege: CollegeItem?
        get() = colleges.firstOrNull { it.id == composer.selectedCollegeId } ?: colleges.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
class MyWrittenAnswersViewModel(
    private val currentUid: String,
    private val initialQuestionId: String?,
    private val initialExamId: String?,
    private val initialCollegeId: String?,
    private val collegeRepo: CollegeExamRepository,
    private val writtenRepo: HandwrittenAnswerRepository,
    private val syllabusRepo: SyllabusRepository,
    private val aiEvaluator: HandwrittenAiEvaluator
) : ViewModel() {

    private val composerFlow = MutableStateFlow(
        WrittenComposerState(
            selectedCollegeId = initialCollegeId,
            selectedExamId = initialExamId?.ifBlank { "general_exam" } ?: "general_exam"
        )
    )
    private val isRunningAiFlow = MutableStateFlow(false)
    private val isSavingFlow = MutableStateFlow(false)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    private val collegesFlow = collegeRepo.observeAvailableCollegesForStudent(currentUid)
    private val enrollmentsFlow = collegeRepo.observeStudentEnrollments(currentUid)

    private val tmQuestionsFlow = syllabusRepo.allQuestions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val selectedCollegeIdFlow = combine(collegesFlow, composerFlow) { list, comp ->
        comp.selectedCollegeId?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    private val examsFlow = selectedCollegeIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else collegeRepo.observeExaminations(cid, null)
    }

    private val submissionsFlow = combine(enrollmentsFlow, collegesFlow) { enrolls, cols ->
        (enrolls.map { it.collegeId } + cols.map { it.id }).distinct()
    }.flatMapLatest { ids ->
        if (ids.isEmpty()) flowOf(emptyList())
        else writtenRepo.observeStudentSubmissionsForColleges(ids, currentUid)
    }

    private val structureBundle = combine(
        collegesFlow,
        enrollmentsFlow,
        examsFlow,
        tmQuestionsFlow,
        submissionsFlow
    ) { cols, enrolls, exams, qs, subs ->
        StructureBundle(cols, enrolls, exams, qs, subs)
    }

    val uiState: StateFlow<MyWrittenAnswersUiState> = combine(
        structureBundle,
        composerFlow,
        isRunningAiFlow,
        isSavingFlow
    ) { bundle, comp, runningAi, saving ->
        val resolvedCollegeId = comp.selectedCollegeId?.takeIf { id -> bundle.colleges.any { it.id == id } }
            ?: bundle.colleges.firstOrNull()?.id
        MyWrittenAnswersUiState(
            colleges = bundle.colleges,
            enrollments = bundle.enrollments,
            examsInSelectedCollege = bundle.exams,
            tmQuestions = bundle.tmQuestions,
            submissions = bundle.submissions,
            composer = comp.copy(selectedCollegeId = resolvedCollegeId),
            isRunningAi = runningAi,
            isSavingOrSubmitting = saving
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MyWrittenAnswersUiState(isLoading = true))

    init {
        if (!initialQuestionId.isNullOrBlank()) {
            viewModelScope.launch {
                val q = syllabusRepo.observeQuestion(initialQuestionId).first()
                if (q != null) {
                    selectQuestion(q)
                }
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun selectCollege(collegeId: String) {
        composerFlow.value = composerFlow.value.copy(selectedCollegeId = collegeId, selectedExamId = "general_exam")
    }

    fun selectExam(examId: String) {
        composerFlow.value = composerFlow.value.copy(selectedExamId = examId.ifBlank { "general_exam" })
    }

    fun selectQuestion(q: QuestionItem) {
        viewModelScope.launch {
            val subject = syllabusRepo.observeSubject(q.subjectId).first()
            val chapter = syllabusRepo.observeChapter(q.chapterId).first()
            val maxM = when (q.questionType) {
                QuestionFormatType.LAQ -> 10
                QuestionFormatType.SAQ_VSAQ -> 5
                QuestionFormatType.VSAQ -> 2
            }
            val normalizedType = when (q.questionType) {
                QuestionFormatType.LAQ -> "LAQ"
                QuestionFormatType.VSAQ -> "VSAQ"
                QuestionFormatType.SAQ_VSAQ -> "SAQ"
            }
            composerFlow.value = composerFlow.value.copy(
                selectedQuestionId = q.id,
                selectedQuestionText = q.originalText,
                selectedSubjectId = q.subjectId,
                selectedSubjectName = subject?.name ?: "MBBS",
                selectedChapterId = q.chapterId,
                selectedChapterTitle = chapter?.title ?: "Theory Syllabus",
                selectedQuestionType = normalizedType,
                maxMarks = maxM
            )
        }
    }

    fun updateStudentNotes(notes: String) {
        composerFlow.value = composerFlow.value.copy(studentNotes = notes)
    }

    fun updateMaxMarks(marks: Int) {
        composerFlow.value = composerFlow.value.copy(maxMarks = marks.coerceIn(1, 100))
    }

    fun addPageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val folderId = composerFlow.value.draftStorageFolderId
        viewModelScope.launch {
            val currentPages = composerFlow.value.pages.toMutableList()
            uris.forEach { uri ->
                if (currentPages.size < 25) {
                    writtenRepo.persistPageLocally(uri, folderId, currentPages.size)
                        .onSuccess { page -> currentPages.add(page) }
                        .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to attach file." }
                }
            }
            val reindexed = currentPages.mapIndexed { idx, p -> p.copy(pageOrder = idx) }
            composerFlow.value = composerFlow.value.copy(pages = reindexed)
        }
    }

    fun movePage(index: Int, delta: Int) {
        val list = composerFlow.value.pages.toMutableList()
        val target = index + delta
        if (index !in list.indices || target !in list.indices) return
        val item = list.removeAt(index)
        list.add(target, item)
        composerFlow.value = composerFlow.value.copy(
            pages = list.mapIndexed { idx, p -> p.copy(pageOrder = idx) }
        )
    }

    fun removePage(index: Int) {
        val list = composerFlow.value.pages.toMutableList()
        if (index !in list.indices) return
        list.removeAt(index)
        composerFlow.value = composerFlow.value.copy(
            pages = list.mapIndexed { idx, p -> p.copy(pageOrder = idx) }
        )
    }

    fun loadSubmissionIntoComposer(sub: HandwrittenAnswerSubmissionItem) {
        composerFlow.value = WrittenComposerState(
            editingSubmissionId = sub.id,
            draftStorageFolderId = sub.id,
            selectedCollegeId = sub.collegeId,
            selectedExamId = sub.examId.ifBlank { "general_exam" },
            selectedQuestionId = sub.questionId,
            selectedQuestionText = sub.questionText,
            selectedSubjectId = sub.subjectId,
            selectedSubjectName = sub.subjectName,
            selectedChapterId = sub.chapterId,
            selectedChapterTitle = sub.chapterTitle,
            selectedTopicTitle = sub.topicTitle,
            selectedQuestionType = sub.questionType,
            maxMarks = sub.maxMarks,
            studentNotes = sub.studentNotes,
            pages = sub.pages,
            aiEvaluation = sub.aiEvaluation
        )
    }

    fun resetComposer() {
        composerFlow.value = WrittenComposerState(
            selectedCollegeId = composerFlow.value.selectedCollegeId,
            selectedExamId = composerFlow.value.selectedExamId
        )
    }

    fun runOptionalAiFeedback() {
        val comp = composerFlow.value
        if (comp.selectedQuestionText.isBlank() || comp.pages.isEmpty()) {
            _statusMessage.value = "Select a question and attach at least 1 handwritten page first."
            return
        }
        viewModelScope.launch {
            isRunningAiFlow.value = true
            val q = uiState.value.tmQuestions.firstOrNull { it.id == comp.selectedQuestionId }
            val marksOption = ExamMarksOption.entries.minByOrNull { kotlin.math.abs(it.marks - comp.maxMarks) }
                ?: ExamMarksOption.FIVE
            val expectedSummary = if (q != null) {
                val (note, _) = syllabusRepo.resolveInstantSmartNote(
                    question = q,
                    subjectName = comp.selectedSubjectName,
                    chapterTitle = comp.selectedChapterTitle,
                    marksOption = marksOption,
                    cachedDbNotes = emptyList()
                )
                note.sections.joinToString("\n") {
                    "${it.heading}: ${it.summary} ${it.bulletPoints.joinToString("; ")}"
                }
            } else {
                ""
            }
            aiEvaluator.evaluateHandwrittenAnswer(
                questionText = comp.selectedQuestionText,
                subjectName = comp.selectedSubjectName,
                maxMarks = comp.maxMarks,
                expectedKeyPointsSummary = expectedSummary,
                pages = comp.pages
            ).onSuccess { feedback ->
                composerFlow.value = composerFlow.value.copy(aiEvaluation = feedback)
                _statusMessage.value = "Advisory AI feedback generated (official marks remain solely with your faculty evaluator)."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "AI handwriting check unavailable."
            }
            isRunningAiFlow.value = false
        }
    }

    fun saveOrSubmit(submitForEvaluation: Boolean) {
        val state = uiState.value
        val comp = state.composer
        val college = state.activeCollege
        if (college == null) {
            _statusMessage.value = "Join or obtain assignment to a medical college first before saving/submitting written answers."
            return
        }
        if (comp.selectedQuestionId.isBlank() || comp.selectedQuestionText.isBlank()) {
            _statusMessage.value = "Select a question from the bank before saving."
            return
        }
        if (submitForEvaluation && comp.pages.isEmpty()) {
            _statusMessage.value = "Attach at least 1 handwritten page or PDF before submitting."
            return
        }
        viewModelScope.launch {
            isSavingFlow.value = true
            writtenRepo.saveOrSubmitAnswer(
                existingSubmissionId = comp.editingSubmissionId,
                collegeId = college.id,
                collegeAdminUids = college.adminUids,
                examId = comp.selectedExamId,
                subjectId = comp.selectedSubjectId,
                subjectName = comp.selectedSubjectName,
                chapterId = comp.selectedChapterId,
                chapterTitle = comp.selectedChapterTitle,
                topicTitle = comp.selectedTopicTitle,
                questionId = comp.selectedQuestionId,
                questionText = comp.selectedQuestionText,
                questionType = comp.selectedQuestionType,
                maxMarks = comp.maxMarks,
                pages = comp.pages,
                studentNotes = comp.studentNotes,
                aiEvaluation = comp.aiEvaluation,
                submitForEvaluation = submitForEvaluation
            ).onSuccess { (_, storageNotice) ->
                _statusMessage.value = buildString {
                    append(if (submitForEvaluation) "Handwritten answer submitted to faculty evaluator!" else "Draft saved.")
                    if (!storageNotice.isNullOrBlank()) append(" $storageNotice")
                }
                if (submitForEvaluation) resetComposer()
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save written answer."
            }
            isSavingFlow.value = false
        }
    }

    fun deleteDraft(sub: HandwrittenAnswerSubmissionItem) {
        viewModelScope.launch {
            writtenRepo.deleteDraftSubmission(sub.collegeId, sub.id)
                .onSuccess { _statusMessage.value = "Draft deleted." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete draft." }
        }
    }

    private data class StructureBundle(
        val colleges: List<CollegeItem>,
        val enrollments: List<CollegeEnrollmentItem>,
        val exams: List<CollegeExaminationItem>,
        val tmQuestions: List<QuestionItem>,
        val submissions: List<HandwrittenAnswerSubmissionItem>
    )

    class Factory(
        private val currentUid: String,
        private val initialQuestionId: String?,
        private val initialExamId: String?,
        private val initialCollegeId: String?,
        private val collegeRepo: CollegeExamRepository,
        private val writtenRepo: HandwrittenAnswerRepository,
        private val syllabusRepo: SyllabusRepository,
        private val aiEvaluator: HandwrittenAiEvaluator
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MyWrittenAnswersViewModel(
                currentUid = currentUid,
                initialQuestionId = initialQuestionId,
                initialExamId = initialExamId,
                initialCollegeId = initialCollegeId,
                collegeRepo = collegeRepo,
                writtenRepo = writtenRepo,
                syllabusRepo = syllabusRepo,
                aiEvaluator = aiEvaluator
            ) as T
        }
    }
}
