package com.example.ui.admin

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.college.CollegeExamRepository
import com.example.data.college.HandwrittenAnswerRepository
import com.example.data.college.ParsedSyllabusDraftNode
import com.example.data.college.SyllabusExtractionResult
import com.example.data.college.SyllabusImportParser
import com.example.data.repository.SyllabusRepository
import com.example.domain.model.AdminAccessState
import com.example.domain.model.CollegeAcademicYearItem
import com.example.domain.model.CollegeBatchItem
import com.example.domain.model.CollegeExamSubjectItem
import com.example.domain.model.CollegeExamType
import com.example.domain.model.CollegeExaminationItem
import com.example.domain.model.CollegeItem
import com.example.domain.model.CollegePracticeTestItem
import com.example.domain.model.CollegeStudentProgressItem
import com.example.domain.model.CollegeSyllabusDocItem
import com.example.domain.model.CollegeSyllabusNodeItem
import com.example.domain.model.HandwrittenAnswerSubmissionItem
import com.example.domain.model.QuestionItem
import com.example.domain.model.SyllabusDifficulty
import com.example.domain.model.SyllabusDocType
import com.example.domain.model.SyllabusExtractionStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AdminTab(val label: String) {
    COLLEGES_EXAMS("Colleges & Exams"),
    SYLLABUS_DOCS("Syllabus & Docs"),
    MAPPING_TESTS("TM Mapping & Tests"),
    STUDENTS_PROGRESS("Students"),
    EVALUATION("Evaluation")
}

