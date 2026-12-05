package com.example.ui.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.UiState
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsPageHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudyHubScreen(
    viewModel: StudyHubViewModel,
    onOpenQuestion: (String) -> Unit,
    onOpenSmartNote: (questionId: String, marks: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (val uiState = state) {
            is UiState.Loading -> LoadingStateView(modifier = Modifier.align(Alignment.Center))
            is UiState.Error -> ErrorStateView(
                message = uiState.message,
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .padding(20.dp)
            )
            is UiState.Success -> {
                val data = uiState.data
                Column(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxSize()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MedAsPageHeader(
                            title = "Study Hub",
                            subtitle = "Planner, flashcards, revision book, OSCE viva & mock exams"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudySummaryPill(
                                label = "Tasks Done",
                                value = "${data.summary.todayCompletedTasks}/${data.summary.todayCompletedTasks + data.summary.todayPendingTasks}",
                                modifier = Modifier.weight(1f)
                            )
                            StudySummaryPill(
                                label = "Due Cards",
                                value = "${data.summary.dueFlashcards}",
                                modifier = Modifier.weight(1f)
                            )
                            StudySummaryPill(
                                label = "Viva",
                                value = "${data.summary.masteredVivaStations}/${data.summary.totalVivaStations}",
                                modifier = Modifier.weight(1f)
                            )
                            StudySummaryPill(
                                label = "Mocks",
                                value = "${data.summary.completedMockExams}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    PrimaryScrollableTabRow(
                        selectedTabIndex = data.activeTab.ordinal,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        edgePadding = 12.dp,
                        indicator = {
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(data.activeTab.ordinal),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        },
                        divider = {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    ) {
                        StudyHubTab.entries.forEach { tab ->
                            Tab(
                                selected = data.activeTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                selectedContentColor = MaterialTheme.colorScheme.primary,
                                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                text = {
                                    Text(
                                        text = tab.label,
                                        fontWeight = if (data.activeTab == tab) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag("study_tab_${tab.name}")
                            )
                        }
                    }

                    when (data.activeTab) {
                        StudyHubTab.PLANNER -> StudyPlannerPane(
                            data = data,
                            onSelectPeriod = viewModel::selectPlannerPeriod,
                            onAddTask = viewModel::addStudyTask,
                            onScheduleHighYield = viewModel::scheduleSuggestedHighYieldQuestion,
                            onToggleCompleted = viewModel::toggleTaskCompleted,
                            onDeleteTask = viewModel::deleteTask,
                            onOpenQuestion = onOpenQuestion
                        )

                        StudyHubTab.FLASHCARDS -> FlashcardsPane(
                            data = data,
                            onSelectFilter = viewModel::selectFlashcardFilter,
                            onAutoCreateFromNotes = viewModel::autoCreateFlashcardsFromNotes,
                            onCreateCustomCard = viewModel::createCustomFlashcard,
                            onReviewCard = viewModel::reviewFlashcard,
                            onToggleDifficult = viewModel::toggleFlashcardDifficult,
                            onDeleteCard = viewModel::deleteFlashcard,
                            onOpenQuestion = onOpenQuestion
                        )

                        StudyHubTab.REVISION_BOOK -> RevisionBookPane(
                            data = data,
                            onQueryChange = viewModel::updateRevisionQuery,
                            onSelectSubjectFilter = viewModel::selectRevisionSubjectFilter,
                            onUpdatePersonalNotes = viewModel::updateRevisionPersonalNotes,
                            onRemoveEntry = viewModel::removeFromRevisionBook,
                            onExportPdf = viewModel::exportRevisionBookPdf,
                            onOpenQuestion = onOpenQuestion,
                            onOpenSmartNote = onOpenSmartNote
                        )

                        StudyHubTab.VIVA -> PracticalVivaPane(
                            data = data,
                            onSelectSubjectFilter = viewModel::selectVivaSubjectFilter,
                            onSelectCategoryFilter = viewModel::selectVivaCategoryFilter,
                            onToggleMastered = viewModel::toggleVivaMastered,
                            onGenerateAiStation = viewModel::generateAiVivaStation
                        )

                        StudyHubTab.MOCK_EXAM -> TimedExamPane(
                            data = data,
                            onStartExam = viewModel::startMockExam,
                            onSelectQuestion = viewModel::selectMockExamQuestion,
                            onUpdateOutline = viewModel::updateQuestionOutline,
                            onFinishAndEvaluate = viewModel::finishExamAndEvaluate,
                            onToggleRubricHeading = viewModel::toggleRubricHeading,
                            onToggleRubricDiagram = viewModel::toggleRubricDiagram,
                            onSetQuestionScore = viewModel::setQuestionSelfScore,
                            onSubmitAttempt = viewModel::submitMockExamAttempt,
                            onDiscardExam = viewModel::discardMockExam,
                            onOpenQuestion = onOpenQuestion
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@Composable
private fun StudySummaryPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
