package com.example.ui.academicadmin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.AdminQuestionMarkOverride
import com.example.domain.model.AssessmentQuestion
import com.example.ui.components.AnswerPaperSheetViewer
import com.example.ui.components.AnswerPaperViewMode
import com.example.ui.components.FullMarksModelAnswerCard
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.formatMarks
import kotlin.math.abs

@Composable
fun AdminEvaluationReviewScreen(
    submissionId: String,
    viewModel: AcademicAdminViewModel,
    onNavigateBack: () -> Unit
) {
    val adminState by viewModel.uiState.collectAsState()
    val submission by remember(submissionId) { viewModel.observeSubmissionById(submissionId) }.collectAsState(initial = null)
    val evaluationVersions by remember(submissionId, adminState.adminAccess.isAdmin) {
        viewModel.observeEvaluationVersions(submissionId)
    }.collectAsState(initial = emptyList())
    val submissionAuditLogs = remember(adminState.auditLogs, submissionId) {
        adminState.auditLogs.filter { it.entityId == submissionId }
    }
    val snackbarHostState = remember { SnackbarHostState() }

    var questions by remember(submissionId) { mutableStateOf<List<AssessmentQuestion>>(emptyList()) }
    var showRejectDialog by remember { mutableStateOf(false) }
    var showWithdrawDialog by remember { mutableStateOf(false) }
    var rejectReasonInput by remember { mutableStateOf("") }
    var withdrawReasonInput by remember { mutableStateOf("") }

    val editedMarks = remember(submissionId) { mutableStateMapOf<String, String>() }
    val editedRemarks = remember(submissionId) { mutableStateMapOf<String, String>() }
    var overallAdminRemarks by remember(submissionId) { mutableStateOf("") }
    var modificationReason by remember(submissionId) { mutableStateOf("") }

    LaunchedEffect(submission?.id, submission?.aiEvaluation?.evaluatedAtEpochMs, submission?.adminReview?.reviewedAtEpochMs) {
        val sub = submission ?: return@LaunchedEffect
        val loadedQs = viewModel.loadQuestionsForSubmission(sub)
        questions = loadedQs
        val aiMap = sub.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
        val ovMap = sub.adminReview?.questionOverrides?.associateBy { it.questionId }.orEmpty()
        loadedQs.forEach { q ->
            if (!editedMarks.containsKey(q.id)) {
                val initial = ovMap[q.id]?.finalApprovedMarks ?: aiMap[q.id]?.aiMarksAwarded ?: 0.0
                editedMarks[q.id] = formatMarks(initial)
            }
            if (!editedRemarks.containsKey(q.id)) {
                editedRemarks[q.id] = ovMap[q.id]?.adminRemarks.orEmpty()
            }
        }
        if (overallAdminRemarks.isBlank() && !sub.adminReview?.overallAdminRemarks.isNullOrBlank()) {
            overallAdminRemarks = sub.adminReview!!.overallAdminRemarks
        }
    }

    LaunchedEffect(adminState.statusMessage, adminState.errorMessage) {
        val msg = adminState.errorMessage ?: adminState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Evaluation Review & Publication",
                subtitle = submission?.assessmentTitle ?: "Loading submission...",
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        if (!adminState.adminAccess.isAdmin) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MedAsSurfaceCard {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text("Administrator Access Required", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Button(onClick = onNavigateBack) { Text("Back") }
                }
            }
            return@Scaffold
        }

        val sub = submission
        if (sub == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val aiById = sub.aiEvaluation?.questionEvaluations?.associateBy { it.questionId }.orEmpty()
        val answerById = sub.answers.associateBy { it.questionId }

        val computedFinalTotal = questions.sumOf { q ->
            val v = editedMarks[q.id]?.toDoubleOrNull() ?: 0.0
            v.coerceIn(0.0, q.maxMarks.toDouble())
        }
        val anyOverrideFromAi = questions.any { q ->
            val aiVal = aiById[q.id]?.aiMarksAwarded ?: 0.0
            val edVal = editedMarks[q.id]?.toDoubleOrNull() ?: 0.0
            abs(edVal - aiVal) > 0.001
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (adminState.isBusy) {
                item {
                    MedAsSurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(adminState.busyLabel.ifBlank { "Working..." })
                        }
                    }
                }
            }

            // Submission Header & Provisional vs Final Marks Banner
            item {
                MedAsSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = "${sub.assessmentKind.label} • ${sub.subjectName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(sub.assessmentTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Student: ${sub.studentName} (${sub.studentUid}) • Receipt: ${sub.receiptCode.ifBlank { "In Progress" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Submitted: ${sub.submittedAtEpochMs?.let { AcademicDateUtils.formatDateTime(it) } ?: "Draft"} • Status: ${sub.status.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("AI PROVISIONAL MARKS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = sub.aiProvisionalMarks?.let { "${formatMarks(it)} / ${sub.maxMarks}" } ?: "Pending AI",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("FINAL APPROVED MARKS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            Text(
                                text = "${formatMarks(computedFinalTotal)} / ${sub.maxMarks}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    if (sub.aiEvaluation?.pendingOnlineAi == true) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                                Text(
                                    text = sub.aiEvaluation.overallSummary.ifBlank {
                                        "Online AI evaluation did not complete. Tap 'Run AI Eval' to retry or enter marks manually."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    if (sub.aiEvaluation?.unreadableImageWarning == true) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                                Text(
                                    "AI flagged unreadable or unclear handwritten regions. Inspect sheets carefully or request clearer upload.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.rerunAiEvaluation(sub.id) },
                            enabled = !adminState.isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (sub.aiEvaluation == null || sub.aiEvaluation.pendingOnlineAi) "Run AI Eval" else "Re-run AI")
                        }
                        if (sub.aiEvaluation != null) {
                            OutlinedButton(
                                onClick = { showRejectDialog = true },
                                enabled = !adminState.isBusy,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reject AI")
                            }
                        }
                    }
                }
            }

            // Original Uploaded Answer Sheets & PDFs Inspector (Read-only preservation)
            item {
                AnswerPaperSheetViewer(
                    submission = sub,
                    questions = questions,
                    hideProvisionalMarks = false,
                    showModeToggle = true,
                    initialMode = AnswerPaperViewMode.ORIGINAL
                )
            }

            // Question-by-Question Review & Editable Final Marks
            itemsIndexed(questions, key = { _, q -> q.id }) { idx, q ->
                val studentAns = answerById[q.id]
                val qAi = aiById[q.id]
                val markStr = editedMarks[q.id] ?: "0"
                val remarkStr = editedRemarks[q.id] ?: ""

                MedAsSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Question ${idx + 1} • ${q.resolvedType.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Max: ${q.maxMarks} Marks", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(q.questionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Student's Original Typed Answer
                    Text("Student Typed Answer:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = studentAns?.typedAnswer?.takeIf { it.isNotBlank() } ?: "[No typed answer submitted]",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    // Question-specific uploaded sheets
                    if (!studentAns?.attachedPages.isNullOrEmpty()) {
                        Text("Question Attached Sheets:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        studentAns!!.attachedPages.sortedBy { it.pageOrder }.forEach { p ->
                            Text("  • Page ${p.pageOrder}: ${p.fileName}", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    // AI Extracted Handwritten Text & Unreadable Warnings
                    if (qAi != null && qAi.extractedHandwrittenText.isNotBlank()) {
                        Text("Extracted Handwritten Text (AI OCR):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(qAi.extractedHandwrittenText, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }
                    if (qAi != null && (qAi.unreadableFlags.isNotEmpty() || qAi.needsClearerImage)) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Unreadable Flags: ${qAi.unreadableFlags.joinToString("; ").ifBlank { "Clearer scan recommended" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    // AI Provisional Rubric Evaluation
                    if (qAi != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("AI Provisional Assessment", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "AI: ${formatMarks(qAi.aiMarksAwarded)} / ${q.maxMarks}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        qAi.rubricBreakdown.forEach { rc ->
                            Text(
                                text = "• ${rc.criterionTitle}: ${formatMarks(rc.awardedMarks)}/${formatMarks(rc.maxMarks)} — ${rc.justification}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (qAi.correctPoints.isNotEmpty()) {
                            Text("Correct Points: ${qAi.correctPoints.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (qAi.equivalentWordingAccepted.isNotEmpty()) {
                            Text("Equivalent Wording Credited: ${qAi.equivalentWordingAccepted.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (qAi.missingPoints.isNotEmpty()) {
                            Text("Missing Points: ${qAi.missingPoints.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (qAi.incorrectStatements.isNotEmpty()) {
                            Text("Factual Errors: ${qAi.incorrectStatements.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (qAi.contradictions.isNotEmpty()) {
                            Text("Contradictions: ${qAi.contradictions.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (qAi.irrelevantContent.isNotEmpty()) {
                            Text("Irrelevant Content: ${qAi.irrelevantContent.joinToString("; ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (qAi.detailedExplanation.isNotBlank()) {
                            Text("Detailed Explanation: ${qAi.detailedExplanation}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (qAi.deductionExplanation.isNotBlank()) {
                            Text("Deduction Basis: ${qAi.deductionExplanation}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (qAi.uncertainJudgments.isNotEmpty()) {
                            Text("AI Uncertainty Note: ${qAi.uncertainJudgments.joinToString("; ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        val modelAns = qAi.modelAnswer.ifBlank { q.modelAnswer }
                        if (modelAns.isNotBlank()) {
                            FullMarksModelAnswerCard(
                                modelAnswer = modelAns,
                                maxMarks = q.maxMarks,
                                textbookReference = qAi.textbookReference.ifBlank { q.textbookReference },
                                showAdminRegenerateHint = true
                            )
                        }
                    } else if (q.modelAnswer.isNotBlank()) {
                        FullMarksModelAnswerCard(
                            modelAnswer = q.modelAnswer,
                            maxMarks = q.maxMarks,
                            textbookReference = q.textbookReference,
                            showAdminRegenerateHint = true
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Administrator Final Mark Override Controls
                    Text("Administrator Final Mark Decision", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = markStr,
                            onValueChange = { editedMarks[q.id] = it },
                            label = { Text("Final Marks (0..${q.maxMarks})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.45f)
                        )
                        OutlinedTextField(
                            value = remarkStr,
                            onValueChange = { editedRemarks[q.id] = it },
                            label = { Text("Question Admin Remarks") },
                            modifier = Modifier.weight(0.55f)
                        )
                    }
                }
            }

            // Final Approval, Audit Reason & Publish Actions
            item {
                MedAsSurfaceCard {
                    Text("Final Approval & Publication Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = overallAdminRemarks,
                        onValueChange = { overallAdminRemarks = it },
                        label = { Text("Overall Administrator Remarks (Visible to Student upon Publication)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = modificationReason,
                        onValueChange = { modificationReason = it },
                        label = {
                            Text(
                                if (anyOverrideFromAi || sub.isPublishedToStudent) {
                                    "Audit Reason for Mark Override / Revision (Required)"
                                } else {
                                    "Audit Note (Optional when accepting AI provisional marks)"
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )

                    val canSubmitReview = !adminState.isBusy &&
                        (!(anyOverrideFromAi || sub.isPublishedToStudent) || modificationReason.trim().isNotBlank())

                    val buildOverrides = {
                        questions.map { q ->
                            val aiVal = aiById[q.id]?.aiMarksAwarded ?: 0.0
                            val finalVal = (editedMarks[q.id]?.toDoubleOrNull() ?: 0.0).coerceIn(0.0, q.maxMarks.toDouble())
                            AdminQuestionMarkOverride(
                                questionId = q.id,
                                aiProvisionalMarks = aiVal,
                                finalApprovedMarks = finalVal,
                                adminRemarks = editedRemarks[q.id].orEmpty().trim(),
                                overrideReason = if (abs(finalVal - aiVal) > 0.001) modificationReason.trim() else ""
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.saveAdminReview(
                                    submissionId = sub.id,
                                    overrides = buildOverrides(),
                                    overallRemarks = overallAdminRemarks,
                                    publishToStudent = false,
                                    modificationReason = modificationReason
                                )
                            },
                            enabled = canSubmitReview,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Approved")
                        }
                        Button(
                            onClick = {
                                viewModel.saveAdminReview(
                                    submissionId = sub.id,
                                    overrides = buildOverrides(),
                                    overallRemarks = overallAdminRemarks,
                                    publishToStudent = true,
                                    modificationReason = modificationReason
                                )
                            },
                            enabled = canSubmitReview,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Publish, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve & Publish")
                        }
                    }
                    if (sub.isPublishedToStudent) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Currently Published to Student & Linked Parents (${formatMarks(sub.finalApprovedMarks ?: 0.0)} / ${sub.maxMarks} • v${sub.evaluationVersion}). Any revision requires an audit reason.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        OutlinedButton(
                            onClick = { showWithdrawDialog = true },
                            enabled = !adminState.isBusy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Withdraw Publication (Mandatory Audit Reason)")
                        }
                    }
                }
            }

            // Immutable Evaluation Version History & Audit Logs
            item {
                MedAsSurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Evaluation Version History (${evaluationVersions.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (evaluationVersions.isEmpty()) {
                        Text(
                            text = "Version snapshots are permanently recorded on every AI evaluation, Admin override, rejection, approval, publication, or withdrawal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        evaluationVersions.forEach { ver ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "v${ver.versionNumber} • ${ver.action.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = AcademicDateUtils.formatDateTime(ver.timestampEpochMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Actor: ${ver.actorName} (${ver.actorRole}) • AI: ${ver.aiProvisionalMarks?.let { formatMarks(it) } ?: "—"} • Final: ${ver.finalApprovedMarks?.let { formatMarks(it) } ?: "—"} / ${formatMarks(ver.maxMarks)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (ver.reason.isNotBlank()) {
                                    Text(
                                        text = "Audit Reason: ${ver.reason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (submissionAuditLogs.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Submission Audit Trail (${submissionAuditLogs.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        submissionAuditLogs.take(10).forEach { log ->
                            Text(
                                text = "• ${AcademicDateUtils.formatDateTime(log.timestampEpochMs)} — ${log.action} (${log.actorRole}): ${log.reason.ifBlank { log.newValue }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (showRejectDialog && submission != null) {
        AlertDialog(
            onDismissRequest = { showRejectDialog = false },
            title = { Text("Reject Provisional AI Evaluation", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Rejecting this AI evaluation hides any unpublished draft and records an immutable version entry. The student's original submitted answer sheets remain permanently preserved.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = rejectReasonInput,
                        onValueChange = { rejectReasonInput = it },
                        label = { Text("Mandatory Rejection Reason") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.rejectAiEvaluation(submission!!.id, rejectReasonInput)
                        rejectReasonInput = ""
                        showRejectDialog = false
                    },
                    enabled = rejectReasonInput.trim().length >= 5,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reject AI Evaluation")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRejectDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showWithdrawDialog && submission != null) {
        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text("Withdraw Published Result", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Withdrawing publication temporarily removes this result from student and parent portals while preserving the original submission and full audit history.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = withdrawReasonInput,
                        onValueChange = { withdrawReasonInput = it },
                        label = { Text("Mandatory Withdrawal Reason") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.withdrawPublishedResult(submission!!.id, withdrawReasonInput)
                        withdrawReasonInput = ""
                        showWithdrawDialog = false
                    },
                    enabled = withdrawReasonInput.trim().length >= 5,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Withdraw Publication")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWithdrawDialog = false }) { Text("Cancel") }
            }
        )
    }
}