data class AdminDashboardUiState(
    val isLoading: Boolean = false,
    val adminAccess: AdminAccessState = AdminAccessState(),
    val colleges: List<CollegeItem> = emptyList(),
    val selectedCollegeId: String? = null,
    val academicYears: List<CollegeAcademicYearItem> = emptyList(),
    val batches: List<CollegeBatchItem> = emptyList(),
    val examinations: List<CollegeExaminationItem> = emptyList(),
    val selectedExamId: String? = null,
    val examSubjects: List<CollegeExamSubjectItem> = emptyList(),
    val syllabusDocs: List<CollegeSyllabusDocItem> = emptyList(),
    val syllabusNodes: List<CollegeSyllabusNodeItem> = emptyList(),
    val practiceTests: List<CollegePracticeTestItem> = emptyList(),
    val studentProgress: List<CollegeStudentProgressItem> = emptyList(),
    val submissions: List<HandwrittenAnswerSubmissionItem> = emptyList(),
    val tmQuestions: List<QuestionItem> = emptyList(),
    val pendingExtraction: SyllabusExtractionResult? = null,
    val isExtractingDocument: Boolean = false,
    val isBusy: Boolean = false
) {
    val selectedCollege: CollegeItem?
        get() = colleges.firstOrNull { it.id == selectedCollegeId } ?: colleges.firstOrNull()

    val selectedExam: CollegeExaminationItem?
        get() = examinations.firstOrNull { it.id == selectedExamId } ?: examinations.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
class MedSignAdminViewModel(
    private val currentUid: String,
    private val collegeRepo: CollegeExamRepository,
    private val writtenRepo: HandwrittenAnswerRepository,
    private val syllabusRepo: SyllabusRepository,
    private val syllabusParser: SyllabusImportParser
) : ViewModel() {

    private val selectedCollegeIdFlow = MutableStateFlow<String?>(null)
    private val selectedExamIdFlow = MutableStateFlow<String?>(null)
    private val pendingExtractionFlow = MutableStateFlow<SyllabusExtractionResult?>(null)
    private val isExtractingFlow = MutableStateFlow(false)
    private val isBusyFlow = MutableStateFlow(false)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    val adminAccessFlow: StateFlow<AdminAccessState> = collegeRepo.observeAdminAccess(currentUid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminAccessState(uid = currentUid))

    private val collegesFlow: StateFlow<List<CollegeItem>> = adminAccessFlow
        .flatMapLatest { access ->
            if (!access.isAdmin) flowOf(emptyList())
            else collegeRepo.observeAdminManagedColleges(currentUid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val effectiveCollegeIdFlow = combine(collegesFlow, selectedCollegeIdFlow) { list, chosen ->
        chosen?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    private val yearsFlow = effectiveCollegeIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else collegeRepo.observeAcademicYears(cid, currentUid)
    }

    private val batchesFlow = effectiveCollegeIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else collegeRepo.observeBatches(cid, currentUid)
    }

    private val examsFlow = effectiveCollegeIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else collegeRepo.observeExaminations(cid, currentUid)
    }

    private val effectiveExamIdFlow = combine(examsFlow, selectedExamIdFlow) { list, chosen ->
        chosen?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    private val examSubjectsFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow) { cid, eid -> cid to eid }
        .flatMapLatest { (cid, eid) ->
            if (cid == null || eid == null) flowOf(emptyList())
            else collegeRepo.observeExamSubjects(cid, eid, currentUid)
        }

    private val syllabusDocsFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow) { cid, eid -> cid to eid }
        .flatMapLatest { (cid, eid) ->
            if (cid == null || eid == null) flowOf(emptyList())
            else collegeRepo.observeSyllabusDocs(cid, eid, currentUid)
        }

    private val syllabusNodesFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow) { cid, eid -> cid to eid }
        .flatMapLatest { (cid, eid) ->
            if (cid == null || eid == null) flowOf(emptyList())
            else collegeRepo.observeSyllabusNodes(cid, eid, currentUid)
        }

    private val practiceTestsFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow) { cid, eid -> cid to eid }
        .flatMapLatest { (cid, eid) ->
            if (cid == null || eid == null) flowOf(emptyList())
            else collegeRepo.observePracticeTests(cid, eid, currentUid)
        }

    private val studentProgressFlow = effectiveCollegeIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else collegeRepo.observeCollegeStudentProgress(cid, currentUid)
    }

    private val submissionsFlow = effectiveCollegeIdFlow.flatMapLatest { cid ->
        if (cid == null) flowOf(emptyList()) else writtenRepo.observeCollegeSubmissionsForAdmin(cid, currentUid)
    }

    private val tmQuestionsFlow = syllabusRepo.allQuestions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val structureBundleFlow = combine(
        adminAccessFlow,
        collegesFlow,
        effectiveCollegeIdFlow,
        yearsFlow,
        batchesFlow
    ) { access, colleges, cid, years, batches ->
        StructureBundle(access, colleges, cid, years, batches)
    }

    private val examBundleFlow = combine(
        examsFlow,
        effectiveExamIdFlow,
        examSubjectsFlow,
        syllabusDocsFlow,
        syllabusNodesFlow
    ) { exams, eid, subjects, docs, nodes ->
        ExamBundle(exams, eid, subjects, docs, nodes)
    }

    private val workBundleFlow = combine(
        practiceTestsFlow,
        studentProgressFlow,
        submissionsFlow,
        tmQuestionsFlow
    ) { tests, progress, subs, tmQs ->
        WorkBundle(tests, progress, subs, tmQs)
    }

    val uiState: StateFlow<AdminDashboardUiState> = combine(
        structureBundleFlow,
        examBundleFlow,
        workBundleFlow,
        pendingExtractionFlow,
        combine(isExtractingFlow, isBusyFlow) { ext, busy -> ext to busy }
    ) { s, e, w, pending, (extracting, busy) ->
        AdminDashboardUiState(
            adminAccess = s.access,
            colleges = s.colleges,
            selectedCollegeId = s.selectedCollegeId,
            academicYears = s.years,
            batches = s.batches,
            examinations = e.exams,
            selectedExamId = e.selectedExamId,
            examSubjects = e.subjects,
            syllabusDocs = e.docs,
            syllabusNodes = e.nodes,
            practiceTests = w.tests,
            studentProgress = w.progress,
            submissions = w.submissions,
            tmQuestions = w.tmQuestions,
            pendingExtraction = pending,
            isExtractingDocument = extracting,
            isBusy = busy
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AdminDashboardUiState(isLoading = true))

    fun selectCollege(collegeId: String) {
        selectedCollegeIdFlow.value = collegeId
        selectedExamIdFlow.value = null
    }

    fun selectExam(examId: String) {
        selectedExamIdFlow.value = examId
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearPendingExtraction() {
        pendingExtractionFlow.value = null
    }

    fun saveCollege(
        existingId: String?,
        name: String,
        shortCode: String,
        universityName: String,
        city: String,
        openCatalog: Boolean
    ) {
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.createOrUpdateCollege(existingId, name, shortCode, universityName, city, openCatalog)
                .onSuccess { id ->
                    selectedCollegeIdFlow.value = id
                    _statusMessage.value = if (existingId == null) "College created in Firestore." else "College updated."
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save college." }
            isBusyFlow.value = false
        }
    }

    fun createAcademicYear(title: String, yearOrder: Int) {
        val college = uiState.value.selectedCollege ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.createAcademicYear(college.id, title, yearOrder, college.adminUids)
                .onSuccess { _statusMessage.value = "Academic year added." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to add academic year." }
            isBusyFlow.value = false
        }
    }

    fun createBatch(academicYearId: String, name: String, admissionYear: Int) {
        val college = uiState.value.selectedCollege ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.createBatch(college.id, academicYearId, name, admissionYear, college.adminUids)
                .onSuccess { _statusMessage.value = "MBBS batch added." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to add batch." }
            isBusyFlow.value = false
        }
    }

    fun saveExamination(
        existingExamId: String?,
        academicYearId: String,
        batchId: String,
        examType: CollegeExamType,
        title: String,
        startEpochDay: Long,
        endEpochDay: Long,
        circularSummary: String,
        published: Boolean
    ) {
        val college = uiState.value.selectedCollege ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.saveExamination(
                existingExamId = existingExamId,
                collegeId = college.id,
                academicYearId = academicYearId,
                batchId = batchId,
                examType = examType,
                title = title,
                startDateEpochDay = startEpochDay,
                endDateEpochDay = endEpochDay,
                circularSummary = circularSummary,
                published = published,
                adminUids = college.adminUids
            ).onSuccess { eid ->
                selectedExamIdFlow.value = eid
                _statusMessage.value = if (published) "Examination saved & published." else "Examination saved as draft."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save examination."
            }
            isBusyFlow.value = false
        }
    }

    fun saveExamSubject(
        subjectId: String,
        subjectName: String,
        examDateEpochDay: Long,
        maxMarks: Int,
        published: Boolean,
        verified: Boolean
    ) {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        val exam = state.selectedExam ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.saveExamSubject(
                collegeId = college.id,
                examId = exam.id,
                subjectId = subjectId,
                subjectName = subjectName,
                examDateEpochDay = examDateEpochDay,
                maxMarks = maxMarks,
                published = published,
                verified = verified,
                adminUids = college.adminUids
            ).onSuccess {
                _statusMessage.value = "Exam date & subject saved."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save subject exam date."
            }
            isBusyFlow.value = false
        }
    }

    fun extractDocumentForReview(
        uri: Uri,
        docType: SyllabusDocType,
        defaultSubjectName: String,
        useAiExtraction: Boolean
    ) {
        viewModelScope.launch {
            isExtractingFlow.value = true
            syllabusParser.extractFromUri(uri, docType, defaultSubjectName, useAiExtraction)
                .onSuccess { result ->
                    pendingExtractionFlow.value = result
                    _statusMessage.value = result.warningMessage
                        ?: "Extracted ${result.draftNodes.size} syllabus entries. Review & save verbatim."
                }
                .onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Failed to inspect selected file."
                }
            isExtractingFlow.value = false
        }
    }

    fun uploadOfficialDocumentAndCommitDrafts(
        docType: SyllabusDocType,
        sourceLabel: String,
        fileUri: Uri?,
        documentName: String,
        extractionStatus: SyllabusExtractionStatus,
        previewText: String,
        subjectId: String,
        subjectName: String,
        draftNodes: List<ParsedSyllabusDraftNode>,
        published: Boolean
    ) {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        val exam = state.selectedExam ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.uploadOfficialSyllabusDocument(
                collegeId = college.id,
                examId = exam.id,
                docType = docType,
                sourceLabel = sourceLabel,
                fileUri = fileUri,
                documentNameOverride = documentName,
                extractionStatus = extractionStatus,
                extractedPreviewText = previewText,
                published = published,
                adminUids = college.adminUids
            ).onSuccess { (docId, storageNotice) ->
                var savedCount = 0
                draftNodes.forEachIndexed { idx, draft ->
                    val res = collegeRepo.saveSyllabusNode(
                        existingNodeId = null,
                        collegeId = college.id,
                        examId = exam.id,
                        subjectId = subjectId,
                        subjectName = subjectName,
                        chapterTitle = draft.chapterTitle,
                        topicTitle = draft.topicTitle,
                        subtopicTitle = draft.subtopicTitle,
                        difficulty = SyllabusDifficulty.fromRaw(draft.difficulty),
                        estimatedMinutes = draft.estimatedMinutes,
                        orderIndex = state.syllabusNodes.size + idx + 1,
                        sourceDocId = docId,
                        verified = extractionStatus == SyllabusExtractionStatus.VERIFIED,
                        published = published,
                        mappedTmQuestionIds = emptyList(),
                        adminUids = college.adminUids
                    )
                    if (res.isSuccess) savedCount++
                }
                pendingExtractionFlow.value = null
                val msg = buildString {
                    append("Saved official document & $savedCount syllabus topics.")
                    if (!storageNotice.isNullOrBlank()) append(" $storageNotice")
                }
                _statusMessage.value = msg
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Document upload failed."
            }
            isBusyFlow.value = false
        }
    }

    fun saveSyllabusNode(
        existingNodeId: String?,
        subjectId: String,
        subjectName: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicTitle: String,
        difficulty: SyllabusDifficulty,
        estimatedMinutes: Int,
        verified: Boolean,
        published: Boolean,
        mappedTmQuestionIds: List<String>
    ) {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        val exam = state.selectedExam ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.saveSyllabusNode(
                existingNodeId = existingNodeId,
                collegeId = college.id,
                examId = exam.id,
                subjectId = subjectId,
                subjectName = subjectName,
                chapterTitle = chapterTitle,
                topicTitle = topicTitle,
                subtopicTitle = subtopicTitle,
                difficulty = difficulty,
                estimatedMinutes = estimatedMinutes,
                orderIndex = state.syllabusNodes.size + 1,
                sourceDocId = null,
                verified = verified,
                published = published,
                mappedTmQuestionIds = mappedTmQuestionIds,
                adminUids = college.adminUids
            ).onSuccess {
                _statusMessage.value = "Syllabus topic saved."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save syllabus topic."
            }
            isBusyFlow.value = false
        }
    }

    fun deleteSyllabusNode(nodeId: String) {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        val exam = state.selectedExam ?: return
        viewModelScope.launch {
            collegeRepo.deleteSyllabusNode(college.id, exam.id, nodeId)
                .onSuccess { _statusMessage.value = "Syllabus topic deleted." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete node." }
        }
    }

    fun toggleQuestionMappingOnNode(node: CollegeSyllabusNodeItem, questionId: String) {
        val current = node.mappedTmQuestionIds.toMutableList()
        if (questionId in current) current.remove(questionId) else current.add(questionId)
        saveSyllabusNode(
            existingNodeId = node.id,
            subjectId = node.subjectId,
            subjectName = node.subjectName,
            chapterTitle = node.chapterTitle,
            topicTitle = node.topicTitle,
            subtopicTitle = node.subtopicTitle,
            difficulty = node.difficulty,
            estimatedMinutes = node.estimatedMinutes,
            verified = node.verified,
            published = node.published,
            mappedTmQuestionIds = current.take(40)
        )
    }

    fun createPracticeTest(
        title: String,
        subjectName: String,
        durationMinutes: Int,
        totalMarks: Int,
        questionIds: List<String>,
        published: Boolean
    ) {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        val exam = state.selectedExam ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.savePracticeTest(
                collegeId = college.id,
                examId = exam.id,
                title = title,
                subjectName = subjectName,
                durationMinutes = durationMinutes,
                totalMarks = totalMarks,
                questionIds = questionIds,
                published = published,
                adminUids = college.adminUids
            ).onSuccess {
                _statusMessage.value = "College practice test saved."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save practice test."
            }
            isBusyFlow.value = false
        }
    }

    fun assignStudent(
        studentUid: String,
        studentEmail: String,
        studentName: String,
        academicYearId: String,
        batchId: String,
        assignedExamIds: List<String>
    ) {
        val college = uiState.value.selectedCollege ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.assignStudentUidToCollege(
                college = college,
                studentUid = studentUid,
                studentEmail = studentEmail,
                studentName = studentName,
                academicYearId = academicYearId,
                batchId = batchId,
                assignedExamIds = assignedExamIds
            ).onSuccess {
                _statusMessage.value = "Student enrolled to ${college.shortCode}."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to enroll student."
            }
            isBusyFlow.value = false
        }
    }

    fun markSubmissionUnderEvaluation(submission: HandwrittenAnswerSubmissionItem) {
        viewModelScope.launch {
            writtenRepo.markUnderEvaluation(submission.collegeId, submission.id)
                .onSuccess { _statusMessage.value = "Marked as Under Evaluation." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to update status." }
        }
    }

    fun submitFacultyEvaluation(
        submission: HandwrittenAnswerSubmissionItem,
        awardedMarks: Int,
        coveredPointsRaw: String,
        missingPointsRaw: String,
        incorrectRaw: String,
        comments: String,
        modelAnswer: String,
        improvementSuggestions: String,
        returnForRevision: Boolean
    ) {
        viewModelScope.launch {
            isBusyFlow.value = true
            val toList = { raw: String ->
                raw.lineSequence().flatMap { it.split(";") }.map { it.trim() }.filter { it.isNotEmpty() }.toList()
            }
            writtenRepo.submitHumanEvaluation(
                collegeId = submission.collegeId,
                submissionId = submission.id,
                maxMarks = submission.maxMarks,
                awardedMarks = awardedMarks,
                coveredPoints = toList(coveredPointsRaw),
                missingPoints = toList(missingPointsRaw),
                incorrectStatements = toList(incorrectRaw),
                evaluatorComments = comments,
                modelAnswer = modelAnswer,
                improvementSuggestions = improvementSuggestions,
                returnForRevision = returnForRevision
            ).onSuccess {
                _statusMessage.value = if (returnForRevision) {
                    "Returned to student for revision."
                } else {
                    "Official marks saved & answer marked Evaluated."
                }
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save evaluation."
            }
            isBusyFlow.value = false
        }
    }

    private data class StructureBundle(
        val access: AdminAccessState,
        val colleges: List<CollegeItem>,
        val selectedCollegeId: String?,
        val years: List<CollegeAcademicYearItem>,
        val batches: List<CollegeBatchItem>
    )

    private data class ExamBundle(
        val exams: List<CollegeExaminationItem>,
        val selectedExamId: String?,
        val subjects: List<CollegeExamSubjectItem>,
        val docs: List<CollegeSyllabusDocItem>,
        val nodes: List<CollegeSyllabusNodeItem>
    )

    private data class WorkBundle(
        val tests: List<CollegePracticeTestItem>,
        val progress: List<CollegeStudentProgressItem>,
        val submissions: List<HandwrittenAnswerSubmissionItem>,
        val tmQuestions: List<QuestionItem>
    )

    class Factory(
        private val currentUid: String,
        private val collegeRepo: CollegeExamRepository,
        private val writtenRepo: HandwrittenAnswerRepository,
        private val syllabusRepo: SyllabusRepository,
        private val syllabusParser: SyllabusImportParser
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MedSignAdminViewModel(currentUid, collegeRepo, writtenRepo, syllabusRepo, syllabusParser) as T
        }
    }
}
