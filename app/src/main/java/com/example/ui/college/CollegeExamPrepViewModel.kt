package com.example.ui.college

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.college.CollegeExamRepository
import com.example.data.college.ExamTimetableGenerator
import com.example.data.repository.SyllabusRepository
import com.example.data.study.SpacedRepetitionScheduler
import com.example.domain.model.AnswerStatus
import com.example.domain.model.CollegeAcademicYearItem
import com.example.domain.model.CollegeBatchItem
import com.example.domain.model.CollegeEnrollmentItem
import com.example.domain.model.CollegeExamSubjectItem
import com.example.domain.model.CollegeExaminationItem
import com.example.domain.model.CollegeItem
import com.example.domain.model.CollegePracticeTestItem
import com.example.domain.model.CollegeSyllabusDocItem
import com.example.domain.model.CollegeSyllabusNodeItem
import com.example.domain.model.GeneratedExamStudyBlock
import com.example.domain.model.QuestionItem
import com.example.domain.model.StudyPlanPeriod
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

data class CollegeExamPrepUiState(
    val isLoading: Boolean = false,
    val colleges: List<CollegeItem> = emptyList(),
    val enrollments: List<CollegeEnrollmentItem> = emptyList(),
    val selectedCollegeId: String? = null,
    val academicYears: List<CollegeAcademicYearItem> = emptyList(),
    val batches: List<CollegeBatchItem> = emptyList(),
    val examinations: List<CollegeExaminationItem> = emptyList(),
    val selectedExamId: String? = null,
    val examSubjects: List<CollegeExamSubjectItem> = emptyList(),
    val syllabusDocs: List<CollegeSyllabusDocItem> = emptyList(),
    val syllabusNodes: List<CollegeSyllabusNodeItem> = emptyList(),
    val practiceTests: List<CollegePracticeTestItem> = emptyList(),
    val tmQuestionsById: Map<String, QuestionItem> = emptyMap(),
    val dailyStudyHours: Int = 4,
    val includeOutsideSyllabus: Boolean = false,
    val completedNodeIds: Set<String> = emptySet(),
    val completedBlockIds: Set<String> = emptySet(),
    val studyBlocks: List<GeneratedExamStudyBlock> = emptyList(),
    val isBusy: Boolean = false
) {
    val selectedCollege: CollegeItem?
        get() = colleges.firstOrNull { it.id == selectedCollegeId } ?: colleges.firstOrNull()

    val isEnrolledInSelected: Boolean
        get() = selectedCollege?.let { col -> enrollments.any { it.collegeId == col.id } } ?: false

    val selectedExam: CollegeExaminationItem?
        get() = examinations.firstOrNull { it.id == selectedExamId } ?: examinations.firstOrNull()
}

