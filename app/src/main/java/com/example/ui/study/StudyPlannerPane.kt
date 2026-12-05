package com.example.ui.study

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.notifications.StudyReminderScheduler
import com.example.domain.model.QuestionItem
import com.example.domain.model.StudyPlanPeriod
import com.example.domain.model.StudyPlanTask
import com.example.domain.model.Subject
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyPlannerPane(
    data: StudyHubData,
    onSelectPeriod: (StudyPlanPeriod) -> Unit,
    onAddTask: (
        title: String,
        subject: Subject?,
        period: StudyPlanPeriod,
        targetMinutes: Int,
        reminderEnabled: Boolean,
        reminderHour: Int,
        notes: String
    ) -> Unit,
    onScheduleHighYield: (QuestionItem, String) -> Unit,
    onToggleCompleted: (StudyPlanTask) -> Unit,
    onDeleteTask: (String) -> Unit,
    onOpenQuestion: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    val totalCount = data.tasks.size
    val completedCount = data.tasks.count { it.isCompleted }
    val totalMinutes = data.tasks.sumOf { it.targetMinutes }
    val doneMinutes = data.tasks.filter { it.isCompleted }.sumOf { it.targetMinutes }
    val progress = if (totalCount == 0) 0f else completedCount.toFloat() / totalCount.toFloat()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyPlanPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = data.plannerPeriod == period,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(period.label) },
                            modifier = Modifier.testTag("planner_period_${period.name}")
                        )
                    }
                }
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("planner_add_task_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Task")
                }
            }
        }

        // Target Completion Progress Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${data.plannerPeriod.label} Target",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$doneMinutes / $totalMinutes min • $completedCount/$totalCount done",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }
        }

        if (data.tasks.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No ${data.plannerPeriod.label} Tasks Yet",
                    message = "Create a custom study schedule with target minutes and revision reminders, or schedule one of the high-yield TM suggestions below.",
                    showIllustration = false,
                    actionLabel = "Create Study Task",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            items(data.tasks, key = { it.id }) { task ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { mod ->
                            if (task.questionId != null) mod.clickable { onOpenQuestion(task.questionId) } else mod
                        },
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = task.isCompleted,
                            onCheckedChange = { onToggleCompleted(task) },
                            modifier = Modifier.testTag("planner_task_check_${task.id}")
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                                color = if (task.isCompleted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (task.subjectName.isNotBlank()) {
                                    StatusBadge(
                                        text = task.subjectName,
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                StatusBadge(
                                    text = "${task.targetMinutes} min",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (task.reminderEnabled) {
                                    StatusBadge(
                                        text = "Reminder ${task.reminderHour}:00",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            if (task.notes.isNotBlank()) {
                                Text(
                                    text = task.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteTask(task.id) }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete study task",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // High-Yield Quick Schedule Suggestions
        if (data.highYieldSuggestions.isNotEmpty()) {
            item {
                Text(
                    text = "High-Yield & ASRAM Quick Schedule",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(data.highYieldSuggestions, key = { "sug_${it.id}" }) { q ->
                val subjectName = data.subjects.firstOrNull { it.id == q.subjectId }?.name ?: "Third MBBS"
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TmStarRatingPill(starCount = q.starCount, originalStarMark = q.originalStarMark)
                            if (q.isAsramFirstInternal) {
                                StatusBadge(
                                    text = "ASRAM 1st Internal",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                        Text(
                            text = q.originalText,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { onOpenQuestion(q.id) }) {
                                Text("View Question")
                            }
                            OutlinedButton(
                                onClick = { onScheduleHighYield(q, subjectName) },
                                modifier = Modifier.testTag("schedule_high_yield_${q.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add to ${data.plannerPeriod.label}")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateStudyTaskDialog(
            subjects = data.subjects,
            initialPeriod = data.plannerPeriod,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, subject, period, minutes, reminder, hour, notes ->
                onAddTask(title, subject, period, minutes, reminder, hour, notes)
                showCreateDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateStudyTaskDialog(
    subjects: List<Subject>,
    initialPeriod: StudyPlanPeriod,
    onDismiss: () -> Unit,
    onConfirm: (String, Subject?, StudyPlanPeriod, Int, Boolean, Int, String) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var selectedSubject by remember { mutableStateOf(subjects.firstOrNull()) }
    var period by remember { mutableStateOf(initialPeriod) }
    var minutes by remember { mutableIntStateOf(45) }
    var reminderEnabled by remember {
        mutableStateOf(StudyReminderScheduler.hasNotificationPermission(context))
    }
    var permissionDeniedNote by remember { mutableStateOf(false) }
    var reminderHour by remember { mutableIntStateOf(19) }
    var notes by remember { mutableStateOf("") }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        reminderEnabled = granted
        permissionDeniedNote = !granted
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Study Target") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Topic / Revision Goal") },
                    placeholder = { Text("e.g. Revise Trachoma & WHO SAFE strategy") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("planner_dialog_title_input")
                )

                Text("Schedule Type", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyPlanPeriod.entries.forEach { option ->
                        FilterChip(
                            selected = period == option,
                            onClick = { period = option },
                            label = { Text(option.label) }
                        )
                    }
                }

                if (subjects.isNotEmpty()) {
                    Text("Subject", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = selectedSubject?.id == subj.id,
                                onClick = { selectedSubject = subj },
                                label = { Text(subj.shortCode) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Target Duration", style = MaterialTheme.typography.labelLarge)
                    Text("$minutes min", color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = minutes.toFloat(),
                    onValueChange = { minutes = it.toInt() },
                    valueRange = 15f..180f,
                    steps = 10
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Revision Reminder (${reminderHour}:00)", style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled) {
                                reminderEnabled = false
                                permissionDeniedNote = false
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !StudyReminderScheduler.hasNotificationPermission(context)
                            ) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                reminderEnabled = true
                                permissionDeniedNote = false
                            }
                        },
                        modifier = Modifier.testTag("planner_reminder_switch")
                    )
                }

                if (permissionDeniedNote) {
                    Text(
                        text = "Notification permission was denied. Enable notifications in system settings to receive timed alerts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (reminderEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7, 15, 19, 21).forEach { hr ->
                            FilterChip(
                                selected = reminderHour == hr,
                                onClick = { reminderHour = hr },
                                label = { Text("$hr:00") }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Focus Notes (Optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(title, selectedSubject, period, minutes, reminderEnabled, reminderHour, notes)
                },
                enabled = title.trim().isNotEmpty(),
                modifier = Modifier.testTag("planner_dialog_save_button")
            ) {
                Text("Save Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
