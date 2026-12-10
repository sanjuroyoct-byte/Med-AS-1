package com.example.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicDateUtils
import com.example.data.academic.AcademicManagementRepository
import com.example.data.checklist.QuestionChecklistRepository
import com.example.data.college.CollegeExamRepository
import com.example.data.local.MedAsDao
import com.example.data.notesstudio.AiNotesStudioRepository
import com.example.data.parent.ParentDailyReviewRepository
import com.example.data.repository.SyllabusRepository
import com.example.domain.checklist.QuestionChecklistMatcher
import com.example.domain.model.AcademicAuditLogItem
import com.example.domain.model.AdminAccessState
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.DailyTheoryTest
import com.example.domain.model.DayScheduleSummary
import com.example.domain.model.NextDayScheduleGateEvaluation
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.StudyMaterialPackage
import com.example.domain.model.TheoryQuestionType
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

data class TmScheduleQuestionItem(
    val questionId: String,
    val subjectId: String,
    val subjectName: String,
    val subjectShortCode: String,
    val chapterId: String,
    val chapterTitle: String,
    val questionText: String,
    val questionType: String,
    val starCount: Int,
    val originalStarMark: String,
    val marksHint: String? = null,
    val sourcePage: Int = 0,
    val checklistQuestionId: String? = null
)

