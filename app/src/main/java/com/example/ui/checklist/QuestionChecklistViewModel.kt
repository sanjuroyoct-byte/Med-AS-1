package com.example.ui.checklist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.academic.AcademicManagementRepository
import com.example.data.checklist.ChecklistSyncStatus
import com.example.data.checklist.QuestionChecklistRepository
import com.example.domain.checklist.ChecklistQuestionItem
import com.example.domain.checklist.ChecklistSubject
import com.example.domain.checklist.QuestionChecklistBank
import com.example.domain.checklist.QuestionChecklistMatcher
import com.example.domain.model.ScheduleTopicStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class ChecklistFilter(val label: String) {
    ALL("All Questions"),
    PENDING("Pending"),
    COMPLETED("Completed"),
    HIGH_PRIORITY("High Priority [5]")
}

data class ChecklistProgressStats(
    val completed: Int,
    val total: Int
) {
    val pending: Int get() = (total - completed).coerceAtLeast(0)
    val fraction: Float get() = if (total <= 0) 0f else (completed.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val percent: Int get() = (fraction * 100f).roundToInt()
}

object QuestionChecklistAnalytics {
    fun computeStats(
        questions: List<ChecklistQuestionItem>,
        completedIds: Set<String>
    ): ChecklistProgressStats {
        val total = questions.size
        val completed = questions.count { it.id in completedIds }
        return ChecklistProgressStats(completed = completed, total = total)
    }

    fun filterQuestions(
        questions: List<ChecklistQuestionItem>,
        completedIds: Set<String>,
        filter: ChecklistFilter,
        query: String
    ): List<ChecklistQuestionItem> {
        val trimmedQuery = query.trim().lowercase()
        return questions.filter { item ->
            val matchesFilter = when (filter) {
                ChecklistFilter.ALL -> true
                ChecklistFilter.PENDING -> item.id !in completedIds
                ChecklistFilter.COMPLETED -> item.id in completedIds
                ChecklistFilter.HIGH_PRIORITY -> item.priority.isHighPriority
            }
            if (!matchesFilter) return@filter false
            if (trimmedQuery.isEmpty()) return@filter true
            item.text.lowercase().contains(trimmedQuery) ||
                item.type.code.lowercase().contains(trimmedQuery) ||
                item.priority.badgeText.lowercase().contains(trimmedQuery)
        }
    }
}

data class QuestionChecklistUiState(
    val subjects: List<ChecklistSubject> = QuestionChecklistBank.subjects,
    val completedIds: Set<String> = emptySet(),
    val selectedSubjectId: String? = null,
    val activeFilter: ChecklistFilter = ChecklistFilter.ALL,
    val searchQuery: String = "",
    val expandedSubtopicIds: Set<String> = setOf("ent_a"),
    val syncStatus: ChecklistSyncStatus = ChecklistSyncStatus.IDLE,
    val autoSyncNotice: String? = null
) {
    val overallStats: ChecklistProgressStats
        get() = QuestionChecklistAnalytics.computeStats(
            questions = QuestionChecklistBank.allQuestions,
            completedIds = completedIds
        )

    fun statsForSubject(subject: ChecklistSubject): ChecklistProgressStats =
        QuestionChecklistAnalytics.computeStats(subject.allQuestions, completedIds)

    fun statsForSubtopic(questions: List<ChecklistQuestionItem>): ChecklistProgressStats =
        QuestionChecklistAnalytics.computeStats(questions, completedIds)

    val visibleSubjects: List<ChecklistSubject>
        get() = if (selectedSubjectId == null) {
            subjects
        } else {
            subjects.filter { it.id == selectedSubjectId }
        }

    val scopedQuestions: List<ChecklistQuestionItem>
        get() = visibleSubjects.flatMap { it.allQuestions }

    val totalInScope: Int get() = scopedQuestions.size
    val pendingInScope: Int get() = scopedQuestions.count { it.id !in completedIds }
    val completedInScope: Int get() = scopedQuestions.count { it.id in completedIds }
    val highPriorityInScope: Int get() = scopedQuestions.count { it.priority.isHighPriority }
}

private data class ChecklistControlsState(
    val selectedSubjectId: String? = null,
    val activeFilter: ChecklistFilter = ChecklistFilter.ALL,
    val searchQuery: String = "",
    val expandedSubtopicIds: Set<String> = setOf("ent_a")
)

class QuestionChecklistViewModel(
    private val studentUid: String,
    private val repository: QuestionChecklistRepository,
    private val academicRepo: AcademicManagementRepository? = null
) : ViewModel() {

    private val controls = MutableStateFlow(ChecklistControlsState())
    private val syncStatusState = MutableStateFlow(ChecklistSyncStatus.SYNCING)
    private val autoSyncNoticeState = MutableStateFlow<String?>(null)

    val uiState: StateFlow<QuestionChecklistUiState> = combine(
        repository.observeCompletedQuestionIds(studentUid),
        controls,
        syncStatusState,
        autoSyncNoticeState
    ) { completedIds, ctrl, sync, notice ->
        QuestionChecklistUiState(
            subjects = QuestionChecklistBank.subjects,
            completedIds = completedIds,
            selectedSubjectId = ctrl.selectedSubjectId,
            activeFilter = ctrl.activeFilter,
            searchQuery = ctrl.searchQuery,
            expandedSubtopicIds = ctrl.expandedSubtopicIds,
            syncStatus = sync,
            autoSyncNotice = notice
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = QuestionChecklistUiState(syncStatus = ChecklistSyncStatus.SYNCING)
    )

    init {
        viewModelScope.launch {
            repository.observeCloudRealtime(studentUid).collect { status ->
                syncStatusState.value = status
            }
        }
    }

    fun toggleQuestion(questionId: String, completed: Boolean) {
        viewModelScope.launch {
            syncStatusState.value = ChecklistSyncStatus.SYNCING
            val result = repository.setQuestionCompleted(
                studentUid = studentUid,
                questionId = questionId,
                completed = completed
            )
            syncStatusState.value = result

            // Auto-sync matching Daily Schedule topics when ticked or unticked in Checklist
            val scheduleRepo = academicRepo
            val question = QuestionChecklistBank.allQuestions.firstOrNull { it.id == questionId }
            if (scheduleRepo != null && question != null) {
                val allScheduled = runCatching {
                    scheduleRepo.observeAllScheduleTopics().first()
                }.getOrDefault(emptyList())
                val matchedTopics = QuestionChecklistMatcher.findMatchingScheduleTopics(question, allScheduled)
                var updatedScheduleCount = 0
                for (topic in matchedTopics) {
                    val targetStatus = if (completed) ScheduleTopicStatus.COMPLETED else ScheduleTopicStatus.NOT_STARTED
                    if (topic.status != targetStatus) {
                        val res = runCatching {
                            scheduleRepo.updateTopicStatus(
                                topicId = topic.id,
                                newStatus = targetStatus,
                                reason = if (completed) {
                                    "Auto-synced from Question Preparation Checklist"
                                } else {
                                    "Unticked for revision in Question Preparation Checklist"
                                },
                                actorUid = studentUid,
                                isAdmin = false
                            )
                        }.getOrNull()
                        if (res?.isSuccess == true) {
                            updatedScheduleCount++
                        }
                    }
                }
                autoSyncNoticeState.value = if (updatedScheduleCount > 0) {
                    val action = if (completed) "Completed" else "Pending"
                    "Auto-synced $updatedScheduleCount matching Daily Schedule topic(s) to $action"
                } else {
                    null
                }
            }
        }
    }

    fun selectSubject(subjectId: String?) {
        controls.update { current ->
            val nextSubjectId = if (current.selectedSubjectId == subjectId) null else subjectId
            val nextExpanded = if (nextSubjectId != null) {
                val subjectSubtopics = QuestionChecklistBank.subjects
                    .firstOrNull { it.id == nextSubjectId }
                    ?.subtopics
                    ?.map { it.id }
                    ?.toSet()
                    ?: emptySet()
                current.expandedSubtopicIds + subjectSubtopics
            } else {
                current.expandedSubtopicIds
            }
            current.copy(
                selectedSubjectId = nextSubjectId,
                expandedSubtopicIds = nextExpanded
            )
        }
    }

    fun selectFilter(filter: ChecklistFilter) {
        controls.update { current ->
            val visibleSubtopicIds = visibleSubtopicsFor(current.selectedSubjectId)
            // When switching to Pending/Completed/High Priority, expand visible subtopics so filtered matches are immediately visible
            val expanded = if (filter != ChecklistFilter.ALL) {
                current.expandedSubtopicIds + visibleSubtopicIds
            } else {
                current.expandedSubtopicIds
            }
            current.copy(activeFilter = filter, expandedSubtopicIds = expanded)
        }
    }

    fun updateSearchQuery(query: String) {
        controls.update { it.copy(searchQuery = query) }
    }

    fun toggleSubtopicExpanded(subtopicId: String) {
        controls.update { current ->
            val updated = if (subtopicId in current.expandedSubtopicIds) {
                current.expandedSubtopicIds - subtopicId
            } else {
                current.expandedSubtopicIds + subtopicId
            }
            current.copy(expandedSubtopicIds = updated)
        }
    }

    fun expandAllVisible() {
        controls.update { current ->
            val ids = visibleSubtopicsFor(current.selectedSubjectId)
            current.copy(expandedSubtopicIds = current.expandedSubtopicIds + ids)
        }
    }

    fun collapseAllVisible() {
        controls.update { current ->
            val ids = visibleSubtopicsFor(current.selectedSubjectId)
            current.copy(expandedSubtopicIds = current.expandedSubtopicIds - ids)
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            syncStatusState.value = ChecklistSyncStatus.SYNCING
            syncStatusState.value = repository.syncNow(studentUid)
        }
    }

    private fun visibleSubtopicsFor(selectedSubjectId: String?): Set<String> {
        val list = if (selectedSubjectId == null) {
            QuestionChecklistBank.subjects
        } else {
            QuestionChecklistBank.subjects.filter { it.id == selectedSubjectId }
        }
        return list.flatMap { subject -> subject.subtopics.map { it.id } }.toSet()
    }

    class Factory(
        private val studentUid: String,
        private val repository: QuestionChecklistRepository,
        private val academicRepo: AcademicManagementRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return QuestionChecklistViewModel(
                studentUid = studentUid,
                repository = repository,
                academicRepo = academicRepo
            ) as T
        }
    }
}