@OptIn(ExperimentalCoroutinesApi::class)
class CollegeExamPrepViewModel(
    private val currentUid: String,
    private val studentName: String,
    private val initialCollegeId: String?,
    private val collegeRepo: CollegeExamRepository,
    private val syllabusRepo: SyllabusRepository
) : ViewModel() {

    private val selectedCollegeIdFlow = MutableStateFlow(initialCollegeId)
    private val selectedExamIdFlow = MutableStateFlow<String?>(null)
    private val dailyHoursFlow = MutableStateFlow(4)
    private val includeOutsideFlow = MutableStateFlow(false)
    private val completedNodesFlow = MutableStateFlow<Set<String>>(emptySet())
    private val completedBlocksFlow = MutableStateFlow<Set<String>>(emptySet())
    private val customRescheduledBlocksFlow = MutableStateFlow<List<GeneratedExamStudyBlock>?>(null)
    private val isBusyFlow = MutableStateFlow(false)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    private val collegesFlow = collegeRepo.observeAvailableCollegesForStudent(currentUid)
    private val enrollmentsFlow = collegeRepo.observeStudentEnrollments(currentUid)

    private val effectiveCollegeIdFlow = combine(collegesFlow, selectedCollegeIdFlow) { list, chosen ->
        chosen?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    private val activeMemberFlow = combine(enrollmentsFlow, effectiveCollegeIdFlow) { enrolls, cid ->
        cid != null && enrolls.any { it.collegeId == cid }
    }

    private val yearsFlow = combine(effectiveCollegeIdFlow, activeMemberFlow) { cid, enrolled -> cid to enrolled }
        .flatMapLatest { (cid, enrolled) ->
            if (cid == null || !enrolled) flowOf(emptyList()) else collegeRepo.observeAcademicYears(cid, null)
        }

    private val batchesFlow = combine(effectiveCollegeIdFlow, activeMemberFlow) { cid, enrolled -> cid to enrolled }
        .flatMapLatest { (cid, enrolled) ->
            if (cid == null || !enrolled) flowOf(emptyList()) else collegeRepo.observeBatches(cid, null)
        }

    private val examsFlow = combine(effectiveCollegeIdFlow, activeMemberFlow) { cid, enrolled -> cid to enrolled }
        .flatMapLatest { (cid, enrolled) ->
            if (cid == null || !enrolled) flowOf(emptyList()) else collegeRepo.observeExaminations(cid, null)
        }

    private val effectiveExamIdFlow = combine(examsFlow, selectedExamIdFlow) { list, chosen ->
        chosen?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
    }

    private val subjectsFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow, activeMemberFlow) { cid, eid, enrolled ->
        Triple(cid, eid, enrolled)
    }.flatMapLatest { (cid, eid, enrolled) ->
        if (cid == null || eid == null || !enrolled) flowOf(emptyList())
        else collegeRepo.observeExamSubjects(cid, eid, null)
    }

    private val docsFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow, activeMemberFlow) { cid, eid, enrolled ->
        Triple(cid, eid, enrolled)
    }.flatMapLatest { (cid, eid, enrolled) ->
        if (cid == null || eid == null || !enrolled) flowOf(emptyList())
        else collegeRepo.observeSyllabusDocs(cid, eid, null)
    }

    private val nodesFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow, activeMemberFlow) { cid, eid, enrolled ->
        Triple(cid, eid, enrolled)
    }.flatMapLatest { (cid, eid, enrolled) ->
        if (cid == null || eid == null || !enrolled) flowOf(emptyList())
        else collegeRepo.observeSyllabusNodes(cid, eid, null)
    }

    private val testsFlow = combine(effectiveCollegeIdFlow, effectiveExamIdFlow, activeMemberFlow) { cid, eid, enrolled ->
        Triple(cid, eid, enrolled)
    }.flatMapLatest { (cid, eid, enrolled) ->
        if (cid == null || eid == null || !enrolled) flowOf(emptyList())
        else collegeRepo.observePracticeTests(cid, eid, null)
    }

    private val tmByIdFlow = syllabusRepo.allQuestions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val baseCollegeBundle = combine(
        collegesFlow,
        enrollmentsFlow,
        effectiveCollegeIdFlow,
        yearsFlow,
        batchesFlow
    ) { cols, enrolls, cid, years, batches ->
        BaseCollegeBundle(cols, enrolls, cid, years, batches)
    }

    private val examDetailBundle = combine(
        examsFlow,
        effectiveExamIdFlow,
        subjectsFlow,
        docsFlow,
        nodesFlow
    ) { exams, eid, subjs, docs, nodes ->
        ExamDetailBundle(exams, eid, subjs, docs, nodes)
    }

    private val plannerConfigBundle = combine(
        dailyHoursFlow,
        includeOutsideFlow,
        completedNodesFlow,
        completedBlocksFlow,
        customRescheduledBlocksFlow
    ) { hrs, outside, doneNodes, doneBlocks, customBlocks ->
        PlannerConfigBundle(hrs, outside, doneNodes, doneBlocks, customBlocks)
    }

    val uiState: StateFlow<CollegeExamPrepUiState> = combine(
        baseCollegeBundle,
        examDetailBundle,
        testsFlow,
        tmByIdFlow,
        plannerConfigBundle,
        isBusyFlow
    ) { values ->
        val base = values[0] as BaseCollegeBundle
        val exam = values[1] as ExamDetailBundle
        @Suppress("UNCHECKED_CAST")
        val tests = values[2] as List<CollegePracticeTestItem>
        @Suppress("UNCHECKED_CAST")
        val tmList = values[3] as List<QuestionItem>
        val cfg = values[4] as PlannerConfigBundle
        val busy = values[5] as Boolean

        val tmMap = tmList.associateBy { it.id }
        val today = SpacedRepetitionScheduler.currentLocalEpochDay()
        val rawBlocks = cfg.customBlocks ?: ExamTimetableGenerator.generateTimetable(
            examSubjects = exam.subjects,
            officialNodes = exam.nodes,
            completedNodeIds = cfg.completedNodeIds,
            dailyStudyHours = cfg.dailyHours,
            startEpochDay = today,
            includeOutsideSyllabus = cfg.includeOutside
        )
        val annotatedBlocks = rawBlocks.map { block ->
            block.copy(isCompleted = block.id in cfg.completedBlockIds)
        }

        CollegeExamPrepUiState(
            colleges = base.colleges,
            enrollments = base.enrollments,
            selectedCollegeId = base.selectedCollegeId,
            academicYears = base.years,
            batches = base.batches,
            examinations = exam.exams,
            selectedExamId = exam.selectedExamId,
            examSubjects = exam.subjects,
            syllabusDocs = exam.docs,
            syllabusNodes = exam.nodes,
            practiceTests = tests,
            tmQuestionsById = tmMap,
            dailyStudyHours = cfg.dailyHours,
            includeOutsideSyllabus = cfg.includeOutside,
            completedNodeIds = cfg.completedNodeIds,
            completedBlockIds = cfg.completedBlockIds,
            studyBlocks = annotatedBlocks,
            isBusy = busy
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CollegeExamPrepUiState(isLoading = true))

    init {
        viewModelScope.launch {
            val prefs = syllabusRepo.studentPreferences.first()
            dailyHoursFlow.value = prefs.dailyTargetHours.coerceIn(1, 16)
        }
    }

    fun selectCollege(collegeId: String) {
        selectedCollegeIdFlow.value = collegeId
        selectedExamIdFlow.value = null
        customRescheduledBlocksFlow.value = null
    }

    fun selectExam(examId: String) {
        selectedExamIdFlow.value = examId
        customRescheduledBlocksFlow.value = null
    }

    fun updateDailyHours(hours: Int) {
        dailyHoursFlow.value = hours.coerceIn(1, 14)
        customRescheduledBlocksFlow.value = null
    }

    fun setIncludeOutsideSyllabus(enabled: Boolean) {
        includeOutsideFlow.value = enabled
        customRescheduledBlocksFlow.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun enrollInSelectedOpenCollege() {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        viewModelScope.launch {
            isBusyFlow.value = true
            collegeRepo.selfEnrollInOpenCollege(
                college = college,
                studentName = studentName,
                academicYearId = "year_3",
                batchId = "batch_default"
            ).onSuccess {
                _statusMessage.value = "Joined ${college.name} syllabus workspace."
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Unable to join college."
            }
            isBusyFlow.value = false
        }
    }

    fun toggleNodeCompleted(node: CollegeSyllabusNodeItem) {
        val next = completedNodesFlow.value.toMutableSet()
        if (node.id in next) next.remove(node.id) else next.add(node.id)
        completedNodesFlow.value = next
        customRescheduledBlocksFlow.value = null
        syncProgressSnapshot()
    }

    fun toggleStudyBlockCompleted(block: GeneratedExamStudyBlock) {
        val next = completedBlocksFlow.value.toMutableSet()
        if (block.id in next) next.remove(block.id) else next.add(block.id)
        completedBlocksFlow.value = next
        syncProgressSnapshot()
    }

    fun rescheduleIncompleteBlocks() {
        val state = uiState.value
        val today = SpacedRepetitionScheduler.currentLocalEpochDay()
        val updated = ExamTimetableGenerator.rescheduleIncompleteBlocks(
            blocks = state.studyBlocks,
            newStartEpochDay = today,
            dailyStudyHours = state.dailyStudyHours
        )
        customRescheduledBlocksFlow.value = updated
        _statusMessage.value = "Incomplete tasks rescheduled across your remaining days before exam."
    }

    fun pushBlockToMainStudyPlanner(block: GeneratedExamStudyBlock) {
        viewModelScope.launch {
            syllabusRepo.addStudyPlanTask(
                title = "${block.phase.shortTag}: ${block.topicTitle}",
                subjectId = block.subjectId,
                subjectName = block.subjectName,
                questionId = null,
                planPeriod = StudyPlanPeriod.DAILY,
                scheduledDateEpochDay = block.scheduledDateEpochDay,
                targetMinutes = block.durationMinutes,
                reminderEnabled = false,
                reminderHour = 19,
                reminderMinute = 0,
                notes = "${block.chapterTitle} • ${block.phase.label}"
            )
            _statusMessage.value = "Added '${block.topicTitle}' (${block.phase.label}) to Study Hub Planner."
        }
    }

    private fun syncProgressSnapshot() {
        val state = uiState.value
        val college = state.selectedCollege ?: return
        if (!state.isEnrolledInSelected) return
        val enrollment = state.enrollments.firstOrNull { it.collegeId == college.id }
        val completedQCount = state.tmQuestionsById.values.count { it.answerStatus == AnswerStatus.COMPLETED }
        val minutesLogged = state.studyBlocks.filter { it.isCompleted }.sumOf { it.durationMinutes }
        viewModelScope.launch {
            collegeRepo.syncStudentProgressSummary(
                collegeId = college.id,
                collegeAdminUids = college.adminUids,
                studentName = studentName.ifBlank { "MBBS Student" },
                academicYearId = enrollment?.academicYearId ?: "year_3",
                batchId = enrollment?.batchId ?: "batch_default",
                completedTopicsCount = state.completedNodeIds.size,
                totalTopicsCount = state.syllabusNodes.size,
                completedQuestionsCount = completedQCount,
                writtenAnswersCount = 0,
                studyMinutesLogged = minutesLogged
            )
        }
    }

    private data class BaseCollegeBundle(
        val colleges: List<CollegeItem>,
        val enrollments: List<CollegeEnrollmentItem>,
        val selectedCollegeId: String?,
        val years: List<CollegeAcademicYearItem>,
        val batches: List<CollegeBatchItem>
    )

    private data class ExamDetailBundle(
        val exams: List<CollegeExaminationItem>,
        val selectedExamId: String?,
        val subjects: List<CollegeExamSubjectItem>,
        val docs: List<CollegeSyllabusDocItem>,
        val nodes: List<CollegeSyllabusNodeItem>
    )

    private data class PlannerConfigBundle(
        val dailyHours: Int,
        val includeOutside: Boolean,
        val completedNodeIds: Set<String>,
        val completedBlockIds: Set<String>,
        val customBlocks: List<GeneratedExamStudyBlock>?
    )

    class Factory(
        private val currentUid: String,
        private val studentName: String,
        private val initialCollegeId: String?,
        private val collegeRepo: CollegeExamRepository,
        private val syllabusRepo: SyllabusRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CollegeExamPrepViewModel(currentUid, studentName, initialCollegeId, collegeRepo, syllabusRepo) as T
        }
    }
}
