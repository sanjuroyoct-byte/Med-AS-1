package com.example.ui.questions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.QuestionBankCard

private val SyllabusCategories = listOf(
    "Definition",
    "Classification",
    "Difference",
    "Diagram-Based",
    "Clinical",
    "Short Note"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionBankScreen(
    viewModel: QuestionBankViewModel,
    onNavigateBack: () -> Unit,
    onOpenQuestion: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialogState by viewModel.dialogState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Question Bank Explorer",
                subtitle = (state as? UiState.Success)?.data?.let { "${it.totalMatchingCount} matching questions" },
                onNavigateBack = onNavigateBack,
                backTestTag = "qbank_back_button"
            )
        },
        floatingActionButton = {
            val successData = (state as? UiState.Success)?.data
            if (successData != null && successData.filters.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS) {
                FloatingActionButton(
                    onClick = {
                        viewModel.openAddAdditionalDialog(successData.chaptersById.values.toList())
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("qbank_add_additional_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add Additional Syllabus Question"
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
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
                    val filters = data.filters

                    Column(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize()
                    ) {
                        // Strict Tab Separation: TM Original vs ADDITIONAL SYLLABUS-BASED QUESTIONS
                        val selectedTabIndex = if (filters.sourceType == QuestionSourceType.TM_ORIGINAL) 0 else 1
                        TabRow(
                            selectedTabIndex = selectedTabIndex,
                            containerColor = MaterialTheme.colorScheme.surface,
                            indicator = { tabPositions ->
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            },
                            divider = {
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        ) {
                            Tab(
                                selected = filters.sourceType == QuestionSourceType.TM_ORIGINAL,
                                onClick = { viewModel.selectSourceTab(QuestionSourceType.TM_ORIGINAL) },
                                text = {
                                    Text("TM Original (${data.tmTotalCount})", maxLines = 1)
                                },
                                modifier = Modifier.testTag("tab_tm_original")
                            )
                            Tab(
                                selected = filters.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS,
                                onClick = { viewModel.selectSourceTab(QuestionSourceType.ADDITIONAL_SYLLABUS) },
                                text = {
                                    Text("Additional Syllabus (${data.additionalTotalCount})", maxLines = 1)
                                },
                                modifier = Modifier.testTag("tab_additional_syllabus")
                            )
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 12.dp,
                                bottom = 88.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filters.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.medium,
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                        )
                                    ) {
                                        Text(
                                            text = "ADDITIONAL SYLLABUS-BASED QUESTIONS: Strictly separated from official Times Medico questions. No TM star ratings are invented for this section.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }

                            // Search Bar
                            item {
                                OutlinedTextField(
                                    value = filters.searchQuery,
                                    onValueChange = viewModel::onSearchQueryChanged,
                                    placeholder = { Text("Search verbatim questions, chapters, or tags...") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Search, contentDescription = null)
                                    },
                                    trailingIcon = {
                                        if (filters.searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("qbank_search_input")
                                )
                            }

                            // Subject Chips
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = filters.subjectId == null,
                                            onClick = { viewModel.selectSubject(null) },
                                            label = { Text("All Subjects") },
                                            modifier = Modifier.testTag("qbank_subj_all")
                                        )
                                    }
                                    items(data.availableSubjects, key = { it.id }) { subject ->
                                        FilterChip(
                                            selected = filters.subjectId == subject.id,
                                            onClick = { viewModel.selectSubject(subject.id) },
                                            label = { Text(subject.shortCode) },
                                            modifier = Modifier.testTag("qbank_subj_${subject.shortCode}")
                                        )
                                    }
                                }
                            }

                            // Format & Importance Chips
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(QuestionFormatFilter.entries) { format ->
                                        FilterChip(
                                            selected = filters.format == format,
                                            onClick = { viewModel.selectFormat(format) },
                                            label = { Text(format.label) }
                                        )
                                    }
                                    if (filters.sourceType == QuestionSourceType.TM_ORIGINAL) {
                                        items(ImportanceFilter.entries.drop(1)) { imp ->
                                            FilterChip(
                                                selected = filters.importance == imp,
                                                onClick = {
                                                    val next = if (filters.importance == imp) ImportanceFilter.ALL else imp
                                                    viewModel.selectImportance(next)
                                                },
                                                label = { Text(imp.label) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Syllabus Category, Instant Offline & Readiness Filters
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = filters.instantReadyOnly,
                                            onClick = viewModel::toggleInstantReadyFilter,
                                            label = { Text("Instant Ready Offline") },
                                            modifier = Modifier.testTag("qbank_filter_instant_ready")
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = filters.asramFirstInternalOnly,
                                            onClick = viewModel::toggleAsramFilter,
                                            label = { Text("ASRAM 1st Internal") },
                                            modifier = Modifier.testTag("qbank_filter_asram")
                                        )
                                    }
                                    items(SyllabusCategories) { cat ->
                                        FilterChip(
                                            selected = filters.categoryTag == cat,
                                            onClick = { viewModel.selectCategoryTag(cat) },
                                            label = { Text(cat) }
                                        )
                                    }
                                    items(StatusFilter.entries.drop(1)) { st ->
                                        FilterChip(
                                            selected = filters.status == st,
                                            onClick = {
                                                val next = if (filters.status == st) StatusFilter.ALL else st
                                                viewModel.selectStatus(next)
                                            },
                                            label = { Text(st.label) }
                                        )
                                    }
                                }
                            }

                            // Results Count Header
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Showing ${data.questions.size} of ${data.totalMatchingCount} matching (${data.totalInSource} total)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (filters.subjectId != null ||
                                        filters.searchQuery.isNotBlank() ||
                                        filters.importance != ImportanceFilter.ALL ||
                                        filters.format != QuestionFormatFilter.ALL ||
                                        filters.categoryTag != null ||
                                        filters.status != StatusFilter.ALL ||
                                        filters.instantReadyOnly ||
                                        filters.asramFirstInternalOnly
                                    ) {
                                        TextButton(onClick = viewModel::clearAllFilters) {
                                            Text("Reset Filters")
                                        }
                                    }
                                }
                            }

                            if (data.questions.isEmpty()) {
                                item {
                                    if (filters.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS && data.additionalTotalCount == 0) {
                                        EmptyStateView(
                                            title = "No Additional Syllabus Questions Yet",
                                            message = "Official TM questions stay in the TM Original tab. Add any non-TM university syllabus question here without inventing star ratings.",
                                            actionLabel = "Add Additional Question",
                                            showIllustration = false,
                                            onAction = {
                                                viewModel.openAddAdditionalDialog(data.chaptersById.values.toList())
                                            }
                                        )
                                    } else {
                                        EmptyStateView(
                                            title = "No Questions Match Current Filters",
                                            message = "Adjust your subject, star rating, format, or keyword filters to view questions.",
                                            actionLabel = "Reset Filters",
                                            showIllustration = false,
                                            onAction = viewModel::clearAllFilters
                                        )
                                    }
                                }
                            } else {
                                items(data.questions, key = { it.id }) { question ->
                                    val subjCode = data.subjectsById[question.subjectId]?.shortCode
                                    val chapTitle = data.chaptersById[question.chapterId]?.title
                                    QuestionBankCard(
                                        question = question,
                                        subjectCode = subjCode,
                                        chapterTitle = chapTitle,
                                        onClick = { onOpenQuestion(question.id) },
                                        onToggleBookmark = { viewModel.toggleBookmark(question) }
                                    )
                                }

                                if (data.hasMoreQuestions) {
                                    item {
                                        OutlinedButton(
                                            onClick = viewModel::loadMoreQuestions,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("qbank_load_more_button")
                                        ) {
                                            Text(
                                                "Load More (${data.totalMatchingCount - data.questions.size} remaining)"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (dialogState.isOpen) {
        val successData = (state as? UiState.Success)?.data
        val subjects = successData?.availableSubjects.orEmpty()
        val chapters = successData?.chaptersForDialogSubject.orEmpty()

        AlertDialog(
            onDismissRequest = viewModel::dismissAddAdditionalDialog,
            title = { Text("Add Additional Syllabus Question") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Saved strictly under ADDITIONAL SYLLABUS-BASED QUESTIONS with no TM star rating.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Subject",
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subjects.forEach { subj ->
                            FilterChip(
                                selected = dialogState.subjectId == subj.id,
                                onClick = {
                                    viewModel.onDialogSubjectSelected(
                                        subj.id,
                                        successData?.chaptersById?.values?.toList().orEmpty()
                                    )
                                },
                                label = { Text(subj.shortCode) }
                            )
                        }
                    }

                    if (chapters.isNotEmpty()) {
                        Text(
                            text = "Chapter",
                            style = MaterialTheme.typography.labelMedium
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(chapters, key = { it.id }) { chap ->
                                FilterChip(
                                    selected = dialogState.chapterId == chap.id,
                                    onClick = { viewModel.onDialogChapterSelected(chap.id) },
                                    label = { Text(chap.title, maxLines = 1) }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = dialogState.questionText,
                        onValueChange = viewModel::onDialogTextChanged,
                        label = { Text("Question Statement") },
                        placeholder = { Text("Enter exact syllabus question...") },
                        minLines = 2,
                        maxLines = 4,
                        isError = dialogState.errorMessage != null,
                        supportingText = dialogState.errorMessage?.let { { Text(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_additional_question_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuestionFormatType.entries.forEach { fmt ->
                            FilterChip(
                                selected = dialogState.format == fmt,
                                onClick = { viewModel.onDialogFormatSelected(fmt) },
                                label = { Text(fmt.label) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = dialogState.marksHint,
                        onValueChange = viewModel::onDialogMarksHintChanged,
                        label = { Text("Marks Hint (Optional)") },
                        placeholder = { Text("e.g. 5M or 10M") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.saveAdditionalQuestion(chapters) },
                    enabled = !dialogState.isSaving,
                    modifier = Modifier.testTag("dialog_additional_question_save")
                ) {
                    Text("Save Question")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAddAdditionalDialog) {
                    Text("Cancel")
                }
            }
        )
    }
}
