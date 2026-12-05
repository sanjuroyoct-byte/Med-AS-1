package com.example.ui.syllabus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.UiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.TmPriorityBadge
import com.example.ui.theme.LocalMedAsColors

private val QuestionTaxonomyTags = listOf(
    "LAQs",
    "SAQs",
    "Short Notes",
    "Definitions",
    "Classifications",
    "Differences",
    "Clinical Applications",
    "Diagram-Based",
    "High-Yield",
    "Additional Syllabus-Based"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectDetailScreen(
    viewModel: SubjectDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenChapter: (String) -> Unit,
    onBrowseSubjectQuestions: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialogState by viewModel.dialogState.collectAsStateWithLifecycle()
    val extColors = LocalMedAsColors.current

    Scaffold(
        topBar = {
            val subjectData = (state as? UiState.Success)?.data
            MedAsTopAppBar(
                title = subjectData?.subject?.name ?: "Subject",
                subtitle = subjectData?.let { "${it.subject.shortCode} • ${it.chapters.size} Chapters" },
                onNavigateBack = onNavigateBack,
                backTestTag = "subject_back_button"
            )
        },
        floatingActionButton = {
            if (state is UiState.Success) {
                FloatingActionButton(
                    onClick = viewModel::openAddChapterDialog,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("subject_add_chapter_fab")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(id = R.string.add_chapter)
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
                    val subject = uiState.data.subject
                    val chapters = uiState.data.chapters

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
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            val progress = if (subject.questionCount > 0) {
                                (subject.completedCount.toFloat() / subject.questionCount.toFloat()).coerceIn(0f, 1f)
                            } else 0f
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
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${subject.shortCode} • ${chapters.size} Chapters",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (subject.isTmSupported) {
                                            TmPriorityBadge(label = "TM Bank Track")
                                        }
                                    }
                                    Text(
                                        text = subject.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${subject.questionCount} questions indexed (${subject.highYieldCount} 5★+ high-yield, ${subject.completedCount} completed)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    if (subject.questionCount > 0) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MaterialTheme.shapes.extraSmall),
                                            color = extColors.chartTeal,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                    if (subject.questionCount > 0) {
                                        Button(
                                            onClick = { onBrowseSubjectQuestions(subject.id) },
                                            modifier = Modifier.testTag("subject_browse_questions_button")
                                        ) {
                                            Text("Explore All ${subject.shortCode} Questions")
                                        }
                                    }
                                    Text(
                                        text = "Exam Organization Categories:",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        QuestionTaxonomyTags.forEach { tag ->
                                            AssistChip(
                                                onClick = { onBrowseSubjectQuestions(subject.id) },
                                                label = {
                                                    Text(
                                                        text = tag,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Text(
                                text = "Chapters",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        if (chapters.isEmpty()) {
                            item {
                                EmptyStateView(
                                    title = stringResource(id = R.string.empty_chapters_title),
                                    message = stringResource(id = R.string.empty_chapters_body),
                                    actionLabel = stringResource(id = R.string.add_chapter),
                                    onAction = viewModel::openAddChapterDialog
                                )
                            }
                        } else {
                            items(chapters, key = { it.id }) { chapter ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onOpenChapter(chapter.id) }
                                        .testTag("chapter_card_${chapter.id}"),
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
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = chapter.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (chapter.questionCount > 0) {
                                                    "${chapter.questionCount} questions (${chapter.highYieldCount} 5★+ high-yield) • ${chapter.topicCount} topics"
                                                } else {
                                                    "${chapter.topicCount} topics • 0 imported questions"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (chapter.isCustom) {
                                            IconButton(
                                                onClick = { viewModel.deleteCustomChapter(chapter.id) },
                                                modifier = Modifier.testTag("delete_chapter_${chapter.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete ${chapter.title}",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Open ${chapter.title}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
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

    if (dialogState.isOpen) {
        AlertDialog(
            onDismissRequest = viewModel::dismissAddChapterDialog,
            title = { Text(stringResource(id = R.string.add_chapter)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dialogState.title,
                        onValueChange = viewModel::onChapterTitleChanged,
                        label = { Text("Chapter Title") },
                        placeholder = { Text("e.g. Anatomy & Physiology of Ear") },
                        isError = dialogState.errorMessage != null,
                        supportingText = dialogState.errorMessage?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_chapter_title_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = viewModel::saveChapter,
                    enabled = !dialogState.isSaving,
                    modifier = Modifier.testTag("dialog_chapter_save_button")
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissAddChapterDialog) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }
}
