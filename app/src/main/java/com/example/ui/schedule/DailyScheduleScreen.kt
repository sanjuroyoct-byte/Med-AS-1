package com.example.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.academic.AcademicDateUtils
import com.example.domain.checklist.ChecklistPriority
import com.example.domain.checklist.QuestionChecklistBank
import com.example.domain.model.DailyScheduleTopic
import com.example.domain.model.NextDayScheduleGateEvaluation
import com.example.domain.model.ScheduleTopicStatus
import com.example.domain.model.TheoryQuestionType
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar

@Composable
fun DailyScheduleScreen(
    viewModel: DailyScheduleViewModel,
    onNavigateBack: () -> Unit,
    onOpenDailyTheoryTest: (Long) -> Unit,
    onOpenAdminConsole: () -> Unit,
    onOpenTopicStudyMaterial: (scheduleTopicId: String?, topicTitle: String?) -> Unit = { _, _ -> }
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var editingTopic by remember { mutableStateOf<DailyScheduleTopic?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var statusChangeTarget by remember { mutableStateOf<Pair<DailyScheduleTopic, ScheduleTopicStatus>?>(null) }
    var rescheduleTarget by remember { mutableStateOf<DailyScheduleTopic?>(null) }
    var deleteTarget by remember { mutableStateOf<DailyScheduleTopic?>(null) }
    var showConfigureTestDialog by remember { mutableStateOf(false) }
    var showHistorySection by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Daily Academic Schedule",
                subtitle = AcademicDateUtils.formatEpochDay(state.selectedEpochDay),
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = { showHistorySection = !showHistorySection }) {
                        Icon(Icons.Filled.History, contentDescription = "Completion History")
                    }
                    IconButton(onClick = { viewModel.syncNow() }) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync Schedule")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (state.adminAccess.isAdmin) {
                FloatingActionButton(
                    onClick = {
                        editingTopic = null
                        showCreateDialog = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add Scheduled Topic")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Date Navigation Bar
            item {
                MedAsSurfaceCard(contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { viewModel.shiftDay(-1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Day")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = AcademicDateUtils.formatEpochDay(state.selectedEpochDay),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val label = when {
                                state.selectedEpochDay == state.todayEpochDay -> "Today's Official Schedule"
                                state.selectedEpochDay < state.todayEpochDay -> "Past Academic Day"
                                else -> "Upcoming Scheduled Day"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(onClick = { viewModel.shiftDay(1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Day")
                        }
                    }
                    if (state.selectedEpochDay != state.todayEpochDay) {
                        TextButton(
                            onClick = { viewModel.goToToday() },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("Jump to Today")
                        }
                    }
                }
            }

            // 1b. Next-Day Schedule Control Gate Card (Topics + Daily Test + Parent Satisfaction Review or Admin Override)
            state.nextDayGate?.takeIf { it.gateEnforced }?.let { gate ->
                item {
                    NextDayScheduleGateCard(
                        gate = gate,
                        isAdmin = state.adminAccess.isAdmin
                    )
                }
            }

            // 2. Day, Weekly & Overall Progress Overview
            item {
                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Day Completion Progress",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${state.daySummary.completedCount} of ${state.daySummary.totalCount} topics completed",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${state.daySummary.progressPercent}%",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.daySummary.progressPercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniScheduleStat(
                            label = "Completed",
                            value = "${state.daySummary.completedCount}",
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        MiniScheduleStat(
                            label = "Pending",
                            value = "${state.daySummary.pendingCount + state.daySummary.inProgressCount}",
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MiniScheduleStat(
                            label = "Overdue",
                            value = "${state.daySummary.overdueCount}",
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Weekly Syllabus", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${state.weeklyCompletionPercent}% (${state.weeklyCompletedCount}/${state.weeklyTotalCount})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Overall Schedule", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${state.overallCompletionPercent}% (${state.overallCompletedCount}/${state.overallTotalCount})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (state.totalOverdueAcrossAllDays > 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${state.totalOverdueAcrossAllDays} overdue topic(s) across earlier dates require completion.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

            // 3. Daily Theory Test Unlock Gate Card
            item {
                val unlocked = state.daySummary.isDailyTestUnlocked
                val remaining = (state.daySummary.mandatoryTotalCount - state.daySummary.mandatoryCompletedCount).coerceAtLeast(0)
                MedAsSurfaceCard(
                    containerColor = if (unlocked) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    borderColor = if (unlocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (unlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = if (unlocked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (unlocked) "Daily Theory Test Unlocked" else "Daily Theory Test Locked",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    state.daySummary.mandatoryTotalCount == 0 ->
                                        "Administrator has not assigned mandatory topics for this date yet."
                                    unlocked ->
                                        "All ${state.daySummary.mandatoryTotalCount} mandatory topics completed. Ready for theory assessment."
                                    else ->
                                        "Complete $remaining remaining mandatory topic(s) to unlock today's Daily Theory Test."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onOpenDailyTheoryTest(state.selectedEpochDay) },
                            enabled = unlocked || state.adminAccess.isAdmin,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (unlocked) "Open Daily Theory Test" else if (state.adminAccess.isAdmin) "Preview Test (Admin)" else "Locked")
                        }
                        if (state.adminAccess.isAdmin) {
                            OutlinedButton(
                                onClick = { showConfigureTestDialog = true },
                                enabled = state.daySummary.totalCount > 0 && !state.isBusy
                            ) {
                                Text(if (state.configuredDailyTest != null) "Reconfigure" else "Generate Test")
                            }
                        }
                    }
                }
            }

            // 4. Subject Filter Strip
            if (state.availableSubjects.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedSubjectFilter == "ALL",
                            onClick = { viewModel.selectSubjectFilter("ALL") },
                            label = { Text("All Subjects") }
                        )
                        state.availableSubjects.forEach { subj ->
                            FilterChip(
                                selected = state.selectedSubjectFilter == subj,
                                onClick = { viewModel.selectSubjectFilter(subj) },
                                label = { Text(subj) }
                            )
                        }
                    }
                }
            }

            // 5. Scheduled Topics List
            if (state.filteredTopics.isEmpty()) {
                item {
                    MedAsSurfaceCard {
                        Text(
                            text = "No Scheduled Topics for ${AcademicDateUtils.formatEpochDay(state.selectedEpochDay)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (state.adminAccess.isAdmin) {
                                "Tap the + button below to assign MBBS subjects, chapters, topics, subtopics, and expected completion time."
                            } else {
                                "Administrator-assigned daily topics will appear here once scheduled."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.adminAccess.isAdmin) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    editingTopic = null
                                    showCreateDialog = true
                                }) {
                                    Text("Add Topic")
                                }
                                OutlinedButton(onClick = onOpenAdminConsole) {
                                    Text("Admin Console")
                                }
                            }
                        }
                    }
                }
            } else {
                val isLockedByGate = (state.nextDayGate?.let { it.gateEnforced && !it.isUnlocked } == true) && !state.adminAccess.isAdmin
                items(state.filteredTopics, key = { it.id }) { topic ->
                    val approvedPacks = state.publishedMaterialsByTopicId[topic.id].orEmpty()
                    val approvedFlashcardCount = approvedPacks.sumOf { it.flashcardCount }
                    ScheduleTopicCard(
                        topic = topic,
                        todayEpochDay = state.todayEpochDay,
                        isAdmin = state.adminAccess.isAdmin,
                        isLockedByGate = isLockedByGate,
                        approvedNotesCount = approvedPacks.size,
                        approvedFlashcardsCount = approvedFlashcardCount,
                        onOpenStudyMaterial = {
                            onOpenTopicStudyMaterial(
                                if (approvedPacks.isNotEmpty()) topic.id else null,
                                topic.topicTitle
                            )
                        },
                        onToggleComplete = { checked ->
                            val targetStatus = if (checked) ScheduleTopicStatus.COMPLETED else ScheduleTopicStatus.IN_PROGRESS
                            statusChangeTarget = topic to targetStatus
                        },
                        onMarkInProgress = {
                            statusChangeTarget = topic to ScheduleTopicStatus.IN_PROGRESS
                        },
                        onToggleReminder = { enabled ->
                            viewModel.toggleReminder(topic.id, enabled, topic.reminderHour, topic.reminderMinute)
                        },
                        onEdit = {
                            editingTopic = topic
                            showCreateDialog = true
                        },
                        onReschedule = { rescheduleTarget = topic },
                        onDelete = { deleteTarget = topic }
                    )
                }
            }

            // 6. Historical Completion Records & Audit Trail
            if (showHistorySection) {
                item {
                    MedAsSurfaceCard {
                        Text(
                            text = "Historical Completion Records",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (state.recentCompletedHistory.isEmpty()) {
                            Text(
                                text = "No completed topics recorded yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            state.recentCompletedHistory.take(10).forEach { hist ->
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "${hist.subjectName} — ${hist.topicTitle}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Completed: ${hist.completedAtEpochMs?.let { AcademicDateUtils.formatDateTime(it) } ?: "-"} • Reason: ${hist.lastModificationReason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    // Status Change Confirmation Dialog (prevents accidental silent changes & records audit reason)
    statusChangeTarget?.let { (topic, targetStatus) ->
        var reason by remember(topic.id, targetStatus) {
            mutableStateOf(
                when (targetStatus) {
                    ScheduleTopicStatus.COMPLETED -> "Completed study of all assigned subtopics"
                    ScheduleTopicStatus.IN_PROGRESS -> if (topic.status == ScheduleTopicStatus.COMPLETED) "" else "Started studying topic"
                    else -> ""
                }
            )
        }
        val requiresExplicitReason = topic.status == ScheduleTopicStatus.COMPLETED && targetStatus != ScheduleTopicStatus.COMPLETED
        AlertDialog(
            onDismissRequest = { statusChangeTarget = null },
            title = {
                Text(
                    text = when {
                        requiresExplicitReason -> "Reopen Completed Topic"
                        targetStatus == ScheduleTopicStatus.COMPLETED -> "Confirm Topic Completion"
                        else -> "Update Topic Status"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${topic.subjectName}: ${topic.topicTitle}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Every completion or status change is timestamped and logged to prevent accidental edits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (requiresExplicitReason) "Reason for Reopening (Required)" else "Modification Note") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateTopicStatus(topic.id, targetStatus, reason)
                        statusChangeTarget = null
                    },
                    enabled = !requiresExplicitReason || reason.trim().isNotBlank()
                ) {
                    Text("Confirm & Record")
                }
            },
            dismissButton = {
                TextButton(onClick = { statusChangeTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Admin Add/Edit Topic Dialog
    if (showCreateDialog && state.adminAccess.isAdmin) {
        val scheduledTitlesForDay = remember(state.daySummary.topics) {
            state.daySummary.topics.map { it.topicTitle.trim().lowercase() }.toSet()
        }
        AdminTopicEditorDialog(
            existing = editingTopic,
            tmQuestions = state.tmBankQuestions,
            isLoadingTmBank = state.isLoadingTmBank,
            existingDayTopicTitles = scheduledTitlesForDay,
            onDismiss = { showCreateDialog = false },
            onSaveManual = { subject, chapter, topicTitle, subtopicsCsv, minutes, mandatory, reason ->
                viewModel.saveTopicAsAdmin(
                    existingId = editingTopic?.id,
                    subjectName = subject,
                    chapterTitle = chapter,
                    topicTitle = topicTitle,
                    subtopicsCsv = subtopicsCsv,
                    expectedMinutes = minutes,
                    isMandatory = mandatory,
                    reason = reason
                )
                showCreateDialog = false
            },
            onAssignTmQuestions = { selectedItems, minutes, mandatory, reason ->
                viewModel.saveMultipleTmQuestionsAsAdmin(
                    selectedItems = selectedItems,
                    expectedMinutes = minutes,
                    isMandatory = mandatory,
                    reason = reason
                )
                showCreateDialog = false
            }
        )
    }

    // Admin Reschedule Dialog
    rescheduleTarget?.let { topic ->
        var daysOffset by remember { mutableStateOf("1") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rescheduleTarget = null },
            title = { Text("Reschedule Topic") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(topic.topicTitle, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = daysOffset,
                        onValueChange = { daysOffset = it },
                        label = { Text("Shift by Days (e.g. 1 = tomorrow, -1 = yesterday)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val targetDay = topic.scheduledDateEpochDay + (daysOffset.toLongOrNull() ?: 0L)
                    Text(
                        text = "New Date: ${AcademicDateUtils.formatEpochDay(targetDay)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reschedule Reason (Required)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val delta = daysOffset.toLongOrNull() ?: 0L
                        viewModel.rescheduleTopicAsAdmin(topic.id, topic.scheduledDateEpochDay + delta, reason)
                        rescheduleTarget = null
                    },
                    enabled = reason.trim().isNotBlank() && (daysOffset.toLongOrNull() ?: 0L) != 0L
                ) { Text("Reschedule") }
            },
            dismissButton = {
                TextButton(onClick = { rescheduleTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Admin Delete Confirmation Dialog
    deleteTarget?.let { topic ->
        var reason by remember { mutableStateOf("Removed from daily academic schedule") }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Scheduled Topic?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Remove \"${topic.topicTitle}\" from ${AcademicDateUtils.formatEpochDay(topic.scheduledDateEpochDay)}?")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteTopicAsAdmin(topic.id, reason)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    // Admin Configure Daily Theory Test Dialog
    if (showConfigureTestDialog && state.adminAccess.isAdmin) {
        ConfigureDailyTestDialog(
            onDismiss = { showConfigureTestDialog = false },
            onGenerate = { totalMarks, passingMarks, duration, qCount, types, instructions ->
                viewModel.generateDailyTestAsAdmin(totalMarks, passingMarks, duration, qCount, types, instructions)
                showConfigureTestDialog = false
            }
        )
    }
}

@Composable
private fun MiniScheduleStat(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NextDayScheduleGateCard(
    gate: NextDayScheduleGateEvaluation,
    isAdmin: Boolean
) {
    val unlocked = gate.isUnlocked
    val containerColor = when {
        gate.adminOverrideActive -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        unlocked -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
        gate.graceExpired -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val borderColor = when {
        gate.adminOverrideActive -> MaterialTheme.colorScheme.tertiary
        unlocked -> MaterialTheme.colorScheme.secondary
        gate.graceExpired -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outline
    }

    MedAsSurfaceCard(
        containerColor = containerColor,
        borderColor = borderColor
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (unlocked) Icons.Filled.LockOpen else Icons.Filled.Lock,
                contentDescription = null,
                tint = borderColor
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        gate.adminOverrideActive -> "Schedule Unlocked via Admin Override"
                        unlocked -> "Next-Day Schedule Unlocked"
                        gate.graceExpired -> "Schedule Locked — Grace Period Expired (Admin Notified)"
                        else -> "Next-Day Schedule Locked"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = gate.blockingReason.ifBlank {
                        "Prerequisites from ${AcademicDateUtils.formatEpochDay(gate.previousEpochDay)} verified."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        GateChecklistRow(
            label = "1. Previous day mandatory topics (${gate.previousMandatoryCompleted}/${gate.previousMandatoryTotal})",
            satisfied = gate.previousTopicsCompleted
        )
        GateChecklistRow(
            label = "2. Previous day Daily Theory Test submitted",
            satisfied = gate.previousDailyTestSubmitted
        )
        GateChecklistRow(
            label = if (gate.adminOverrideActive) {
                "3. Authorized Admin Override active (${gate.overrideReason})"
            } else {
                "3. Parent Daily Satisfaction Review submitted"
            },
            satisfied = gate.parentReviewSubmitted || gate.adminOverrideActive
        )
        if (!unlocked && gate.graceDeadlineEpochMs != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (gate.graceExpired) {
                    "Grace window (${gate.gracePeriodHours}h) elapsed. Administrator has been notified to review and grant an override so progress is never permanently locked."
                } else {
                    "Parent review grace deadline (${gate.gracePeriodHours}h): ${AcademicDateUtils.formatDateTime(gate.graceDeadlineEpochMs, "dd MMM, hh:mm a")}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (gate.graceExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        if (!unlocked && isAdmin) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Admin Preview: You can grant a Schedule Override from Parent / Guardian Governance → Satisfaction.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun GateChecklistRow(label: String, satisfied: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (satisfied) Icons.Filled.CheckCircle else Icons.Filled.Lock,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (satisfied) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (satisfied) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ScheduleTopicCard(
    topic: DailyScheduleTopic,
    todayEpochDay: Long,
    isAdmin: Boolean,
    isLockedByGate: Boolean = false,
    approvedNotesCount: Int = 0,
    approvedFlashcardsCount: Int = 0,
    onOpenStudyMaterial: () -> Unit = {},
    onToggleComplete: (Boolean) -> Unit,
    onMarkInProgress: () -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onReschedule: () -> Unit,
    onDelete: () -> Unit
) {
    val effective = topic.effectiveStatus(todayEpochDay)
    val badgeBg = when (effective) {
        ScheduleTopicStatus.COMPLETED -> MaterialTheme.colorScheme.secondaryContainer
        ScheduleTopicStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primaryContainer
        ScheduleTopicStatus.OVERDUE -> MaterialTheme.colorScheme.errorContainer
        ScheduleTopicStatus.NOT_STARTED -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeFg = when (effective) {
        ScheduleTopicStatus.COMPLETED -> MaterialTheme.colorScheme.onSecondaryContainer
        ScheduleTopicStatus.IN_PROGRESS -> MaterialTheme.colorScheme.onPrimaryContainer
        ScheduleTopicStatus.OVERDUE -> MaterialTheme.colorScheme.onErrorContainer
        ScheduleTopicStatus.NOT_STARTED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    MedAsSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = topic.status == ScheduleTopicStatus.COMPLETED,
                onCheckedChange = onToggleComplete,
                enabled = !isLockedByGate
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${topic.subjectName}${if (topic.isMandatory) " • Mandatory" else " • Optional"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(color = badgeBg, shape = MaterialTheme.shapes.extraSmall) {
                        Text(
                            text = effective.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = topic.topicTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (topic.chapterTitle.isNotBlank()) {
                    Text(
                        text = "Chapter: ${topic.chapterTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (topic.subtopics.isNotEmpty()) {
                    Text(
                        text = "Subtopics: ${topic.subtopics.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${topic.expectedMinutes} min",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (topic.completedAtEpochMs != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = AcademicDateUtils.formatDateTime(topic.completedAtEpochMs, "dd MMM, hh:mm a"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }

        if (approvedNotesCount > 0) {
            OutlinedButton(
                onClick = onOpenStudyMaterial,
                enabled = !isLockedByGate,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Study Approved Notes ($approvedNotesCount) & Flashcards ($approvedFlashcardsCount)")
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (topic.status == ScheduleTopicStatus.NOT_STARTED || effective == ScheduleTopicStatus.OVERDUE) {
                    TextButton(onClick = onMarkInProgress, enabled = !isLockedByGate) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isLockedByGate) "Locked" else "Start")
                    }
                }
                IconButton(onClick = { onToggleReminder(!topic.reminderEnabled) }) {
                    Icon(
                        imageVector = if (topic.reminderEnabled) Icons.Filled.Alarm else Icons.Filled.AlarmOff,
                        contentDescription = "Toggle Reminder",
                        tint = if (topic.reminderEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isAdmin) {
                Row {
                    if (topic.status == ScheduleTopicStatus.COMPLETED) {
                        IconButton(onClick = { onToggleComplete(false) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reopen Topic")
                        }
                    }
                    IconButton(onClick = onReschedule) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = "Reschedule")
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminTopicEditorDialog(
    existing: DailyScheduleTopic?,
    tmQuestions: List<TmScheduleQuestionItem>,
    isLoadingTmBank: Boolean,
    existingDayTopicTitles: Set<String>,
    onDismiss: () -> Unit,
    onSaveManual: (String, String, String, String, Int, Boolean, String) -> Unit,
    onAssignTmQuestions: (List<TmScheduleQuestionItem>, Int, Boolean, String) -> Unit
) {
    // Default to 1st Internal Checklist (360 Qs) when creating a new schedule topic; Manual tab when editing an existing one
    var pickerMode by remember(existing) { mutableStateOf(if (existing == null) "CHECKLIST" else "MANUAL") }
    val usePicker = pickerMode != "MANUAL"

    // Convert exact 360-question TIMES MEDICO Checklist into selectable picker items with 1-to-1 checklistQuestionId link
    val checklistPickerItems = remember {
        QuestionChecklistBank.subjects.flatMap { subj ->
            val mappedSubjectId = when (subj.id) {
                "ent_ear" -> "subj_ent"
                "psm" -> "subj_psm"
                "ophthalmology" -> "subj_ophth"
                "fmt" -> "subj_fmt_y3"
                else -> subj.id
            }
            val mappedSubjectName = when (subj.id) {
                "ent_ear" -> "ENT – EAR"
                "psm" -> "PSM (Community Medicine)"
                "ophthalmology" -> "Ophthalmology"
                "fmt" -> "FMT (Forensic Medicine)"
                else -> subj.shortTitle
            }
            val shortCode = when (subj.id) {
                "ent_ear" -> "ENT"
                "psm" -> "PSM"
                "ophthalmology" -> "OPHT"
                "fmt" -> "FMT"
                else -> subj.shortTitle.take(4).uppercase()
            }
            subj.subtopics.flatMap { sub ->
                val subLabel = "${sub.code}. ${sub.title}"
                sub.questions.map { q ->
                    val stars = when (q.priority) {
                        ChecklistPriority.MOST_REPEATED -> 5
                        ChecklistPriority.LESS_COMMON -> 3
                        ChecklistPriority.HAS_SCOPE -> 1
                        ChecklistPriority.MINOR_TOPIC -> 0
                    }
                    TmScheduleQuestionItem(
                        questionId = "chk_${q.id}",
                        subjectId = mappedSubjectId,
                        subjectName = mappedSubjectName,
                        subjectShortCode = shortCode,
                        chapterId = sub.id,
                        chapterTitle = subLabel,
                        questionText = q.text,
                        questionType = q.type.code,
                        starCount = stars,
                        originalStarMark = q.priority.badgeText,
                        marksHint = q.type.code,
                        sourcePage = 0,
                        checklistQuestionId = q.id
                    )
                }
            }
        }
    }

    val activeSourceQuestions = remember(pickerMode, checklistPickerItems, tmQuestions) {
        if (pickerMode == "CHECKLIST") checklistPickerItems else tmQuestions
    }

    // Manual / Custom editor state
    var subject by remember { mutableStateOf(existing?.subjectName ?: "PSM (Community Medicine)") }
    var chapter by remember { mutableStateOf(existing?.chapterTitle ?: "") }
    var topicTitle by remember { mutableStateOf(existing?.topicTitle ?: "") }
    var subtopics by remember { mutableStateOf(existing?.subtopics?.joinToString(", ") ?: "") }
    var minutes by remember { mutableStateOf((existing?.expectedMinutes ?: 45).toString()) }
    var mandatory by remember { mutableStateOf(existing?.isMandatory ?: true) }
    var reason by remember { mutableStateOf(if (existing == null) "Assigned daily academic topic" else "Updated topic details") }

    // Question Bank browser state (shared across Internal Checklist & Full TM Book)
    val tmSubjects = remember(activeSourceQuestions) {
        val preferredOrder = listOf("subj_psm", "subj_ent", "subj_ophth", "subj_fmt_y3")
        activeSourceQuestions.groupBy { it.subjectId }
            .entries
            .sortedWith(
                compareBy<Map.Entry<String, List<TmScheduleQuestionItem>>> { entry ->
                    val idx = preferredOrder.indexOf(entry.key)
                    if (idx >= 0) idx else 100
                }.thenBy { it.value.firstOrNull()?.subjectName.orEmpty() }
            )
            .map { entry ->
                val sample = entry.value.first()
                Triple(entry.key, sample.subjectName, entry.value.size)
            }
    }
    var selectedSubjectId by remember(tmSubjects) {
        mutableStateOf(
            tmSubjects.firstOrNull { (_, name, _) -> name.equals(subject, ignoreCase = true) }?.first
                ?: tmSubjects.firstOrNull()?.first
                ?: "ALL"
        )
    }
    var selectedChapter by remember { mutableStateOf("ALL") }
    var selectedFormatFilter by remember { mutableStateOf("ALL") } // ALL, LAQ, SAQ, HIGH_YIELD
    var searchQuery by remember { mutableStateOf("") }
    var selectedQuestionIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val subjectQuestions = remember(activeSourceQuestions, selectedSubjectId) {
        if (selectedSubjectId == "ALL") activeSourceQuestions else activeSourceQuestions.filter { it.subjectId == selectedSubjectId }
    }
    val chaptersForSubject = remember(subjectQuestions) {
        subjectQuestions.map { it.chapterTitle }.distinct()
    }
    LaunchedEffect(selectedSubjectId, chaptersForSubject) {
        if (selectedChapter != "ALL" && selectedChapter !in chaptersForSubject) {
            selectedChapter = "ALL"
        }
    }

    val filteredTmQuestions = remember(subjectQuestions, selectedChapter, selectedFormatFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        subjectQuestions.filter { item ->
            val matchesChapter = selectedChapter == "ALL" || item.chapterTitle == selectedChapter
            val matchesFormat = when (selectedFormatFilter) {
                "LAQ" -> item.questionType == "LAQ"
                "SAQ" -> item.questionType != "LAQ"
                "HIGH_YIELD" -> item.starCount >= 5
                else -> true
            }
            val matchesSearch = q.isBlank() ||
                item.questionText.lowercase().contains(q) ||
                item.chapterTitle.lowercase().contains(q) ||
                item.subjectName.lowercase().contains(q)
            matchesChapter && matchesFormat && matchesSearch
        }
    }

    val allCombinedPickerItems = remember(checklistPickerItems, tmQuestions) {
        checklistPickerItems + tmQuestions
    }
    val selectedTmItems = remember(allCombinedPickerItems, selectedQuestionIds) {
        allCombinedPickerItems.filter { it.questionId in selectedQuestionIds }
    }

    val quickSubjects = listOf("PSM (Community Medicine)", "ENT", "Ophthalmology", "FMT (Forensic Medicine)")

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .padding(vertical = 12.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (existing == null) "Assign Daily Academic Topic" else "Edit Scheduled Topic",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (existing == null) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = pickerMode == "CHECKLIST",
                                onClick = { pickerMode = "CHECKLIST" },
                                label = { Text("Internal Checklist (${checklistPickerItems.size})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = pickerMode == "FULL_TM",
                                onClick = { pickerMode = "FULL_TM" },
                                label = { Text("Full TM Book (${tmQuestions.size})") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = pickerMode == "MANUAL",
                                onClick = {
                                    if (selectedTmItems.size == 1) {
                                        val pick = selectedTmItems.first()
                                        subject = pick.subjectName
                                        chapter = pick.chapterTitle
                                        val lines = pick.questionText.lines().map { it.trim() }.filter { it.isNotBlank() }
                                        topicTitle = lines.firstOrNull().orEmpty().take(285)
                                        subtopics = lines.drop(1).joinToString(", ")
                                    }
                                    pickerMode = "MANUAL"
                                },
                                label = { Text("Manual") }
                            )
                        }
                    }
                }
            }
        },
        text = {
            if (usePicker) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pickerMode == "FULL_TM" && isLoadingTmBank && tmQuestions.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Loading Times Medico Question Banks...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (activeSourceQuestions.isEmpty()) {
                        Text(
                            text = "No TM Question Bank items loaded yet. Switch to Manual / Custom or reopen once Q-Bank import finishes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        // Subject selector chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = selectedSubjectId == "ALL",
                                onClick = { selectedSubjectId = "ALL" },
                                label = { Text("All (${tmQuestions.size})") }
                            )
                            tmSubjects.forEach { (subjId, subjName, count) ->
                                val shortLabel = when (subjId) {
                                    "subj_psm" -> "PSM ($count)"
                                    "subj_ent" -> "ENT ($count)"
                                    "subj_ophth" -> "Ophth ($count)"
                                    "subj_fmt_y3" -> "FMT ($count)"
                                    else -> "${subjName.substringBefore(" ")} ($count)"
                                }
                                FilterChip(
                                    selected = selectedSubjectId == subjId,
                                    onClick = { selectedSubjectId = subjId },
                                    label = { Text(shortLabel) }
                                )
                            }
                        }

                        // Chapter selector chips
                        if (chaptersForSubject.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedChapter == "ALL",
                                    onClick = { selectedChapter = "ALL" },
                                    label = { Text("All Chapters (${chaptersForSubject.size})") }
                                )
                                chaptersForSubject.forEach { ch ->
                                    FilterChip(
                                        selected = selectedChapter == ch,
                                        onClick = { selectedChapter = ch },
                                        label = {
                                            Text(
                                                text = ch,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        // Question type & priority quick filters
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to "All Types",
                                "HIGH_YIELD" to "5★ Most Repeated",
                                "LAQ" to "LAQ",
                                "SAQ" to "SAQ / VSAQ"
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedFormatFilter == key,
                                    onClick = { selectedFormatFilter = key },
                                    label = { Text(label) }
                                )
                            }
                        }

                        // Search bar
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search TM topics or questions...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Selection count banner
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Showing ${filteredTmQuestions.size} TM question(s) • Selected: ${selectedQuestionIds.size}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (selectedQuestionIds.isNotEmpty()) {
                                TextButton(onClick = { selectedQuestionIds = emptySet() }) {
                                    Text("Clear")
                                }
                            }
                        }

                        // Scrollable TM Questions List
                        if (filteredTmQuestions.isEmpty()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No TM questions match the current filter. Clear search or pick another chapter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 160.dp, max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(filteredTmQuestions, key = { it.questionId }) { item ->
                                    val isChecked = item.questionId in selectedQuestionIds
                                    val firstLine = item.questionText.lines().firstOrNull { it.isNotBlank() }?.trim()
                                        ?: item.questionText
                                    val alreadyScheduled = firstLine.lowercase() in existingDayTopicTitles ||
                                        item.questionText.replace(Regex("\\s+"), " ").trim().lowercase() in existingDayTopicTitles

                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (isChecked) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                        },
                                        border = BorderStroke(
                                            width = if (isChecked) 1.5.dp else 1.dp,
                                            color = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedQuestionIds = if (isChecked) {
                                                    selectedQuestionIds - item.questionId
                                                } else {
                                                    selectedQuestionIds + item.questionId
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    selectedQuestionIds = if (checked) {
                                                        selectedQuestionIds + item.questionId
                                                    } else {
                                                        selectedQuestionIds - item.questionId
                                                    }
                                                }
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "${item.subjectShortCode} • ${item.chapterTitle}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = buildString {
                                                            append(item.questionType)
                                                            if (item.originalStarMark.isNotBlank()) {
                                                                append(" ")
                                                                append(item.originalStarMark)
                                                            }
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (item.starCount >= 5) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Text(
                                                    text = item.questionText,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (alreadyScheduled) {
                                                    Text(
                                                        text = "Already in this day's schedule",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.secondary,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = minutes,
                                onValueChange = { minutes = it },
                                label = { Text("Min / topic") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.width(110.dp)
                            )
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Mandatory", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Switch(checked = mandatory, onCheckedChange = { mandatory = it })
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickSubjects.forEach { s ->
                            FilterChip(
                                selected = subject == s,
                                onClick = { subject = s },
                                label = { Text(s.substringBefore(" ")) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = chapter,
                        onValueChange = { chapter = it },
                        label = { Text("Chapter") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = topicTitle,
                        onValueChange = { topicTitle = it },
                        label = { Text("Topic Title *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subtopics,
                        onValueChange = { subtopics = it },
                        label = { Text("Subtopics (comma-separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { minutes = it },
                        label = { Text("Expected Time (minutes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mandatory for Daily Theory Test Unlock", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = mandatory, onCheckedChange = { mandatory = it })
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Audit Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (usePicker) {
                Button(
                    onClick = {
                        onAssignTmQuestions(
                            selectedTmItems,
                            minutes.toIntOrNull()?.coerceIn(5, 600) ?: 45,
                            mandatory,
                            reason
                        )
                    },
                    enabled = selectedTmItems.isNotEmpty()
                ) {
                    Text(
                        if (selectedTmItems.size <= 1) {
                            "Assign Topic"
                        } else {
                            "Assign ${selectedTmItems.size} Topics"
                        }
                    )
                }
            } else {
                Button(
                    onClick = {
                        onSaveManual(
                            subject,
                            chapter,
                            topicTitle,
                            subtopics,
                            minutes.toIntOrNull()?.coerceIn(5, 600) ?: 45,
                            mandatory,
                            reason
                        )
                    },
                    enabled = subject.isNotBlank() && topicTitle.isNotBlank()
                ) { Text("Save") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ConfigureDailyTestDialog(
    onDismiss: () -> Unit,
    onGenerate: (Int, Int, Int, Int, List<TheoryQuestionType>, String) -> Unit
) {
    var totalMarks by remember { mutableStateOf("25") }
    var passingMarks by remember { mutableStateOf("13") }
    var duration by remember { mutableStateOf("45") }
    var qCount by remember { mutableStateOf("4") }
    var instructions by remember { mutableStateOf("") }
    var selectedTypes by remember {
        mutableStateOf(
            setOf(
                TheoryQuestionType.SHORT_ANSWER,
                TheoryQuestionType.STRUCTURED,
                TheoryQuestionType.CLINICAL_CASE
            )
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Daily Theory Test") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Questions will be generated strictly from today's scheduled topics only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = totalMarks,
                        onValueChange = { totalMarks = it },
                        label = { Text("Total Marks") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = passingMarks,
                        onValueChange = { passingMarks = it },
                        label = { Text("Pass Marks") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it },
                        label = { Text("Duration (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qCount,
                        onValueChange = { qCount = it },
                        label = { Text("Questions") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Question Types:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TheoryQuestionType.entries.forEach { t ->
                        val active = t in selectedTypes
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedTypes = if (active && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t
                            },
                            label = { Text(t.label.substringBefore(" (")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Instructions (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tm = totalMarks.toIntOrNull() ?: 25
                    val pm = passingMarks.toIntOrNull() ?: (tm / 2)
                    val dur = duration.toIntOrNull() ?: 45
                    val qc = qCount.toIntOrNull() ?: 4
                    onGenerate(tm, pm, dur, qc, selectedTypes.toList(), instructions)
                }
            ) { Text("Generate Test") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
