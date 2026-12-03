package com.example.ui.questions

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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AnswerStatus
import com.example.domain.model.QuestionFormatType
import com.example.domain.model.QuestionSourceType
import com.example.domain.model.UiState
import com.example.ui.components.AnswerReadinessPill
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.TmStarRatingPill

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuestionDetailScreen(
    viewModel: QuestionDetailViewModel,
    onNavigateBack: () -> Unit,
    onOpenRelatedQuestion: (String) -> Unit,
    onOpenSmartNote: (questionId: String, initialMarks: Int) -> Unit,
    onWriteHandwrittenAnswer: (questionId: String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val actionNotice by viewModel.actionNotice.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(actionNotice) {
        actionNotice?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionNotice()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    val code = (state as? UiState.Success)?.data?.subject?.shortCode ?: "Question"
                    Text("$code Question Detail", maxLines = 1)
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("qdetail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    val question = (state as? UiState.Success)?.data?.question
                    if (question != null) {
                        IconButton(
                            onClick = { viewModel.toggleBookmark(question) },
                            modifier = Modifier.testTag("qdetail_bookmark_button")
                        ) {
                            Icon(
                                imageVector = if (question.isBookmarked) {
                                    Icons.Filled.Bookmark
                                } else {
                                    Icons.Outlined.BookmarkBorder
                                },
                                contentDescription = if (question.isBookmarked) {
                                    "Remove bookmark"
                                } else {
                                    "Bookmark question"
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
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
                    val q = data.question

                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Main Question Card (Verbatim wording + source badges)
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (q.sourceType == QuestionSourceType.ADDITIONAL_SYLLABUS) {
                                            StatusBadge(
                                                text = "ADDITIONAL SYLLABUS-BASED QUESTION",
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        } else {
                                            TmStarRatingPill(
                                                starCount = q.starCount,
                                                originalStarMark = q.originalStarMark
                                            )
                                        }

                                        StatusBadge(
                                            text = q.questionType.label,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        )

                                        q.marksHint?.let { hint ->
                                            StatusBadge(
                                                text = hint,
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }

                                        AnswerReadinessPill(status = q.answerStatus)
                                    }

                                    Text(
                                        text = q.originalText,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    q.remarks?.let { remarks ->
                                        Text(
                                            text = "TM Remark: $remarks",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Text(
                                        text = buildString {
                                            append(data.subject?.name ?: "Subject")
                                            data.chapter?.let { append(" • ${it.title}") }
                                            if (q.sourcePage > 0) append(" • Page ${q.sourcePage}")
                                            data.importBatch?.let { append("\nSource: ${it.sourceTitle} (${it.edition})") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (q.categoryTags.isNotEmpty()) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            q.categoryTags.forEach { tag ->
                                                AssistChip(
                                                    onClick = {},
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
                        }

                        // Smart Exam Notes Launch, ASRAM Priority & Verification Card
                        item {
                            val suggestedMarks = data.cachedNotes.firstOrNull()?.marks
                                ?: if (q.questionType == QuestionFormatType.LAQ) 10 else data.defaultMarks.marks

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Smart Exam Notes & Labelled Diagrams",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (data.cachedNotes.isEmpty()) {
                                            "Inbuilt 3-level MBBS answer & labelled diagrams are ready offline for ${suggestedMarks}M (and all 2M–15M formats). AI enhancement & PDF import are optional."
                                        } else {
                                            "Inbuilt & saved offline notes ready (custom/verified: ${data.cachedNotes.joinToString(", ") { "${it.marks}M v${it.contentVersion}" }}). Opens immediately with zero wait."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { onOpenSmartNote(q.id, suggestedMarks) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qdetail_open_smart_note_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            if (data.cachedNotes.isEmpty()) {
                                                "Open Inbuilt Notes & Diagrams (${suggestedMarks}M)"
                                            } else {
                                                "Open Instant Notes (${suggestedMarks}M Offline)"
                                            }
                                        )
                                    }
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = { onWriteHandwrittenAnswer(q.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("qdetail_write_handwritten_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.EditNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Write & Upload Handwritten Answer")
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = q.isAsramFirstInternal,
                                            onClick = { viewModel.toggleAsramFirstInternal(q) },
                                            label = { Text("ASRAM 1st Internal (Tier 1)") },
                                            modifier = Modifier.testTag("qdetail_asram_chip")
                                        )
                                        listOf(
                                            AnswerStatus.PENDING,
                                            AnswerStatus.AWAITING_VERIFICATION,
                                            AnswerStatus.COMPLETED
                                        ).forEach { statusOption ->
                                            FilterChip(
                                                selected = q.answerStatus == statusOption,
                                                onClick = { viewModel.updateAnswerStatus(statusOption) },
                                                label = { Text(statusOption.label) },
                                                modifier = Modifier.testTag("qdetail_status_${statusOption.name}")
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AssistChip(
                                            onClick = { viewModel.toggleRevisionBook(data, suggestedMarks) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (data.isInRevisionBook) {
                                                        Icons.Filled.CheckCircle
                                                    } else {
                                                        Icons.Filled.BookmarkAdd
                                                    },
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    if (data.isInRevisionBook) "In Revision Book" else "Save to Revision Book"
                                                )
                                            },
                                            modifier = Modifier.testTag("qdetail_revision_book_chip")
                                        )
                                        AssistChip(
                                            onClick = { viewModel.createFlashcard(data) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Style,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text("Create Flashcard") },
                                            modifier = Modifier.testTag("qdetail_flashcard_chip")
                                        )
                                        AssistChip(
                                            onClick = { viewModel.addToTodayPlan(data) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.CalendarToday,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            label = { Text("Add to Plan") },
                                            modifier = Modifier.testTag("qdetail_add_plan_chip")
                                        )
                                    }
                                }
                            }
                        }

                        // Linked Duplicate & Overlapping Questions
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Linked Duplicate & Overlapping Questions (${data.linkedQuestions.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }

                        if (data.linkedQuestions.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    )
                                ) {
                                    Text(
                                        text = "No overlapping or duplicate entries detected for this question across the imported banks.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        } else {
                            items(data.linkedQuestions, key = { it.linkId }) { link ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { onOpenRelatedQuestion(link.relatedQuestion.id) }
                                        .testTag("linked_question_${link.relatedQuestion.id}"),
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                StatusBadge(
                                                    text = link.linkType.label,
                                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                                StatusBadge(
                                                    text = "${(link.similarityScore * 100).toInt()}% match",
                                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = link.relatedQuestion.originalText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "${link.relatedSubjectName} • ${link.relatedChapterTitle}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Open linked question",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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
