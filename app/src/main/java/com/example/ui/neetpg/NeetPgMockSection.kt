package com.example.ui.neetpg

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.neetpg.NeetPgBankProvider
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalMedAsColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeetPgMockContent(
    uiState: NeetPgUiState,
    onStartMock: (subjectFilter: String, count: Int) -> Unit,
    onSelectOption: (questionIndex: Int, optionIndex: Int) -> Unit,
    onClearOption: (questionIndex: Int) -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onSubmitMock: () -> Unit,
    onDismissSession: () -> Unit
) {
    val session = uiState.mockSession
    if (session == null) {
        NeetPgMockSetupPane(onStartMock = onStartMock)
    } else if (session.isSubmitted && session.resultAttempt != null) {
        NeetPgMockReviewPane(
            session = session,
            onDone = onDismissSession
        )
    } else {
        NeetPgActiveMockRunner(
            session = session,
            onSelectOption = onSelectOption,
            onClearOption = onClearOption,
            onJumpToQuestion = onJumpToQuestion,
            onSubmitMock = onSubmitMock
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NeetPgMockSetupPane(
    onStartMock: (subjectFilter: String, count: Int) -> Unit
) {
    var selectedSubject by remember { mutableStateOf("All Subjects") }
    var selectedCount by remember { mutableIntStateOf(10) }

    val matchingCount = remember(selectedSubject) {
        NeetPgBankProvider.questions.count {
            selectedSubject == "All Subjects" || it.subjectName.equals(selectedSubject, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 860.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Configure Timed NEET-PG Mock Test",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Official marking scheme: +4 for each correct answer, -1 for incorrect, 0 for skipped. 1 minute per MCQ.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Subject Scope ($matchingCount MCQs available)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(NeetPgBankProvider.allSubjects) { subject ->
                            FilterChip(
                                selected = selectedSubject == subject,
                                onClick = { selectedSubject = subject },
                                label = { Text(subject) }
                            )
                        }
                    }

                    Text(
                        text = "Test Length",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 24).forEach { count ->
                            FilterChip(
                                selected = selectedCount == count,
                                onClick = { selectedCount = count },
                                label = { Text("$count Qs") },
                                modifier = Modifier.testTag("neet_pg_mock_len_$count")
                            )
                        }
                    }

                    val effectiveCount = selectedCount.coerceAtMost(matchingCount.coerceAtLeast(1))
                    Button(
                        onClick = { onStartMock(selectedSubject, selectedCount) },
                        enabled = matchingCount > 0,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("start_neet_pg_mock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start $effectiveCount-MCQ Timed Mock ($effectiveCount min)")
                    }
                }
            }
        }
    }
}

@Composable
private fun NeetPgActiveMockRunner(
    session: NeetPgMockSession,
    onSelectOption: (Int, Int) -> Unit,
    onClearOption: (Int) -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onSubmitMock: () -> Unit
) {
    val qIndex = session.currentIndex
    val question = session.questions[qIndex]
    val selectedOption = session.selectedAnswers[qIndex]
    val mins = session.remainingSeconds / 60
    val secs = session.remainingSeconds % 60
    val timeText = "%02d:%02d".format(mins, secs)

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 860.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Question ${qIndex + 1} of ${session.questions.size}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (session.remainingSeconds <= 60) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = "Remaining time",
                                modifier = Modifier.size(16.dp),
                                tint = if (session.remainingSeconds <= 60) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(session.questions) { idx, _ ->
                    val answered = session.selectedAnswers.containsKey(idx)
                    val isCurrent = idx == qIndex
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { onJumpToQuestion(idx) },
                        shape = CircleShape,
                        color = when {
                            isCurrent -> MaterialTheme.colorScheme.primary
                            answered -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isCurrent -> MaterialTheme.colorScheme.onPrimary
                                    answered -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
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
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusBadge(
                        text = "${question.subjectName} • ${question.pyqExamTag}",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = question.stem,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    question.options.forEachIndexed { optIdx, text ->
                        val isSelected = selectedOption == optIdx
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectOption(qIndex, optIdx) }
                                .testTag("mock_opt_${qIndex}_$optIdx"),
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${'A' + optIdx}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (selectedOption != null) {
                        TextButton(onClick = { onClearOption(qIndex) }) {
                            Text("Clear Selection (Skip)")
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onJumpToQuestion((qIndex - 1).coerceAtLeast(0)) },
                    enabled = qIndex > 0,
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Text("Previous")
                }
                if (qIndex < session.questions.lastIndex) {
                    Button(
                        onClick = { onJumpToQuestion(qIndex + 1) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                    ) {
                        Text("Next")
                    }
                } else {
                    Button(
                        onClick = onSubmitMock,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("submit_neet_pg_mock_button")
                    ) {
                        Text("Submit Exam")
                    }
                }
            }
            if (qIndex < session.questions.lastIndex) {
                Spacer(modifier = Modifier.size(6.dp))
                OutlinedButton(
                    onClick = onSubmitMock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("finish_mock_early_button")
                ) {
                    Text("Finish & Submit (${session.selectedAnswers.size}/${session.questions.size} answered)")
                }
            }
        }
    }
}

@Composable
private fun NeetPgMockReviewPane(
    session: NeetPgMockSession,
    onDone: () -> Unit
) {
    val result = session.resultAttempt ?: return
    val extColors = LocalMedAsColors.current

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 860.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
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
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "NEET-PG Mock Scorecard",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${result.scoreMarks} / ${result.maxMarks} Marks",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${result.correctCount} Correct (+${result.correctCount * 4}) • ${result.wrongCount} Incorrect (-${result.wrongCount}) • ${result.skippedCount} Skipped",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("done_mock_review_button")
                    ) {
                        Text("Done & Close Review")
                    }
                }
            }
        }

        itemsIndexed(session.questions, key = { _, q -> q.id }) { idx, q ->
            val chosen = session.selectedAnswers[idx]
            val isCorrect = chosen == q.correctIndex
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Q${idx + 1} • ${q.subjectName}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCorrect) Icons.Filled.CheckCircle else Icons.Filled.Close,
                                contentDescription = null,
                                tint = if (isCorrect) extColors.onVerifiedContainer else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    chosen == null -> "Skipped"
                                    isCorrect -> "+4"
                                    else -> "-1"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isCorrect) extColors.onVerifiedContainer else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    Text(text = q.stem, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "Correct Answer: ${q.options[q.correctIndex]}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = extColors.onVerifiedContainer
                    )
                    if (chosen != null && chosen != q.correctIndex) {
                        Text(
                            text = "Your Choice: ${q.options[chosen]}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider()
                    Text(
                        text = q.explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
