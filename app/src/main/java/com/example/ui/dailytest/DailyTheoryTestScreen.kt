package com.example.ui.dailytest

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.academic.AcademicDateUtils
import com.example.domain.model.SubmissionWorkflowStatus
import com.example.domain.model.TheoryQuestionType
import com.example.ui.components.MedAsSurfaceCard
import com.example.ui.components.MedAsTopAppBar
import com.example.ui.components.StudentEvaluationResultSection
import com.example.ui.components.formatMarks
import kotlinx.coroutines.delay

@Composable
fun DailyTheoryTestScreen(
    viewModel: DailyTheoryTestViewModel,
    onNavigateBack: () -> Unit,
    onOpenDailySchedule: () -> Unit,
    onOpenAdminReview: (String) -> Unit,
    onOpenPostTestReview: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showSubmitConfirm by remember { mutableStateOf(false) }
    var showAdminConfigDialog by remember { mutableStateOf(false) }
    var activeUploadQuestionId by remember { mutableStateOf<String?>(null) }

    val draftAnswers = remember(state.currentSubmission?.id) {
        mutableStateMapOf<String, String>().apply {
            state.currentSubmission?.answers?.forEach { put(it.questionId, it.typedAnswer) }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val (name, mime) = resolveFileMeta(context, uri)
            viewModel.attachAnswerSheet(activeUploadQuestionId, uri, name, mime)
        }
    }

    LaunchedEffect(state.statusMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    // Live countdown timer when IN_PROGRESS
    val activeSub = state.currentSubmission
    val test = state.dailyTest
    var remainingSeconds by remember(activeSub?.id, test?.durationMinutes) {
        val durationSec = (test?.durationMinutes ?: 45) * 60L
        val elapsedSec = if (activeSub != null) ((System.currentTimeMillis() - activeSub.startedAtEpochMs) / 1000L).coerceAtLeast(0L) else 0L
        mutableLongStateOf((durationSec - elapsedSec).coerceAtLeast(0L))
    }

    LaunchedEffect(activeSub?.id, activeSub?.status) {
        if (activeSub != null && activeSub.status == SubmissionWorkflowStatus.IN_PROGRESS) {
            while (remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds = (remainingSeconds - 1L).coerceAtLeast(0L)
            }
        }
    }

    Scaffold(
        topBar = {
            MedAsTopAppBar(
                title = "Daily Theory Assessment",
                subtitle = AcademicDateUtils.formatEpochDay(state.epochDay),
                onNavigateBack = onNavigateBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.isBusy) {
                item {
                    MedAsSurfaceCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(
                                text = state.busyLabel.ifBlank { "Working..." },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // Locked state if mandatory schedule topics not completed
            if (!state.daySummary.isDailyTestUnlocked && activeSub == null) {
                item {
                    val remaining = (state.daySummary.mandatoryTotalCount - state.daySummary.mandatoryCompletedCount).coerceAtLeast(0)
                    MedAsSurfaceCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Assessment Locked Until Schedule Completion",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (state.daySummary.mandatoryTotalCount == 0) {
                                        "No mandatory topics have been scheduled for ${AcademicDateUtils.formatEpochDay(state.epochDay)}."
                                    } else {
                                        "Completed ${state.daySummary.mandatoryCompletedCount} of ${state.daySummary.mandatoryTotalCount} mandatory topics. Complete $remaining remaining topic(s) to unlock this Daily Theory Test."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenDailySchedule) {
                                Text("Go to Daily Schedule")
                            }
                            if (state.adminAccess.isAdmin && state.daySummary.totalCount > 0) {
                                OutlinedButton(onClick = { showAdminConfigDialog = true }) {
                                    Text("Configure Test (Admin)")
                                }
                            }
                        }
                    }
                }
            } else if (activeSub == null) {
                // Unlocked & Ready: Instructions + Start Test
                item {
                    MedAsSurfaceCard {
                        Text(
                            text = test?.title ?: "Daily Theory Assessment — ${AcademicDateUtils.formatEpochDay(state.epochDay, "dd MMM yyyy")}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Strictly scoped to today's completed topics: ${state.daySummary.topics.joinToString(", ") { it.topicTitle }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Marks: ${test?.totalMarks ?: (state.daySummary.totalCount.coerceIn(2, 5) * 5)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("Duration: ${test?.durationMinutes ?: 45} min", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("Questions: ${test?.questionCount ?: state.daySummary.totalCount.coerceIn(2, 5)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Examination Instructions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = test?.instructions?.ifBlank {
                                "1. Write structured MBBS answers using standard textbook terminology.\n2. You may type answers directly or upload handwritten photographs / PDF sheets.\n3. Answers auto-save while in progress. Once submitted, editing is locked.\n4. Provisional AI evaluation is reviewed and published by the Administrator."
                            } ?: "1. Questions are generated strictly from today's completed topics.\n2. Type answers or upload handwritten pages/PDFs.\n3. Final results are published after Administrator review.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.startOrResumeTest() },
                                enabled = !state.isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Start Daily Theory Test")
                            }
                            if (state.adminAccess.isAdmin) {
                                OutlinedButton(onClick = { showAdminConfigDialog = true }) {
                                    Text("Configure")
                                }
                            }
                        }
                    }
                }
            } else if (activeSub.status == SubmissionWorkflowStatus.IN_PROGRESS && test != null) {
                // Active Examination Writing Interface with Timer + Typed + Handwritten Uploads
                item {
                    MedAsSurfaceCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(test.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Total: ${test.totalMarks} Marks • Auto-save active",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = if (remainingSeconds < 300) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primary,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Timer,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = if (remainingSeconds < 300) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                                    )
                                    val mins = remainingSeconds / 60
                                    val secs = remainingSeconds % 60
                                    Text(
                                        text = "%02d:%02d".format(mins, secs),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (remainingSeconds < 300) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // General multi-page handwritten sheet uploader
                item {
                    MedAsSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Handwritten Answer Booklet (Photos / PDF)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Upload full handwritten pages in strict page order, or attach pages per question below.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    activeUploadQuestionId = null
                                    filePicker.launch(arrayOf("image/*", "application/pdf"))
                                }
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Upload")
                            }
                        }
                        if (activeSub.uploadedSheets.isNotEmpty()) {
                            activeSub.uploadedSheets.sortedBy { it.pageOrder }.forEach { page ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                        Text("Page ${page.pageOrder}: ${page.fileName}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { viewModel.removeAnswerSheet(null, page.pageOrder) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Question-by-question answer editors
                itemsIndexed(test.questions, key = { _, q -> q.id }) { idx, q ->
                    val qAnswer = activeSub.answers.firstOrNull { it.questionId == q.id }
                    val currentText = draftAnswers[q.id] ?: qAnswer?.typedAnswer.orEmpty()
                    MedAsSurfaceCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Q${idx + 1} • ${q.resolvedType.label} (${q.subjectName})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${q.maxMarks} Marks",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(text = q.questionText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        if (q.topicTitle.isNotBlank()) {
                            Text(
                                text = "Topic: ${q.topicTitle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = currentText,
                            onValueChange = { updated ->
                                draftAnswers[q.id] = updated
                                viewModel.autoSaveAnswer(q.id, updated)
                            },
                            label = { Text("Typed Theory Answer (Auto-saved)") },
                            placeholder = { Text("Write structured headings, clinical points, mechanisms, and management...") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 4
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${qAnswer?.attachedPages?.size ?: 0} sheet(s) attached to Q${idx + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    activeUploadQuestionId = q.id
                                    filePicker.launch(arrayOf("image/*", "application/pdf"))
                                }
                            ) {
                                Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Attach Photo / PDF")
                            }
                        }
                        qAnswer?.attachedPages?.sortedBy { it.pageOrder }?.forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("  • Page ${p.pageOrder}: ${p.fileName}", style = MaterialTheme.typography.labelSmall)
                                IconButton(onClick = { viewModel.removeAnswerSheet(q.id, p.pageOrder) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                // Final Submit CTA
                item {
                    Button(
                        onClick = { showSubmitConfirm = true },
                        enabled = !state.isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Submit Daily Theory Test for Evaluation")
                    }
                }
            } else if (activeSub != null && test != null) {
                // Submitted / Under Evaluation / Published Result View
                item {
                    StudentEvaluationResultSection(
                        submission = activeSub,
                        questions = test.questions,
                        passingMarks = test.passingMarks,
                        onOpenFullPostTestReview = onOpenPostTestReview
                    )
                }
                item {
                    MedAsSurfaceCard(
                        containerColor = if (activeSub.synced) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                        },
                        borderColor = if (activeSub.synced) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                        }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (activeSub.synced) Icons.Filled.CheckCircle else Icons.Filled.Send,
                                contentDescription = null,
                                tint = if (activeSub.synced) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (activeSub.synced) {
                                        "Delivered to Admin Portal"
                                    } else {
                                        "Pending Cloud Delivery to Admin Portal"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (activeSub.synced) {
                                        "Your test paper and answers are synced for AI evaluation and Administrator review."
                                    } else {
                                        "Tap below to upload this submission immediately to the Admin Portal for AI evaluation."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (activeSub.synced) {
                            OutlinedButton(
                                onClick = { viewModel.syncSubmissionToAdminNow() },
                                enabled = !state.isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Re-Sync with Admin Portal")
                            }
                        } else {
                            Button(
                                onClick = { viewModel.syncSubmissionToAdminNow() },
                                enabled = !state.isBusy,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send to Admin Portal Now")
                            }
                        }
                    }
                }
                if (state.adminAccess.isAdmin) {
                    item {
                        OutlinedButton(
                            onClick = { onOpenAdminReview(activeSub.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open in Administrator Evaluation Review Console")
                        }
                    }
                }
            }

            // Historical Published Daily Theory Test Performance
            val publishedHistory = state.pastDailySubmissions.filter { it.isPublishedToStudent }
            if (publishedHistory.isNotEmpty()) {
                item {
                    MedAsSurfaceCard {
                        Text(
                            text = "Published Daily Theory Test History",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        publishedHistory.take(10).forEach { sub ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.assessmentTitle, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${sub.subjectName} • ${sub.submittedAtEpochMs?.let { AcademicDateUtils.formatDateTime(it, "dd MMM yyyy") } ?: ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${formatMarks(sub.finalApprovedMarks ?: 0.0)} / ${sub.maxMarks}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (showSubmitConfirm) {
        AlertDialog(
            onDismissRequest = { showSubmitConfirm = false },
            title = { Text("Confirm Final Submission") },
            text = {
                Text(
                    "Once submitted, your Daily Theory Assessment will be locked against editing and sent to the Strict AI Evaluation Engine for provisional marking, followed by Administrator review and official publication."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSubmitConfirm = false
                    viewModel.submitTest()
                }) { Text("Submit Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitConfirm = false }) { Text("Continue Writing") }
            }
        )
    }

    if (showAdminConfigDialog && state.adminAccess.isAdmin) {
        var totalMarks by remember { mutableStateOf((test?.totalMarks ?: 25).toString()) }
        var passingMarks by remember { mutableStateOf((test?.passingMarks ?: 13).toString()) }
        var duration by remember { mutableStateOf((test?.durationMinutes ?: 45).toString()) }
        var qCount by remember { mutableStateOf((test?.questionCount ?: 4).toString()) }
        var instructions by remember { mutableStateOf(test?.instructions.orEmpty()) }
        var selectedTypes by remember {
            mutableStateOf(
                setOf(
                    TheoryQuestionType.SHORT_ANSWER,
                    TheoryQuestionType.STRUCTURED,
                    TheoryQuestionType.CLINICAL_CASE
                )
            )
        }
        AlertDialog(
            onDismissRequest = { showAdminConfigDialog = false },
            title = { Text("Configure Daily Theory Test") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = totalMarks,
                            onValueChange = { totalMarks = it },
                            label = { Text("Total Marks") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = passingMarks,
                            onValueChange = { passingMarks = it },
                            label = { Text("Passing") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = duration,
                            onValueChange = { duration = it },
                            label = { Text("Minutes") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = qCount,
                            onValueChange = { qCount = it },
                            label = { Text("Questions") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TheoryQuestionType.entries.forEach { t ->
                            val active = t in selectedTypes
                            FilterChip(
                                selected = active,
                                onClick = {
                                    selectedTypes = if (active && selectedTypes.size > 1) selectedTypes - t else selectedTypes + t
                                },
                                label = { Text(t.label.substringBefore(" (")) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = instructions,
                        onValueChange = { instructions = it },
                        label = { Text("Instructions") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val tm = totalMarks.toIntOrNull() ?: 25
                    val pm = passingMarks.toIntOrNull() ?: (tm / 2)
                    val dur = duration.toIntOrNull() ?: 45
                    val qc = qCount.toIntOrNull() ?: 4
                    viewModel.generateDailyTestAsAdmin(tm, pm, dur, qc, selectedTypes.toList(), instructions)
                    showAdminConfigDialog = false
                }) { Text("Generate") }
            },
            dismissButton = {
                TextButton(onClick = { showAdminConfigDialog = false }) { Text("Cancel") }
            }
        )
    }
}

fun resolveFileMeta(context: Context, uri: Uri): Pair<String, String> {
    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
    var name = if (mime == "application/pdf") "answer_sheet.pdf" else "answer_page.jpg"
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it }
                }
            }
        }
    }
    return name to mime
}
