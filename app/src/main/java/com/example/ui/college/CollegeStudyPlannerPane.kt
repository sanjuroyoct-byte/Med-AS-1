package com.example.ui.college

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.StudyPhaseType
import com.example.ui.admin.formatEpochDay
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.collegeStudyPlannerContent(
    state: CollegeExamPrepUiState,
    viewModel: CollegeExamPrepViewModel
) {
    item {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Personalized 6-Phase Examination Timetable", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Schedules First-time study, Concept understanding, Notes preparation, Question practice, First revision & Final revision strictly from official exam dates and syllabus topics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daily Study Hours", style = MaterialTheme.typography.titleSmall)
                    Text("${state.dailyStudyHours} hrs/day", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = state.dailyStudyHours.toFloat(),
                    onValueChange = { viewModel.updateDailyHours(it.toInt()) },
                    valueRange = 1f..14f,
                    steps = 12
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Include outside-syllabus topics",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = state.includeOutsideSyllabus,
                        onCheckedChange = viewModel::setIncludeOutsideSyllabus
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudyPhaseType.entries.forEach { ph ->
                        StatusBadge(ph.label, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.rescheduleIncompleteBlocks() },
                    enabled = state.studyBlocks.isNotEmpty(),
                    modifier = Modifier.testTag("college_reschedule_plan_button")
                ) {
                    Icon(Icons.Filled.Update, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reschedule Incomplete Tasks")
                }
            }
        }
    }

    if (state.studyBlocks.isEmpty()) {
        item {
            EmptyStateView(
                title = "No Timetable Blocks Yet",
                message = "Once your college publishes syllabus topics and exam dates for this examination, your 6-phase timetable builds automatically.",
                showIllustration = false
            )
        }
    } else {
        items(state.studyBlocks.take(60), key = { it.id }) { block ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(
                        checked = block.isCompleted,
                        onCheckedChange = { viewModel.toggleStudyBlockCompleted(block) }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusBadge(block.phase.label, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                            StatusBadge(formatEpochDay(block.scheduledDateEpochDay), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                            StatusBadge("${block.durationMinutes} min", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(block.topicTitle, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${block.subjectName} • ${block.chapterTitle} (Exam: ${formatEpochDay(block.examDateEpochDay)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { viewModel.pushBlockToMainStudyPlanner(block) }) {
                        Icon(Icons.Filled.AddTask, contentDescription = "Save to main planner")
                    }
                }
            }
        }
    }
}
