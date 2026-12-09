package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.AssessmentQuestion
import com.example.domain.model.AssessmentSubmission
import com.example.domain.model.QuestionAiEvaluation
import com.example.domain.model.SubmissionWorkflowStatus

@Composable
fun SubmissionReceiptCard(
    submission: AssessmentSubmission,
    modifier: Modifier = Modifier
) {
    MedAsSurfaceCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ReceiptLong,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Official Submission Receipt",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Receipt ID: ${submission.receiptCode.ifBlank { submission.id }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.extraSmall
            ) {
                Text(
                    text = submission.status.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = "${submission.assessmentTitle} • ${submission.subjectName}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = "Submitted: ${submission.submittedAtEpochMs?.let { AcademicDateUtils.formatDateTime(it) } ?: "In Progress"} • Attempt #${submission.attemptNumber}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Submission is permanently locked against unauthorized post-submission editing.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun StudentEvaluationResultSection(
    submission: AssessmentSubmission,
    questions: List<AssessmentQuestion>,
    passingMarks: Int,
    onOpenFullPostTestReview: ((String) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubmissionReceiptCard(submission = submission)

        if (!submission.isPublishedToStudent) {
            MedAsSurfaceCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.HourglassTop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (submission.status) {
                                SubmissionWorkflowStatus.AI_EVALUATED_PROVISIONAL ->
                                    "Provisional AI Evaluation Completed — Awaiting Administrator Approval"
                                SubmissionWorkflowStatus.EVALUATED_APPROVED ->
                                    "Evaluation Approved — Awaiting Official Publication"
                                else ->
                                    "Under Evaluation"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Your answers have been recorded securely. Official marks, rubric breakdown, and model answers will appear in your performance history once reviewed and published by the Administrator.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return
        }

        // Published Official Result Summary
        val finalMarks = submission.finalApprovedMarks ?: submission.adminReview?.totalFinalMarks ?: 0.0
        val maxMarks = submission.maxMarks.toDouble().coerceAtLeast(1.0)
        val pct = ((finalMarks / maxMarks) * 100.0).toInt().coerceIn(0, 100)
        val passed = finalMarks >= passingMarks.toDouble()

        MedAsSurfaceCard(
            containerColor = if (passed) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
            borderColor = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Official Published Result",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Approved by ${submission.adminReview?.reviewerName?.ifBlank { "Administrator" } ?: "Administrator"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatMarks(finalMarks)} / ${submission.maxMarks}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "$pct% • ${if (passed) "PASS" else "NEEDS IMPROVEMENT"}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (passed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                }
            }
            submission.adminReview?.overallAdminRemarks?.takeIf { it.isNotBlank() }?.let { remarks ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Administrator Remarks:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = remarks, style = MaterialTheme.typography.bodySmall)
            }
            submission.aiEvaluation?.overallSummary?.takeIf { it.isNotBlank() }?.let { summary ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Academic Evaluation Summary:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(text = summary, style = MaterialTheme.typography.bodySmall)
            }
            if (onOpenFullPostTestReview != null) {
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { onOpenFullPostTestReview(submission.id) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Answer Paper, Mistake Notebook & Retry")
                }
            }
        }

        // Per-question detailed feedback
        val aiById = submission.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
        val overrideById = submission.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()
        val answerById = submission.answers.associateBy { it.questionId }

        questions.forEachIndexed { idx, question ->
            val qAi = aiById[question.id]
            val qOverride = overrideById[question.id]
            val qAns = answerById[question.id]
            val approvedMarks = qOverride?.finalApprovedMarks ?: qAi?.aiMarksAwarded ?: 0.0

            PublishedQuestionFeedbackCard(
                index = idx + 1,
                question = question,
                originalSubmittedAnswer = qAns?.typedAnswer.orEmpty(),
                approvedMarks = approvedMarks,
                adminRemarks = qOverride?.adminRemarks.orEmpty(),
                aiEval = qAi
            )
        }
    }
}