data class DailyScheduleUiState(
    val todayEpochDay: Long = AcademicDateUtils.todayEpochDay(),
    val selectedEpochDay: Long = AcademicDateUtils.todayEpochDay(),
    val selectedSubjectFilter: String = "ALL",
    val daySummary: DayScheduleSummary = DayScheduleSummary(
        epochDay = AcademicDateUtils.todayEpochDay(),
        topics = emptyList(),
        totalCount = 0,
        completedCount = 0,
        inProgressCount = 0,
        overdueCount = 0,
        pendingCount = 0,
        mandatoryTotalCount = 0,
        mandatoryCompletedCount = 0,
        progressPercent = 0,
        isDailyTestUnlocked = false
    ),
    val filteredTopics: List<DailyScheduleTopic> = emptyList(),
    val availableSubjects: List<String> = emptyList(),
    val weeklyCompletionPercent: Int = 0,
    val weeklyCompletedCount: Int = 0,
    val weeklyTotalCount: Int = 0,
    val overallCompletionPercent: Int = 0,
    val overallCompletedCount: Int = 0,
    val overallTotalCount: Int = 0,
    val totalOverdueAcrossAllDays: Int = 0,
    val recentCompletedHistory: List<DailyScheduleTopic> = emptyList(),
    val recentAuditLogs: List<AcademicAuditLogItem> = emptyList(),
    val configuredDailyTest: DailyTheoryTest? = null,
    val nextDayGate: NextDayScheduleGateEvaluation? = null,
    val publishedMaterialsByTopicId: Map<String, List<StudyMaterialPackage>> = emptyMap(),
    val tmBankQuestions: List<TmScheduleQuestionItem> = emptyList(),
    val isLoadingTmBank: Boolean = false,
    val adminAccess: AdminAccessState = AdminAccessState(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class DailyScheduleViewModel(
    private val repo: AcademicManagementRepository,
    private val collegeRepo: CollegeExamRepository,
    private val reviewRepo: ParentDailyReviewRepository,
    private val notesStudioRepo: AiNotesStudioRepository,
    private val syllabusRepo: SyllabusRepository? = null,
    private val medAsDao: MedAsDao? = null,
    private val checklistRepo: QuestionChecklistRepository? = null
) : ViewModel() {

    private val selectedEpochDay = MutableStateFlow(AcademicDateUtils.todayEpochDay())
    private val selectedSubjectFilter = MutableStateFlow("ALL")
    private val tmBankQuestions = MutableStateFlow<List<TmScheduleQuestionItem>>(emptyList())
    private val isLoadingTmBank = MutableStateFlow(medAsDao != null)
    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val currentUid: String
        get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: repo.currentUidOrLocal()

    private val adminAccessFlow = collegeRepo.observeAdminAccess(
        runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
    )

    private data class CoreScheduleBundle(
        val allTopics: List<DailyScheduleTopic>,
        val allDailyTests: List<DailyTheoryTest>,
        val auditLogs: List<AcademicAuditLogItem>,
        val adminAccess: AdminAccessState,
        val publishedMaterials: List<StudyMaterialPackage>
    )

    private val coreBundleFlow = combine(
        repo.observeAllScheduleTopics(),
        repo.observeAllDailyTests(),
        repo.observeRecentAuditLogs(40),
        adminAccessFlow,
        notesStudioRepo.observePublishedPackagesForStudent()
    ) { topics, tests, logs, access, materials ->
        CoreScheduleBundle(topics, tests, logs, access, materials)
    }

    private data class FeedbackState(
        val busy: Boolean,
        val status: String?,
        val error: String?,
        val tmQuestions: List<TmScheduleQuestionItem>,
        val loadingTm: Boolean
    )

    private val feedbackFlow = combine(
        isBusy,
        statusMessage,
        errorMessage,
        tmBankQuestions,
        isLoadingTmBank
    ) { b, s, e, tm, loadingTm ->
        FeedbackState(b, s, e, tm, loadingTm)
    }

    private val nextDayGateFlow = selectedEpochDay.flatMapLatest { epochDay ->
        reviewRepo.observeNextDayScheduleGate(currentUid, epochDay)
    }

    val uiState: StateFlow<DailyScheduleUiState> = combine(
        selectedEpochDay,
        selectedSubjectFilter,
        coreBundleFlow,
        feedbackFlow,
        nextDayGateFlow
    ) { epochDay, subjectFilter, bundle, feedback, nextDayGate ->
        val today = AcademicDateUtils.todayEpochDay()
        val dayTopics = bundle.allTopics.filter { it.scheduledDateEpochDay == epochDay }
        val daySummary = repo.buildDaySummary(epochDay, dayTopics, today)

        val subjects = bundle.allTopics.map { it.subjectName }.distinct().sorted()
        val filtered = if (subjectFilter == "ALL") {
            dayTopics
        } else {
            dayTopics.filter { it.subjectName.equals(subjectFilter, ignoreCase = true) }
        }

        // Weekly window: selectedDay - 6 .. selectedDay
        val weekStart = epochDay - 6
        val weekTopics = bundle.allTopics.filter { it.scheduledDateEpochDay in weekStart..epochDay }
        val weekDone = weekTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val weekPct = if (weekTopics.isEmpty()) 0 else ((weekDone * 100.0) / weekTopics.size).roundToInt()

        val overallDone = bundle.allTopics.count { it.status == ScheduleTopicStatus.COMPLETED }
        val overallPct = if (bundle.allTopics.isEmpty()) 0 else ((overallDone * 100.0) / bundle.allTopics.size).roundToInt()
        val totalOverdue = bundle.allTopics.count { it.effectiveStatus(today) == ScheduleTopicStatus.OVERDUE }

        val history = bundle.allTopics
            .filter { it.completedAtEpochMs != null }
            .sortedByDescending { it.completedAtEpochMs ?: 0L }
            .take(20)

        val configuredTest = bundle.allDailyTests.firstOrNull { it.scheduledDateEpochDay == epochDay }

        DailyScheduleUiState(
            todayEpochDay = today,
            selectedEpochDay = epochDay,
            selectedSubjectFilter = subjectFilter,
            daySummary = daySummary,
            filteredTopics = filtered,
            availableSubjects = subjects,
            weeklyCompletionPercent = weekPct,
            weeklyCompletedCount = weekDone,
            weeklyTotalCount = weekTopics.size,
            overallCompletionPercent = overallPct,
            overallCompletedCount = overallDone,
            overallTotalCount = bundle.allTopics.size,
            totalOverdueAcrossAllDays = totalOverdue,
            recentCompletedHistory = history,
            recentAuditLogs = bundle.auditLogs.filter { it.entityType == "SCHEDULE_TOPIC" }.take(15),
            configuredDailyTest = configuredTest,
            nextDayGate = nextDayGate,
            publishedMaterialsByTopicId = bundle.publishedMaterials
                .filter { !it.linkedScheduleTopicId.isNullOrBlank() }
                .groupBy { it.linkedScheduleTopicId!! },
            tmBankQuestions = feedback.tmQuestions,
            isLoadingTmBank = feedback.loadingTm,
            adminAccess = bundle.adminAccess,
            isBusy = feedback.busy,
            statusMessage = feedback.status,
            errorMessage = feedback.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DailyScheduleUiState()
    )

    init {
        viewModelScope.launch {
            repo.syncAllWithCloud(uiState.value.adminAccess.isAdmin)
        }
        if (medAsDao != null) {
            viewModelScope.launch {
                isLoadingTmBank.value = true
                runCatching { syllabusRepo?.ensureOfficialTmBanksImported() }
                medAsDao.observeAllQuestions().collect { rows ->
                    val items = withContext(Dispatchers.IO) {
                        val chaptersById = medAsDao.getAllChaptersSync().associateBy { it.id }
                        val subjectMetaCache = mutableMapOf<String, Pair<String, String>>()
                        rows.map { q ->
                            val (subjName, shortCode) = subjectMetaCache.getOrPut(q.subjectId) {
                                val entity = medAsDao.getSubjectByIdSync(q.subjectId)
                                if (entity != null) {
                                    canonicalSubjectLabel(q.subjectId, entity.name) to entity.shortCode
                                } else {
                                    canonicalSubjectLabel(q.subjectId, q.subjectId) to fallbackShortCode(q.subjectId)
                                }
                            }
                            val chapterTitle = chaptersById[q.chapterId]?.title?.takeIf { it.isNotBlank() }
                                ?: "General"
                            val formattedType = when (q.questionType.uppercase()) {
                                QuestionFormatType.LAQ.name -> "LAQ"
                                QuestionFormatType.VSAQ.name -> "VSAQ"
                                else -> "SAQ / VSAQ"
                            }
                            TmScheduleQuestionItem(
                                questionId = q.id,
                                subjectId = q.subjectId,
                                subjectName = subjName,
                                subjectShortCode = shortCode,
                                chapterId = q.chapterId,
                                chapterTitle = chapterTitle,
                                questionText = q.originalText.trim(),
                                questionType = formattedType,
                                starCount = q.starCount,
                                originalStarMark = q.originalStarMark,
                                marksHint = q.marksHint,
                                sourcePage = q.sourcePage
                            )
                        }
                    }
                    tmBankQuestions.value = items
                    isLoadingTmBank.value = false
                }
            }
        }
    }

    private fun canonicalSubjectLabel(subjectId: String, rawName: String): String = when (subjectId) {
        "subj_psm" -> "PSM (Community Medicine)"
        "subj_fmt_y3" -> "FMT (Forensic Medicine)"
        "subj_ophth" -> "Ophthalmology"
        "subj_ent" -> "ENT"
        else -> rawName.trim().ifBlank { subjectId }
    }

    private fun fallbackShortCode(subjectId: String): String = when (subjectId) {
        "subj_psm" -> "PSM"
        "subj_fmt_y3" -> "FMT"
        "subj_ophth" -> "OPHT"
        "subj_ent" -> "ENT"
        else -> subjectId.removePrefix("subj_").uppercase().take(6)
    }

    fun selectDay(epochDay: Long) {
        selectedEpochDay.value = epochDay
    }

    fun shiftDay(delta: Long) {
        selectedEpochDay.value = selectedEpochDay.value + delta
    }

    fun goToToday() {
        selectedEpochDay.value = AcademicDateUtils.todayEpochDay()
    }

    fun selectSubjectFilter(subject: String) {
        selectedSubjectFilter.value = subject
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun syncNow() {
        viewModelScope.launch {
            isBusy.value = true
            val isAdmin = uiState.value.adminAccess.isAdmin
            val res = repo.syncAllWithCloud(isAdmin)
            reviewRepo.syncReviewsFromCloud(actorUid = currentUid, isAdmin = isAdmin)
            isBusy.value = false
            res.onSuccess { count ->
                statusMessage.value = "Schedule synchronized ($count update(s))."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Cloud sync unavailable offline."
            }
        }
    }

    fun updateTopicStatus(topicId: String, newStatus: ScheduleTopicStatus, reason: String) {
        viewModelScope.launch {
            isBusy.value = true
            clearMessages()
            val isAdmin = uiState.value.adminAccess.isAdmin
            val gateCheck = reviewRepo.assertScheduleDayUnlockedForStudent(
                studentUid = currentUid,
                targetEpochDay = selectedEpochDay.value,
                isAdmin = isAdmin
            )
            if (gateCheck.isFailure) {
                isBusy.value = false
                errorMessage.value = gateCheck.exceptionOrNull()?.message
                    ?: "Next day's schedule is locked until previous day's topics, daily test, and parent review are completed."
                return@launch
            }
            val res = repo.updateTopicStatus(
                topicId = topicId,
                newStatus = newStatus,
                reason = reason,
                actorUid = currentUid,
                isAdmin = isAdmin
            )
            isBusy.value = false
            res.onSuccess { updated ->
                var syncedChecklistCount = 0
                if (checklistRepo != null &&
                    (updated.status == ScheduleTopicStatus.COMPLETED ||
                        updated.status == ScheduleTopicStatus.NOT_STARTED ||
                        updated.status == ScheduleTopicStatus.IN_PROGRESS)
                ) {
                    val matchedChecklist = QuestionChecklistMatcher.findMatchingChecklistItems(updated)
                    val markCompleted = updated.status == ScheduleTopicStatus.COMPLETED
                    matchedChecklist.forEach { item ->
                        runCatching {
                            checklistRepo.setQuestionCompleted(
                                studentUid = currentUid,
                                questionId = item.id,
                                completed = markCompleted
                            )
                            syncedChecklistCount++
                        }
                    }
                }
                statusMessage.value = if (syncedChecklistCount > 0) {
                    val verb = if (updated.status == ScheduleTopicStatus.COMPLETED) "ticked" else "unticked"
                    "Topic updated to ${updated.status.label} • Auto-$verb $syncedChecklistCount matching question(s) in Checklist."
                } else {
                    "Topic updated to ${updated.status.label} (audit recorded)."
                }
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to update topic status."
            }
        }
    }

    fun toggleReminder(topicId: String, enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            val res = repo.toggleTopicReminder(
                topicId = topicId,
                enabled = enabled,
                hour = hour,
                minute = minute,
                actorUid = currentUid
            )
            res.onSuccess {
                statusMessage.value = if (enabled) {
                    "Reminder set for %02d:%02d.".format(hour, minute)
                } else {
                    "Schedule reminder cancelled."
                }
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Unable to update reminder."
            }
        }
    }

    fun saveTopicAsAdmin(
        existingId: String?,
        subjectName: String,
        chapterTitle: String,
        topicTitle: String,
        subtopicsCsv: String,
        expectedMinutes: Int,
        isMandatory: Boolean,
        reason: String
    ) {
        viewModelScope.launch {
            isBusy.value = true
            clearMessages()
            val subtopics = subtopicsCsv.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }
            val epochDay = selectedEpochDay.value
            val subjectId = subjectName.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_")
            val topic = DailyScheduleTopic(
                id = existingId.orEmpty(),
                scheduledDateEpochDay = epochDay,
                subjectId = subjectId.ifBlank { "mbbs_subject" },
                subjectName = subjectName.trim(),
                chapterTitle = chapterTitle.trim(),
                topicTitle = topicTitle.trim(),
                subtopics = subtopics,
                expectedMinutes = expectedMinutes,
                isMandatory = isMandatory,
                orderIndex = uiState.value.daySummary.totalCount,
                createdByAdminUid = currentUid
            )
            val res = repo.saveScheduleTopic(
                topic = topic,
                actorUid = currentUid,
                isAdmin = uiState.value.adminAccess.isAdmin,
                reason = reason
            )
            isBusy.value = false
            res.onSuccess {
                statusMessage.value = if (existingId.isNullOrBlank()) {
                    "Topic added to ${AcademicDateUtils.formatEpochDay(epochDay)}."
                } else {
                    "Scheduled topic updated."
                }
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Unable to save topic."
            }
        }
    }

    fun saveMultipleTmQuestionsAsAdmin(
        selectedItems: List<TmScheduleQuestionItem>,
        expectedMinutes: Int,
        isMandatory: Boolean,
        reason: String
    ) {
        if (selectedItems.isEmpty()) return
        viewModelScope.launch {
            isBusy.value = true
            clearMessages()
            val epochDay = selectedEpochDay.value
            val isAdmin = uiState.value.adminAccess.isAdmin
            var nextOrder = uiState.value.daySummary.totalCount
            var savedCount = 0
            var firstError: String? = null

            for (item in selectedItems) {
                val lines = item.questionText.lines().map { it.trim() }.filter { it.isNotBlank() }
                val primaryTitle = (lines.firstOrNull() ?: item.questionText)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(285)
                val extraSubParts = lines.drop(1).map { it.take(180) }
                val priorityBadge = buildString {
                    append("TM ")
                    append(item.questionType)
                    if (item.originalStarMark.isNotBlank()) {
                        append(" (")
                        append(item.originalStarMark)
                        append(")")
                    }
                    if (!item.marksHint.isNullOrBlank()) {
                        append(" • ")
                        append(item.marksHint)
                    }
                }
                val checklistTag = item.checklistQuestionId?.takeIf { it.isNotBlank() }?.let {
                    listOf(QuestionChecklistMatcher.formatChecklistTag(it))
                }.orEmpty()
                val subtopics = (listOf(priorityBadge) + checklistTag + extraSubParts).take(20)
                val topic = DailyScheduleTopic(
                    id = "",
                    scheduledDateEpochDay = epochDay,
                    subjectId = item.subjectId.take(64).ifBlank { "mbbs_subject" },
                    subjectName = item.subjectName.take(100),
                    chapterTitle = item.chapterTitle.take(200),
                    topicTitle = primaryTitle.ifBlank { item.chapterTitle.take(285) },
                    subtopics = subtopics,
                    expectedMinutes = expectedMinutes.coerceIn(5, 600),
                    isMandatory = isMandatory,
                    orderIndex = nextOrder++,
                    createdByAdminUid = currentUid
                )
                val res = repo.saveScheduleTopic(
                    topic = topic,
                    actorUid = currentUid,
                    isAdmin = isAdmin,
                    reason = reason.ifBlank { "Assigned from Times Medico Question Bank (${item.chapterTitle})" }.take(480)
                )
                if (res.isSuccess) {
                    savedCount++
                } else if (firstError == null) {
                    firstError = res.exceptionOrNull()?.localizedMessage ?: "Unable to assign TM topic."
                }
            }

            isBusy.value = false
            if (savedCount > 0) {
                statusMessage.value = "Assigned $savedCount TM question(s) to ${AcademicDateUtils.formatEpochDay(epochDay)}."
            } else {
                errorMessage.value = firstError ?: "Unable to assign selected TM questions."
            }
        }
    }

    fun rescheduleTopicAsAdmin(topicId: String, newEpochDay: Long, reason: String) {
        viewModelScope.launch {
            isBusy.value = true
            clearMessages()
            val res = repo.rescheduleTopic(
                topicId = topicId,
                newEpochDay = newEpochDay,
                actorUid = currentUid,
                isAdmin = uiState.value.adminAccess.isAdmin,
                reason = reason
            )
            isBusy.value = false
            res.onSuccess {
                statusMessage.value = "Topic rescheduled to ${AcademicDateUtils.formatEpochDay(newEpochDay)}."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Unable to reschedule topic."
            }
        }
    }

    fun deleteTopicAsAdmin(topicId: String, reason: String) {
        viewModelScope.launch {
            isBusy.value = true
            clearMessages()
            val res = repo.deleteScheduleTopic(
                topicId = topicId,
                actorUid = currentUid,
                isAdmin = uiState.value.adminAccess.isAdmin,
                reason = reason
            )
            isBusy.value = false
            res.onSuccess {
                statusMessage.value = "Topic deleted from schedule."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Unable to delete topic."
            }
        }
    }

    fun generateDailyTestAsAdmin(
        totalMarks: Int,
        passingMarks: Int,
        durationMinutes: Int,
        questionCount: Int,
        types: List<TheoryQuestionType>,
        instructions: String
    ) {
        viewModelScope.launch {
            isBusy.value = true
            clearMessages()
            val res = repo.generateAndSaveDailyTest(
                epochDay = selectedEpochDay.value,
                totalMarks = totalMarks,
                passingMarks = passingMarks,
                durationMinutes = durationMinutes,
                questionCount = questionCount,
                allowedTypes = types,
                instructions = instructions,
                adminUid = currentUid,
                isAdmin = uiState.value.adminAccess.isAdmin
            )
            isBusy.value = false
            res.onSuccess { test ->
                statusMessage.value = "Daily Theory Test ready (${test.questionCount} Qs, ${test.totalMarks} Marks)."
            }.onFailure { err ->
                errorMessage.value = err.localizedMessage ?: "Failed to generate Daily Theory Test."
            }
        }
    }

    class Factory(
        private val repo: AcademicManagementRepository,
        private val collegeRepo: CollegeExamRepository,
        private val reviewRepo: ParentDailyReviewRepository,
        private val notesStudioRepo: AiNotesStudioRepository,
        private val syllabusRepo: SyllabusRepository? = null,
        private val medAsDao: MedAsDao? = null,
        private val checklistRepo: QuestionChecklistRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DailyScheduleViewModel(
                repo,
                collegeRepo,
                reviewRepo,
                notesStudioRepo,
                syllabusRepo,
                medAsDao,
                checklistRepo
            ) as T
        }
    }
}
