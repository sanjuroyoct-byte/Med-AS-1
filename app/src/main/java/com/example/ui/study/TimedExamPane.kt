package com.example.ui.study

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.MockExamPreset
import com.example.domain.model.Subject
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill
import com.example.ui.theme.LocalMedAsColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimedExamPane(
    data: StudyHubData,
    onStartExam: (MockExamPreset, Subject?) -> Unit,
    onSelectQuestion: (Int) -> Unit,
    onUpdateOutline: (questionId: String, outline: String) -> Unit,
    onFinishAndEvaluate: () -> Unit,
    onToggleRubricHeading: (questionId: String, heading: String) -> Unit,
    onToggleRubricDiagram: (questionId: String) -> Unit,
    onSetQuestionScore: (questionId: String, score: Int) -> Unit,
    onSubmitAttempt: () -> Unit,
    onDiscardExam: () -> Unit,
    onOpenQuestion: (String) -> Unit
) {
    val session = data.activeMockExam
    if (session == null) {
        MockExamSetupAndHistoryView(
            data = data,
            onStartExam = onStartExam
        )
    } else if (session.isRunning) {
        MockExamActiveRunnerView(
            session = session,
            onSelectQuestion = onSelectQuestion,
            onUpdateOutline = onUpdateOutline,
            onFinishAndEvaluate = onFinishAndEvaluate,
            onDiscardExam = onDiscardExam
        )
    } else {
        MockExamEvaluationView(
            session = session,
            onToggleRubricHeading = onToggleRubricHeading,
            onToggleRubricDiagram = onToggleRubricDiagram,
            onSetQuestionScore = onSetQuestionScore,
            onSubmitAttempt = onSubmitAttempt,
            onDiscardExam = onDiscardExam,
            onOpenQuestion = onOpenQuestion
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockExamSetupAndHistoryView(
    data: StudyHubData,
    onStartExam: (MockExamPreset, Subject?) -> Unit
) {
    var selectedSubject by remember { mutableStateOf<Subject?>(null) }
    var selectedPreset by remember { mutableStateOf(MockExamPreset.ASRAM_MINI_PAPER) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Timed Mock Theory Exam",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Simulate university paper timing with live countdown & rubric self-scoring.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text("Select Subject Scope", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedSubject == null,
                            onClick = { selectedSubject = null },
                            label = { Text("Mixed All") },
                            modifier = Modifier.testTag("mock_subject_all")
                        )
                        data.subjects.forEach { subj ->
                            FilterChip(
                                selected = selectedSubject?.id == subj.id,
                                onClick = { selectedSubject = subj },
                                label = { Text(subj.shortCode) },
                                modifier = Modifier.testTag("mock_subject_${subj.id}")
                            )
                        }
                    }

                    Text("Exam Paper Format", style = MaterialTheme.typography.labelLarge)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MockExamPreset.entries.forEach { preset ->
                            val isSelected = selectedPreset == preset
                            Surface(
                                onClick = { selectedPreset = preset },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mock_preset_${preset.name}"),
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = preset.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { onStartExam(selectedPreset, selectedSubject) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mock_start_exam_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Timed Mock Paper")
                    }
                }
            }
        }

        item {
            Text(
                text = "Completed Mock Attempts (${data.timedExamAttempts.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (data.timedExamAttempts.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No Timed Attempts Recorded Yet",
                    message = "Start a Quick SAQ Drill or ASRAM Mini-Paper above to test recall speed and score yourself against University rubrics.",
                    showIllustration = false
                )
            }
        } else {
            items(data.timedExamAttempts, key = { it.id }) { attempt ->
                val pct = if (attempt.totalMarks > 0) {
                    (attempt.scoredMarks * 100) / attempt.totalMarks
                } else 0
                val formattedDate = remember(attempt.completedAtEpochMs) {
                    SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                        .format(Date(attempt.completedAtEpochMs))
                }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = attempt.title,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${attempt.items.size} Qs • ${attempt.durationMinutes} min • $formattedDate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusBadge(
                            text = "${attempt.scoredMarks}/${attempt.totalMarks} ($pct%)",
                            containerColor = if (pct >= 60) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.errorContainer
                            },
                            contentColor = if (pct >= 60) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockExamActiveRunnerView(
    session: ActiveMockExamSession,
    onSelectQuestion: (Int) -> Unit,
    onUpdateOutline: (String, String) -> Unit,
    onFinishAndEvaluate: () -> Unit,
    onDiscardExam: () -> Unit
) {
    val activeItem = session.items.getOrNull(session.currentQuestionIndex) ?: return
    val mins = session.remainingSeconds / 60
    val secs = session.remainingSeconds % 60
    val formattedTimer = String.format(Locale.US, "%02d:%02d", mins, secs)
    val totalSec = (session.durationMinutes * 60).coerceAtLeast(1)
    val progress = session.remainingSeconds.toFloat() / totalSec.toFloat()

    val extColors = LocalMedAsColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = extColors.heroCardContainer),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = extColors.heroOnPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Total: ${session.totalMarks} Marks • Write bullet outline or practice on paper",
                                style = MaterialTheme.typography.bodySmall,
                                color = extColors.heroMutedInk
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusBadge(
                                text = "⏱ $formattedTimer",
                                containerColor = if (session.remainingSeconds <= 120) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else {
                                    extColors.heroAccent
                                },
                                contentColor = if (session.remainingSeconds <= 120) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondary
                                }
                            )
                            IconButton(onClick = onDiscardExam) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Discard mock exam",
                                    tint = extColors.heroOnPrimary
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = extColors.heroAccent,
                        trackColor = extColors.heroPillSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        session.items.forEachIndexed { idx, q ->
                            FilterChip(
                                selected = idx == session.currentQuestionIndex,
                                onClick = { onSelectQuestion(idx) },
                                label = { Text("Q${idx + 1} (${q.marks}M)") },
                                modifier = Modifier.testTag("mock_q_nav_$idx")
                            )
                        }
                    }
                }
            }
        }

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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = "Question ${session.currentQuestionIndex + 1} of ${session.items.size} • ${activeItem.marks} Marks",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (activeItem.starMark.isNotBlank()) {
                            TmStarRatingPill(
                                starCount = activeItem.starMark.count { it == '*' || it == '★' },
                                originalStarMark = activeItem.starMark
                            )
                        }
                    }

                    Text(
                        text = activeItem.originalText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )

                    OutlinedTextField(
                        value = activeItem.studentOutline,
                        onValueChange = { onUpdateOutline(activeItem.questionId, it) },
                        label = { Text("Answer Outline / Key Headings Scratchpad") },
                        placeholder = { Text("Jot headings, classification, investigations, diagrams to draw...") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mock_outline_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        OutlinedButton(
                            onClick = { onSelectQuestion((session.currentQuestionIndex - 1).coerceAtLeast(0)) },
                            enabled = session.currentQuestionIndex > 0
                        ) {
                            Text("Previous")
                        }
                        if (session.currentQuestionIndex < session.items.lastIndex) {
                            Button(
                                onClick = { onSelectQuestion(session.currentQuestionIndex + 1) }
                            ) {
                                Text("Next Question")
                            }
                        } else {
                            Button(
                                onClick = onFinishAndEvaluate,
                                modifier = Modifier.testTag("mock_finish_evaluate_button")
                            ) {
                                Icon(Icons.Filled.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Finish & Self-Evaluate")
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onFinishAndEvaluate,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Submit Paper Early & Grade With Rubric")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MockExamEvaluationView(
    session: ActiveMockExamSession,
    onToggleRubricHeading: (String, String) -> Unit,
    onToggleRubricDiagram: (String) -> Unit,
    onSetQuestionScore: (String, Int) -> Unit,
    onSubmitAttempt: () -> Unit,
    onDiscardExam: () -> Unit,
    onOpenQuestion: (String) -> Unit
) {
    val pct = if (session.totalMarks > 0) (session.scoredMarks * 100) / session.totalMarks else 0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "University Self-Evaluation Rubric",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Current Score: ${session.scoredMarks} / ${session.totalMarks} ($pct%) — Check off headings & diagrams you covered.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        items(session.items, key = { it.questionId }) { item ->
            val rubric = session.rubrics[item.questionId]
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusBadge(
                            text = "${item.marks} Marks • Score: ${item.selfScoreOutOfMarks}/${item.marks}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        OutlinedButton(onClick = { onOpenQuestion(item.questionId) }) {
                            Text("View Full Note")
                        }
                    }

                    Text(
                        text = item.originalText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (item.studentOutline.isNotBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ) {
                            Text(
                                text = "Your Scratchpad: ${item.studentOutline}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (rubric != null) {
                        Text(
                            text = rubric.quickSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        Text(
                            text = "Expected MBBS Headings",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        rubric.expectedHeadings.forEach { heading ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = heading in item.checkedHeadings,
                                    onCheckedChange = { onToggleRubricHeading(item.questionId, heading) }
                                )
                                Text(
                                    text = heading,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        if (rubric.expectedDiagrams.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = item.diagramChecked,
                                    onCheckedChange = { onToggleRubricDiagram(item.questionId) }
                                )
                                Text(
                                    text = "Draw in Exam Diagram: ${rubric.expectedDiagrams.joinToString()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Adjust Marks:", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "${item.selfScoreOutOfMarks} / ${item.marks}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = item.selfScoreOutOfMarks.toFloat(),
                        onValueChange = { onSetQuestionScore(item.questionId, it.toInt()) },
                        valueRange = 0f..item.marks.toFloat(),
                        steps = (item.marks - 1).coerceAtLeast(0)
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDiscardExam,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Discard")
                }
                Button(
                    onClick = onSubmitAttempt,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mock_save_attempt_button")
                ) {
                    Text("Save Attempt")
                }
            }
        }
    }
}