@Composable
private fun PublishedQuestionFeedbackCard(
    index: Int,
    question: AssessmentQuestion,
    originalSubmittedAnswer: String,
    approvedMarks: Double,
    adminRemarks: String,
    aiEval: QuestionAiEvaluation?
) {
    MedAsSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Question $index • ${question.resolvedType.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = question.questionText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = "${formatMarks(approvedMarks)} / ${question.maxMarks}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (originalSubmittedAnswer.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Your Original Submitted Answer",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(text = originalSubmittedAnswer, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (adminRemarks.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = "Administrator Note",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(text = adminRemarks, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (aiEval != null) {
            if (aiEval.rubricBreakdown.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Marking Rubric Breakdown", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                aiEval.rubricBreakdown.forEach { r ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.criterionTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            if (r.justification.isNotBlank()) {
                                Text(r.justification, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            text = "${formatMarks(r.awardedMarks)}/${formatMarks(r.maxMarks)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (aiEval.correctPoints.isNotEmpty()) {
                BulletFeedbackBlock(title = "Correct Points Covered", items = aiEval.correctPoints, isWarning = false)
            }
            if (aiEval.equivalentWordingAccepted.isNotEmpty()) {
                BulletFeedbackBlock(title = "Equivalent Medical Wording Credited", items = aiEval.equivalentWordingAccepted, isWarning = false)
            }
            if (aiEval.missingPoints.isNotEmpty()) {
                BulletFeedbackBlock(title = "Missing Essential MBBS Points", items = aiEval.missingPoints, isWarning = true)
            }
            if (aiEval.incorrectStatements.isNotEmpty()) {
                BulletFeedbackBlock(title = "Factually Incorrect Statements", items = aiEval.incorrectStatements, isWarning = true)
            }
            if (aiEval.contradictions.isNotEmpty()) {
                BulletFeedbackBlock(title = "Contradictions Flagged", items = aiEval.contradictions, isWarning = true)
            }
            if (aiEval.detailedExplanation.isNotBlank()) {
                Text("Detailed Explanation: ${aiEval.detailedExplanation}", style = MaterialTheme.typography.bodySmall)
            }
            if (aiEval.deductionExplanation.isNotBlank()) {
                Text("Deduction Explanation: ${aiEval.deductionExplanation}", style = MaterialTheme.typography.bodySmall)
            }
            if (aiEval.medicalTerminologyNote.isNotBlank()) {
                Text("Medical Terminology: ${aiEval.medicalTerminologyNote}", style = MaterialTheme.typography.bodySmall)
            }
            if (aiEval.improvementSuggestions.isNotEmpty()) {
                BulletFeedbackBlock(title = "Improvement Suggestions", items = aiEval.improvementSuggestions, isWarning = false)
            }
            if (aiEval.unreadableFlags.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Handwriting Notice: ${aiEval.unreadableFlags.joinToString("; ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            val modelAns = aiEval.modelAnswer.ifBlank { question.modelAnswer }
            if (modelAns.isNotBlank()) {
                FullMarksModelAnswerCard(
                    modelAnswer = modelAns,
                    maxMarks = question.maxMarks,
                    textbookReference = aiEval.textbookReference.ifBlank { question.textbookReference },
                    showAdminRegenerateHint = false
                )
            }
        }
    }
}

@Composable
fun FullMarksModelAnswerCard(
    modelAnswer: String,
    maxMarks: Int = 0,
    textbookReference: String = "",
    showAdminRegenerateHint: Boolean = false,
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier
) {
    val cleanAnswer = modelAnswer.trim()
    if (cleanAnswer.isBlank()) return

    var expanded by rememberSaveable(cleanAnswer.hashCode()) { mutableStateOf(initiallyExpanded) }
    val lower = cleanAnswer.lowercase()
    val isLegacyPlaceholder = lower.startsWith("model answer framework") ||
        lower.contains("definition & classification using exact textbook terminology")

    val headerTitle = if (maxMarks > 0) {
        "Full-Marks Model Answer ($maxMarks Marks)"
    } else {
        "Full-Marks Model Answer"
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Exam-ready answer to score full marks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse model answer" else "Expand model answer",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val lines = cleanAnswer.lines()
                    lines.forEachIndexed { idx, rawLine ->
                        val line = rawLine.trim()
                        if (line.isBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                        } else {
                            val isHeading = isModelAnswerHeadingLine(line)
                            val isBullet = line.startsWith("- ") || line.startsWith("• ") || line.startsWith("* ")
                            when {
                                isHeading -> {
                                    if (idx > 0) Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = formatModelAnswerRichText(
                                            line.removePrefix("### ").removePrefix("## ").removePrefix("# ").trim()
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                isBullet -> {
                                    val body = line.drop(2).trim()
                                    Row(
                                        modifier = Modifier.padding(start = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = formatModelAnswerRichText(body),
                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                else -> {
                                    Text(
                                        text = formatModelAnswerRichText(line),
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    if (isLegacyPlaceholder && showAdminRegenerateHint) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Legacy outline detected from an earlier evaluation. Tap 'Run AI Eval' above to generate the complete full-marks MBBS university answer.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    if (textbookReference.isNotBlank()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Text(
                            text = "Standard Reference: $textbookReference",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

private val NUMBERED_HEADING_REGEX = Regex("""^(?:\d+[\.\)]\s+|[A-F]\)\s+|Part\s+[A-F]\b|#{1,3}\s+).*""")
private val BOLD_MARKER_REGEX = Regex("""\*\*(.+?)\*\*""")

private fun isModelAnswerHeadingLine(line: String): Boolean {
    if (line.startsWith("#")) return true
    if (NUMBERED_HEADING_REGEX.matches(line) && line.length <= 110) return true
    if (line.startsWith("**") && line.endsWith("**") && line.length <= 100) return true
    return false
}

private fun formatModelAnswerRichText(raw: String): AnnotatedString {
    val text = raw.trim()
    return buildAnnotatedString {
        var cursor = 0
        val boldMatches = BOLD_MARKER_REGEX.findAll(text).toList()
        if (boldMatches.isNotEmpty()) {
            for (match in boldMatches) {
                if (match.range.first > cursor) {
                    append(text.substring(cursor, match.range.first))
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(match.groupValues[1])
                }
                cursor = match.range.last + 1
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        } else {
            val colonIdx = text.indexOf(':')
            if (colonIdx in 2..46 && !text.startsWith("http")) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(text.substring(0, colonIdx + 1))
                }
                append(text.substring(colonIdx + 1))
            } else {
                append(text)
            }
        }
    }
}

@Composable
private fun BulletFeedbackBlock(
    title: String,
    items: List<String>,
    isWarning: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
        )
        items.forEach { item ->
            Text(
                text = "• $item",
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp)
            )
        }
    }
}

fun formatMarks(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)
}
