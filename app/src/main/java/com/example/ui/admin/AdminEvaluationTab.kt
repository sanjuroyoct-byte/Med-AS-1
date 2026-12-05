package com.example.ui.admin

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.model.HandwrittenAnswerSubmissionItem
import com.example.domain.model.HandwrittenSubmissionStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.adminEvaluationContent(
    state: AdminDashboardUiState,
    selectedSubmissionId: String?,
    onSelectSubmission: (String?) -> Unit,
    statusFilter: HandwrittenSubmissionStatus?,
    onSelectStatusFilter: (HandwrittenSubmissionStatus?) -> Unit,
    viewModel: MedSignAdminViewModel
) {
    if (state.selectedCollege == null) {
        item {
            EmptyStateView(
                title = "No College Selected",
                message = "Select or create a college to review student handwritten answer submissions.",
                showIllustration = false
            )
        }
        return
    }

    item {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = statusFilter == null,
                onClick = { onSelectStatusFilter(null) },
                label = { Text("All (${state.submissions.size})") }
            )
            HandwrittenSubmissionStatus.entries
                .filter { it != HandwrittenSubmissionStatus.DRAFT }
                .forEach { st ->
                    val count = state.submissions.count { it.status == st }
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { onSelectStatusFilter(st) },
                        label = { Text("${st.label} ($count)") }
                    )
                }
        }
    }

    val filtered = state.submissions
        .filter { it.status != HandwrittenSubmissionStatus.DRAFT }
        .filter { statusFilter == null || it.status == statusFilter }

    val selected = filtered.firstOrNull { it.id == selectedSubmissionId }

    if (selected != null) {
        item(key = "eval_detail_${selected.id}") {
            FacultyEvaluationDetailCard(
                submission = selected,
                isBusy = state.isBusy,
                onClose = { onSelectSubmission(null) },
                viewModel = viewModel
            )
        }
    }

    if (filtered.isEmpty()) {
        item {
            EmptyStateView(
                title = "No Submitted Handwritten Answers",
                message = "Student answer sheets submitted via 'My Written Answers' will appear here for page-by-page grading and feedback.",
                showIllustration = false
            )
        }
    } else {
        items(filtered, key = { it.id }) { sub ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (sub.id == selectedSubmissionId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${sub.studentName} • ${sub.subjectName} (${sub.maxMarks}M)",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        StatusBadge(
                            text = sub.status.label,
                            containerColor = when (sub.status) {
                                HandwrittenSubmissionStatus.EVALUATED -> MaterialTheme.colorScheme.primaryContainer
                                HandwrittenSubmissionStatus.REVISION_REQUIRED -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = when (sub.status) {
                                HandwrittenSubmissionStatus.EVALUATED -> MaterialTheme.colorScheme.onPrimaryContainer
                                HandwrittenSubmissionStatus.REVISION_REQUIRED -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                    Text(sub.questionText, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                    Text(
                        text = "${sub.pages.size} page(s) uploaded" +
                            (sub.humanEvaluation?.let { " • Official Marks: ${it.awardedMarks}/${it.maxMarks}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onSelectSubmission(sub.id) },
                        modifier = Modifier.testTag("admin_open_submission_${sub.id}")
                    ) {
                        Icon(Icons.Filled.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (sub.status == HandwrittenSubmissionStatus.EVALUATED) "View Evaluated Record" else "Review & Grade Answer")
                    }
                }
            }
        }
    }
}

@Composable
private fun FacultyEvaluationDetailCard(
    submission: HandwrittenAnswerSubmissionItem,
    isBusy: Boolean,
    onClose: () -> Unit,
    viewModel: MedSignAdminViewModel
) {
    val context = LocalContext.current
    val existing = submission.humanEvaluation
    var marksInput by remember(submission.id) { mutableStateOf(existing?.awardedMarks?.toString() ?: "") }
    var coveredInput by remember(submission.id) { mutableStateOf(existing?.coveredPoints?.joinToString("\n") ?: "") }
    var missingInput by remember(submission.id) { mutableStateOf(existing?.missingPoints?.joinToString("\n") ?: "") }
    var incorrectInput by remember(submission.id) { mutableStateOf(existing?.incorrectStatements?.joinToString("\n") ?: "") }
    var commentsInput by remember(submission.id) { mutableStateOf(existing?.evaluatorComments ?: "") }
    var modelAnswerInput by remember(submission.id) { mutableStateOf(existing?.modelAnswer ?: "") }
    var improvementInput by remember(submission.id) { mutableStateOf(existing?.improvementSuggestions ?: "") }

    val isLockedEvaluated = submission.status == HandwrittenSubmissionStatus.EVALUATED

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${submission.studentName} (${submission.studentEmail.ifBlank { submission.studentUid }})", style = MaterialTheme.typography.titleMedium)
                    Text("${submission.subjectName} • ${submission.questionType} • Max ${submission.maxMarks} Marks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                OutlinedButton(onClick = onClose) { Text("Close") }
            }

            Text(submission.questionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (submission.studentNotes.isNotBlank()) {
                Text("Student note: ${submission.studentNotes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Text("Uploaded Answer Pages (${submission.pages.size})", style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(submission.pages, key = { "${it.pageOrder}_${it.fileName}" }) { page ->
                    val uriStr = page.downloadUrl.ifBlank { page.localUriString }
                    Card(
                        shape = MaterialTheme.shapes.small,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp).width(160.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                    contentDescription = "Submitted handwritten page ${page.pageOrder + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxWidth().height(170.dp).clip(MaterialTheme.shapes.small)
                                )
                                Text(page.fileName, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Advisory AI suggestion separated clearly from human marks
            submission.aiEvaluation?.let { ai ->
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("AI Pre-Check (Suggestion Only — Not Official Marks)", style = MaterialTheme.typography.labelLarge)
                        }
                        Text("Indicative AI Score: ${ai.suggestedIndicativeScore}% • Concepts: ${ai.detectedConcepts.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        if (ai.missingPoints.isNotEmpty()) {
                            Text("AI flagged missing: ${ai.missingPoints.joinToString("; ")}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (!isLockedEvaluated && submission.status != HandwrittenSubmissionStatus.UNDER_EVALUATION) {
                OutlinedButton(
                    onClick = { viewModel.markSubmissionUnderEvaluation(submission) },
                    enabled = !isBusy
                ) {
                    Text("Mark Status: Under Evaluation")
                }
            }

            OutlinedTextField(
                value = marksInput,
                onValueChange = { if (!isLockedEvaluated) marksInput = it.filter(Char::isDigit) },
                enabled = !isLockedEvaluated,
                label = { Text("Official Marks Awarded (out of ${submission.maxMarks})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("admin_eval_marks_input")
            )
            OutlinedTextField(
                value = coveredInput,
                onValueChange = { if (!isLockedEvaluated) coveredInput = it },
                enabled = !isLockedEvaluated,
                label = { Text("Important Points Covered (one per line)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = missingInput,
                onValueChange = { if (!isLockedEvaluated) missingInput = it },
                enabled = !isLockedEvaluated,
                label = { Text("Missing High-Yield Points (one per line)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = incorrectInput,
                onValueChange = { if (!isLockedEvaluated) incorrectInput = it },
                enabled = !isLockedEvaluated,
                label = { Text("Incorrect Statements / Concepts (one per line)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = commentsInput,
                onValueChange = { if (!isLockedEvaluated) commentsInput = it },
                enabled = !isLockedEvaluated,
                label = { Text("Evaluator Comments") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = modelAnswerInput,
                onValueChange = { if (!isLockedEvaluated) modelAnswerInput = it },
                enabled = !isLockedEvaluated,
                label = { Text("Model Answer / Marking Scheme Reference") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = improvementInput,
                onValueChange = { if (!isLockedEvaluated) improvementInput = it },
                enabled = !isLockedEvaluated,
                label = { Text("Improvement Suggestions (Diagrams, Headings, Keywords)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (isLockedEvaluated) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            text = "Evaluated & finalized (${existing?.awardedMarks ?: 0}/${submission.maxMarks}) by ${existing?.evaluatorName ?: "Faculty"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                val parsedMarks = (marksInput.toIntOrNull() ?: 0).coerceIn(0, submission.maxMarks)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            viewModel.submitFacultyEvaluation(
                                submission = submission,
                                awardedMarks = parsedMarks,
                                coveredPointsRaw = coveredInput,
                                missingPointsRaw = missingInput,
                                incorrectRaw = incorrectInput,
                                comments = commentsInput,
                                modelAnswer = modelAnswerInput,
                                improvementSuggestions = improvementInput,
                                returnForRevision = true
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("admin_return_revision_button")
                    ) {
                        Text("Return for Revision")
                    }
                    Button(
                        onClick = {
                            viewModel.submitFacultyEvaluation(
                                submission = submission,
                                awardedMarks = parsedMarks,
                                coveredPointsRaw = coveredInput,
                                missingPointsRaw = missingInput,
                                incorrectRaw = incorrectInput,
                                comments = commentsInput,
                                modelAnswer = modelAnswerInput,
                                improvementSuggestions = improvementInput,
                                returnForRevision = false
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f).testTag("admin_finalize_eval_button")
                    ) {
                        Text("Mark Evaluated")
                    }
                }
            }
        }
    }
}
