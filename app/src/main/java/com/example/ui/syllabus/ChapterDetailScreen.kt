package com.example.ui.syllabus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.QuestionBankCard
import com.example.ui.components.TmPriorityBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterDetailScreen(
    viewModel: ChapterDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenQuestion: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialogState by viewModel.dialogState.collectAsStateWithLifecycle()
    val questionDialogState by viewModel.questionDialogState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val titleText = (state as? UiState.Success)?.data?.chapter?.title ?: "Chapter"
                    Text(titleText, maxLines = 1)
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("chapter_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Subject"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (state is UiState.Success) {
                FloatingActionButton(
                    onClick = viewModel::openAddTopicDialog,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("chapter_add_topic_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(id = R.string.add_topic)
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
                    val chapter = data.chapter
                    val topics = data.topics
                    val tmQuestions = data.tmQuestions
                    val additionalQuestions = data.additionalQuestions

                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 8.dp,
                            bottom = 88.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Chapter TM Summary Banner
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                )
                            ) {
                                Text(
                                    text = "${tmQuestions.size} TM Original questions (${chapter.highYieldCount} 5★+ high-yield) • ${additionalQuestions.size} Additional Syllabus questions • ${topics.size} custom study topics.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        // TM Original Questions Section
                        item {
                            Text(
                                text = "TM Original Questions (${tmQuestions.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        if (tmQuestions.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "No TM original questions imported into this chapter yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(tmQuestions, key = { it.id }) { question ->
                                QuestionBankCard(
                                    question = question,
                                    subjectCode = null,
                                    chapterTitle = null,
                                    onClick = { onOpenQuestion(question.id) },
                                    onToggleBookmark = { viewModel.toggleBookmark(question) }
                                )
                            }
                        }

                        // Strictly Segregated ADDITIONAL SYLLABUS-BASED QUESTIONS Section
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ADDITIONAL SYLLABUS-BASED QUESTIONS (${additionalQuestions.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = viewModel::openAddQuestionDialog,
                                    modifier = Modifier.testTag("chapter_add_additional_q_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Q")
                                }
                            }
                        }

                        if (additionalQuestions.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                                    )
                                ) {
                                    Text(
                                        text = "Extra non-TM syllabus questions added here remain strictly separated from TM Original questions and never carry invented TM star ratings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(additionalQuestions, key = { it.id }) { question ->
                                QuestionBankCard(
                                    question = question,
                                    subjectCode = null,
                                    chapterTitle = null,
                                    onClick = { onOpenQuestion(question.id) },
                                    onToggleBookmark = { viewModel.toggleBookmark(question) }
                                )
                            }
                        }

                        // Custom Syllabus Topics Section
                        item {
                            Text(
                                text = "Custom Syllabus Topics (${topics.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        if (topics.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = stringResource(id = R.string.empty_topics_title),
                                    message = stringResource(id = R.string.empty_topics_body),
                                    actionLabel = stringResource(id = R.string.add_topic),
                                    showIllustration = false,
                                    onAction = viewModel::openAddTopicDialog
                                )
                            }
                        } else {
                            items(topics, key = { it.id }) { topic ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("topic_card_${topic.id}"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = topic.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (topic.isHighYieldFocus) {
                                                TmPriorityBadge(label = "High-Yield Focus")
                                            }
                                        }
                                        IconButton(
                                            onClick = { viewModel.deleteTopic(topic.id) },
                                            modifier = Modifier.testTag("delete_topic_${topic.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete ${topic.title}",
                                                tint = MaterialTheme.colorScheme.error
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
        AlertDialog(
            onDismissRequest = viewModel::dismissAddTopicDialog,
            title = { Text(stringResource(id = R.string.add_topic)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dialogState.title,
                        onValueChange = viewModel::onTopicTitleChanged,
                        label = { Text("Topic Name") },
                        placeholder = { Text("e.g. Tympanic Membrane & Middle Ear Cleft") },
                        isError = dialogState.errorMessage != null,
                        supportingText = dialogState.errorMessage?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_topic_title_input")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = dialogState.isHighYieldFocus,
                            onCheckedChange = viewModel::onHighYieldToggled
                        )
                        Text(
                            text = "Mark as personal High-Yield focus",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::saveTopic,
                    enabled = !dialogState.isSaving,
                    modifier = Modifier.testTag("dialog_topic_save_button")
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAddTopicDialog) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    if (questionDialogState.isOpen) {
        val subjectId = (state as? UiState.Success)?.data?.chapter?.subjectId.orEmpty()
        AlertDialog(
            onDismissRequest = viewModel::dismissAddQuestionDialog,
            title = { Text("Add Additional Syllabus Question") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Saved under ADDITIONAL SYLLABUS-BASED QUESTIONS (never mixed with TM Original or given invented stars).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = questionDialogState.text,
                        onValueChange = viewModel::onQuestionTextChanged,
                        label = { Text("Question Statement") },
                        minLines = 2,
                        maxLines = 4,
                        isError = questionDialogState.errorMessage != null,
                        supportingText = questionDialogState.errorMessage?.let { { Text(it) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chapter_additional_q_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuestionFormatType.entries.forEach { fmt ->
                            FilterChip(
                                selected = questionDialogState.format == fmt,
                                onClick = { viewModel.onQuestionFormatSelected(fmt) },
                                label = { Text(fmt.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = questionDialogState.marksHint,
                        onValueChange = viewModel::onQuestionMarksChanged,
                        label = { Text("Marks Hint (Optional)") },
                        placeholder = { Text("e.g. 5M") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.saveAdditionalQuestion(subjectId) },
                    enabled = !questionDialogState.isSaving,
                    modifier = Modifier.testTag("chapter_additional_q_save")
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAddQuestionDialog) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }
}
