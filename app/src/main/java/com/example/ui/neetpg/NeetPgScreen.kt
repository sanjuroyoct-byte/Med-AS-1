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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.neetpg.NeetPgBankProvider
import com.example.data.neetpg.NeetPgQuestion
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.StatMetricCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.LocalMedAsColors
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NeetPgScreen(
    viewModel: NeetPgViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extColors = LocalMedAsColors.current

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MedAsTopAppBar(
                title = "NEET-PG & INI-CET Hub",
                subtitle = "Clinical MCQs, PYQs & +4/-1 timed mocks",
                onNavigateBack = onNavigateBack,
                backTestTag = "neet_pg_back_button"
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PrimaryTabRow(
                selectedTabIndex = uiState.selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(uiState.selectedTab.ordinal),
                        color = MaterialTheme.colorScheme.secondary
                    )
                },
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
            ) {
                NeetPgTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.selectedTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        text = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag("neet_pg_tab_${tab.name.lowercase()}")
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (uiState.selectedTab) {
                    NeetPgTab.PRACTICE -> {
                        NeetPgPracticeContent(
                            uiState = uiState,
                            onSelectSubject = viewModel::selectSubject,
                            onTogglePyq = viewModel::togglePyqOnly,
                            onToggleClinical = viewModel::toggleClinicalOnly,
                            onAnswerQuestion = viewModel::submitPracticeAnswer,
                            extColors = extColors
                        )
                    }

                    NeetPgTab.MOCK_TEST -> {
                        NeetPgMockContent(
                            uiState = uiState,
                            onStartMock = viewModel::startTimedMock,
                            onSelectOption = viewModel::selectMockOption,
                            onClearOption = viewModel::clearMockOption,
                            onJumpToQuestion = viewModel::jumpToMockQuestion,
                            onSubmitMock = viewModel::submitTimedMock,
                            onDismissSession = viewModel::dismissMockSession
                        )
                    }

                    NeetPgTab.HISTORY -> {
                        NeetPgHistoryContent(uiState = uiState)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NeetPgPracticeContent(
    uiState: NeetPgUiState,
    onSelectSubject: (String) -> Unit,
    onTogglePyq: () -> Unit,
    onToggleClinical: () -> Unit,
    onAnswerQuestion: (NeetPgQuestion, Int) -> Unit,
    extColors: com.example.ui.theme.MedAsExtendedColors
) {
    LazyColumn(
        modifier = Modifier
            .widthIn(max = 860.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricCard(
                    label = "Attempted",
                    value = "${uiState.attemptedCount}/${NeetPgBankProvider.questions.size}",
                    subtitle = "${uiState.correctCount} correct",
                    icon = Icons.Filled.Quiz,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    label = "Accuracy",
                    value = "${uiState.accuracyPercent}%",
                    subtitle = "+4 / -1 PG pattern",
                    icon = Icons.Filled.CheckCircle,
                    accentColor = extColors.onVerifiedContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(NeetPgBankProvider.allSubjects) { subject ->
                        FilterChip(
                            selected = uiState.selectedSubject == subject,
                            onClick = { onSelectSubject(subject) },
                            label = { Text(subject) },
                            modifier = Modifier.testTag("neet_pg_subject_${subject.lowercase().replace(" ", "_")}")
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = uiState.pyqOnly,
                        onClick = onTogglePyq,
                        label = { Text("PYQs Only (NEET-PG / INI-CET)") },
                        modifier = Modifier.testTag("neet_pg_pyq_filter")
                    )
                    FilterChip(
                        selected = uiState.clinicalOnly,
                        onClick = onToggleClinical,
                        label = { Text("Clinical Vignettes") },
                        modifier = Modifier.testTag("neet_pg_clinical_filter")
                    )
                }
            }
        }

        if (uiState.filteredQuestions.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No matching MCQs",
                    message = "Adjust the subject or PYQ/Clinical filters to view questions.",
                    showIllustration = false
                )
            }
        } else {
            items(uiState.filteredQuestions, key = { it.id }) { question ->
                val attempt = uiState.practiceAttempts[question.id]
                NeetPgPracticeQuestionCard(
                    question = question,
                    selectedOption = attempt?.selectedOption,
                    onSelectOption = { idx -> onAnswerQuestion(question, idx) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NeetPgPracticeQuestionCard(
    question: NeetPgQuestion,
    selectedOption: Int?,
    onSelectOption: (Int) -> Unit
) {
    val extColors = LocalMedAsColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("neet_pg_card_${question.id}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(
                    text = question.subjectName,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                StatusBadge(
                    text = question.pyqExamTag,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
                if (question.topicTag.isNotBlank()) {
                    StatusBadge(
                        text = question.topicTag,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = question.stem,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.options.forEachIndexed { index, optionText ->
                    val isSelected = selectedOption == index
                    val isCorrectOption = index == question.correctIndex
                    val showFeedback = selectedOption != null

                    val containerColor = when {
                        !showFeedback -> MaterialTheme.colorScheme.surfaceContainerLow
                        isCorrectOption -> extColors.verifiedContainer
                        isSelected && !isCorrectOption -> MaterialTheme.colorScheme.errorContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val contentColor = when {
                        !showFeedback -> MaterialTheme.colorScheme.onSurface
                        isCorrectOption -> extColors.onVerifiedContainer
                        isSelected && !isCorrectOption -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val borderColor = when {
                        !showFeedback -> MaterialTheme.colorScheme.outlineVariant
                        isCorrectOption -> extColors.onVerifiedContainer
                        isSelected -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelectOption(index) }
                            .testTag("neet_pg_opt_${question.id}_$index"),
                        shape = MaterialTheme.shapes.small,
                        color = containerColor,
                        border = BorderStroke(if (isSelected || (showFeedback && isCorrectOption)) 1.5.dp else 1.dp, borderColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(contentColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = ('A' + index).toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = contentColor
                                )
                            }
                            Text(
                                text = optionText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor,
                                modifier = Modifier.weight(1f)
                            )
                            if (showFeedback && isCorrectOption) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Correct option",
                                    tint = extColors.onVerifiedContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else if (showFeedback && isSelected && !isCorrectOption) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Incorrect choice",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (selectedOption != null) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (selectedOption == question.correctIndex) "Correct Explanation" else "Explanation",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = question.explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Pearl: ${question.highYieldPearl}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeetPgHistoryContent(uiState: NeetPgUiState) {
    val extColors = LocalMedAsColors.current
    val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 860.dp)
            .fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.mockHistory.isEmpty()) {
            item {
                EmptyStateView(
                    title = "No NEET-PG Mock Tests Completed Yet",
                    message = "Switch to the Timed Mock tab to take a +4 / -1 timed assessment and track your improvement.",
                    showIllustration = false
                )
            }
        } else {
            items(uiState.mockHistory, key = { it.id }) { attempt ->
                val pct = if (attempt.maxMarks > 0) ((attempt.scoreMarks.coerceAtLeast(0)) * 100) / attempt.maxMarks else 0
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = attempt.modeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StatusBadge(
                                text = "${attempt.scoreMarks}/${attempt.maxMarks}",
                                containerColor = if (pct >= 60) extColors.verifiedContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = if (pct >= 60) extColors.onVerifiedContainer else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Text(
                            text = "${attempt.subjectFilter} • ${attempt.correctCount} correct, ${attempt.wrongCount} wrong, ${attempt.skippedCount} skipped",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${dateFormatter.format(Date(attempt.completedAtEpochMs))} • ${attempt.durationMinutes} min",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
