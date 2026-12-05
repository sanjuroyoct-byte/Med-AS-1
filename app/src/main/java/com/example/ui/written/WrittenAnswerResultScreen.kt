package com.example.ui.written

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.domain.model.HandwrittenSubmissionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LoadingStateView
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.StatusBadge

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WrittenAnswerResultScreen(
    collegeId: String,
    submissionId: String,
    viewModel: MyWrittenAnswersViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val submission = state.submissions.firstOrNull { it.id == submissionId && it.collegeId == collegeId }
        ?: state.submissions.firstOrNull { it.id == submissionId }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Handwritten Answer Result",
                subtitle = submission?.let { "${it.subjectName} • ${it.questionType}" },
                onNavigateBack = onNavigateBack,
                backTestTag = "written_result_back_button"
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (state.isLoading) {
                LoadingStateView(label = "Loading submission record...", modifier = Modifier.align(Alignment.Center))
            } else if (submission == null) {
                EmptyStateView(
                    title = "Submission Not Found",
                    message = "This handwritten answer record is no longer available or belongs to another account.",
                    modifier = Modifier.widthIn(max = 640.dp).padding(20.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Question & Status Header
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusBadge(submission.status.label, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                    StatusBadge("${submission.subjectName} • ${submission.questionType}", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                    StatusBadge("Max ${submission.maxMarks} Marks", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(submission.questionText, style = MaterialTheme.typography.titleMedium)
                                if (submission.chapterTitle.isNotBlank()) {
                                    Text("Chapter: ${submission.chapterTitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Uploaded Answer Pages
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Submitted Answer Pages (${submission.pages.size})", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(submission.pages, key = { "${it.pageOrder}_${it.fileName}" }) { page ->
                                    val uriStr = page.downloadUrl.ifBlank { page.localUriString }
                                    Card(
                                        shape = MaterialTheme.shapes.small,
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp).width(165.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Page ${page.pageOrder + 1}", style = MaterialTheme.typography.labelMedium)
                                            if (page.mimeType == "application/pdf") {
                                                Icon(Icons.Filled.PictureAsPdf, contentDescription = page.fileName, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
                                                Text(page.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                                if (uriStr.isNotBlank()) {
                                                    OutlinedButton(onClick = {
                                                        runCatching {
                                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                                        }
                                                    }) { Text("Open PDF") }
                                                }
                                            } else {
                                                AsyncImage(
                                                    model = uriStr.ifBlank { null },
                                                    contentDescription = "Page ${page.pageOrder + 1}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(MaterialTheme.shapes.small)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Official Faculty Evaluation Card
                    item {
                        val human = submission.humanEvaluation
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("written_result_official_card"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(
                                        imageVector = if (human != null) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("Official Faculty Evaluation", style = MaterialTheme.typography.titleMedium)
                                }

                                if (human == null) {
                                    Text(
                                        text = when (submission.status) {
                                            HandwrittenSubmissionStatus.UNDER_EVALUATION -> "Your college faculty evaluator is currently reviewing your uploaded pages."
                                            HandwrittenSubmissionStatus.SUBMITTED -> "Submitted and queued for faculty evaluation."
                                            else -> "Not officially graded yet."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Marks Awarded", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                            Text("${human.awardedMarks} / ${human.maxMarks}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                        }
                                    }

                                    BulletSection("Important Points Covered", human.coveredPoints)
                                    BulletSection("Missing Points", human.missingPoints)
                                    BulletSection("Incorrect Statements", human.incorrectStatements)

                                    if (human.evaluatorComments.isNotBlank()) {
                                        TextSection("Evaluator Comments", human.evaluatorComments)
                                    }
                                    if (human.modelAnswer.isNotBlank()) {
                                        TextSection("Model Answer Reference", human.modelAnswer)
                                    }
                                    if (human.improvementSuggestions.isNotBlank()) {
                                        TextSection("Improvement Suggestions", human.improvementSuggestions)
                                    }
                                    Text(
                                        text = "Evaluated by ${human.evaluatorName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Separate Advisory AI Feedback Card
                    submission.aiEvaluation?.let { ai ->
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth().testTag("written_result_ai_card"),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                        Text("Optional AI Pre-Check (Suggestion Only)", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(ai.disclaimer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                    Text("Indicative AI Practice Estimate: ${ai.suggestedIndicativeScore}%", style = MaterialTheme.typography.bodyMedium)
                                    if (ai.extractedText.isNotBlank()) {
                                        TextSection("AI Transcribed Handwriting", ai.extractedText)
                                    }
                                    BulletSection("Detected Medical Concepts", ai.detectedConcepts)
                                    BulletSection("AI Covered Points", ai.coveredPoints)
                                    BulletSection("AI Suggested Missing Points", ai.missingPoints)
                                    BulletSection("AI Potential Factual Errors", ai.factualErrors)
                                    BulletSection("AI Presentation Suggestions", ai.suggestions)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulletSection(title: String, items: List<String>) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        items.forEach { item ->
            Text("• $item", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TextSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodySmall)
    }
}
